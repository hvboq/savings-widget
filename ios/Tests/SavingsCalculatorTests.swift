import XCTest
@testable import SavingsWidget

final class SavingsCalculatorTests: XCTestCase {
    private let savings = Savings(
        id: "test", name: "청년 적금", startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10),
        currentAmount: 11_000_000, currentAmountDate: CalendarDate(2026, 12, 4),
        monthlyAmount: 1_000_000, finalAmount: 12_300_000, interestRate: 4.5
    )

    func testEstimateInterestPreservesBoundaryAndNonFiniteFallback() {
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(1_199_999, 0.001, 1, taxRate: 0), 1_200_000)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(1_199_998, 0.001, 1, taxRate: 0), 1_199_998)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(1, .nan, 1), 1)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(1, .infinity, 1), 1)
        let start = CalendarDate(2026, 1, 1)
        let maturity = CalendarDate(2027, 1, 1)
        XCTAssertEqual(SavingsCalculator.estimateDepositFinalAmount(9_000_000_000_000, 999.999, startDate: start, maturityDate: CalendarDate(202026, 1, 1), taxRate: 0), .max)
        XCTAssertEqual(SavingsCalculator.estimateDepositFinalAmount(16_795_580, 0.001, startDate: start, maturityDate: maturity, taxRate: 0.095), 16_795_732)
        XCTAssertEqual(SavingsCalculator.estimateDepositFinalAmount(16_795_579, 0.001, startDate: start, maturityDate: maturity, taxRate: 0.095), 16_795_730)
        XCTAssertEqual(SavingsCalculator.estimateDepositFinalAmount(1, .nan, startDate: start, maturityDate: maturity), 1)
        XCTAssertEqual(SavingsCalculator.estimateDepositFinalAmount(1, .infinity, startDate: start, maturityDate: maturity), 1)
    }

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

    func testYouthInterestExcludesBenefitAndSaturates() {
        var youth = savings
        youth.type = .youth
        youth.monthlyBenefit = 30_000
        youth.finalAmount = 12_660_000
        XCTAssertEqual(SavingsCalculator.status(youth, youth.currentAmountDate).expectedInterest, 300_000)
        XCTAssertEqual(SavingsCalculator.status(youth, youth.maturityDate).expectedInterest, 300_000)
        youth.finalAmount = 12_360_000
        XCTAssertEqual(SavingsCalculator.status(youth, youth.currentAmountDate).expectedInterest, 0)
        youth.type = .regular
        youth.finalAmount = 12_660_000
        XCTAssertEqual(SavingsCalculator.status(youth, youth.currentAmountDate).expectedInterest, 660_000)
        youth.type = .youth
        youth.monthlyBenefit = -1
        XCTAssertEqual(SavingsCalculator.status(youth, youth.currentAmountDate).expectedInterest, 660_000)
        youth.monthlyBenefit = .max
        XCTAssertEqual(SavingsCalculator.status(youth, youth.currentAmountDate).expectedInterest, 0)
        youth.monthlyBenefit = 30_000
        youth.currentAmount = Int64.max - 1
        youth.monthlyAmount = 100
        XCTAssertEqual(SavingsCalculator.status(youth, youth.currentAmountDate).expectedInterest, 0)
        youth.type = .deposit
        youth.currentAmount = .min
        youth.finalAmount = 1
        XCTAssertEqual(SavingsCalculator.status(youth, youth.currentAmountDate).expectedInterest, .max)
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

    func testCalendarDateNonFiniteInstantFallsBackSafely() {
        XCTAssertEqual(CalendarDate(Date(timeIntervalSince1970: .nan), in: .current), CalendarDate(1970, 1, 1))
        XCTAssertEqual(CalendarDate(Date(timeIntervalSince1970: .infinity), in: .current), CalendarDate(1970, 1, 1))
        XCTAssertEqual(CalendarDate(Date(timeIntervalSince1970: -.infinity), in: .current), CalendarDate(1970, 1, 1))
    }

    func testMalformedJSONRejectsNonFiniteInterestRate() {
        let encoded = SavingsJson.encode([savings])
        let nonFinite = encoded.replacingOccurrences(of: #""interestRate":4.5"#, with: #""interestRate":1e400"#)
        XCTAssertTrue(nonFinite.contains("1e400"))
        XCTAssertTrue(SavingsJson.decode(nonFinite).isEmpty)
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

    func testJsonRejectsInvalidOrDuplicateIDs() throws {
        let validLong = String(repeating: "가", count: 42) // 126 UTF-8 bytes
        var validItem = savings
        validItem.id = validLong
        XCTAssertEqual(SavingsJson.decode(SavingsJson.encode([validItem])), [validItem])

        let oversized = String(repeating: "가", count: 43) // 129 UTF-8 bytes
        for badID in ["", "a\nb", "a\u{00}b", "a\u{7F}b", oversized] {
            var bad = savings
            bad.id = badID
            XCTAssertEqual(SavingsJson.encode([bad]), "", badID)
            let data = try XCTUnwrap(JSONSerialization.data(withJSONObject: [[
                "id": badID,
                "name": "청년 적금",
                "startDate": "2026-01-10",
                "maturityDate": "2027-01-10",
                "currentAmount": 11_000_000,
                "currentAmountDate": "2026-12-04",
                "monthlyAmount": 1_000_000,
                "finalAmount": 12_300_000,
                "interestRate": 4.5
            ]]))
            XCTAssertTrue(SavingsJson.decode(String(decoding: data, as: UTF8.self)).isEmpty, badID)
        }

        XCTAssertEqual(SavingsJson.encode([savings, savings]), "")
        let single = SavingsJson.encode([savings])
        let duplicated = "[" + single.dropFirst().dropLast() + "," + single.dropFirst().dropLast() + "]"
        XCTAssertTrue(SavingsJson.decode(duplicated).isEmpty)
    }

    func testFixedDepositStatusUsesElapsedDaysAndMaturityAmount() {
        let deposit = Savings(
            id: "dep-1", name: "정기예금 1년",
            startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10),
            currentAmount: 10_000_000, currentAmountDate: CalendarDate(2026, 1, 10),
            monthlyAmount: 500_000, finalAmount: 10_296_100, interestRate: 3.5,
            type: .deposit
        )
        let mid = SavingsCalculator.status(deposit, CalendarDate(2026, 7, 10))
        XCTAssertEqual(mid.estimatedPrincipal, 10_000_000)
        XCTAssertEqual(mid.displayAmount, 10_000_000)
        XCTAssertEqual(mid.progress, 181.0 / 365.0, accuracy: 1e-12)
        XCTAssertEqual(mid.paidCount, 0)
        XCTAssertEqual(mid.totalCount, 0)
        XCTAssertEqual(mid.daysToMaturity, 184)
        XCTAssertNil(mid.nextDepositDate)
        XCTAssertFalse(mid.isMatured)
        XCTAssertEqual(mid.expectedInterest, 296_100)

        let matured = SavingsCalculator.status(deposit, CalendarDate(2027, 1, 10))
        XCTAssertTrue(matured.isMatured)
        XCTAssertEqual(matured.displayAmount, 10_296_100)
        XCTAssertEqual(matured.progress, 1)

        var noFinal = deposit
        noFinal.finalAmount = 0
        XCTAssertEqual(SavingsCalculator.status(noFinal, CalendarDate(2027, 1, 10)).displayAmount, 10_000_000)
    }

    func testFreeInstallmentDirectAndScheduledStatus() {
        let direct = Savings(
            id: "free-d", name: "자유적금",
            startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10),
            currentAmount: 1_500_000, currentAmountDate: CalendarDate(2026, 1, 10),
            monthlyAmount: 300_000, finalAmount: 5_000_000, interestRate: 3.5,
            type: .free, freeDepositMode: .direct
        )
        let directStatus = SavingsCalculator.status(direct, CalendarDate(2026, 7, 10))
        XCTAssertEqual(directStatus.estimatedPrincipal, 1_500_000)
        XCTAssertEqual(directStatus.progress, 0.3, accuracy: 1e-12)
        XCTAssertEqual(directStatus.paidCount, 0)
        XCTAssertNil(directStatus.nextDepositDate)

        var directNoGoal = direct
        directNoGoal.finalAmount = 0
        XCTAssertEqual(SavingsCalculator.status(directNoGoal, CalendarDate(2026, 7, 10)).progress, 181.0 / 365.0, accuracy: 1e-12)

        let scheduled = Savings(
            id: "free-s", name: "자유적금",
            startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2026, 7, 10),
            currentAmount: 300_000, currentAmountDate: CalendarDate(2026, 1, 10),
            monthlyAmount: 300_000, finalAmount: 2_000_000, interestRate: 3.5,
            type: .free, freeDepositMode: .scheduled
        )
        let scheduledStatus = SavingsCalculator.status(scheduled, CalendarDate(2026, 3, 10))
        XCTAssertEqual(scheduledStatus.estimatedPrincipal, 900_000)
        XCTAssertEqual(scheduledStatus.paidCount, 3)
        XCTAssertEqual(scheduledStatus.totalCount, 6)
        XCTAssertEqual(scheduledStatus.nextDepositDate, CalendarDate(2026, 4, 10))
    }

    func testOpenEndedHousingStatusAndYouthPolicyBenefitEstimate() {
        let housing = Savings(
            id: "house-1", name: "주택청약종합저축",
            startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10),
            currentAmount: 100_000, currentAmountDate: CalendarDate(2026, 1, 10),
            monthlyAmount: 100_000, finalAmount: 6_000_000, interestRate: 2.8,
            type: .housing, taxType: .skipped, hasMaturity: false
        )
        XCTAssertTrue(housing.isOpenEnded)
        XCTAssertTrue(housing.usesAutoMonthlyAccrual)

        let status = SavingsCalculator.status(housing, CalendarDate(2026, 4, 10))
        XCTAssertFalse(status.isMatured)
        XCTAssertEqual(status.daysToMaturity, 0)
        XCTAssertEqual(status.paidCount, 4)
        XCTAssertEqual(status.totalCount, 4)
        XCTAssertEqual(status.estimatedPrincipal, 400_000)
        XCTAssertEqual(status.progress, 400_000.0 / 6_000_000.0, accuracy: 1e-12)
        XCTAssertEqual(status.nextDepositDate, CalendarDate(2026, 5, 10))

        XCTAssertEqual(
            SavingsCalculator.estimateFinalAmount(1_000_000, 4.5, 12, taxRate: SavingsCalculator.PREFERENTIAL_TAX_RATE),
            12_264_712
        )
        XCTAssertEqual(
            SavingsCalculator.estimateFinalAmount(500_000, 4.5, 36, taxRate: 0, monthlyBenefit: 30_000),
            20_328_750
        )
    }

    func testEstimateDepositFinalAmountMonthAndDayBasis() {
        XCTAssertEqual(
            SavingsCalculator.estimateDepositFinalAmount(
                10_000_000, 3.5,
                startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10)
            ),
            10_296_100
        )
        XCTAssertEqual(
            SavingsCalculator.estimateDepositFinalAmount(
                10_000_000, 3.5,
                startDate: CalendarDate(2026, 1, 31), maturityDate: CalendarDate(2026, 7, 31),
                taxRate: SavingsCalculator.PREFERENTIAL_TAX_RATE
            ),
            10_158_375
        )
        XCTAssertEqual(
            SavingsCalculator.estimateDepositFinalAmount(
                10_000_000, 3.65,
                startDate: CalendarDate(2026, 1, 1), maturityDate: CalendarDate(2026, 4, 11),
                taxRate: 0
            ),
            10_100_000
        )
        XCTAssertEqual(
            SavingsCalculator.estimateDepositFinalAmount(
                10_000_000, 3.5,
                startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2026, 1, 10)
            ),
            10_000_000
        )
    }

    func testExtendedFieldsRoundTripWhileDefaultsStayNineKeys() throws {
        let regularEncoded = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(SavingsJson.encode([savings]).utf8)) as? [[String: Any]])
        XCTAssertEqual(regularEncoded.first?.count, 9)

        let extended = [
            Savings(
                id: "youth-1", name: "청년미래적금",
                startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2029, 1, 10),
                currentAmount: 500_000, currentAmountDate: CalendarDate(2026, 1, 10),
                monthlyAmount: 500_000, finalAmount: 20_328_750, interestRate: 4.5,
                type: .youth, taxType: .exempt, monthlyBenefit: 30_000
            ),
            Savings(
                id: "free-1", name: "자유적금",
                startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10),
                currentAmount: 300_000, currentAmountDate: CalendarDate(2026, 1, 10),
                monthlyAmount: 300_000, finalAmount: 3_600_000, interestRate: 3.5,
                type: .free, freeDepositMode: .scheduled, taxType: .preferential
            ),
            Savings(
                id: "housing-1", name: "주택청약종합저축",
                startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10),
                currentAmount: 100_000, currentAmountDate: CalendarDate(2026, 1, 10),
                monthlyAmount: 100_000, finalAmount: 6_000_000, interestRate: 2.8,
                type: .housing, taxType: .skipped, hasMaturity: false
            )
        ]
        XCTAssertEqual(SavingsJson.decode(SavingsJson.encode(extended)), extended)
    }

    func testUnknownEnumValuesFallBackToDefaultsAndUnreadableDataIsFlagged() throws {
        let future = #"[{"id":"f","name":"미래 유형","startDate":"2026-01-10","maturityDate":"2027-01-10","currentAmount":1000,"currentAmountDate":"2026-01-10","monthlyAmount":100,"finalAmount":2000,"interestRate":3.0,"type":"pension","freeDepositMode":"weekly","taxType":"isa","hasMaturity":null}]"#
        let decoded = try XCTUnwrap(SavingsJson.decodeOrNil(future)?.first)
        XCTAssertEqual(decoded.type, .regular)
        XCTAssertEqual(decoded.freeDepositMode, .direct)
        XCTAssertEqual(decoded.taxType, .standard)
        XCTAssertTrue(decoded.hasMaturity)
        XCTAssertEqual(decoded.currentAmount, 1000)

        XCTAssertEqual(SavingsJson.decodeOrNil(nil), [])
        XCTAssertEqual(SavingsJson.decodeOrNil("  "), [])
        XCTAssertEqual(SavingsJson.decodeOrNil("[]"), [])
        XCTAssertNil(SavingsJson.decodeOrNil("{damaged"))
        XCTAssertTrue(SavingsJson.decode("{damaged").isEmpty)
    }

    func testNullIDMatchesAndroidAndSecurityGuardsRejectBadPayloads() throws {
        let encoded = SavingsJson.encode([savings])
        let objects = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(encoded.utf8)) as? [[String: Any]])
        var missingObj = try XCTUnwrap(objects.first)
        missingObj.removeValue(forKey: "id")
        let missingJSON = String(decoding: try JSONSerialization.data(withJSONObject: [missingObj], options: [.sortedKeys]), as: UTF8.self)
        var nullObj = missingObj
        nullObj["id"] = NSNull()
        let nullJSON = String(decoding: try JSONSerialization.data(withJSONObject: [nullObj], options: [.sortedKeys]), as: UTF8.self)

        let missingDecoded = try XCTUnwrap(SavingsJson.decodeOrNil(missingJSON)?.first)
        let nullDecoded = try XCTUnwrap(SavingsJson.decodeOrNil(nullJSON)?.first)
        XCTAssertEqual(nullDecoded.id, missingDecoded.id)
        XCTAssertEqual(nullDecoded.id, "00000000-0000-4000-8000-000000000000")

        let dupKey = #"[{"id":"a","id":"b","name":"중복","startDate":"2026-01-10","maturityDate":"2027-01-10","currentAmount":100,"currentAmountDate":"2026-01-10","monthlyAmount":100,"finalAmount":200,"interestRate":3.0}]"#
        XCTAssertFalse(SavingsJson.validateJsonStructure(dupKey))
        XCTAssertNil(SavingsJson.decodeOrNil(dupKey))

        let deep = String(repeating: "[", count: SavingsJson.maxNestingDepth + 1) + String(repeating: "]", count: SavingsJson.maxNestingDepth + 1)
        XCTAssertFalse(SavingsJson.validateJsonStructure(deep))
        XCTAssertNil(SavingsJson.decodeOrNil(deep))

        let negativeRate = encoded.replacingOccurrences(of: "4.5", with: "-1.0")
        XCTAssertNil(SavingsJson.decodeOrNil(negativeRate))

        var bidi = savings
        bidi.name = "청년\u{202E}적금\u{0000}"
        XCTAssertEqual(SavingsJson.decode(SavingsJson.encode([bidi])).first?.name, "청년적금")
        XCTAssertFalse(Savings.isValidID("bad\u{202E}id"))
        XCTAssertEqual(Savings.sanitizeDisplayText("  청년\u{2066}적금\u{2069}  "), "청년적금")

        // 극단 날짜·비유한 이율·포화 산술 방어
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(0, 4.0, 12), 0)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(0, 4.0, 12, monthlyBenefit: 30_000), 360_000)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(100_000, .nan, 12), 1_200_000)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(100_000, -3.0, 12), 1_200_000)
        XCTAssertEqual(SavingsCalculator.estimateFinalAmount(100_000, 4.0, 12, taxRate: .nan), 1_200_000)
        XCTAssertEqual(SavingsCalculator.estimateDepositFinalAmount(10_000_000, .infinity, startDate: CalendarDate(2026, 1, 1), maturityDate: CalendarDate(2027, 1, 1)), 10_000_000)
        XCTAssertEqual(SavingsCalculator.openEndedDepositDates(CalendarDate(CalendarDate.maxYear, 12, 1)).count, 1)
        XCTAssertEqual(CalendarDate(CalendarDate.maxYear, 12, 31).plusDays(10), CalendarDate.maxDate)
        XCTAssertEqual(CalendarDate(CalendarDate.minYear, 1, 1).plusMonths(-1), CalendarDate.minDate)

        var huge = savings
        huge.currentAmount = .max - 10
        huge.currentAmountDate = CalendarDate(2026, 1, 1)
        huge.monthlyAmount = 1_000_000
        XCTAssertEqual(SavingsCalculator.status(huge, CalendarDate(2026, 6, 10)).estimatedPrincipal, .max)
    }
}
