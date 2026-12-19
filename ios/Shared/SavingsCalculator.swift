import Foundation

struct SavingsStatus: Equatable, Sendable {
    let estimatedPrincipal: Int64
    let principalAtMaturity: Int64
    let displayAmount: Int64
    let progress: Double
    let paidCount: Int
    let totalCount: Int
    let daysToMaturity: Int
    let nextDepositDate: CalendarDate?
    let isMatured: Bool
    let expectedInterest: Int64
    let totalBenefit: Int64
}

enum SavingsCalculator {
    static let MAX_DEPOSITS = 1200
    static let INTEREST_TAX_RATE = 0.154
    static let PREFERENTIAL_TAX_RATE = 0.095

    static func depositDates(_ startDate: CalendarDate, _ maturityDate: CalendarDate) -> [CalendarDate] {
        var dates: [CalendarDate] = []
        for k in 0..<MAX_DEPOSITS {
            guard let date = startDate.addingMonthsIfValid(k), date < maturityDate else { break }
            dates.append(date)
        }
        return dates
    }

    static func openEndedDepositDates(_ startDate: CalendarDate) -> [CalendarDate] {
        var dates: [CalendarDate] = []
        dates.reserveCapacity(MAX_DEPOSITS)
        for k in 0..<MAX_DEPOSITS {
            guard let date = startDate.addingMonthsIfValid(k) else { break }
            dates.append(date)
        }
        return dates
    }

    static func projectedPrincipalAtMaturity(estimatedPrincipal: Int64, remainingCount: Int, monthlyAmount: Int64) -> Int64 {
        let exact = Decimal(estimatedPrincipal) + Decimal(max(0, monthlyAmount)) * Decimal(max(0, remainingCount))
        return NSDecimalNumber(decimal: min(max(exact, Decimal(Int64.min)), Decimal(Int64.max))).int64Value
    }

    static func expectedInterest(finalAmount: Int64, projectedPrincipal: Int64, totalBenefit: Int64 = 0) -> Int64 {
        let diff = Decimal(finalAmount) - Decimal(projectedPrincipal) - Decimal(max(0, totalBenefit))
        return NSDecimalNumber(decimal: min(max(diff, Decimal(0)), Decimal(Int64.max))).int64Value
    }

