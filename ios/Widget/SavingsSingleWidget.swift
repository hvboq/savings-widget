import AppIntents
import SwiftUI
import WidgetKit

struct SavingsEntry: TimelineEntry {
    let date: Date
    let record: WidgetSavingsRecord?

    init(date: Date, savings: Savings?) {
        self.date = date
        record = savings.map { WidgetSavingsRecord($0, today: CalendarDate(date, in: .current)) }
    }

    static func sample(at date: Date = .now) -> Self {
        Self(date: date, savings: WidgetSamples.savings(at: date).first)
    }
}

private struct SingleProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> SavingsEntry { .sample() }

    private func selected(_ intent: SelectSavingsIntent) -> Savings? {
        SavingsWidgetSupport.resolveSavings(selectedID: intent.savings?.id, items: SavingsStore.loadAll())
    }

    func snapshot(for configuration: SelectSavingsIntent, in context: Context) async -> SavingsEntry {
        let savings = selected(configuration)
        return context.isPreview && savings == nil ? .sample() : SavingsEntry(date: .now, savings: savings)
    }

    func timeline(for configuration: SelectSavingsIntent, in context: Context) async -> Timeline<SavingsEntry> {
        let savings = selected(configuration)
        return dailySavingsTimeline(from: .now) { SavingsEntry(date: $0, savings: savings) }
    }
}

