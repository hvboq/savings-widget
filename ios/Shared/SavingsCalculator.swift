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

    static func depositDates(_ startDate: CalendarDate, _ maturityDate: CalendarDate) -> [CalendarDate] {
        var dates: [CalendarDate] = []
        for k in 0..<MAX_DEPOSITS {
            let date = startDate.plusMonths(k)
            guard date < maturityDate else { break }
            dates.append(date)
        }
        return dates
    }

    static func status(_ savings: Savings, _ today: CalendarDate) -> SavingsStatus {
        let dates = depositDates(savings.startDate, savings.maturityDate)
        let paid = dates.prefix { $0 <= today }
        let sinceBase = paid.filter { $0 > savings.currentAmountDate }.count
        // Wrapping arithmetic matches Kotlin Long when reading externally produced JSON.
        let principal = savings.currentAmount &+ (savings.monthlyAmount &* Int64(sinceBase))
        let matured = today >= savings.maturityDate
        let progress = savings.finalAmount > 0 ? Double(principal) / Double(savings.finalAmount) : 0
        let atMaturity = principal &+ (savings.monthlyAmount &* Int64(dates.count - paid.count))
        return SavingsStatus(
            estimatedPrincipal: principal,
            principalAtMaturity: atMaturity,
            displayAmount: matured ? savings.finalAmount : principal,
            progress: matured ? 1 : min(max(progress, 0), 1),
            paidCount: paid.count, totalCount: dates.count,
            daysToMaturity: today.days(until: savings.maturityDate),
            nextDepositDate: dates.dropFirst(paid.count).first, isMatured: matured,
            expectedInterest: max(0, savings.finalAmount &- atMaturity)
        )
    }

    static func scheduledPrincipal(_ startDate: CalendarDate, _ maturityDate: CalendarDate, _ monthlyAmount: Int64, _ today: CalendarDate) -> Int64 {
        monthlyAmount &* Int64(depositDates(startDate, maturityDate).prefix { $0 <= today }.count)
    }

    static func estimateFinalAmount(_ monthlyAmount: Int64, _ annualRatePercent: Double, _ depositCount: Int, taxRate: Double = INTEREST_TAX_RATE) -> Int64 {
        let n = Double(depositCount)
        let interest = Double(monthlyAmount) * annualRatePercent * n * (n + 1) / 2400
        let net = floor(interest * (1 - taxRate) + 1e-6)
        // JVM floating-to-integer conversions saturate at Long's bounds.
        let netWon: Int64
        if net.isNaN { netWon = 0 }
        else if net >= Double(Int64.max) { netWon = .max }
        else if net <= Double(Int64.min) { netWon = .min }
        else { netWon = Int64(net) }
        return monthlyAmount &* Int64(depositCount) &+ netWon
    }
}
