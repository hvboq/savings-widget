import XCTest
@testable import SavingsWidget

final class SavingsWidgetExtensionTests: XCTestCase {
    private let today = CalendarDate(2026, 12, 4)
    private let first = Savings(id: "first", name: "청년 적금", startDate: CalendarDate(2026, 1, 10),
                                maturityDate: CalendarDate(2027, 1, 10), currentAmount: 11_000_000,
                                currentAmountDate: CalendarDate(2026, 12, 4), monthlyAmount: 1_000_000,
                                finalAmount: 12_300_000, interestRate: 4.5)

    func testSelectionResolvesIDAndFallsBackToStoredOrder() {
        var second = first
        second.id = "second"
        let items = [first, second]
        XCTAssertEqual(SavingsWidgetSupport.resolveSavings(selectedID: second.id, items: items), second)
        XCTAssertEqual(SavingsWidgetSupport.resolveSavings(selectedID: "deleted", items: items), first)
        XCTAssertEqual(SavingsWidgetSupport.resolveSavings(selectedID: nil, items: items), first)
        XCTAssertNil(SavingsWidgetSupport.resolveSavings(selectedID: first.id, items: []))
    }

    func testRefreshIsOneMinuteIntoTheFollowingLocalDay() throws {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = try XCTUnwrap(TimeZone(identifier: "Asia/Seoul"))
        let dates = [
            ("2026-12-04T12:20:00+09:00", "2026-12-05T00:01:00+09:00"),
            ("2026-01-31T23:59:59+09:00", "2026-02-01T00:01:00+09:00"),
            ("2024-02-28T22:00:00+09:00", "2024-02-29T00:01:00+09:00"),
            ("2026-12-31T23:59:59+09:00", "2027-01-01T00:01:00+09:00"),
            ("2026-02-01T00:00:30+09:00", "2026-02-02T00:01:00+09:00")
        ]
        let iso = ISO8601DateFormatter()
        for (start, end) in dates {
            let date = try XCTUnwrap(iso.date(from: start))
            XCTAssertEqual(SavingsWidgetSupport.nextMidnightRefreshDate(after: date, in: calendar),
                           try XCTUnwrap(iso.date(from: end)), start)
        }
    }

    func testRefreshFollowsDaylightSavingTransitions() throws {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = try XCTUnwrap(TimeZone(identifier: "America/Los_Angeles"))
        let iso = ISO8601DateFormatter()
        for (start, end) in [("2026-03-08T00:00:30-08:00", "2026-03-09T00:01:00-07:00"),
                             ("2026-11-01T00:00:30-07:00", "2026-11-02T00:01:00-08:00")] {
            XCTAssertEqual(SavingsWidgetSupport.nextMidnightRefreshDate(after: try XCTUnwrap(iso.date(from: start)), in: calendar),
                           try XCTUnwrap(iso.date(from: end)))
        }
    }

    func testWidgetURLsAndEscapedID() {
        XCTAssertEqual(SavingsWidgetSupport.widgetURL(for: nil).absoluteString, "savingswidget://add")
        XCTAssertEqual(SavingsWidgetSupport.widgetURL(for: "a-b").absoluteString, "savingswidget://savings/a-b")
        let url = SavingsWidgetSupport.widgetURL(for: "적금/a? #%")
        XCTAssertEqual(String(url.path(percentEncoded: true).dropFirst()).removingPercentEncoding, "적금/a? #%")
        XCTAssertNil(url.query)
        XCTAssertNil(url.fragment)
        XCTAssertTrue(url.absoluteString.contains("%2F"))
    }

    func testInlineSummaryActiveMaturedAndEmpty() {
        XCTAssertEqual(SavingsWidgetSupport.inlineSummary(for: WidgetSavingsRecord(first, today: today)), "청년 적금 · 1,100만원 · D-37")
        XCTAssertEqual(SavingsWidgetSupport.inlineSummary(for: WidgetSavingsRecord(first, today: first.maturityDate)), "청년 적금 · 1,230만원 · 만기")
        XCTAssertEqual(SavingsWidgetSupport.inlineSummary(for: nil), "적금을 추가하세요")
    }

