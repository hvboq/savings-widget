import SwiftUI

struct SavingsSnapshot: Identifiable, Sendable {
    let savings: Savings
    let status: SavingsStatus
    var id: String { savings.id }

    init(_ savings: Savings, today: CalendarDate) {
        self.savings = savings
        status = SavingsCalculator.status(savings, today)
    }
}

enum SavingsFilter: String, CaseIterable, Identifiable, Sendable {
    case all = "전체"
    case active = "진행중"
    case matured = "만기"

    var id: Self { self }

    func matches(_ record: SavingsSnapshot) -> Bool {
        switch self {
        case .all: true
        case .active: !record.status.isMatured
        case .matured: record.status.isMatured
        }
    }
}

enum SavingsSortOrder: String, CaseIterable, Identifiable, Sendable {
    case stored = "기본순"
    case maturitySoon = "만기 임박순"
    case amountDesc = "금액순"
    case progressDesc = "진행률순"

    var id: Self { self }

    var systemImage: String {
        switch self {
        case .stored: "list.bullet"
        case .maturitySoon: "calendar.badge.clock"
        case .amountDesc: "wonsign.circle"
        case .progressDesc: "chart.bar.fill"
        }
    }

    func sort(_ records: [SavingsSnapshot]) -> [SavingsSnapshot] {
        switch self {
        case .stored:
            return records
        case .maturitySoon:
            return records.sorted { lhs, rhs in
                let lhsRank = lhs.status.isMatured ? 2 : (lhs.savings.isOpenEnded ? 1 : 0)
                let rhsRank = rhs.status.isMatured ? 2 : (rhs.savings.isOpenEnded ? 1 : 0)
                if lhsRank != rhsRank { return lhsRank < rhsRank }
                switch lhsRank {
                case 0: return lhs.status.daysToMaturity < rhs.status.daysToMaturity
                case 1: return false
                default: return lhs.status.daysToMaturity > rhs.status.daysToMaturity
                }
            }
        case .amountDesc:
            return records.sorted { $0.status.displayAmount > $1.status.displayAmount }
        case .progressDesc:
            return records.sorted { $0.status.progress > $1.status.progress }
        }
    }
}

struct SavingsMilestone: Identifiable, Equatable, Sendable {
    enum Kind: Int, CaseIterable, Sendable {
        case quarter = 25
        case half = 50
        case threeQuarters = 75
        case maturity = 100

        var title: String {
            switch self {
            case .quarter: "25%"
            case .half: "50%"
            case .threeQuarters: "75%"
            case .maturity: "만기"
            }
        }

        var ratio: Decimal {
            Decimal(rawValue) / Decimal(100)
        }
    }

    let kind: Kind
    let targetAmount: Int64?
    let expectedDate: CalendarDate?
    let isReached: Bool
    var id: Int { kind.rawValue }
}

struct UpcomingDeposit: Identifiable, Equatable, Sendable {
    let installment: Int
    let date: CalendarDate
    let projectedAmount: Int64?
    var id: Int { installment }
}

struct SavingsScheduleInsight: Equatable, Sendable {
    let milestones: [SavingsMilestone]
    let upcomingDeposits: [UpcomingDeposit]
    let remainingDepositCount: Int
    let isMatured: Bool