    static func status(_ savings: Savings, _ today: CalendarDate) -> SavingsStatus {
        if savings.type == .deposit {
            let principal = savings.currentAmount
            let matured = today >= savings.maturityDate
            let daysToMaturity = today.days(until: savings.maturityDate)
            let totalDays = savings.startDate.days(until: savings.maturityDate)
            let elapsedDays = savings.startDate.days(until: today)
            let progress: Double
            if matured {
                progress = 1
            } else if totalDays <= 0 {
                progress = 0
            } else {
                progress = min(max(Double(elapsedDays) / Double(totalDays), 0), 1)
            }
            return SavingsStatus(
                estimatedPrincipal: principal,
                principalAtMaturity: principal,
                displayAmount: (matured && savings.finalAmount > 0) ? savings.finalAmount : principal,
                progress: progress,
                paidCount: 0, totalCount: 0,
                daysToMaturity: daysToMaturity,
                nextDepositDate: nil,
                isMatured: matured,
                expectedInterest: expectedInterest(finalAmount: savings.finalAmount, projectedPrincipal: principal),
                totalBenefit: 0
            )
        }

        if savings.isOpenEnded {
            let dates = openEndedDepositDates(savings.startDate)
            let paid = dates.prefix { $0 <= today }
            let sinceBase = paid.filter { $0 > savings.currentAmountDate }.count
            let principal = saturatingAdd(savings.currentAmount, saturatingMultiply(savings.monthlyAmount, Int64(sinceBase)))
            let progress = savings.finalAmount > 0
                ? min(max(Double(principal) / Double(savings.finalAmount), 0), 1)
                : 0
            return SavingsStatus(
                estimatedPrincipal: principal,
                principalAtMaturity: principal,
                displayAmount: principal,
                progress: progress,
                paidCount: paid.count, totalCount: paid.count,
                daysToMaturity: 0,
                nextDepositDate: savings.monthlyAmount > 0 ? dates.dropFirst(paid.count).first : nil,
                isMatured: false,
                expectedInterest: expectedInterest(finalAmount: savings.finalAmount, projectedPrincipal: principal),
                totalBenefit: 0
            )
        }

        if savings.type == .free && savings.freeDepositMode == .direct {
            let principal = savings.currentAmount
            let matured = today >= savings.maturityDate
            let daysToMaturity = today.days(until: savings.maturityDate)
            let totalDays = savings.startDate.days(until: savings.maturityDate)
            let elapsedDays = savings.startDate.days(until: today)
            let progress: Double
            if matured {
                progress = 1
            } else if savings.finalAmount > 0 {
                progress = min(max(Double(principal) / Double(savings.finalAmount), 0), 1)
            } else if totalDays > 0 {
                progress = min(max(Double(elapsedDays) / Double(totalDays), 0), 1)
            } else {
                progress = 0
            }
            return SavingsStatus(
                estimatedPrincipal: principal,
                principalAtMaturity: principal,
                displayAmount: (matured && savings.finalAmount > 0) ? savings.finalAmount : principal,
                progress: progress,
                paidCount: 0, totalCount: 0,
                daysToMaturity: daysToMaturity,
                nextDepositDate: nil,
                isMatured: matured,
                expectedInterest: expectedInterest(finalAmount: savings.finalAmount, projectedPrincipal: principal),
                totalBenefit: 0
            )
        }

        let dates = depositDates(savings.startDate, savings.maturityDate)
        let paid = dates.prefix { $0 <= today }
        let sinceBase = paid.filter { $0 > savings.currentAmountDate }.count
        let principal = saturatingAdd(savings.currentAmount, saturatingMultiply(savings.monthlyAmount, Int64(sinceBase)))
        let matured = today >= savings.maturityDate
        let progress: Double
        if matured {
            progress = 1
        } else if savings.finalAmount > 0 {
            progress = min(max(Double(principal) / Double(savings.finalAmount), 0), 1)
        } else if savings.type != .regular && !dates.isEmpty {
            progress = min(max(Double(paid.count) / Double(dates.count), 0), 1)
        } else {
            progress = 0
        }
        let atMaturity = projectedPrincipalAtMaturity(
            estimatedPrincipal: principal, remainingCount: dates.count - paid.count, monthlyAmount: savings.monthlyAmount
        )
        let benefit = savings.type == .youth
            ? projectedPrincipalAtMaturity(estimatedPrincipal: 0, remainingCount: dates.count, monthlyAmount: savings.monthlyBenefit)
            : 0
        let showFinalAmount = matured && (savings.type == .regular || savings.finalAmount > 0)
        return SavingsStatus(
            estimatedPrincipal: principal,
            principalAtMaturity: atMaturity,
            displayAmount: showFinalAmount ? savings.finalAmount : principal,
            progress: progress,
            paidCount: paid.count, totalCount: dates.count,
            daysToMaturity: today.days(until: savings.maturityDate),
            nextDepositDate: (savings.type == .housing && savings.monthlyAmount <= 0) ? nil : dates.dropFirst(paid.count).first,
            isMatured: matured,
            expectedInterest: expectedInterest(finalAmount: savings.finalAmount, projectedPrincipal: atMaturity, totalBenefit: benefit),
            totalBenefit: benefit
        )
    }

    static func scheduledPrincipal(_ startDate: CalendarDate, _ maturityDate: CalendarDate, _ monthlyAmount: Int64, _ today: CalendarDate) -> Int64 {
        saturatingMultiply(monthlyAmount, Int64(depositDates(startDate, maturityDate).prefix { $0 <= today }.count))
    }

    static func estimateFinalAmount(
        _ monthlyAmount: Int64,
        _ annualRatePercent: Double,
        _ depositCount: Int,
        taxRate: Double = INTEREST_TAX_RATE,
        monthlyBenefit: Int64 = 0
    ) -> Int64 {
        guard depositCount > 0, monthlyAmount > 0 || monthlyBenefit > 0 else { return 0 }
        let count = Int64(depositCount)
        let principal = saturatingMultiply(max(0, monthlyAmount), count)
        let benefit = saturatingMultiply(max(0, monthlyBenefit), count)
        let baseTotal = saturatingAdd(principal, benefit)
        guard monthlyAmount > 0, annualRatePercent.isFinite, annualRatePercent > 0, taxRate.isFinite else {
            return baseTotal
        }
        let safeTaxRate = min(max(taxRate, 0), 1)
        if depositCount <= MAX_DEPOSITS,
           let netWon = exactInterest(monthlyAmount, annualRatePercent, count * Int64(depositCount + 1), 2400, safeTaxRate) {
            return saturatingAdd(baseTotal, netWon)
        }
        let n = Double(depositCount)
        let interest = Double(monthlyAmount) * annualRatePercent * n * (n + 1) / 2400
        if interest.isInfinite && interest > 0 { return .max }
        guard interest.isFinite, interest > 0 else { return baseTotal }
        return saturatingAdd(baseTotal, saturateNonNegativeToInt64(floor(interest * (1 - safeTaxRate) + 1e-6)))
    }