    func testUpcomingInstallmentsUseTheOriginalDayAndSkipPaidDates() {
        var item = first
        item.startDate = CalendarDate(2024, 1, 31)
        item.maturityDate = CalendarDate(2024, 6, 30)
        let dates = WidgetSavingsRecord(item, today: CalendarDate(2024, 2, 29)).upcomingDeposits
        XCTAssertEqual(Array(dates), [CalendarDate(2024, 3, 31), CalendarDate(2024, 4, 30), CalendarDate(2024, 5, 31)])
        XCTAssertEqual(dates.startIndex + 1, 3)
        XCTAssertTrue(WidgetSavingsRecord(item, today: CalendarDate(2024, 5, 31)).upcomingDeposits.isEmpty)
    }

    func testMidnightEntrySwitchesToMaturityAmount() throws {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = try XCTUnwrap(TimeZone(identifier: "Asia/Seoul"))
        let now = try XCTUnwrap(ISO8601DateFormatter().date(from: "2027-01-09T23:59:59+09:00"))
        let next = SavingsWidgetSupport.nextMidnightRefreshDate(after: now, in: calendar)
        let before = WidgetSavingsRecord(first, today: CalendarDate(now, in: calendar.timeZone))
        let after = WidgetSavingsRecord(first, today: CalendarDate(next, in: calendar.timeZone))
        XCTAssertEqual(before.status.displayAmount, 12_000_000)
        XCTAssertEqual(after.status.displayAmount, first.finalAmount)
        XCTAssertEqual(after.status.progress, 1)
        XCTAssertTrue(after.status.isMatured)
    }

    func testEmptyPortfolio() {
        let summary = WidgetPortfolioSnapshot(items: [], today: today)
        XCTAssertEqual(summary.totalCount, 0)
        XCTAssertEqual(summary.activeCount, 0)
        XCTAssertEqual(summary.maturedCount, 0)
        XCTAssertEqual(summary.totalDisplayAmount, 0)
        XCTAssertEqual(summary.totalFinalAmount, 0)
        XCTAssertEqual(summary.totalExpectedInterest, 0)
        XCTAssertEqual(summary.progress, 0)
        XCTAssertNil(summary.nextDeposit)
        XCTAssertNil(summary.nextMaturity)
        XCTAssertTrue(summary.topSavings.isEmpty)
    }

    func testActivePortfolio() {
        let summary = WidgetPortfolioSnapshot(items: [first], today: today)
        XCTAssertEqual(summary.totalCount, 1)
        XCTAssertEqual(summary.activeCount, 1)
        XCTAssertEqual(summary.maturedCount, 0)
        XCTAssertEqual(summary.totalDisplayAmount, 11_000_000)
        XCTAssertEqual(summary.totalFinalAmount, 12_300_000)
        XCTAssertEqual(summary.totalExpectedInterest, 300_000)
        XCTAssertEqual(summary.progress, 11.0 / 12.3, accuracy: 1e-12)
        XCTAssertEqual(summary.nextDeposit, CalendarDate(2026, 12, 10))
        XCTAssertEqual(summary.nextMaturity, first.maturityDate)
    }

    func testMaturedPortfolio() {
        let summary = WidgetPortfolioSnapshot(items: [first], today: CalendarDate(2027, 1, 11))
        XCTAssertEqual(summary.totalDisplayAmount, first.finalAmount)
        XCTAssertEqual(summary.totalFinalAmount, first.finalAmount)
        XCTAssertEqual(summary.totalExpectedInterest, 300_000)
        XCTAssertEqual(summary.progress, 1)
        XCTAssertEqual(summary.activeCount, 0)
        XCTAssertEqual(summary.maturedCount, 1)
        XCTAssertNil(summary.nextDeposit)
        XCTAssertNil(summary.nextMaturity)
    }

    func testMixedPortfolioWeightsGoalsAndIncludesTodaysMaturity() {
        var closed = first
        closed.id = "closed"
        closed.maturityDate = today
        closed.finalAmount = 1_000_000
        closed.currentAmount = 900_000
        let summary = WidgetPortfolioSnapshot(items: [closed, first], today: today)
        XCTAssertEqual(summary.totalDisplayAmount, 12_000_000)
        XCTAssertEqual(summary.totalFinalAmount, 13_300_000)
        XCTAssertEqual(summary.totalExpectedInterest, 400_000)
        XCTAssertEqual(summary.progress, 12.0 / 13.3, accuracy: 1e-12)
        XCTAssertEqual(summary.totalCount, 2)
        XCTAssertEqual(summary.activeCount, 1)
        XCTAssertEqual(summary.maturedCount, 1)
        XCTAssertEqual(summary.nextDeposit, CalendarDate(2026, 12, 10))
        XCTAssertEqual(summary.nextMaturity, today)
        XCTAssertEqual(summary.topSavings.map(\.id), ["first", "closed"])
    }

