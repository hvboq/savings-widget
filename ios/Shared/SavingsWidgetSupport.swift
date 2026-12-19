import Foundation

enum SavingsDeepLink: Equatable, Sendable {
    case add
    case savings(id: String)
    case portfolio

    static let maxURILength = 512
    static let maxSavingsIDLength = 128

    init?(url: URL) {
        guard url.absoluteString.utf8.count <= Self.maxURILength else { return nil }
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
            guard !id.isEmpty, id.utf8.count <= Self.maxSavingsIDLength,
                  !id.unicodeScalars.contains(where: { $0.value < 0x20 || $0.value == 0x7F }) else { return nil }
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
        guard date.timeIntervalSinceReferenceDate.isFinite,
              let interval = calendar.dateInterval(of: .day, for: date) else {
            let base = date.timeIntervalSinceReferenceDate.isFinite ? date : Date()
            return base.addingTimeInterval(86_400)
        }
        return interval.end.addingTimeInterval(60)
    }

    static func widgetURL(for savingsID: String?) -> URL {
        guard let savingsID, !savingsID.isEmpty else { return URL(string: "savingswidget://add")! }
        return URL(string: "savingswidget://savings")!.appending(component: savingsID, directoryHint: .notDirectory)
    }

    static func inlineSummary(for record: WidgetSavingsRecord?) -> String {
        guard let record else { return "적금을 추가하세요" }
        let status = record.status
        if record.savings.type == .deposit {
            let remaining = status.isMatured ? "만기" : "\(Format.remainingPeriod(record.today, record.savings.maturityDate)) 남음"
            return "\(record.name) · \(Format.compactWon(status.displayAmount)) · \(remaining)"
        }
        if record.savings.isOpenEnded {
            let badge = status.paidCount > 0 ? "\(status.paidCount)회차" : "청약"
            return "\(record.name) · \(Format.compactWon(status.displayAmount)) · \(badge)"
        }
        let remaining = status.isMatured ? "만기" : Format.dDay(status.daysToMaturity)
        return "\(record.name) · \(Format.compactWon(status.displayAmount)) · \(remaining)"
    }
}

struct WidgetSavingsRecord: Identifiable, Sendable {
    let savings: Savings
    let today: CalendarDate
    let status: SavingsStatus
    var id: String { savings.id }
    var name: String {
        let trimmed = savings.name.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? "내 적금" : trimmed
    }

    var badgeText: String {
        if savings.isOpenEnded {
            return status.paidCount > 0 ? "\(status.paidCount)회차" : "청약"
        }
        return Format.dDay(status.daysToMaturity)
    }

    var widgetAmountLabel: String {
        if status.isMatured && (savings.type == .regular || savings.finalAmount > 0) {
            return "만기 금액"
        }
        switch savings.type {
        case .deposit: return "예치 원금"
        case .regular: return "현재 예상 금액"
        case .free, .housing, .youth:
            return savings.usesAutoMonthlyAccrual ? "현재 예상 금액" : "현재 금액"
        }
    }

    /// 만기일 당일은 "오늘 만기", 지난 뒤에는 "만기 완료"로 표시하는 남은 기간 문구.
    var remainingPeriodLabel: String {
        status.daysToMaturity < 0 ? "만기 완료" : Format.remainingPeriod(today, savings.maturityDate)
    }

    var progressFooterDetail: String {
        if savings.isOpenEnded { return "\(status.paidCount)회 납입" }
        if savings.type == .deposit || (savings.type == .free && savings.freeDepositMode == .direct) {
            return status.daysToMaturity > 0
                ? "\(Format.remainingPeriod(today, savings.maturityDate)) 남음"
                : remainingPeriodLabel
        }
        return "\(status.paidCount)/\(status.totalCount)회"
    }

    var upcomingDeposits: ArraySlice<CalendarDate> {
        guard savings.usesAutoMonthlyAccrual else { return [] }
        if savings.isOpenEnded {
            guard savings.monthlyAmount > 0 else { return [] }
            return SavingsCalculator.openEndedDepositDates(savings.startDate)
                .dropFirst(status.paidCount).prefix(3)
        }
        if savings.type == .housing && savings.monthlyAmount <= 0 {
            return []
        }
        return SavingsCalculator.depositDates(savings.startDate, savings.maturityDate)
            .dropFirst(status.paidCount).prefix(3)
    }

    init(_ savings: Savings, today: CalendarDate) {
        self.savings = savings
        self.today = today
        status = SavingsCalculator.status(savings, today)
    }
}

struct WidgetPortfolioSnapshot: Sendable {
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
        nextMaturity = records.filter { !$0.savings.isOpenEnded }.map(\.savings.maturityDate).filter { $0 >= today }.min()
        topSavings = Array(records.sorted { $0.status.displayAmount > $1.status.displayAmount }.prefix(5))
    }
}
