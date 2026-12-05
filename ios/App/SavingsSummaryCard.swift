import SwiftUI

struct SavingsSnapshot: Identifiable {
    let savings: Savings
    let status: SavingsStatus
    var id: String { savings.id }

    init(_ savings: Savings, today: CalendarDate) {
        self.savings = savings
        status = SavingsCalculator.status(savings, today)
    }
}

struct PortfolioSummary {
    let current: Decimal
    let goal: Decimal
    let interest: Decimal
    let progress: Double
    let nextDeposit: CalendarDate?
    let nextMaturity: CalendarDate?

    init(_ records: [SavingsSnapshot], today: CalendarDate) {
        current = records.reduce(0) { $0 + Decimal($1.status.displayAmount) }
        goal = records.reduce(0) { $0 + Decimal($1.savings.finalAmount) }
        interest = records.reduce(0) { $0 + Decimal($1.status.expectedInterest) }
        if goal > 0 {
            progress = min(max(NSDecimalNumber(decimal: current / goal).doubleValue, 0), 1)
        } else {
            progress = !records.isEmpty && records.allSatisfy(\.status.isMatured) ? 1 : 0
        }
        nextDeposit = records.compactMap(\.status.nextDepositDate).min()
        nextMaturity = records.map(\.savings.maturityDate).filter { $0 >= today }.min()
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

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Label("총 현재 예상 금액", systemImage: "wallet.bifold")
                .font(.subheadline.weight(.semibold))
            Text(won(summary.current))
                .font(.system(.largeTitle, design: .rounded, weight: .bold))
                .monospacedDigit().lineLimit(1).minimumScaleFactor(0.55)
                .accessibilityAddTraits(.isHeader)
            VStack(alignment: .leading, spacing: 7) {
                ProgressView(value: summary.progress)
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
        .clipShape(.rect(cornerRadius: 22))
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