    func testZeroGoalAndProgressBounds() {
        var item = first
        item.finalAmount = 0
        XCTAssertEqual(WidgetPortfolioSnapshot(items: [item], today: today).progress, 0)
        XCTAssertEqual(WidgetPortfolioSnapshot(items: [item], today: item.maturityDate).progress, 1)
        item.finalAmount = 1
        XCTAssertEqual(WidgetPortfolioSnapshot(items: [item], today: today).progress, 1)
        item.currentAmount = -1
        XCTAssertEqual(WidgetPortfolioSnapshot(items: [item], today: today).progress, 0)
    }

    func testLargeTotalsSaturateOnlyAfterComputingWeightedProgress() {
        var item = first
        item.monthlyAmount = 0
        item.finalAmount = .max
        item.currentAmount = .max / 2
        let summary = WidgetPortfolioSnapshot(items: [item, item, item], today: today)
        XCTAssertEqual(summary.totalDisplayAmount, .max)
        XCTAssertEqual(summary.totalFinalAmount, .max)
        XCTAssertEqual(summary.totalExpectedInterest, .max)
        XCTAssertEqual(summary.progress, 0.5, accuracy: 1e-12)
        item.currentAmount = .min
        XCTAssertEqual(WidgetPortfolioSnapshot(items: [item, item], today: today).totalDisplayAmount, .min)
    }

    func testRankingCapsAtFiveAndPreservesStoreOrderForTies() {
        let items = [2, 6, 2, 4, 1, 3, 0].enumerated().map { index, balance in
            var item = first
            item.id = String(index)
            item.currentAmount = Int64(balance)
            return item
        }
        let summary = WidgetPortfolioSnapshot(items: items, today: today)
        XCTAssertEqual(summary.totalCount, 7)
        XCTAssertEqual(summary.topSavings.map(\.id), ["1", "3", "5", "0", "2"])
    }

    func testPortfolioURLAndDeepLinkRouting() throws {
        XCTAssertEqual(SavingsWidgetSupport.portfolioURL.absoluteString, "savingswidget://portfolio")
        XCTAssertEqual(SavingsDeepLink(url: SavingsWidgetSupport.portfolioURL), .portfolio)
        XCTAssertEqual(SavingsDeepLink(url: SavingsWidgetSupport.widgetURL(for: nil)), .add)
        XCTAssertEqual(SavingsDeepLink(url: SavingsWidgetSupport.widgetURL(for: "youth-1")), .savings(id: "youth-1"))

        let specialID = "적금/a? #%"
        let specialURL = SavingsWidgetSupport.widgetURL(for: specialID)
        XCTAssertEqual(SavingsDeepLink(url: specialURL), .savings(id: specialID))

        for dotID in [".", ".."] {
            let dotURL = SavingsWidgetSupport.widgetURL(for: dotID)
            XCTAssertEqual(SavingsDeepLink(url: dotURL), .savings(id: dotID), dotID)
        }

        XCTAssertEqual(SavingsDeepLink(url: try XCTUnwrap(URL(string: "SAVINGSWIDGET://PORTFOLIO"))), .portfolio)
        XCTAssertEqual(SavingsDeepLink(url: try XCTUnwrap(URL(string: "SavingsWidget://Add"))), .add)
        XCTAssertEqual(SavingsDeepLink(url: try XCTUnwrap(URL(string: "SavingsWidget://Savings/item-9"))), .savings(id: "item-9"))

        let invalid = [
            "https://portfolio",
            "savingswidget://unknown",
            "savingswidget://add/extra",
            "savingswidget://portfolio/extra",
            "savingswidget://savings",
            "savingswidget://savings/",
            "savingswidget://savings/a/b",
            "savingswidget://add?ref=widget",
            "savingswidget://portfolio#top",
            "savingswidget://savings/id?x=1",
            "savingswidget://user@add",
            "savingswidget://add:8080",
            "savingswidget://add:",
            "savingswidget://savings:/item-1"
        ]
        for raw in invalid {
            XCTAssertNil(SavingsDeepLink(url: try XCTUnwrap(URL(string: raw))), raw)
        }
    }

