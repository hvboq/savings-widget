import XCTest
@testable import SavingsWidget

final class SavingsCalculatorTests: XCTestCase {
    private let savings = Savings(
        id: "test", name: "청년 적금", startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10),
        currentAmount: 11_000_000, currentAmountDate: CalendarDate(2026, 12, 4),
        monthlyAmount: 1_000_000, finalAmount: 12_300_000, interestRate: 4.5
    )

    func testMonthEndKeepsOriginalDayAndExcludesMaturity() {
        let start = CalendarDate(2026, 1, 31)
        XCTAssertEqual(SavingsCalculator.depositDates(start, CalendarDate(2026, 5, 31)),
                       [start, CalendarDate(2026, 2, 28), CalendarDate(2026, 3, 31), CalendarDate(2026, 4, 30)])
    }

    func testClampsOnLeapDaysAndCenturies() {
        XCTAssertEqual(CalendarDate(2024, 1, 31).plusMonths(1), CalendarDate(2024, 2, 29))
        XCTAssertEqual(CalendarDate(2024, 2, 29).plusMonths(12), CalendarDate(2025, 2, 28))
        XCTAssertEqual(CalendarDate(2000, 3, 31).plusMonths(-1), CalendarDate(2000, 2, 29))
        XCTAssertEqual(CalendarDate(1900, 1, 31).plusMonths(1), CalendarDate(1900, 2, 28))
    }

    func testCalendarDayDistanceSpansDSTAndGregorianCycles() {
        XCTAssertEqual(CalendarDate(2026, 3, 7).days(until: CalendarDate(2026, 3, 9)), 2)
        XCTAssertEqual(CalendarDate(2026, 11, 2).days(until: CalendarDate(2026, 10, 31)), -2)
        XCTAssertEqual(CalendarDate(1582, 10, 4).days(until: CalendarDate(1582, 10, 15)), 11)
        XCTAssertEqual(CalendarDate(1600, 2, 29).days(until: CalendarDate(2000, 2, 29)), 146_097)
    }

    func testLocalDayFollowsTimeZoneButPickerRoundTripsInUTC() throws {
        let instant = try XCTUnwrap(ISO8601DateFormatter().date(from: "2026-03-08T06:00:00Z"))
        XCTAssertEqual(CalendarDate(instant, in: try XCTUnwrap(TimeZone(identifier: "America/Los_Angeles"))), CalendarDate(2026, 3, 7))
        XCTAssertEqual(CalendarDate(instant, in: try XCTUnwrap(TimeZone(identifier: "Asia/Seoul"))), CalendarDate(2026, 3, 8))
        let leap = CalendarDate(2024, 2, 29)
        XCTAssertEqual(CalendarDate(leap.pickerDate, in: .gmt), leap)
    }

    func testEmptyAndHundredYearCap() {
        let start = CalendarDate(2026, 3, 1)
        XCTAssertTrue(SavingsCalculator.depositDates(start, start).isEmpty)
        XCTAssertTrue(SavingsCalculator.depositDates(start, start.plusMonths(-1)).isEmpty)
        let dates = SavingsCalculator.depositDates(start, start.plusMonths(2400))
        XCTAssertEqual(dates.count, 1200)
        XCTAssertEqual(dates.last, start.plusMonths(1199))
    }

    func testStatusOnBalanceDate() {
        let s = SavingsCalculator.status(savings, savings.currentAmountDate)
        XCTAssertEqual(s.estimatedPrincipal, 11_000_000)
        XCTAssertEqual(s.principalAtMaturity, 12_000_000)
        XCTAssertEqual(s.displayAmount, 11_000_000)
        XCTAssertEqual(s.paidCount, 11)
        XCTAssertEqual(s.totalCount, 12)
        XCTAssertEqual(s.daysToMaturity, 37)
        XCTAssertEqual(s.nextDepositDate, CalendarDate(2026, 12, 10))
        XCTAssertFalse(s.isMatured)
        XCTAssertEqual(s.expectedInterest, 300_000)
        XCTAssertEqual(Format.percent(s.progress), "89%")
    }

    func testStatusAddsDepositsOnlyAfterBaseAndThroughToday() {
        XCTAssertEqual(SavingsCalculator.status(savings, CalendarDate(2026, 12, 9)).estimatedPrincipal, 11_000_000)
        let s = SavingsCalculator.status(savings, CalendarDate(2026, 12, 10))
        XCTAssertEqual(s.estimatedPrincipal, 12_000_000)
        XCTAssertEqual(s.paidCount, 12)
        XCTAssertNil(s.nextDepositDate)
        XCTAssertEqual(s.expectedInterest, 300_000)
        var rebased = savings
        rebased.currentAmountDate = CalendarDate(2026, 12, 10)
        XCTAssertEqual(SavingsCalculator.status(rebased, rebased.currentAmountDate).estimatedPrincipal, savings.currentAmount)
    }

    func testStatusOnAndAfterMaturity() {
        let s = SavingsCalculator.status(savings, savings.maturityDate)
        XCTAssertTrue(s.isMatured)
        XCTAssertEqual(s.displayAmount, 12_300_000)
        XCTAssertEqual(s.progress, 1)
        XCTAssertEqual(s.daysToMaturity, 0)
        let after = SavingsCalculator.status(savings, CalendarDate(2027, 2, 1))
        XCTAssertEqual(after.daysToMaturity, -22)
        XCTAssertEqual(after.displayAmount, 12_300_000)
    }

    func testStatusBeforeStart() {
        var future = savings
        future.startDate = CalendarDate(2026, 3, 15)
        future.maturityDate = CalendarDate(2026, 9, 15)
        future.currentAmount = 0
        future.currentAmountDate = CalendarDate(2026, 3, 1)
        future.finalAmount = 6_100_000
        let s = SavingsCalculator.status(future, future.currentAmountDate)
        XCTAssertEqual(s.estimatedPrincipal, 0)
        XCTAssertEqual(s.paidCount, 0)
        XCTAssertEqual(s.totalCount, 6)
        XCTAssertEqual(s.nextDepositDate, future.startDate)
        XCTAssertEqual(SavingsCalculator.status(future, future.startDate).estimatedPrincipal, 1_000_000)
    }

    func testProgressAndInterestClamp() {
        var item = savings
        item.currentAmount = 20_000_000
        let s = SavingsCalculator.status(item, item.currentAmountDate)
        XCTAssertEqual(s.progress, 1)
        XCTAssertEqual(Format.percent(s.progress), "100%")
        XCTAssertEqual(s.expectedInterest, 0)
        item.currentAmount = -1
        XCTAssertEqual(SavingsCalculator.status(item, item.currentAmountDate).progress, 0)
        item.finalAmount = 0
        XCTAssertEqual(SavingsCalculator.status(item, item.currentAmountDate).progress, 0)
        XCTAssertEqual(SavingsCalculator.status(item, item.maturityDate).progress, 1)
    }

    func testScheduledPrincipalAndThirteenDigitAmounts() {
        XCTAssertEqual(SavingsCalculator.scheduledPrincipal(savings.startDate, savings.maturityDate, 1_000_000, savings.currentAmountDate), 11_000_000)
        XCTAssertEqual(SavingsCalculator.scheduledPrincipal(savings.startDate, savings.maturityDate, 1_000_000, CalendarDate(2026, 1, 9)), 0)
        XCTAssertEqual(SavingsCalculator.scheduledPrincipal(savings.startDate, savings.maturityDate, 9_999_999_999_999, savings.maturityDate), 119_999_999_999_988)
    }

    func testSimpleInterestAfterTaxAndZeroRate() {
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(1_000_000, 4.5, 12), 12_247_455)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(500_000, 3.5, 24), 12_370_125)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(1_000_000, 0, 12), 12_000_000)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(9_000_000_000_000, 4.5, 12), 110_227_095_000_000)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(1_000_000, 4.5, 12, taxRate: 0), 12_292_500)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(1_000_000, 4.5, 0), 0)
    }

    func testAndroidJSONAndRoundTrip() throws {
        let android = #"[{"id":"test","name":"청년 적금","startDate":"2026-01-10","maturityDate":"2027-01-10","currentAmount":11000000,"currentAmountDate":"2026-12-04","monthlyAmount":1000000,"finalAmount":12300000,"interestRate":4.5,"futureKey":{"v":1}}]"#
        XCTAssertEqual(SavingsJson.decode(android), [savings])
        var second = savings
        second.id = "second"
        second.name = "두 번째"
        XCTAssertEqual(SavingsJson.decode(SavingsJson.encode([savings, second])), [savings, second])
        let encoded = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(SavingsJson.encode([savings]).utf8)) as? [[String: Any]])
        XCTAssertEqual(encoded.first?["startDate"] as? String, "2026-01-10")
        XCTAssertEqual(encoded.first?.count, 9)
        let missingID = android.replacingOccurrences(of: #""id":"test","#, with: "")
        let id = try XCTUnwrap(SavingsJson.decode(missingID).first?.id)
        XCTAssertNotNil(UUID(uuidString: id))
    }

    func testMalformedJSONAndDatesRejectWholeArray() {
        let valid = SavingsJson.encode([savings])
        for raw: String? in [nil, "", " \n", "not json", "{}", "[{}]", valid.replacingOccurrences(of: "2026-01-10", with: "2026-02-29"),
                             valid.replacingOccurrences(of: "2026-01-10", with: "2026-1-10"), String(valid.dropLast()) + ",{}]"] {
            XCTAssertTrue(SavingsJson.decode(raw).isEmpty)
        }
    }

    func testPortfolioUsesDisplayedMaturityAmountAndNearestDates() {
        let today = CalendarDate(2026, 12, 4)
        var matured = savings
        matured.id = "matured"
        matured.maturityDate = today
        let active = SavingsSnapshot(savings, today: today)
        let closed = SavingsSnapshot(matured, today: today)
        let summary = PortfolioSummary([active, closed], today: today)
        XCTAssertEqual(summary.current, 23_300_000)
        XCTAssertEqual(summary.goal, 24_600_000)
        XCTAssertEqual(summary.progress, 23_300_000.0 / 24_600_000, accuracy: 1e-12)
        XCTAssertEqual(summary.interest, Decimal(active.status.expectedInterest + closed.status.expectedInterest))
        XCTAssertEqual(summary.nextDeposit, CalendarDate(2026, 12, 10))
        XCTAssertEqual(summary.nextMaturity, today)
    }
}