    init(_ savings: Savings, today: CalendarDate) {
        let status = SavingsCalculator.status(savings, today)
        isMatured = status.isMatured
        let principalDecimal = Decimal(status.estimatedPrincipal)
        let monthlyDecimal = Decimal(savings.monthlyAmount)

        if savings.type == .deposit {
            remainingDepositCount = 0
            upcomingDeposits = []
            milestones = Self.elapsedDayMilestones(for: savings, status: status, today: today)
            return
        }

        if savings.type == .free && savings.freeDepositMode == .direct {
            remainingDepositCount = 0
            upcomingDeposits = []
            if savings.finalAmount > 0 {
                milestones = SavingsMilestone.Kind.allCases.map { kind in
                    if kind == .maturity {
                        return SavingsMilestone(
                            kind: kind,
                            targetAmount: savings.finalAmount,
                            expectedDate: savings.maturityDate,
                            isReached: status.isMatured
                        )
                    }
                    let targetDecimal = Decimal(savings.finalAmount) * kind.ratio
                    let targetAmount = Self.roundedInt64(targetDecimal)
                    let reached = status.isMatured || Decimal(status.displayAmount) >= targetDecimal
                    return SavingsMilestone(
                        kind: kind,
                        targetAmount: targetAmount,
                        expectedDate: reached ? nil : savings.maturityDate,
                        isReached: reached
                    )
                }
            } else {
                milestones = Self.elapsedDayMilestones(for: savings, status: status, today: today)
            }
            return
        }

        if savings.isOpenEnded {
            let dates = SavingsCalculator.openEndedDepositDates(savings.startDate)
            let remaining = dates.dropFirst(status.paidCount)
            remainingDepositCount = 0

            if savings.monthlyAmount > 0 {
                upcomingDeposits = remaining.indices.prefix(3).enumerated().map { offset, index in
                    let total = principalDecimal + monthlyDecimal * Decimal(offset + 1)
                    return UpcomingDeposit(installment: index + 1, date: dates[index], projectedAmount: Self.exactInt64(total))
                }
            } else {
                upcomingDeposits = []
            }

            if savings.finalAmount <= 0 {
                milestones = []
            } else {
                milestones = SavingsMilestone.Kind.allCases.map { kind in
                    let targetDecimal = Decimal(savings.finalAmount) * kind.ratio
                    let targetAmount = kind == .maturity ? savings.finalAmount : Self.roundedInt64(targetDecimal)
                    if principalDecimal >= targetDecimal {
                        return SavingsMilestone(
                            kind: kind,
                            targetAmount: targetAmount,
                            expectedDate: nil,
                            isReached: true
                        )
                    }
                    var foundDate: CalendarDate?
                    if savings.monthlyAmount > 0 {
                        var projected = principalDecimal
                        for date in remaining {
                            projected += monthlyDecimal
                            if projected >= targetDecimal {
                                foundDate = date
                                break
                            }
                        }
                    }
                    return SavingsMilestone(
                        kind: kind,
                        targetAmount: targetAmount,
                        expectedDate: foundDate,
                        isReached: false
                    )
                }
            }
            return
        }

        let dates = SavingsCalculator.depositDates(savings.startDate, savings.maturityDate)
        let remaining = dates.dropFirst(status.paidCount)
        let showUpcoming = !(savings.type == .housing && savings.monthlyAmount <= 0)
        remainingDepositCount = showUpcoming ? remaining.count : 0

        milestones = SavingsMilestone.Kind.allCases.map { kind in
            if kind == .maturity {
                return SavingsMilestone(
                    kind: kind,
                    targetAmount: savings.finalAmount > 0 ? savings.finalAmount : nil,
                    expectedDate: savings.maturityDate,
                    isReached: status.isMatured
                )
            }
            guard savings.finalAmount > 0 else {
                return SavingsMilestone(
                    kind: kind,
                    targetAmount: nil,
                    expectedDate: nil,
                    isReached: status.isMatured
                )
            }
            let targetDecimal = Decimal(savings.finalAmount) * kind.ratio
            let targetAmount = Self.roundedInt64(targetDecimal)
            if status.isMatured || principalDecimal >= targetDecimal {
                return SavingsMilestone(
                    kind: kind,
                    targetAmount: targetAmount,
                    expectedDate: nil,
                    isReached: true
                )
            }
            var foundDate: CalendarDate?
            if savings.monthlyAmount > 0 {
                var projected = principalDecimal
                for date in remaining {
                    projected += monthlyDecimal
                    if projected >= targetDecimal {
                        foundDate = date
                        break
                    }
                }
            }
            return SavingsMilestone(
                kind: kind,
                targetAmount: targetAmount,
                expectedDate: foundDate ?? savings.maturityDate,
                isReached: false
            )
        }

        if showUpcoming {
            upcomingDeposits = remaining.indices.prefix(3).enumerated().map { offset, index in
                let projected: Int64?
                if savings.monthlyAmount > 0 {
                    let total = principalDecimal + monthlyDecimal * Decimal(offset + 1)
                    projected = Self.exactInt64(total)
                } else {
                    projected = nil
                }
                return UpcomingDeposit(installment: index + 1, date: dates[index], projectedAmount: projected)
            }
        } else {
            upcomingDeposits = []
        }
    }

    private static func elapsedDayMilestones(
        for savings: Savings,
        status: SavingsStatus,
        today: CalendarDate
    ) -> [SavingsMilestone] {
        let totalDays = savings.startDate.days(until: savings.maturityDate)
        guard totalDays > 0 else { return [] }
        let elapsedDays = max(0, savings.startDate.days(until: today))
        return SavingsMilestone.Kind.allCases.map { kind in
            if kind == .maturity {
                return SavingsMilestone(
                    kind: kind,
                    targetAmount: savings.finalAmount > 0 ? savings.finalAmount : nil,
                    expectedDate: savings.maturityDate,
                    isReached: status.isMatured
                )
            }
            let offset = min(totalDays, max(1, (totalDays * kind.rawValue + 99) / 100))
            let reached = status.isMatured || elapsedDays * 100 >= totalDays * kind.rawValue
            return SavingsMilestone(
                kind: kind,
                targetAmount: nil,
                expectedDate: savings.startDate.plusDays(offset),
                isReached: reached
            )
        }
    }

    static func compactDate(_ date: CalendarDate) -> String {
        String(format: "%02d.%02d.%02d", abs(date.year) % 100, date.month, date.day)
    }

    private static func roundedInt64(_ value: Decimal) -> Int64? {
        var input = value
        var rounded = Decimal()
        NSDecimalRound(&rounded, &input, 0, .plain)
        return exactInt64(rounded)
    }

    private static func exactInt64(_ value: Decimal) -> Int64? {
        guard value >= Decimal(0), value <= Decimal(Int64.max) else { return nil }
        return NSDecimalNumber(decimal: value).int64Value
    }
}