    func testMidnightRefreshAndDeepLinkGuardsHandleEdgeCases() throws {
        XCTAssertTrue(SavingsWidgetSupport.nextMidnightRefreshDate(after: Date(timeIntervalSince1970: .nan)).timeIntervalSinceReferenceDate.isFinite)
        XCTAssertTrue(SavingsWidgetSupport.nextMidnightRefreshDate(after: Date(timeIntervalSince1970: .infinity)).timeIntervalSinceReferenceDate.isFinite)
        XCTAssertEqual(SavingsWidgetSupport.widgetURL(for: "").absoluteString, "savingswidget://add")

        let maxID = String(repeating: "a", count: SavingsDeepLink.maxSavingsIDLength)
        XCTAssertEqual(SavingsDeepLink(url: try XCTUnwrap(URL(string: "savingswidget://savings/" + maxID))), .savings(id: maxID))
        XCTAssertNil(SavingsDeepLink(url: try XCTUnwrap(URL(string: "savingswidget://savings/" + maxID + "a"))))
        XCTAssertNil(SavingsDeepLink(url: try XCTUnwrap(URL(string: "savingswidget://savings/" + String(repeating: "a", count: SavingsDeepLink.maxURILength)))))
        for raw in ["savingswidget://savings/a%0Ab", "savingswidget://savings/a%00b", "savingswidget://savings/a%7Fb"] {
            XCTAssertNil(SavingsDeepLink(url: try XCTUnwrap(URL(string: raw))), raw)
        }
    }