struct SavingsSingleWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "SavingsWidget", intent: SelectSavingsIntent.self, provider: SingleProvider()) { entry in
            Group {
                if let record = entry.record {
                    SingleContent(record: record).privacySensitive()
                } else {
                    WidgetEmptyView()
                }
            }
            .containerBackground(CupertinoPalette.surface, for: .widget)
            .widgetURL(SavingsWidgetSupport.widgetURL(for: entry.record?.id))
        }
        .configurationDisplayName("내 적금")
        .description("선택한 적금의 현재 금액과 납입 일정, 만기까지 남은 날을 확인하세요.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

private struct SingleContent: View {
    @Environment(\.widgetFamily) private var family
    let record: WidgetSavingsRecord
    private var item: Savings { record.savings }
    private var status: SavingsStatus { record.status }
    private var day: String { Format.dDay(status.daysToMaturity) }
    private var percent: String { Format.percent(status.progress) }
    private var amountLabel: String { status.isMatured ? "만기 금액" : "현재 예상 금액" }

    @ViewBuilder var body: some View {
        switch family {
        case .accessoryInline:
            Text(SavingsWidgetSupport.inlineSummary(for: record))
        case .accessoryCircular:
            Gauge(value: SavingsWidgetSupport.clampedProgress(status.progress)) {
                Image(systemName: "wonsign").accessibilityHidden(true)
            } currentValueLabel: {
                if status.isMatured {
                    Image(systemName: "checkmark")
                } else {
                    Text(percent).font(.caption.bold()).monospacedDigit().minimumScaleFactor(0.55)
                }
            }
            .gaugeStyle(.accessoryCircular)
            .accessibilityLabel(Text(record.name))
            .accessibilityValue(Text(status.isMatured ? "만기" : percent))
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 3) {
                HStack {
                    Text(record.name).font(.caption.bold()).lineLimit(1)
                    Spacer(minLength: 2)
                    Text(day).font(.caption2).monospacedDigit().fixedSize()
                }
                WidgetMoney(amount: status.displayAmount, style: .headline)
                WidgetProgressBar(progress: status.progress)
            }
            .accessibilityElement(children: .combine)
            .accessibilityValue(Text("진행률 \(percent)"))
        case .systemMedium:
            HStack(spacing: 12) {
                summary
                details.frame(maxWidth: .infinity, maxHeight: .infinity)
                    .padding(8).background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
            }
        case .systemLarge:
            VStack(alignment: .leading, spacing: 8) {
                summary
                Spacer(minLength: 0)
                Grid(alignment: .leading, horizontalSpacing: 12, verticalSpacing: 7) {
                    GridRow {
                        metric("만기 금액", Format.won(item.finalAmount))
                        metric("월 납입", Format.compactWon(item.monthlyAmount))
                    }
                    Divider().gridCellUnsizedAxes(.horizontal)
                    GridRow {
                        metric("연 이율", Format.rate(item.interestRate))
                        metric("예상 세후 이자", Format.won(status.expectedInterest))
                    }
                }
                .padding(10).background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
                Spacer(minLength: 0)
                schedule
            }
        default:
            summary
        }
    }

    private var summary: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 4) {
                Text(record.name).font(.subheadline.weight(.semibold)).lineLimit(1)
                Spacer(minLength: 0)
                WidgetDayBadge(text: day)
            }
            if family != .systemLarge { Spacer(minLength: 2) }
            Text(amountLabel).font(.caption2).foregroundStyle(.secondary)
            WidgetMoney(amount: status.displayAmount, style: family == .systemLarge ? .largeTitle : .title2)
            WidgetProgressBar(progress: status.progress).padding(.vertical, 2)
            Text("\(percent) · \(status.paidCount)/\(status.totalCount)회")
                .font(.caption2.weight(.semibold)).monospacedDigit().lineLimit(1)
                .accessibilityLabel("진행률 \(percent), \(status.totalCount)회 중 \(status.paidCount)회 납입")
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    private var details: some View {
        ViewThatFits(in: .vertical) {
            VStack(spacing: 5) {
                detailRows
                detail("예상 이자", Format.won(status.expectedInterest))
            }
            VStack(spacing: 3) { detailRows }
        }
    }

    @ViewBuilder private var detailRows: some View {
        detail("만기 금액", Format.won(item.finalAmount))
        detail("월 납입", Format.compactWon(item.monthlyAmount))
        detail("연 이율", Format.rate(item.interestRate))
        if let next = status.nextDepositDate {
            detail("다음 납입", Format.shortDate(next))
        } else {
            detail("만기일", Format.fullDate(item.maturityDate))
        }
    }

    private func detail(_ label: String, _ value: String) -> some View {
        HStack(spacing: 4) {
            Text(label).foregroundStyle(.secondary).fixedSize()
            Spacer(minLength: 0)
            Text(value).bold().minimumScaleFactor(0.55)
        }
        .font(.caption2).monospacedDigit().lineLimit(1)
        .accessibilityElement(children: .combine)
    }

    private func metric(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(label).font(.caption2).foregroundStyle(.secondary)
            Text(value).font(.subheadline.bold()).monospacedDigit().lineLimit(1).minimumScaleFactor(0.55)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private var schedule: some View {
        if status.nextDepositDate != nil {
            let dates = record.upcomingDeposits
            VStack(alignment: .leading, spacing: 5) {
                Label("다가오는 납입", systemImage: "calendar").font(.caption.bold())
                HStack(spacing: 8) {
                    ForEach(dates.indices, id: \.self) { index in
                        VStack(spacing: 1) {
                            Text("\(index + 1)회차").font(.caption2).foregroundStyle(.secondary)
                            Text(Format.shortDate(dates[index])).font(.subheadline.weight(.semibold))
                        }
                        .monospacedDigit().frame(maxWidth: .infinity).padding(.vertical, 4)
                        .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 6))
                        .accessibilityElement(children: .combine)
                    }
                }
            }
        } else {
            HStack {
                Label(status.isMatured ? "만기 달성" : "납입 완료", systemImage: "checkmark.seal")
                    .foregroundStyle(CupertinoPalette.green).widgetAccentable()
                Spacer(minLength: 4)
                Text("만기일 \(Format.fullDate(item.maturityDate))").monospacedDigit()
            }
            .font(.caption.bold()).padding(10)
            .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
            .accessibilityElement(children: .combine)
        }
    }
}
