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

    @MainActor func testYouthInterestMatchesEditListAndPortfolioWidget() {
        let day = CalendarDate(2026, 12, 4)
        var youth = makeSavings(id: "youth-interest", current: 11_000_000, currentDate: day, final: 12_660_000)
        youth.type = .youth
        youth.monthlyBenefit = 30_000
        let record = SavingsSnapshot(youth, today: day)
        let status = record.status
        XCTAssertEqual(status.principalAtMaturity, 12_000_000)
        XCTAssertEqual(status.totalBenefit, 360_000)
        XCTAssertEqual(status.expectedInterest, 300_000)
        XCTAssertEqual(PortfolioSummary([record], today: day).interest, Decimal(status.expectedInterest))
        XCTAssertEqual(WidgetPortfolioSnapshot(items: [youth], today: day).totalExpectedInterest, status.expectedInterest)
    }

    @MainActor func testInitialRateTextPreservesThreeDecimalsAndHandlesBoundaries() {
        XCTAssertEqual(SavingsEditView.initialRateText(for: 0), "")
        XCTAssertEqual(SavingsEditView.initialRateText(for: -0.0), "")
        XCTAssertEqual(SavingsEditView.initialRateText(for: -1), "")
        XCTAssertEqual(SavingsEditView.initialRateText(for: .nan), "")
        XCTAssertEqual(SavingsEditView.initialRateText(for: .infinity), "")
        XCTAssertEqual(SavingsEditView.initialRateText(for: -.infinity), "")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 4.0), "4")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 3.5), "3.5")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 3.25), "3.25")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 3.125), "3.125")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 12.340), "12.34")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 3.1500000000000004), "3.15")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 3.1255), "3.126")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 0.0004), "")
        XCTAssertEqual(SavingsEditView.initialRateText(for: 0.0005), "0.001")
    }

    @MainActor func testDeepLinkApplicationIgnoresInvalidURLsAndMissingIDsWithoutClearingAlerts() throws {
        let first = makeSavings(id: "first", name: "청년 적금", current: 1_000_000)
        let second = makeSavings(id: "second", name: "여행 적금", current: 2_000_000)
        let items = [first, second]

        var editor: Savings? = first
        var deletion: Savings? = second

        // 유효하지 않은 URL은 editor와 deletion 상태를 건드리지 않는다.
        let invalidURLs = [
            "https://portfolio",
            "savingswidget://unknown",
            "savingswidget://savings/",
            "savingswidget://add?extra=1"
        ]
        for raw in invalidURLs {
            let url = try XCTUnwrap(URL(string: raw))
            XCTAssertEqual(SavingsListView.resolveDeepLink(url, items: items), .ignored, raw)
            XCTAssertFalse(SavingsListView.applyDeepLink(url, items: items, today: today, editor: &editor, deletion: &deletion), raw)
            XCTAssertEqual(editor, first)
            XCTAssertEqual(deletion, second)
        }

        // 존재하지 않는 ID도 editor와 deletion 상태를 유지한다.
        let missingURL = SavingsWidgetSupport.widgetURL(for: "missing-id")
        XCTAssertEqual(SavingsListView.resolveDeepLink(missingURL, items: items), .ignored)
        XCTAssertFalse(SavingsListView.applyDeepLink(missingURL, items: items, today: today, editor: &editor, deletion: &deletion))
        XCTAssertEqual(editor, first)
        XCTAssertEqual(deletion, second)

        // 존재하는 ID로 전환하면 deletion을 닫고 새 적금을 연다.
        let secondURL = SavingsWidgetSupport.widgetURL(for: second.id)
        XCTAssertTrue(SavingsListView.applyDeepLink(secondURL, items: items, today: today, editor: &editor, deletion: &deletion))
        XCTAssertEqual(editor, second)
        XCTAssertNil(deletion)

        // portfolio URL은 열려 있는 시트와 삭제 알림을 모두 닫는다.
        deletion = first
        XCTAssertTrue(SavingsListView.applyDeepLink(SavingsWidgetSupport.portfolioURL, items: items, today: today, editor: &editor, deletion: &deletion))
        XCTAssertNil(editor)
        XCTAssertNil(deletion)

        // add URL은 삭제 알림을 닫고 새 초안을 생성한다.
        deletion = first
        XCTAssertTrue(SavingsListView.applyDeepLink(SavingsWidgetSupport.widgetURL(for: nil), items: items, today: today, editor: &editor, deletion: &deletion))
        XCTAssertNil(deletion)
        let created = try XCTUnwrap(editor)
        XCTAssertEqual(created.startDate, today)
        XCTAssertEqual(created.maturityDate, today.plusMonths(12))
        XCTAssertFalse(items.contains { $0.id == created.id })
    }

    @MainActor func testListDeletionDisplayNameFallsBackForBlankNames() {
        XCTAssertEqual(SavingsListView.deletionDisplayName(for: makeSavings(id: "1", name: "", current: 0)), "적금")
        XCTAssertEqual(SavingsListView.deletionDisplayName(for: makeSavings(id: "2", name: "  \n\t ", current: 0)), "적금")
        XCTAssertEqual(SavingsListView.deletionDisplayName(for: makeSavings(id: "3", name: "  청년 적금\n ", current: 0)), "청년 적금")
    }

    @MainActor func testSanitizeRateChangeNormalizesRejectsNonAsciiAndAllowsDeletion() {
        XCTAssertEqual(SavingsEditView.sanitizeRateChange(previous: "", input: "3,125"), "3.125")
        XCTAssertEqual(SavingsEditView.sanitizeRateChange(previous: "4.5", input: "١٢.٣"), "4.5")
        XCTAssertEqual(SavingsEditView.sanitizeRateChange(previous: "123", input: "1234"), "123")
        XCTAssertEqual(SavingsEditView.sanitizeRateChange(previous: "12345", input: "1234"), "1234")
        XCTAssertEqual(SavingsEditView.sanitizeRateChange(previous: "12345", input: "123456"), "")
        XCTAssertEqual(SavingsEditView.sanitizeRateChange(previous: "abc", input: "abcd"), "")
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

    @MainActor func testMoveStartPreservesPresetCustomAndMonthEndTerms() {
        let monthEndStart = CalendarDate(2025, 1, 31)
        let customMonthEnd = monthEndStart.plusMonths(3) // 2025-04-30
        let shiftedStart = CalendarDate(2025, 3, 4)
        XCTAssertEqual(
            SavingsEditView.moveStart(start: monthEndStart, maturity: customMonthEnd, newStart: shiftedStart),
            CalendarDate(2025, 6, 4)
        )
        let arbitraryEnd = CalendarDate(2025, 5, 15)
        XCTAssertEqual(
            SavingsEditView.moveStart(start: monthEndStart, maturity: arbitraryEnd, newStart: shiftedStart),
            arbitraryEnd
        )
    }

    @MainActor func testEditSafeArithmeticPreventsWrappingOverflow() {
        let amountLimit: Int64 = 9_999_999_999_999
        let start = CalendarDate(2026, 1, 31)
        let maturity = CalendarDate(2027, 1, 31)

        // 일정대로 납입한 원금 추천
        XCTAssertEqual(
            SavingsEditView.safeScheduledPrincipal(startDate: start, maturityDate: maturity, monthlyAmount: 500_000, today: CalendarDate(2026, 2, 28)),
            1_000_000
        )
        XCTAssertNil(SavingsEditView.safeScheduledPrincipal(startDate: start, maturityDate: maturity, monthlyAmount: Int64.max / 2, today: CalendarDate(2026, 3, 31)))
        XCTAssertNil(SavingsEditView.safeScheduledPrincipal(startDate: start, maturityDate: maturity, monthlyAmount: amountLimit, today: CalendarDate(2026, 2, 28)))
        XCTAssertNil(SavingsEditView.safeScheduledPrincipal(startDate: start, maturityDate: start, monthlyAmount: 100_000, today: start))

        // 단리·세후 만기 예상 추천
        XCTAssertEqual(
            SavingsEditView.safeEstimateFinalAmount(monthlyAmount: 100_000, interestRate: 4.0, depositCount: 12),
            SavingsCalculator.estimateFinalAmount(100_000, 4.0, 12)
        )
        XCTAssertNil(SavingsEditView.safeEstimateFinalAmount(monthlyAmount: amountLimit, interestRate: 4.0, depositCount: 12))
        XCTAssertNil(SavingsEditView.safeEstimateFinalAmount(monthlyAmount: Int64.max / 2, interestRate: 4.0, depositCount: 12))
        XCTAssertNil(SavingsEditView.safeEstimateFinalAmount(monthlyAmount: 100_000, interestRate: .nan, depositCount: 12))
        XCTAssertNil(SavingsEditView.safeEstimateFinalAmount(monthlyAmount: 100_000, interestRate: -1.0, depositCount: 12))

        // 리베이스 및 만기 예상 원금 포화
        let item = makeSavings(id: "rebased", start: start, maturity: maturity, current: 100_000, currentDate: start, monthly: 100_000)
        XCTAssertEqual(SavingsEditView.safeRebasedPrincipal(for: item, from: start, to: CalendarDate(2026, 2, 28)), 200_000)
        let overflowItem = makeSavings(id: "ovf", start: start, maturity: maturity, current: Int64.max - 100, currentDate: start, monthly: 200)
        XCTAssertNil(SavingsEditView.safeRebasedPrincipal(for: overflowItem, from: start, to: CalendarDate(2026, 2, 28)))
        XCTAssertEqual(SavingsCalculator.projectedPrincipalAtMaturity(estimatedPrincipal: Int64.max - 10, remainingCount: 5, monthlyAmount: 1_000), Int64.max)
    }

    @MainActor func testEditSafeInterestOverflowAndStrictRateValidation() {
        XCTAssertEqual(SavingsCalculator.expectedInterest(finalAmount: 1, projectedPrincipal: Int64.min), Int64.max)
        XCTAssertEqual(SavingsCalculator.expectedInterest(finalAmount: Int64.max, projectedPrincipal: Int64.min), Int64.max)
        XCTAssertEqual(SavingsCalculator.expectedInterest(finalAmount: 100, projectedPrincipal: 100), 0)
        XCTAssertEqual(SavingsCalculator.expectedInterest(finalAmount: 50, projectedPrincipal: 100), 0)
        XCTAssertEqual(SavingsCalculator.expectedInterest(finalAmount: 12_300_000, projectedPrincipal: 12_000_000), 300_000)
        XCTAssertEqual(SavingsCalculator.expectedInterest(finalAmount: 12_660_000, projectedPrincipal: 12_000_000, totalBenefit: 360_000), 300_000)
        XCTAssertEqual(SavingsCalculator.expectedInterest(finalAmount: 12_360_000, projectedPrincipal: 12_000_000, totalBenefit: 360_000), 0)
        XCTAssertEqual(SavingsCalculator.expectedInterest(finalAmount: 12_300_000, projectedPrincipal: 12_000_000, totalBenefit: 360_000), 0)

        XCTAssertTrue(SavingsEditView.isValidRateInput("4.5"))
        XCTAssertFalse(SavingsEditView.isValidRateInput("4.5\n"))
        XCTAssertFalse(SavingsEditView.isValidRateInput("\n4.5"))
        XCTAssertEqual(SavingsEditView.sanitizeRateChange(previous: "4.5", input: "4.5\n"), "4.5")
    }

    func testCalendarDateInstantHandlesBceAndLeapDay() throws {
        let utc = try XCTUnwrap(TimeZone(secondsFromGMT: 0))
        let bceLeap = CalendarDate(-4, 2, 29)
        let oneBce = CalendarDate(0, 1, 1)
        let zeroLeap = CalendarDate(0, 2, 29)

        XCTAssertEqual(CalendarDate(bceLeap.pickerDate, in: utc), bceLeap)
        XCTAssertEqual(CalendarDate(oneBce.pickerDate, in: utc), oneBce)
        XCTAssertEqual(CalendarDate(zeroLeap.pickerDate, in: utc), zeroLeap)
        XCTAssertEqual(CalendarDate(Date(timeIntervalSince1970: 1e20), in: utc), CalendarDate(1970, 1, 1))
    }

    @MainActor func testCanSaveAndNormalizationFollowFiveTypesAndTaxSkipRules() {
        let start = CalendarDate(2026, 1, 10)
        let maturity = CalendarDate(2026, 4, 10) // 3회 납입

        // 정기적금: 과세 스킵 시 월 납입액 원금 합계 자동 채움, 13자리 초과 시 차단
        var regularSkip = makeSavings(id: "r-skip", start: start, maturity: maturity, current: 0, monthly: 100_000, final: 0)
        regularSkip.taxType = .skipped
        XCTAssertTrue(SavingsEditView.canSave(regularSkip))
        XCTAssertEqual(SavingsEditView.normalizedForSave(regularSkip).finalAmount, 300_000)

        var regularSkipOverflow = regularSkip
        regularSkipOverflow.monthlyAmount = 9_999_999_999_999
        XCTAssertFalse(SavingsEditView.canSave(regularSkipOverflow))

        // 청년·정책적금: 과세 스킵 시 월 납입액 + 정부기여금 합산
        var youthSkip = regularSkip
        youthSkip.type = .youth
        youthSkip.monthlyAmount = 500_000
        youthSkip.monthlyBenefit = 30_000
        XCTAssertTrue(SavingsEditView.canSave(youthSkip))
        XCTAssertEqual(SavingsEditView.normalizedForSave(youthSkip).finalAmount, 1_590_000)

        // 정기예금: 원금만으로 저장 가능, 월 납입/기여금 0 정규화 및 만기 금액 원금 채움
        var deposit = makeSavings(id: "dep", start: start, maturity: maturity, current: 10_000_000, monthly: 500_000, final: 0)
        deposit.type = .deposit
        deposit.monthlyBenefit = 10_000
        XCTAssertTrue(SavingsEditView.canSave(deposit))
        let normalizedDeposit = SavingsEditView.normalizedForSave(deposit)
        XCTAssertEqual(normalizedDeposit.monthlyAmount, 0)
        XCTAssertEqual(normalizedDeposit.monthlyBenefit, 0)
        XCTAssertEqual(normalizedDeposit.finalAmount, 10_000_000)

        var emptyDeposit = deposit
        emptyDeposit.currentAmount = 0
        XCTAssertFalse(SavingsEditView.canSave(emptyDeposit))

        // 자유적금: 목표 0 허용, 직접 입력 모드 시 월 납입액 0 정규화
        var freeDirect = makeSavings(id: "free", start: start, maturity: maturity, current: 0, monthly: 200_000, final: 0)
        freeDirect.type = .free
        freeDirect.freeDepositMode = .direct
        XCTAssertTrue(SavingsEditView.canSave(freeDirect))
        XCTAssertEqual(SavingsEditView.normalizedForSave(freeDirect).monthlyAmount, 0)

        // 주택청약 무기한: 시작일 == 만기일 및 0원 스킵 허용
        var openHousing = makeSavings(id: "house", start: start, maturity: start, current: 0, monthly: 0, final: 0)
        openHousing.type = .housing
        openHousing.hasMaturity = false
        XCTAssertTrue(SavingsEditView.canSave(openHousing))
    }

    @MainActor func testPresetsApplyTemplatesAndPreserveExistingDepositPrincipal() {
        let blank = Savings(
            id: "p1", name: "",
            startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10),
            currentAmount: 0, currentAmountDate: CalendarDate(2026, 1, 10),
            monthlyAmount: 0, finalAmount: 0, interestRate: 0
        )

        let youthFuture = SavingsPreset.youthFuture.apply(to: blank)
        XCTAssertEqual(youthFuture.type, .youth)
        XCTAssertEqual(youthFuture.maturityDate, CalendarDate(2029, 1, 10))
        XCTAssertEqual(youthFuture.monthlyAmount, 500_000)
        XCTAssertEqual(youthFuture.monthlyBenefit, 30_000)
        XCTAssertEqual(youthFuture.taxType, .exempt)

        let housing = SavingsPreset.housing.apply(to: blank)
        XCTAssertEqual(housing.name, "주택청약종합저축")
        XCTAssertTrue(housing.isOpenEnded)
        XCTAssertEqual(housing.monthlyAmount, 100_000)
        XCTAssertEqual(housing.finalAmount, 6_000_000)
        XCTAssertEqual(housing.taxType, .skipped)

        let depositBlank = SavingsPreset.fixedDeposit1Y.apply(to: blank)
        XCTAssertEqual(depositBlank.type, .deposit)
        XCTAssertEqual(depositBlank.currentAmount, 10_000_000)
        XCTAssertEqual(depositBlank.finalAmount, 10_296_100)
        XCTAssertEqual(depositBlank.interestRate, 3.5)

        var existingPrincipal = blank
        existingPrincipal.currentAmount = 20_000_000
        let depositExisting = SavingsPreset.fixedDeposit1Y.apply(to: existingPrincipal)
        XCTAssertEqual(depositExisting.currentAmount, 20_000_000)
    }

    @MainActor func testRebaseAndSafeDepositEstimateRespectProductTypes() {
        let baseDate = CalendarDate(2026, 1, 10)
        let laterDate = CalendarDate(2026, 4, 10)

        var directFree = makeSavings(
            id: "free-d", start: baseDate, maturity: CalendarDate(2027, 1, 10),
            current: 500_000, currentDate: baseDate, monthly: 200_000
        )
        directFree.type = .free
        directFree.freeDepositMode = .direct
        XCTAssertEqual(SavingsEditView.safeRebasedPrincipal(for: directFree, from: baseDate, to: laterDate), 500_000)

        var scheduledFree = directFree
        scheduledFree.freeDepositMode = .scheduled
        XCTAssertEqual(SavingsEditView.safeRebasedPrincipal(for: scheduledFree, from: baseDate, to: laterDate), 1_100_000)

        var openHousing = directFree
        openHousing.type = .housing
        openHousing.hasMaturity = false
        openHousing.monthlyAmount = 100_000
        XCTAssertEqual(SavingsEditView.safeRebasedPrincipal(for: openHousing, from: baseDate, to: laterDate), 800_000)

        XCTAssertEqual(
            SavingsEditView.safeEstimateDepositFinalAmount(
                principal: 10_000_000, interestRate: 3.5,
                startDate: baseDate, maturityDate: CalendarDate(2027, 1, 10)
            ),
            10_296_100
        )
        XCTAssertNil(
            SavingsEditView.safeEstimateDepositFinalAmount(
                principal: 9_999_999_999_999, interestRate: 50.0,
                startDate: baseDate, maturityDate: CalendarDate(2027, 1, 10)
            )
        )
    }

    func testScheduleInsightCoversFixedDepositDirectFreeAndOpenEndedHousing() {
        let start = CalendarDate(2026, 1, 10)
        let maturity = CalendarDate(2027, 1, 10)
        let mid = CalendarDate(2026, 7, 15)

        var deposit = makeSavings(id: "dep", start: start, maturity: maturity, current: 10_000_000, currentDate: start, monthly: 0, final: 10_296_100)
        deposit.type = .deposit
        let depositInsight = SavingsScheduleInsight(deposit, today: mid)
        XCTAssertTrue(depositInsight.upcomingDeposits.isEmpty)
        XCTAssertEqual(depositInsight.milestones.map(\.isReached), [true, true, false, false])
        XCTAssertEqual(depositInsight.milestones.last?.expectedDate, maturity)

        var directFree = makeSavings(id: "free-d", start: start, maturity: maturity, current: 3_000_000, currentDate: start, monthly: 0, final: 5_000_000)
        directFree.type = .free
        directFree.freeDepositMode = .direct
        let freeInsight = SavingsScheduleInsight(directFree, today: mid)
        XCTAssertTrue(freeInsight.upcomingDeposits.isEmpty)
        XCTAssertEqual(freeInsight.milestones.map(\.isReached), [true, true, false, false])

        var openNoGoal = makeSavings(id: "h0", start: start, maturity: maturity, current: 100_000, currentDate: start, monthly: 100_000, final: 0)
        openNoGoal.type = .housing
        openNoGoal.hasMaturity = false
        let openNoGoalInsight = SavingsScheduleInsight(openNoGoal, today: start)
        XCTAssertTrue(openNoGoalInsight.milestones.isEmpty)
        XCTAssertEqual(openNoGoalInsight.upcomingDeposits.map(\.date), [
            CalendarDate(2026, 2, 10),
            CalendarDate(2026, 3, 10),
            CalendarDate(2026, 4, 10)
        ])

        var openWithGoal = openNoGoal
        openWithGoal.finalAmount = 1_000_000
        let openWithGoalInsight = SavingsScheduleInsight(openWithGoal, today: start)
        XCTAssertEqual(openWithGoalInsight.milestones.count, 4)
        XCTAssertEqual(openWithGoalInsight.milestones.last?.expectedDate, CalendarDate(2026, 10, 10))
    }

    func testMaturitySoonSortAndPortfolioSummaryExcludeOpenEndedFromNextMaturity() {
        let activeShort = SavingsSnapshot(
            makeSavings(id: "short", maturity: CalendarDate(2026, 7, 1), current: 5_000_000),
            today: today
        )
        var openItem = makeSavings(id: "open", maturity: CalendarDate(2026, 6, 16), current: 1_000_000)
        openItem.type = .housing
        openItem.hasMaturity = false
        let openSnapshot = SavingsSnapshot(openItem, today: today)
        let matured = SavingsSnapshot(
            makeSavings(id: "done", maturity: CalendarDate(2026, 5, 1), current: 2_000_000),
            today: today
        )
        let sorted = SavingsSortOrder.maturitySoon.sort([matured, openSnapshot, activeShort])
        XCTAssertEqual(sorted.map(\.id), ["short", "open", "done"])

        let summary = PortfolioSummary([openSnapshot, activeShort], today: today)
        XCTAssertEqual(summary.nextMaturity, CalendarDate(2026, 7, 1))
        XCTAssertNil(PortfolioSummary([openSnapshot], today: today).nextMaturity)
    }

    @MainActor func testDeletionDisplayNameStripsControlAndUnicodeBidi() {
        let spoofed = makeSavings(id: "bidi-1", name: " \u{202E}청년\u{2066} 적금\u{200F}\u{061C}\n ", current: 0)
        XCTAssertEqual(SavingsListView.deletionDisplayName(for: spoofed), "청년 적금")
        let onlyBidi = makeSavings(id: "bidi-2", name: "\u{202E}\u{2066}\u{200F}\u{061C}\u{0000}\u{0085}", current: 0)
        XCTAssertEqual(SavingsListView.deletionDisplayName(for: onlyBidi), "적금")
    }
}
