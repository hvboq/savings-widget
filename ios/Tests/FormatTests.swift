import XCTest
@testable import SavingsWidget

final class FormatTests: XCTestCase {
    func testGroupedAndWon() {
        XCTAssertEqual(Format.won(0), "0원")
        XCTAssertEqual(Format.won(12_345_678), "12,345,678원")
        XCTAssertEqual(Format.grouped(-12_345), "-12,345")
        XCTAssertEqual(Format.grouped(.max), "9,223,372,036,854,775,807")
        XCTAssertEqual(Format.grouped(.min), "-9,223,372,036,854,775,808")
    }

    func testCompactWonOnlyCollapsesPositiveWholeMan() {
        XCTAssertEqual(Format.compactWon(1_000_000), "100만원")
        XCTAssertEqual(Format.compactWon(1_234_567), "1,234,567원")
        XCTAssertEqual(Format.compactWon(5_000), "5,000원")
        XCTAssertEqual(Format.compactWon(10_000), "1만원")
        XCTAssertEqual(Format.compactWon(-10_000), "-10,000원")
    }

    func testKoreanUnits() {
        XCTAssertEqual(Format.koreanUnits(0), "0원")
        XCTAssertEqual(Format.koreanUnits(123_456_789), "1억 2,345만 6,789원")
        XCTAssertEqual(Format.koreanUnits(100_000_000), "1억원")
        XCTAssertEqual(Format.koreanUnits(12_300_000), "1,230만원")
        XCTAssertEqual(Format.koreanUnits(9_999), "9,999원")
        XCTAssertEqual(Format.koreanUnits(-100_006_789), "-1억 6,789원")
        XCTAssertEqual(Format.koreanUnits(.min), "-원")
        XCTAssertEqual(Format.koreanUnits(.max), "92,233,720,368억 5,477만 5,807원")
    }

    func testDecimalRateRoundsHalfUpInBothDirections() {
        XCTAssertEqual(Format.rate(4.5), "4.5%")
        XCTAssertEqual(Format.rate(4), "4%")
        XCTAssertEqual(Format.rate(3.255), "3.255%")
        XCTAssertEqual(Format.rate(3.2555), "3.256%")
        XCTAssertEqual(Format.rate(0), "0%")
        XCTAssertEqual(Format.rateNumber(1.005), "1.005")
        XCTAssertEqual(Format.rateNumber(-3.2555), "-3.256")
        XCTAssertEqual(Format.rateNumber(-0.004), "-0.004")
        XCTAssertEqual(Format.rateNumber(-0.0004), "0")
        XCTAssertEqual(Format.rateNumber(99.9995), "100")
        XCTAssertEqual(Format.rateNumber(1.25e32), "125" + String(repeating: "0", count: 30))
    }

    func testPercentFloorsWithAndroidTolerance() {
        XCTAssertEqual(Format.percent(0.8943), "89%")
        XCTAssertEqual(Format.percent(0.99999), "99%")
        XCTAssertEqual(Format.percent(1), "100%")
        XCTAssertEqual(Format.percent(0), "0%")
        XCTAssertEqual(Format.percent(0.29), "29%")
        XCTAssertEqual(Format.percent(-0.001), "-1%")
    }

    func testDDayAndDateStrings() {
        XCTAssertEqual(Format.dDay(37), "D-37")
        XCTAssertEqual(Format.dDay(0), "D-Day")
        XCTAssertEqual(Format.dDay(-3), "만기")
        XCTAssertEqual(Format.shortDate(CalendarDate(2027, 1, 5)), "1/5")
        XCTAssertEqual(Format.fullDate(CalendarDate(2027, 1, 5)), "2027.01.05")
        XCTAssertEqual(Format.fullDate(CalendarDate(22, 12, 9)), "0022.12.09")
    }

    func testRemainingPeriodFormatsYearsMonthsDaysAndBoundaries() {
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2026, 4, 11), CalendarDate(2026, 4, 10)), "만기")
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2026, 4, 10), CalendarDate(2026, 4, 10)), "오늘 만기")
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2026, 3, 14), CalendarDate(2026, 4, 10)), "27일")
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2026, 3, 4), CalendarDate(2026, 4, 10)), "1개월 6일")
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2026, 1, 31), CalendarDate(2026, 5, 31)), "4개월")
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2026, 1, 10), CalendarDate(2027, 1, 10)), "1년")
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2026, 1, 10), CalendarDate(2027, 1, 15)), "1년 5일")
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2026, 1, 10), CalendarDate(2027, 7, 10)), "1년 6개월")
    }

    func testRemainingPeriodHandlesMonthEndAndLeapYearEdges() {
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2024, 1, 31), CalendarDate(2024, 2, 29)), "1개월")
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2024, 2, 29), CalendarDate(2025, 2, 28)), "1년")
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2026, 1, 31), CalendarDate(2026, 2, 28)), "1개월")
        XCTAssertEqual(Format.remainingPeriod(CalendarDate(2024, 2, 29), CalendarDate(2026, 3, 3)), "2년 3일")
    }
}
