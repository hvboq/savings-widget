import XCTest
@testable import SavingsWidget

private struct DepositCase: Decodable {
    let startDate, maturityDate: CalendarDate
    let expected: [CalendarDate]
}

private struct StatusCase: Decodable {
    let savings: Savings
    let today: CalendarDate
    let expected: Expected

    struct Expected: Decodable {
        let estimatedPrincipal, principalAtMaturity, displayAmount, expectedInterest: Int64
        let totalBenefit: Int64?
        let progress: Double
        let paidCount, totalCount, daysToMaturity: Int
        let nextDepositDate: CalendarDate?
        let isMatured: Bool
    }
}

private struct EstimateCase: Decodable {
    let monthlyAmount, expected: Int64
    let annualRatePercent: Double
    let depositCount: Int
    let taxRate: Double?
    let monthlyBenefit: Int64?
}

private struct DepositEstimateCase: Decodable {
    let principal, expected: Int64
    let annualRatePercent: Double
    let startDate, maturityDate: CalendarDate
    let taxRate: Double?
}

private struct RemainingPeriodCase: Decodable {
    let today, maturityDate: CalendarDate
    let expected: String
}

private struct FormatCase<Input: Decodable>: Decodable {
    let input: Input
    let expected: String
}

private struct FormatCases: Decodable {
    let won, compactWon, koreanUnits: [FormatCase<Int64>]
    let rateNumber, percent: [FormatCase<Double>]
    let dDay: [FormatCase<Int>]
    let shortDate, fullDate: [FormatCase<CalendarDate>]
    let remainingPeriod: [RemainingPeriodCase]
}

private struct Vectors: Decodable {
    let depositDates: [DepositCase]
    let status: [StatusCase]
    let estimateFinalAmount: [EstimateCase]
    let estimateDepositFinalAmount: [DepositEstimateCase]
    let format: FormatCases
}

final class CrossPlatformParityTests: XCTestCase {
    private func vectors() throws -> Vectors {
        let root = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
        let url = root.appendingPathComponent("shared/test-vectors/savings-parity.json")
        return try JSONDecoder().decode(Vectors.self, from: Data(contentsOf: url))
    }

    func testDepositDates() throws {
        for test in try vectors().depositDates {
            XCTAssertEqual(SavingsCalculator.depositDates(test.startDate, test.maturityDate), test.expected,
                           "\(test.startDate.isoString) ~ \(test.maturityDate.isoString)")
        }
    }

    func testStatus() throws {
        for test in try vectors().status {
            let e = test.expected
            let expected = SavingsStatus(
                estimatedPrincipal: e.estimatedPrincipal, principalAtMaturity: e.principalAtMaturity,
                displayAmount: e.displayAmount, progress: e.progress, paidCount: e.paidCount, totalCount: e.totalCount,
                daysToMaturity: e.daysToMaturity, nextDepositDate: e.nextDepositDate,
                isMatured: e.isMatured, expectedInterest: e.expectedInterest, totalBenefit: e.totalBenefit ?? 0
            )
            XCTAssertEqual(SavingsCalculator.status(test.savings, test.today), expected, test.savings.name)
        }
    }

    func testEstimateFinalAmount() throws {
        for test in try vectors().estimateFinalAmount {
            let actual = SavingsCalculator.estimateFinalAmount(
                test.monthlyAmount,
                test.annualRatePercent,
                test.depositCount,
                taxRate: test.taxRate ?? SavingsCalculator.INTEREST_TAX_RATE,
                monthlyBenefit: test.monthlyBenefit ?? 0
            )
            XCTAssertEqual(actual, test.expected, "\(test.annualRatePercent)% · \(test.depositCount)회")
        }
    }

    func testEstimateDepositFinalAmount() throws {
        for test in try vectors().estimateDepositFinalAmount {
            let actual = SavingsCalculator.estimateDepositFinalAmount(
                test.principal,
                test.annualRatePercent,
                startDate: test.startDate,
                maturityDate: test.maturityDate,
                taxRate: test.taxRate ?? SavingsCalculator.INTEREST_TAX_RATE
            )
            XCTAssertEqual(actual, test.expected, "\(test.startDate.isoString) ~ \(test.maturityDate.isoString)")
        }
    }

    func testFormat() throws {
        let cases = try vectors().format
        func check<Input>(_ cases: [FormatCase<Input>], _ format: (Input) -> String, line: UInt = #line) {
            for test in cases {
                XCTAssertEqual(format(test.input), test.expected, "\(test.input)", line: line)
            }
        }
        check(cases.won, Format.won)
        check(cases.compactWon, Format.compactWon)
        check(cases.koreanUnits, Format.koreanUnits)
        check(cases.rateNumber, Format.rateNumber)
        check(cases.percent, Format.percent)
        check(cases.dDay, Format.dDay)
        check(cases.shortDate, Format.shortDate)
        check(cases.fullDate, Format.fullDate)
        for test in cases.remainingPeriod {
            XCTAssertEqual(
                Format.remainingPeriod(test.today, test.maturityDate),
                test.expected,
                "\(test.today.isoString) ~ \(test.maturityDate.isoString)"
            )
        }
    }
}
