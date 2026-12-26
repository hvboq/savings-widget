import SwiftUI
import WidgetKit

struct PortfolioEntry: TimelineEntry {
    let date: Date
    let today: CalendarDate
    let snapshot: WidgetPortfolioSnapshot

    init(date: Date, items: [Savings]) {
        self.date = date
        today = CalendarDate(date, in: .current)
        snapshot = WidgetPortfolioSnapshot(items: items, today: today)
    }

    static func sample(at date: Date = .now) -> Self {
        Self(date: date, items: WidgetSamples.savings(at: date))
    }
}

private struct PortfolioProvider: TimelineProvider {
    func placeholder(in context: Context) -> PortfolioEntry { .sample() }

    func getSnapshot(in context: Context, completion: @escaping (PortfolioEntry) -> Void) {
        completion(context.isPreview ? .sample() : PortfolioEntry(date: .now, items: SavingsStore.loadAll()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<PortfolioEntry>) -> Void) {
        let result = SavingsStore.loadAllForWidget()
        let items = result.items
        completion(dailySavingsTimeline(from: .now, temporarilyUnavailable: result.isTemporarilyUnavailable) { PortfolioEntry(date: $0, items: items) })
    }
}

struct SavingsPortfolioWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "SavingsPortfolioWidget", provider: PortfolioProvider()) { entry in
            Group {
                if entry.snapshot.totalCount == 0 {
                    WidgetEmptyView().widgetURL(SavingsWidgetSupport.widgetURL(for: nil))
                } else {
                    PortfolioContent(entry: entry)
                        .privacySensitive()
                        .widgetURL(SavingsWidgetSupport.portfolioURL)
                }
            }
            .containerBackground(CupertinoPalette.surface, for: .widget)
        }
        .configurationDisplayName("적금 모아보기")
        .description("전체 적금의 합산 금액과 목표 진행률, 가까운 만기를 한눈에 확인하세요.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

private struct PortfolioContent: View {
    @Environment(\.widgetFamily) private var family
    let entry: PortfolioEntry
    private var snapshot: WidgetPortfolioSnapshot { entry.snapshot }

    var body: some View {
        switch family {
        case .systemMedium:
            HStack(spacing: 12) {
                summary
                VStack(alignment: .leading, spacing: 5) {
                    Text("보유 금액순").font(.caption2).foregroundStyle(.secondary)
                    ViewThatFits(in: .vertical) {
                        rows(limit: 3)
                        rows(limit: 2)
                    }
                }
                .padding(8).frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
            }
        case .systemLarge:
            VStack(alignment: .leading, spacing: 8) {
                summary
                Divider()
                Text("보유 금액순").font(.caption2).foregroundStyle(.secondary)
                ViewThatFits(in: .vertical) {
                    rows(limit: 5)
                    rows(limit: 4)
                }
                Spacer(minLength: 0)
                HStack {
                    Text("총 예상 세후 이자").foregroundStyle(.secondary)
                    Spacer(minLength: 3)
                    Text(Format.won(snapshot.totalExpectedInterest)).bold().minimumScaleFactor(0.55)
                }
                .font(.caption).monospacedDigit().lineLimit(1)
                .accessibilityElement(children: .combine)
            }
        default:
            summary
        }
    }

    private var summary: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 4) {
                Image(systemName: "wallet.bifold").foregroundStyle(CupertinoPalette.green).widgetAccentable()
                Text("전체 적금 \(snapshot.totalCount)개").lineLimit(1).minimumScaleFactor(0.7)
            }
            .font(.subheadline.bold())
            if family != .systemLarge { Spacer(minLength: 1) }
            Text("총 현재 예상 금액").font(.caption2).foregroundStyle(.secondary)
            WidgetMoney(amount: snapshot.totalDisplayAmount, style: family == .systemLarge ? .title : .title2)
            HStack(spacing: 6) {
                WidgetProgressBar(progress: snapshot.progress)
                Text(Format.percent(snapshot.progress)).font(.caption2.bold()).monospacedDigit().fixedSize()
            }
            HStack(spacing: 5) {
                if let next = snapshot.nextMaturity {
                    Text("가까운 만기").font(.caption2).foregroundStyle(.secondary)
                    WidgetDayBadge(text: Format.dDay(entry.today.days(until: next)))
                } else {
                    WidgetDayBadge(text: snapshot.activeCount > 0 ? "진행 중" : "모두 만기")
                }
                if family == .systemLarge {
                    Spacer(minLength: 2)
                    Text("진행 \(snapshot.activeCount) · 만기 \(snapshot.maturedCount)")
                        .font(.caption2.weight(.medium))
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    private func rows(limit: Int) -> some View {
        VStack(alignment: .leading, spacing: family == .systemLarge ? 6 : 5) {
            ForEach(snapshot.topSavings.prefix(limit)) { record in
                Link(destination: SavingsWidgetSupport.widgetURL(for: record.id)) {
                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 4) {
                            Text(record.name).font(.caption.weight(.semibold)).lineLimit(1)
                            Spacer(minLength: 0)
                            if family == .systemLarge {
                                Text(Format.compactWon(record.status.displayAmount)).font(.caption).lineLimit(1)
                                    .monospacedDigit().minimumScaleFactor(0.55)
                            }
                            Text(Format.percent(record.status.progress)).font(.caption2.bold())
                                .foregroundStyle(.secondary).monospacedDigit().fixedSize()
                        }
                        WidgetProgressBar(progress: record.status.progress)
                    }
                    .accessibilityElement(children: .combine)
                }
                .buttonStyle(.plain)
            }
        }
        .fixedSize(horizontal: false, vertical: true)
    }
}