    func testClampedProgressHandlesBoundsAndNonFiniteValues() {
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(0), 0)
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(-0.0), 0)
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(0.42), 0.42)
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(1), 1)
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(-0.5), 0)
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(-999), 0)
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(1.01), 1)
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(100), 1)
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(.nan), 0)
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(.infinity), 0)
        XCTAssertEqual(SavingsWidgetSupport.clampedProgress(-.infinity), 0)
    }

    func testBlankNamesFallBackToDefaultWidgetTitle() {
        for blank in ["", "   ", "\n\t "] {
            var item = first
            item.name = blank
            XCTAssertEqual(WidgetSavingsRecord(item, today: today).name, "내 적금")
        }
        var padded = first
        padded.name = "  청년 적금\n "
        XCTAssertEqual(WidgetSavingsRecord(padded, today: today).name, "청년 적금")
    }

    func testFixedDepositInlineSummaryAndProgressFooter() {
        let deposit = Savings(
            id: "dep-1", name: "정기예금 1년",
            startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10),
            currentAmount: 10_000_000, currentAmountDate: CalendarDate(2026, 1, 10),
            monthlyAmount: 0, finalAmount: 10_296_100, interestRate: 3.5,
            type: .deposit
        )
        let activeRecord = WidgetSavingsRecord(deposit, today: today)
        XCTAssertEqual(activeRecord.widgetAmountLabel, "예치 원금")
        XCTAssertEqual(activeRecord.badgeText, "D-37")
        XCTAssertEqual(activeRecord.progressFooterDetail, "1개월 6일 남음")
        XCTAssertEqual(SavingsWidgetSupport.inlineSummary(for: activeRecord), "정기예금 1년 · 1,000만원 · 1개월 6일 남음")
        XCTAssertTrue(activeRecord.upcomingDeposits.isEmpty)

        let maturedRecord = WidgetSavingsRecord(deposit, today: deposit.maturityDate)
        XCTAssertEqual(maturedRecord.widgetAmountLabel, "만기 금액")
        XCTAssertEqual(maturedRecord.progressFooterDetail, "오늘 만기")
        XCTAssertEqual(maturedRecord.remainingPeriodLabel, "오늘 만기")
        XCTAssertEqual(SavingsWidgetSupport.inlineSummary(for: maturedRecord), "정기예금 1년 · 10,296,100원 · 만기")

        let afterRecord = WidgetSavingsRecord(deposit, today: deposit.maturityDate.plusDays(1))
        XCTAssertEqual(afterRecord.progressFooterDetail, "만기 완료")
        XCTAssertEqual(afterRecord.remainingPeriodLabel, "만기 완료")
    }

    func testOpenEndedHousingInlineSummaryBadgeAndUpcomingDeposits() {
        let housing = Savings(
            id: "house-1", name: "주택청약종합저축",
            startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2027, 1, 10),
            currentAmount: 100_000, currentAmountDate: CalendarDate(2026, 1, 10),
            monthlyAmount: 100_000, finalAmount: 0, interestRate: 2.8,
            type: .housing, taxType: .skipped, hasMaturity: false
        )
        let record = WidgetSavingsRecord(housing, today: CalendarDate(2026, 4, 10))
        XCTAssertEqual(record.badgeText, "4회차")
        XCTAssertEqual(record.progressFooterDetail, "4회 납입")
        XCTAssertEqual(SavingsWidgetSupport.inlineSummary(for: record), "주택청약종합저축 · 40만원 · 4회차")
        XCTAssertEqual(
            Array(record.upcomingDeposits),
            [CalendarDate(2026, 5, 10), CalendarDate(2026, 6, 10), CalendarDate(2026, 7, 10)]
        )

        let beforeStart = WidgetSavingsRecord(housing, today: CalendarDate(2026, 1, 1))
        XCTAssertEqual(beforeStart.badgeText, "청약")
        XCTAssertEqual(SavingsWidgetSupport.inlineSummary(for: beforeStart), "주택청약종합저축 · 10만원 · 청약")
    }

    func testPortfolioExcludesOpenEndedHousingFromNextMaturity() {
        let openHousing = Savings(
            id: "open-h", name: "청약",
            startDate: CalendarDate(2026, 1, 10), maturityDate: CalendarDate(2026, 12, 10),
            currentAmount: 1_200_000, currentAmountDate: today,
            monthlyAmount: 100_000, finalAmount: 6_000_000, interestRate: 2.8,
            type: .housing, hasMaturity: false
        )
        let onlyOpen = WidgetPortfolioSnapshot(items: [openHousing], today: today)
        XCTAssertEqual(onlyOpen.activeCount, 1)
        XCTAssertEqual(onlyOpen.maturedCount, 0)
        XCTAssertNil(onlyOpen.nextMaturity)

        let mixed = WidgetPortfolioSnapshot(items: [openHousing, first], today: today)
        XCTAssertEqual(mixed.nextMaturity, first.maturityDate)
    }

    func testExpectedInterestParityAndDisplayNameSanitization() throws {
        var unsetRegular = first
        unsetRegular.finalAmount = 0
        let unsetRecord = WidgetSavingsRecord(unsetRegular, today: today)
        XCTAssertFalse(unsetRecord.showsExpectedInterestDetail)
        XCTAssertEqual(unsetRecord.expectedInterestLabel, "미설정")

        let setRecord = WidgetSavingsRecord(first, today: today)
        XCTAssertTrue(setRecord.showsExpectedInterestDetail)
        XCTAssertEqual(setRecord.expectedInterestLabel, Format.won(setRecord.status.expectedInterest))

        var openHousing = first
        openHousing.type = .housing
        openHousing.hasMaturity = false
        let openRecord = WidgetSavingsRecord(openHousing, today: today)
        XCTAssertFalse(openRecord.showsExpectedInterestDetail)

        var dirty = first
        dirty.name = String(repeating: "가", count: 80) + "\u{202E}"
        XCTAssertEqual(WidgetSavingsRecord(dirty, today: today).name.count, WidgetSavingsRecord.maxDisplayNameLength)
        XCTAssertFalse(WidgetSavingsRecord(dirty, today: today).name.contains("\u{202E}"))

        XCTAssertEqual(SavingsWidgetSupport.widgetURL(for: "bad\u{202E}id").absoluteString, "savingswidget://add")
        XCTAssertNil(SavingsDeepLink(url: try XCTUnwrap(URL(string: "savingswidget://savings/id%E2%80%AE1"))))
        XCTAssertNil(SavingsDeepLink(url: try XCTUnwrap(URL(string: "savingswidget://add?"))))
    }

    func testWidgetURLAndDisplayNameRejectInvalidIDsAndCapLongNames() {
        let oversizedID = String(repeating: "a", count: 129)
        XCTAssertEqual(SavingsWidgetSupport.widgetURL(for: "bad\nid").absoluteString, "savingswidget://add")
        XCTAssertEqual(SavingsWidgetSupport.widgetURL(for: oversizedID).absoluteString, "savingswidget://add")
        XCTAssertEqual(SavingsWidgetSupport.resolveSavings(selectedID: "bad\nid", items: [first]), first)
        XCTAssertEqual(SavingsWidgetSupport.resolveSavings(selectedID: oversizedID, items: [first]), first)

        var longNameItem = first
        longNameItem.name = String(repeating: "가", count: 200)
        XCTAssertEqual(WidgetSavingsRecord(longNameItem, today: today).name.count, WidgetSavingsRecord.maxDisplayNameLength)
    }

    func testDeepLinkRejectsQueryParamsBidiAndInvalidEncodingBoundaries() {
        let invalid = [
            "savingswidget://add?",
            "savingswidget://portfolio?",
            "savingswidget://savings/abc?",
            "savingswidget://savings/abc?a=1&b=2&c=3",
            "savingswidget://savings/abc#",
            "savingswidget://savings/" + String(repeating: "%EA%B0%80", count: 60), // > 512 UTF-8 bytes
            "savingswidget://savings/%C0%AF",
            "savingswidget://savings/%ED%A0%80",
            "savingswidget://savings/%FF",
            "savingswidget://savings/id%E2%80%AA1",
            "savingswidget://savings/id%E2%80%AB1",
            "savingswidget://savings/id%E2%80%AC1",
            "savingswidget://savings/id%E2%80%AD1",
            "savingswidget://savings/id%E2%80%AE1",
            "savingswidget://savings/id%E2%81%A61",
            "savingswidget://savings/id%E2%81%A71",
            "savingswidget://savings/id%E2%81%A81",
            "savingswidget://savings/id%E2%81%A91",
            "savingswidget://savings/id%D8%9C1",
            "savingswidget://savings/id%E2%80%8E1",
            "savingswidget://savings/id%E2%80%8F1",
            "savingswidget://savings/id%C2%851",
            "savingswidget://savings/id%E2%80%A81",
            "savingswidget://savings/id%E2%80%A91"
        ]
        for raw in invalid {
            if let url = URL(string: raw) {
                XCTAssertNil(SavingsDeepLink(url: url), raw)
            }
        }
        // 명시적 비인코딩·잘못된 퍼센트 시퀀스도 직접 검증한다.
        for malformed in ["savingswidget://savings/%2", "savingswidget://savings/%ZZ"] {
            if let url = URL(string: malformed, encodingInvalidCharacters: false) {
                XCTAssertNil(SavingsDeepLink(url: url), malformed)
            }
        }
    }

    func testWidgetDisplayNameAndInlineSummaryStripControlAndUnicodeBidi() {
        let bidiChars = "\u{202A}\u{202B}\u{202C}\u{202D}\u{202E}\u{2066}\u{2067}\u{2068}\u{2069}\u{200E}\u{200F}\u{061C}\u{0000}\u{0007}\u{007F}\u{0085}\u{2028}\u{2029}"
        var spoofed = first
        spoofed.name = "  청년\(bidiChars) 적금  "
        let record = WidgetSavingsRecord(spoofed, today: today)
        XCTAssertEqual(record.name, "청년 적금")
        XCTAssertEqual(SavingsWidgetSupport.inlineSummary(for: record), "청년 적금 · 1,100만원 · D-37")

        var onlyBidi = first
        onlyBidi.name = bidiChars
        XCTAssertEqual(WidgetSavingsRecord(onlyBidi, today: today).name, "내 적금")
        XCTAssertEqual(SavingsWidgetSupport.inlineSummary(for: WidgetSavingsRecord(onlyBidi, today: today)), "내 적금 · 1,100만원 · D-37")
    }

    func testTransientUnavailableRefreshUsesShortRetryInterval() throws {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = try XCTUnwrap(TimeZone(identifier: "Asia/Seoul"))
        let now = try XCTUnwrap(ISO8601DateFormatter().date(from: "2026-12-04T12:20:00+09:00"))
        XCTAssertEqual(SavingsWidgetSupport.transientRetryInterval, 300)
        XCTAssertEqual(
            SavingsWidgetSupport.nextRefreshDate(after: now, temporarilyUnavailable: true, in: calendar),
            now.addingTimeInterval(300)
        )
        XCTAssertEqual(
            SavingsWidgetSupport.nextRefreshDate(after: now, temporarilyUnavailable: false, in: calendar),
            SavingsWidgetSupport.nextMidnightRefreshDate(after: now, in: calendar)
        )
        XCTAssertTrue(
            SavingsWidgetSupport.nextRefreshDate(after: Date(timeIntervalSince1970: .nan), temporarilyUnavailable: true, in: calendar)
                .timeIntervalSinceReferenceDate.isFinite
        )
    }
}
