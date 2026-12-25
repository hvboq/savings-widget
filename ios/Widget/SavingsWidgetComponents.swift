import SwiftUI
import WidgetKit

func dailySavingsTimeline<Entry: TimelineEntry>(
    from now: Date,
    temporarilyUnavailable: Bool = false,
    entry: (Date) -> Entry
) -> Timeline<Entry> {
    if temporarilyUnavailable {
        let retry = SavingsWidgetSupport.nextRefreshDate(after: now, temporarilyUnavailable: true)
        return Timeline(entries: [entry(now)], policy: .after(retry))
    }
    let next = SavingsWidgetSupport.nextMidnightRefreshDate(after: now)
    return Timeline(entries: [entry(now), entry(next)], policy: .after(next))
}

enum WidgetSamples {
    static func savings(at date: Date) -> [Savings] {
        let today = CalendarDate(date, in: .current)
        return [
            Savings(id: "youth", name: "청년 적금", startDate: today.plusMonths(-8), maturityDate: today.plusMonths(4),
                    currentAmount: 9_000_000, currentAmountDate: today, monthlyAmount: 1_000_000, finalAmount: 12_300_000, interestRate: 4.5),
            Savings(id: "home", name: "우리 집 마련", startDate: today.plusMonths(-5), maturityDate: today.plusMonths(7),
                    currentAmount: 3_000_000, currentAmountDate: today, monthlyAmount: 500_000, finalAmount: 6_100_000, interestRate: 3.8),
            Savings(id: "trip", name: "여행 적금", startDate: today.plusMonths(-11), maturityDate: today.plusMonths(1),
                    currentAmount: 1_200_000, currentAmountDate: today, monthlyAmount: 100_000, finalAmount: 1_225_000, interestRate: 4)
        ]
    }
}

struct WidgetMoney: View {
    let amount: Int64
    let style: Font.TextStyle

    var body: some View {
        Text(Format.won(amount))
            .font(.system(style, design: .rounded, weight: .bold))
            .monospacedDigit().lineLimit(1).minimumScaleFactor(0.55)
    }
}

struct WidgetDayBadge: View {
    @Environment(\.widgetRenderingMode) private var mode
    let text: String

    var body: some View {
        Text(text)
            .font(.caption2.bold()).monospacedDigit().lineLimit(1)
            .foregroundStyle(mode == .fullColor ? CupertinoPalette.onGreenContainer : Color.primary)
            .widgetAccentable()
            .padding(.horizontal, 7).padding(.vertical, 3)
            .background(mode == .fullColor ? CupertinoPalette.greenContainer : Color.primary.opacity(0.15), in: .capsule)
            .fixedSize()
    }
}

struct WidgetProgressBar: View {
    @Environment(\.widgetRenderingMode) private var mode
    let progress: Double

    var body: some View {
        let clamped = SavingsWidgetSupport.clampedProgress(progress)
        GeometryReader { proxy in
            ZStack(alignment: .leading) {
                Capsule().fill(mode == .fullColor ? CupertinoPalette.track : Color.primary.opacity(0.22))
                Capsule().fill(mode == .fullColor ? CupertinoPalette.green : Color.primary)
                    .frame(width: max(0, proxy.size.width) * clamped)
                    .widgetAccentable()
            }
        }
        .frame(height: 6)
        .accessibilityHidden(true)
    }
}

struct WidgetEmptyView: View {
    @Environment(\.widgetFamily) private var family

    var body: some View {
        switch family {
        case .accessoryInline:
            Text(SavingsWidgetSupport.inlineSummary(for: nil))
        case .accessoryCircular:
            Image(systemName: "plus.circle").font(.title).accessibilityLabel("적금 추가")
        case .accessoryRectangular:
            Label("적금을 추가하세요", systemImage: "plus.circle").font(.headline)
        default:
            VStack(alignment: .leading, spacing: 6) {
                Image(systemName: "wonsign.circle")
                    .font(.largeTitle).foregroundStyle(CupertinoPalette.green).widgetAccentable()
                    .accessibilityHidden(true)
                Text("등록된 적금이 없어요").font(.headline)
                Text("탭해서 첫 적금을 추가하세요").font(.caption).foregroundStyle(.secondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            .accessibilityElement(children: .combine)
        }
    }
}
