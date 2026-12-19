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
            let date = startDate.plusMonths(k)
            guard date < maturityDate else { break }
            dates.append(date)
        }
        return dates
    }

    static func openEndedDepositDates(_ startDate: CalendarDate) -> [CalendarDate] {
        (0..<MAX_DEPOSITS).map { startDate.plusMonths($0) }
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
            let principal = savings.currentAmount &+ (savings.monthlyAmount &* Int64(sinceBase))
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
        // Wrapping arithmetic matches Kotlin Long when reading externally produced JSON.
        let principal = savings.currentAmount &+ (savings.monthlyAmount &* Int64(sinceBase))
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
        monthlyAmount &* Int64(depositDates(startDate, maturityDate).prefix { $0 <= today }.count)
    }

    static func estimateFinalAmount(
        _ monthlyAmount: Int64,
        _ annualRatePercent: Double,
        _ depositCount: Int,
        taxRate: Double = INTEREST_TAX_RATE,
        monthlyBenefit: Int64 = 0
    ) -> Int64 {
        let n = Double(depositCount)
        let interest = Double(monthlyAmount) * annualRatePercent * n * (n + 1) / 2400
        let net = floor(interest * (1 - taxRate) + 1e-6)
        let netWon = (0...MAX_DEPOSITS).contains(depositCount)
            ? exactInterest(monthlyAmount, annualRatePercent, Int64(depositCount) * Int64(depositCount + 1), 2400, taxRate) ?? saturateToInt64(net)
            : saturateToInt64(net)
        let benefit = max(0, monthlyBenefit) &* Int64(max(0, depositCount))
        return monthlyAmount &* Int64(depositCount) &+ benefit &+ netWon
    }

    static func estimateDepositFinalAmount(
        _ principal: Int64,
        _ annualRatePercent: Double,
        startDate: CalendarDate,
        maturityDate: CalendarDate,
        taxRate: Double = INTEREST_TAX_RATE
    ) -> Int64 {
        guard maturityDate > startDate, principal > 0 else { return max(0, principal) }
        let rawMonths = Int64(maturityDate.year - startDate.year) * 12 + Int64(maturityDate.month - startDate.month)
        let wholeMonths = rawMonths >= 1 && rawMonths <= Int64(MAX_DEPOSITS) && startDate.plusMonths(Int(rawMonths)) == maturityDate
        let duration = wholeMonths ? rawMonths : Int64(startDate.days(until: maturityDate))
        let divisor: Int64 = wholeMonths ? 1200 : 36500
        let gross = Double(principal) * annualRatePercent * Double(duration) / Double(divisor)
        let net = floor(gross * (1 - taxRate) + 1e-6)
        return principal &+ (exactInterest(principal, annualRatePercent, duration, divisor, taxRate) ?? saturateToInt64(net))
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

    private static func saturateToInt64(_ value: Double) -> Int64 {
        // JVM floating-to-integer conversions saturate at Long's bounds.
        if value.isNaN { return 0 }
        if value >= Double(Int64.max) { return .max }
        if value <= Double(Int64.min) { return .min }
        return Int64(value)
    }
}
