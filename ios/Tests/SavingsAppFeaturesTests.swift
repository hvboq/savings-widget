import XCTest
@testable import SavingsWidget

final class SavingsAppFeaturesTests: XCTestCase {
    private let today = CalendarDate(2026, 6, 15)

    private func makeSavings(
        id: String,
        name: String = "적금",
        start: CalendarDate = CalendarDate(2026, 1, 10),
        maturity: CalendarDate = CalendarDate(2027, 1, 10),
        current: Int64,
        currentDate: CalendarDate? = nil,
        monthly: Int64 = 1_000_000,
        final: Int64 = 12_300_000,
        rate: Double = 4.5
    ) -> Savings {
        Savings(
            id: id, name: name, startDate: start, maturityDate: maturity,
            currentAmount: current, currentAmountDate: currentDate ?? today,
            monthlyAmount: monthly, finalAmount: final, interestRate: rate
        )
    }

    func testInitialRateTextMatchesFormatRateNumberAndOmitsZero() {
        XCTAssertEqual(SavingsEditView.initialRateText(for: 0), "")
        XCTAssertEqual(SavingsEditView.initialRateText(for: -0.0), "")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 4.0), "4")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 4.5), "4.5")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 3.255), "3.26")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 3.1500000000000004), "3.15")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 1.005), "1.01")
        XCTAssertEqual(SavingsEditView.initialRateText(for: .nan), "")
        XCTAssertEqual(SavingsEditView.initialRateText(for: .infinity), "")
    }

    func testPreviewSizesIncludeSmallMediumAndLargeDimensions() {
        XCTAssertEqual(PreviewSize.allCases, [.small, .medium, .large])
        XCTAssertEqual(PreviewSize.small.maxWidth, 164)
        XCTAssertEqual(PreviewSize.small.height, 164)
        XCTAssertEqual(PreviewSize.medium.maxWidth, 344)
        XCTAssertEqual(PreviewSize.medium.height, 164)
        XCTAssertEqual(PreviewSize.large.maxWidth, 344)
        XCTAssertEqual(PreviewSize.large.height, 344)
    }

    func testFilterAndSortOrdersWithStableTieBreaking() {
        let activeFar = SavingsSnapshot(
            makeSavings(id: "far", maturity: CalendarDate(2027, 6, 15), current: 8_000_000, final: 10_000_000),
            today: today
        )
        let activeSoonA = SavingsSnapshot(
            makeSavings(id: "soonA", maturity: CalendarDate(2026, 7, 1), current: 5_000_000, final: 10_000_000),
            today: today
        )
        let activeSoonB = SavingsSnapshot(
            makeSavings(id: "soonB", maturity: CalendarDate(2026, 7, 1), current: 5_000_000, final: 10_000_000),
            today: today
        )
        let maturedToday = SavingsSnapshot(
            makeSavings(id: "dDay", maturity: today, current: 2_000_000, final: 3_000_000),
            today: today
        )
        let maturedOld = SavingsSnapshot(
            makeSavings(id: "old", maturity: CalendarDate(2026, 4, 1), current: 1_000_000, final: 9_000_000),
            today: today
        )
        let records = [activeFar, maturedOld, activeSoonA, maturedToday, activeSoonB]

        XCTAssertEqual(records.filter { SavingsFilter.all.matches($0) }.map(\.id), ["far", "old", "soonA", "dDay", "soonB"])
        XCTAssertEqual(records.filter { SavingsFilter.active.matches($0) }.map(\.id), ["far", "soonA", "soonB"])
        XCTAssertEqual(records.filter { SavingsFilter.matured.matches($0) }.map(\.id), ["old", "dDay"])

        XCTAssertEqual(SavingsSortOrder.stored.sort(records).map(\.id), ["far", "old", "soonA", "dDay", "soonB"])
        XCTAssertEqual(SavingsSortOrder.maturitySoon.sort(records).map(\.id), ["soonA", "soonB", "far", "dDay", "old"])
        // maturedOld displays its finalAmount (9,000,000) which exceeds activeFar (8,000,000).
        XCTAssertEqual(SavingsSortOrder.amountDesc.sort(records).map(\.id), ["old", "far", "soonA", "soonB", "dDay"])
        // maturedOld and maturedToday both have progress 1.0, preserving stored order between them.
        XCTAssertEqual(SavingsSortOrder.progressDesc.sort(records).map(\.id), ["old", "dDay", "far", "soonA", "soonB"])

        let summary = PortfolioSummary(records, today: today)
        XCTAssertEqual(summary.totalCount, 5)
        XCTAssertEqual(summary.activeCount, 3)
        XCTAssertEqual(summary.maturedCount, 2)
    }

    func testScheduleInsightComputesMilestonesAndUpcomingThreeDeposits() {
        let start = CalendarDate(2026, 1, 10)
        let maturity = CalendarDate(2027, 1, 10)
        let item = makeSavings(
            id: "plan", start: start, maturity: maturity,
            current: 1_000_000, currentDate: start,
            monthly: 1_000_000, final: 12_247_455, rate: 4.5
        )
        let insight = SavingsScheduleInsight(item, today: start)

        XCTAssertFalse(insight.isMatured)
        XCTAssertEqual(insight.remainingDepositCount, 11)
        XCTAssertEqual(insight.upcomingDeposits, [
            UpcomingDeposit(installment: 2, date: CalendarDate(2026, 2, 10), projectedAmount: 2_000_000),
            UpcomingDeposit(installment: 3, date: CalendarDate(2026, 3, 10), projectedAmount: 3_000_000),
            UpcomingDeposit(installment: 4, date: CalendarDate(2026, 4, 10), projectedAmount: 4_000_000)
        ])

        // 25% = 3,061,863.75 -> reached at 4th deposit (Apr 10, 4M)
        // 50% = 6,123,727.50 -> reached at 7th deposit (Jul 10, 7M)
        // 75% = 9,185,591.25 -> reached at 10th deposit (Oct 10, 10M)
        XCTAssertEqual(insight.milestones.map(\.kind), [.quarter, .half, .threeQuarters, .maturity])
        XCTAssertEqual(insight.milestones.map(\.isReached), [false, false, false, false])
        XCTAssertEqual(insight.milestones.map(\.expectedDate), [
            CalendarDate(2026, 4, 10),
            CalendarDate(2026, 7, 10),
            CalendarDate(2026, 10, 10),
            maturity
        ])
        XCTAssertEqual(insight.milestones.map(\.targetAmount), [3_061_864, 6_123_728, 9_185_591, 12_247_455])
        XCTAssertEqual(SavingsScheduleInsight.compactDate(CalendarDate(2026, 4, 10)), "26.04.10")
    }

    func testScheduleInsightMidwayMarksReachedMilestones() {
        let start = CalendarDate(2026, 1, 31)
        let maturity = CalendarDate(2027, 1, 31)
        let midway = CalendarDate(2026, 7, 1) // 6 deposits paid (Jan 31 .. Jun 30) -> 6M / 10M = 60%
        let item = makeSavings(
            id: "mid", start: start, maturity: maturity,
            current: 6_000_000, currentDate: midway,
            monthly: 1_000_000, final: 10_000_000
        )
        let insight = SavingsScheduleInsight(item, today: midway)

        XCTAssertEqual(insight.milestones[0].isReached, true)
        XCTAssertNil(insight.milestones[0].expectedDate)
        XCTAssertEqual(insight.milestones[1].isReached, true)
        XCTAssertNil(insight.milestones[1].expectedDate)
        XCTAssertEqual(insight.milestones[2].isReached, false)
        XCTAssertEqual(insight.milestones[2].expectedDate, CalendarDate(2026, 8, 31))
        XCTAssertEqual(insight.milestones[3].isReached, false)
        XCTAssertEqual(insight.milestones[3].expectedDate, maturity)
        XCTAssertEqual(insight.upcomingDeposits.map(\.date), [
            CalendarDate(2026, 7, 31),
            CalendarDate(2026, 8, 31),
            CalendarDate(2026, 9, 30)
        ])
        XCTAssertEqual(insight.upcomingDeposits.map(\.installment), [7, 8, 9])
    }

    func testScheduleInsightHandlesZeroGoalZeroMonthlyMaturedAndExtremeAmounts() {
        let start = CalendarDate(2026, 1, 10)
        let maturity = CalendarDate(2027, 1, 10)

        // 0원 목표
        let zeroGoal = makeSavings(id: "z0", start: start, maturity: maturity, current: 0, currentDate: start, monthly: 500_000, final: 0)
        let zeroGoalInsight = SavingsScheduleInsight(zeroGoal, today: start)
        XCTAssertEqual(zeroGoalInsight.milestones.map(\.isReached), [false, false, false, false])
        XCTAssertEqual(zeroGoalInsight.milestones.map(\.expectedDate), [nil, nil, nil, maturity])
        XCTAssertEqual(zeroGoalInsight.milestones.map(\.targetAmount), [nil, nil, nil, nil])

        // 월 납입액 0원: 미달성 구간은 만기일로 귀결, 누적 예상액은 nil
        let zeroMonthly = makeSavings(id: "m0", start: start, maturity: maturity, current: 3_000_000, currentDate: start, monthly: 0, final: 10_000_000)
        let zeroMonthlyInsight = SavingsScheduleInsight(zeroMonthly, today: start)
        XCTAssertEqual(zeroMonthlyInsight.milestones.map(\.isReached), [true, false, false, false])
        XCTAssertEqual(zeroMonthlyInsight.milestones.map(\.expectedDate), [nil, maturity, maturity, maturity])
        XCTAssertTrue(zeroMonthlyInsight.upcomingDeposits.allSatisfy { $0.projectedAmount == nil })

        // 만기 후
        let matured = makeSavings(id: "done", start: start, maturity: maturity, current: 11_000_000, currentDate: CalendarDate(2026, 12, 10), monthly: 1_000_000, final: 12_300_000)
        let maturedInsight = SavingsScheduleInsight(matured, today: CalendarDate(2027, 2, 1))
        XCTAssertTrue(maturedInsight.isMatured)
        XCTAssertTrue(maturedInsight.upcomingDeposits.isEmpty)
        XCTAssertEqual(maturedInsight.remainingDepositCount, 0)
        XCTAssertEqual(maturedInsight.milestones.map(\.isReached), [true, true, true, true])
        XCTAssertEqual(maturedInsight.milestones.last?.expectedDate, maturity)

        // 대액(Int64.max 근접) 오버플로우 안전 처리
        let extreme = makeSavings(id: "big", start: start, maturity: maturity, current: Int64.max / 4, currentDate: start, monthly: Int64.max / 2, final: Int64.max)
        let extremeInsight = SavingsScheduleInsight(extreme, today: start)
        XCTAssertEqual(extremeInsight.milestones.count, 4)
        XCTAssertEqual(extremeInsight.milestones[0].isReached, false)
        XCTAssertEqual(extremeInsight.milestones[0].expectedDate, CalendarDate(2026, 2, 10))
        XCTAssertEqual(extremeInsight.milestones[1].expectedDate, CalendarDate(2026, 2, 10))
        XCTAssertEqual(extremeInsight.milestones[2].expectedDate, CalendarDate(2026, 3, 10))
        XCTAssertEqual(extremeInsight.milestones[3].targetAmount, Int64.max)
        XCTAssertEqual(extremeInsight.upcomingDeposits.count, 3)
        XCTAssertNotNil(extremeInsight.upcomingDeposits[0].projectedAmount)
        XCTAssertNil(extremeInsight.upcomingDeposits[1].projectedAmount)
        XCTAssertNil(extremeInsight.upcomingDeposits[2].projectedAmount)
    }
}