    static func estimateDepositFinalAmount(
        _ principal: Int64,
        _ annualRatePercent: Double,
        startDate: CalendarDate,
        maturityDate: CalendarDate,
        taxRate: Double = INTEREST_TAX_RATE
    ) -> Int64 {
        guard maturityDate > startDate, principal > 0 else { return max(0, principal) }
        guard annualRatePercent.isFinite, annualRatePercent > 0, taxRate.isFinite else { return principal }
        let safeTaxRate = min(max(taxRate, 0), 1)
        let rawMonths = Int64(maturityDate.year - startDate.year) * 12 + Int64(maturityDate.month - startDate.month)
        let wholeMonths = rawMonths >= 1 && rawMonths <= Int64(MAX_DEPOSITS) && startDate.addingMonthsIfValid(Int(rawMonths)) == maturityDate
        let duration = wholeMonths ? rawMonths : Int64(startDate.days(until: maturityDate))
        let divisor: Int64 = wholeMonths ? 1200 : 36500
        if let netWon = exactInterest(principal, annualRatePercent, duration, divisor, safeTaxRate) {
            return saturatingAdd(principal, netWon)
        }
        let gross = Double(principal) * annualRatePercent * Double(duration) / Double(divisor)
        if gross.isInfinite && gross > 0 { return .max }
        guard gross.isFinite, gross > 0 else { return principal }
        return saturatingAdd(principal, saturateNonNegativeToInt64(floor(gross * (1 - safeTaxRate) + 1e-6)))
    }

    // 입력 가능한 금액과 소수 세 자리 이율·세율만 십진수로 계산한다.
    private static func exactInterest(_ amount: Int64, _ rate: Double, _ duration: Int64, _ divisor: Int64, _ taxRate: Double) -> Int64? {
        guard (0...9_999_999_999_999).contains(amount), (0...999.999).contains(rate), (0...1).contains(taxRate),
              var rateDecimal = Decimal(string: String(rate), locale: Locale(identifier: "en_US_POSIX")),
              var taxDecimal = Decimal(string: String(taxRate), locale: Locale(identifier: "en_US_POSIX")) else { return nil }
        var roundedRate = Decimal()
        var roundedTax = Decimal()
        NSDecimalRound(&roundedRate, &rateDecimal, 3, .plain)
        NSDecimalRound(&roundedTax, &taxDecimal, 3, .plain)
        guard roundedRate == rateDecimal, roundedTax == taxDecimal else { return nil }
        let divisorDecimal = Decimal(divisor)
        var net = (Decimal(amount) * rateDecimal * Decimal(duration) * (1 - taxDecimal) + divisorDecimal / 1_000_000) / divisorDecimal
        var rounded = Decimal()
        NSDecimalRound(&rounded, &net, 0, .down)
        if rounded >= Decimal(Int64.max) { return .max }
        return NSDecimalNumber(decimal: rounded).int64Value
    }

    private static func saturatingAdd(_ lhs: Int64, _ rhs: Int64) -> Int64 {
        let (result, overflow) = lhs.addingReportingOverflow(rhs)
        if !overflow { return result }
        return rhs >= 0 ? .max : .min
    }

    private static func saturatingMultiply(_ lhs: Int64, _ rhs: Int64) -> Int64 {
        let (result, overflow) = lhs.multipliedReportingOverflow(by: rhs)
        if !overflow { return result }
        return (lhs >= 0) == (rhs >= 0) ? .max : .min
    }

    private static func saturateNonNegativeToInt64(_ value: Double) -> Int64 {
        if value.isNaN || value <= 0 { return 0 }
        if value >= Double(Int64.max) { return .max }
        return Int64(value)
    }
}
