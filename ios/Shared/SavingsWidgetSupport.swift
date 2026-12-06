import Foundation

enum SavingsDeepLink: Equatable, Sendable {
    case add
    case savings(id: String)
    case portfolio

    init?(url: URL) {
        guard let parts = URLComponents(url: url, resolvingAgainstBaseURL: false),
              parts.scheme?.lowercased() == "savingswidget",
              parts.user == nil, parts.password == nil, parts.port == nil,
              parts.query == nil, parts.fragment == nil else { return nil }
        let path = parts.percentEncodedPath
        switch parts.host?.lowercased() {
        case "add" where path.isEmpty:
            self = .add
        case "portfolio" where path.isEmpty:
            self = .portfolio
        case "savings" where path.hasPrefix("/"):
            let segment = path.dropFirst()
            guard !segment.isEmpty, !segment.contains("/"),
                  let id = segment.removingPercentEncoding else { return nil }
            self = .savings(id: id)
        default:
            return nil
        }
    }
}

enum SavingsWidgetSupport {
    static let portfolioURL = URL(string: "savingswidget://portfolio")!

    static func clampedProgress(_ progress: Double) -> Double {
        progress.isFinite ? min(max(progress, 0), 1) : 0
    }

    static func resolveSavings(selectedID: String?, items: [Savings]) -> Savings? {
        items.first { $0.id == selectedID } ?? items.first
    }

    static func nextMidnightRefreshDate(after date: Date, in calendar: Calendar = .current) -> Date {
        calendar.dateInterval(of: .day, for: date)!.end.addingTimeInterval(60)
    }

    static func widgetURL(for savingsID: String?) -> URL {
        guard let savingsID else { return URL(string: "savingswidget://add")! }
        return URL(string: "savingswidget://savings")!.appending(component: savingsID, directoryHint: .notDirectory)
    }

    static func inlineSummary(for record: WidgetSavingsRecord?) -> String {
        guard let record else { return "적금을 추가하세요" }
        let status = record.status
        let remaining = status.isMatured ? "만기" : Format.dDay(status.daysToMaturity)
        return "\(record.name) · \(Format.compactWon(status.displayAmount)) · \(remaining)"
    }
}

struct WidgetSavingsRecord: Identifiable {
    let savings: Savings
    let status: SavingsStatus
    var id: String { savings.id }
    var name: String { savings.name.isEmpty ? "내 적금" : savings.name }

    var upcomingDeposits: ArraySlice<CalendarDate> {
        SavingsCalculator.depositDates(savings.startDate, savings.maturityDate)
            .dropFirst(status.paidCount).prefix(3)
    }

    init(_ savings: Savings, today: CalendarDate) {
        self.savings = savings
        status = SavingsCalculator.status(savings, today)
    }
}

struct WidgetPortfolioSnapshot {
    let totalDisplayAmount: Int64
    let totalFinalAmount: Int64
    let totalExpectedInterest: Int64
    let progress: Double
    let totalCount: Int
    let maturedCount: Int
    var activeCount: Int { totalCount - maturedCount }
    let nextDeposit: CalendarDate?
    let nextMaturity: CalendarDate?
    let topSavings: [WidgetSavingsRecord]

    init(items: [Savings], today: CalendarDate) {
        let records = items.map { WidgetSavingsRecord($0, today: today) }
        let current = records.reduce(Decimal.zero) { $0 + Decimal($1.status.displayAmount) }
        let goal = records.reduce(Decimal.zero) { $0 + Decimal($1.savings.finalAmount) }
        let interest = records.reduce(Decimal.zero) { $0 + Decimal($1.status.expectedInterest) }
        // 진행률은 원래 합계로 계산하고 표시 금액만 Int64 범위로 제한한다.
        func amount(_ value: Decimal) -> Int64 {
            NSDecimalNumber(decimal: min(max(value, Decimal(Int64.min)), Decimal(Int64.max))).int64Value
        }
        totalDisplayAmount = amount(current)
        totalFinalAmount = amount(goal)
        totalExpectedInterest = amount(interest)
        totalCount = records.count
        maturedCount = records.filter(\.status.isMatured).count
        if goal > 0 {
            progress = min(max(NSDecimalNumber(decimal: current / goal).doubleValue, 0), 1)
        } else {
            progress = totalCount > 0 && maturedCount == totalCount ? 1 : 0
        }
        nextDeposit = records.compactMap(\.status.nextDepositDate).min()
        nextMaturity = records.map(\.savings.maturityDate).filter { $0 >= today }.min()
        topSavings = Array(records.sorted { $0.status.displayAmount > $1.status.displayAmount }.prefix(5))
    }
}