struct PortfolioSummary: Sendable {
    let current: Decimal
    let principal: Decimal
    let goal: Decimal
    let interest: Decimal
    let progress: Double
    let totalCount: Int
    let maturedCount: Int
    var activeCount: Int { totalCount - maturedCount }
    let nextDeposit: CalendarDate?
    let nextMaturity: CalendarDate?

    init(_ records: [SavingsSnapshot], today: CalendarDate) {
        current = records.reduce(0) { $0 + Decimal($1.status.displayAmount) }
        principal = records.reduce(0) { $0 + Decimal($1.status.estimatedPrincipal) }
        goal = records.reduce(0) { $0 + Decimal($1.savings.finalAmount) }
        interest = records.reduce(0) { $0 + Decimal($1.status.expectedInterest) }
        totalCount = records.count
        maturedCount = records.filter(\.status.isMatured).count
        if goal > 0 {
            progress = min(max(NSDecimalNumber(decimal: current / goal).doubleValue, 0), 1)
        } else {
            progress = !records.isEmpty && records.allSatisfy(\.status.isMatured) ? 1 : 0
        }
        nextDeposit = records.compactMap(\.status.nextDepositDate).min()
        nextMaturity = records.filter { !$0.savings.isOpenEnded }.map(\.savings.maturityDate).filter { $0 >= today }.min()
    }
}

// Fine engraved lines repeat the circle motif of the won-coin app icon.
struct CoinLines: View {
    var body: some View {
        Canvas { context, size in
            let center = CGPoint(x: size.width, y: size.height * 0.12)
            for n in 0..<14 {
                let r = CGFloat(22 + n * 7)
                let rect = CGRect(x: center.x - r, y: center.y - r, width: r * 2, height: r * 2)
                context.stroke(Path(ellipseIn: rect), with: .foreground, lineWidth: 0.7)
            }
        }
        .accessibilityHidden(true)
        .allowsHitTesting(false)
    }
}

struct SavingsSummaryCard: View {
    let summary: PortfolioSummary
    let today: CalendarDate

    private func won(_ amount: Decimal) -> String { amount.formatted(.number.locale(Format.us)) + "원" }

    private var statusBadgeText: String {
        if summary.activeCount > 0 && summary.maturedCount > 0 {
            return "진행 \(summary.activeCount) · 만기 \(summary.maturedCount)"
        }
        if summary.maturedCount > 0 {
            return "만기 \(summary.maturedCount)개"
        }
        return "총 \(summary.totalCount)개"
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Label("총 현재 예상 금액", systemImage: "wallet.bifold")
                    .font(.subheadline.weight(.semibold))
                Spacer(minLength: 4)
                Text(statusBadgeText)
                    .font(.caption2.weight(.semibold))
                    .monospacedDigit()
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(CupertinoPalette.onGreenContainer.opacity(0.1), in: .capsule)
            }
            VStack(alignment: .leading, spacing: 4) {
                Text(won(summary.current))
                    .font(.system(.largeTitle, design: .rounded, weight: .bold))
                    .contentTransition(.numericText())
                    .monospacedDigit().lineLimit(1).minimumScaleFactor(0.55)
                    .accessibilityAddTraits(.isHeader)
                if summary.current != summary.principal {
                    Text("납입 원금 \(won(summary.principal))")
                        .font(.caption)
                        .monospacedDigit()
                        .foregroundStyle(CupertinoPalette.onGreenContainer.opacity(0.78))
                }
            }
            VStack(alignment: .leading, spacing: 7) {
                ProgressView(value: SavingsWidgetSupport.clampedProgress(summary.progress))
                    .tint(CupertinoPalette.green)
                    .accessibilityLabel("전체 진행률")
                HStack(alignment: .firstTextBaseline) {
                    Text("목표 \(won(summary.goal))")
                    Spacer(minLength: 4)
                    Text(Format.percent(summary.progress)).bold()
                }
                .font(.footnote).monospacedDigit()
            }
            Divider().overlay(CupertinoPalette.onGreenContainer.opacity(0.12))
            LabeledContent("예상 세후 이자", value: won(summary.interest))
                .font(.subheadline.weight(.semibold)).monospacedDigit()
            if summary.nextDeposit != nil || summary.nextMaturity != nil {
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 14) { dates }
                    VStack(alignment: .leading, spacing: 6) { dates }
                }
                .font(.caption.weight(.medium))
            }
        }
        .padding(22)
        .frame(maxWidth: .infinity, alignment: .leading)
        .foregroundStyle(CupertinoPalette.onGreenContainer)
        .background(alignment: .topTrailing) {
            CoinLines().foregroundStyle(CupertinoPalette.green.opacity(0.25))
        }
        .background(CupertinoPalette.greenContainer.gradient)
        .clipShape(.rect(cornerRadius: 22, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .strokeBorder(CupertinoPalette.green.opacity(0.18), lineWidth: 0.5)
        }
    }

    @ViewBuilder private var dates: some View {
        if let date = summary.nextDeposit {
            Label("다음 납입 \(Format.shortDate(date))", systemImage: "calendar")
        }
        if let date = summary.nextMaturity {
            Label("가까운 만기 \(Format.dDay(today.days(until: date)))", systemImage: "flag")
        }
    }
}
