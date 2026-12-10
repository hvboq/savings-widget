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
                expectedInterest: max(0, savings.finalAmount &- principal)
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
                expectedInterest: max(0, savings.finalAmount &- principal)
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
                expectedInterest: max(0, savings.finalAmount &- principal)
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
        let atMaturity = principal &+ (savings.monthlyAmount &* Int64(dates.count - paid.count))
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
            expectedInterest: max(0, savings.finalAmount &- atMaturity)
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
        let netWon = saturateToInt64(net)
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
        let gross: Double
        if rawMonths >= 1, rawMonths <= Int64(MAX_DEPOSITS), startDate.plusMonths(Int(rawMonths)) == maturityDate {
            gross = Double(principal) * annualRatePercent * Double(rawMonths) / 1200
        } else {
            let days = startDate.days(until: maturityDate)
            gross = Double(principal) * annualRatePercent * Double(days) / 36500
        }
        let net = floor(gross * (1 - taxRate) + 1e-6)
        return principal &+ saturateToInt64(net)
    }

    private static func saturateToInt64(_ value: Double) -> Int64 {
        // JVM floating-to-integer conversions saturate at Long's bounds.
        if value.isNaN { return 0 }
        if value >= Double(Int64.max) { return .max }
        if value <= Double(Int64.min) { return .min }
        return Int64(value)
    }
}
