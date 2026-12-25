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

    private func loadSelected(_ intent: SelectSavingsIntent) -> (savings: Savings?, isTemporarilyUnavailable: Bool) {
        let result = SavingsStore.loadAllForWidget()
        return (SavingsWidgetSupport.resolveSavings(selectedID: intent.savings?.id, items: result.items), result.isTemporarilyUnavailable)
    }

    func snapshot(for configuration: SelectSavingsIntent, in context: Context) async -> SavingsEntry {
        let result = loadSelected(configuration)
        return context.isPreview && result.savings == nil ? .sample() : SavingsEntry(date: .now, savings: result.savings)
    }

    func timeline(for configuration: SelectSavingsIntent, in context: Context) async -> Timeline<SavingsEntry> {
        let result = loadSelected(configuration)
        return dailySavingsTimeline(
            from: .now,
            temporarilyUnavailable: result.isTemporarilyUnavailable
        ) { SavingsEntry(date: $0, savings: result.savings) }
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
    private var badge: String { record.badgeText }
    private var percent: String { Format.percent(status.progress) }
    private var amountLabel: String { record.widgetAmountLabel }
    private var remainingPeriodText: String {
        record.remainingPeriodLabel
    }

    private var rectangularTrailing: String {
        if item.type == .deposit {
            return status.isMatured ? Format.dDay(status.daysToMaturity) : Format.remainingPeriod(record.today, item.maturityDate)
        }
        return badge
    }

    private var circularAccessibilityValue: String {
        if item.type == .deposit && !status.isMatured {
            return "\(percent), 남은 기간 \(Format.remainingPeriod(record.today, item.maturityDate))"
        }
        return status.isMatured ? "만기" : percent
    }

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
                    Text(percent).font(.caption.bold()).monospacedDigit().minimumScaleFactor(0.5)
                }
            }
            .gaugeStyle(.accessoryCircular)
            .accessibilityLabel(Text(record.name))
            .accessibilityValue(Text(circularAccessibilityValue))
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 4) {
                    Text(record.name).font(.caption.bold()).lineLimit(1)
                    Spacer(minLength: 2)
                    Text(rectangularTrailing).font(.caption2).monospacedDigit().lineLimit(1).minimumScaleFactor(0.75)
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
                largeMetrics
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
                WidgetDayBadge(text: badge)
            }
            if family != .systemLarge { Spacer(minLength: 2) }
            Text(amountLabel).font(.caption2).foregroundStyle(.secondary).lineLimit(1)
            WidgetMoney(amount: status.displayAmount, style: family == .systemLarge ? .largeTitle : .title2)
            WidgetProgressBar(progress: status.progress).padding(.vertical, 2)
            Text("\(percent) · \(record.progressFooterDetail)")
                .font(.caption2.weight(.semibold)).monospacedDigit().lineLimit(1).minimumScaleFactor(0.7)
                .accessibilityLabel("진행률 \(percent), \(record.progressFooterDetail)")
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private var largeMetrics: some View {
        Grid(alignment: .leading, horizontalSpacing: 12, verticalSpacing: 7) {
            if item.type == .deposit {
                let maturityAmount = item.finalAmount > 0 ? item.finalAmount : item.currentAmount
                GridRow {
                    metric("만기 금액", Format.won(maturityAmount))
                    metric("남은 기간", remainingPeriodText)
                }
                Divider().gridCellUnsizedAxes(.horizontal)
                GridRow {
                    metric("연 이율", Format.rate(item.interestRate))
                    metric("예상 세후 이자", record.expectedInterestLabel)
                }
            } else if item.isOpenEnded {
                GridRow {
                    metric("목표 금액", item.finalAmount > 0 ? Format.won(item.finalAmount) : "미설정")
                    metric("월 납입", item.monthlyAmount > 0 ? Format.compactWon(item.monthlyAmount) : "자유 납입")
                }
                Divider().gridCellUnsizedAxes(.horizontal)
                GridRow {
                    metric("납입 회차", "\(status.paidCount)회")
                    metric("연 이율", Format.rate(item.interestRate))
                }
            } else if item.type == .free && item.freeDepositMode == .direct {
                GridRow {
                    metric("목표 금액", item.finalAmount > 0 ? Format.won(item.finalAmount) : "미설정")
                    metric("남은 기간", remainingPeriodText)
                }
                Divider().gridCellUnsizedAxes(.horizontal)
                GridRow {
                    metric("연 이율", Format.rate(item.interestRate))
                    metric("예상 세후 이자", record.expectedInterestLabel)
                }
            } else {
                GridRow {
                    metric("만기 금액", item.finalAmount > 0 ? Format.won(item.finalAmount) : "미설정")
                    metric("월 납입", Format.compactWon(item.monthlyAmount))
                }
                Divider().gridCellUnsizedAxes(.horizontal)
                GridRow {
                    metric("연 이율", Format.rate(item.interestRate))
                    metric("예상 세후 이자", record.expectedInterestLabel)
                }
            }
        }
    }

    private var details: some View {
        ViewThatFits(in: .vertical) {
            VStack(spacing: 5) {
                detailRows
                if item.type == .youth && item.monthlyBenefit > 0 {
                    detail("정부 기여", "월 \(Format.compactWon(item.monthlyBenefit))")
                }
                if record.showsExpectedInterestDetail {
                    detail("예상 이자", Format.won(status.expectedInterest))
                }
            }
            VStack(spacing: 3) { detailRows }
        }
    }

    @ViewBuilder private var detailRows: some View {
        if item.type == .deposit {
            let maturityAmount = item.finalAmount > 0 ? item.finalAmount : item.currentAmount
            detail("만기 금액", Format.won(maturityAmount))
            detail("남은 기간", remainingPeriodText)
            detail("연 이율", Format.rate(item.interestRate))
            detail("만기일", Format.fullDate(item.maturityDate))
        } else if item.isOpenEnded {
            detail("목표 금액", item.finalAmount > 0 ? Format.won(item.finalAmount) : "미설정")
            detail("월 납입", item.monthlyAmount > 0 ? Format.compactWon(item.monthlyAmount) : "자유 납입")
            detail("납입 회차", "\(status.paidCount)회")
            if let next = status.nextDepositDate {
                detail("다음 납입", Format.shortDate(next))
            } else {
                detail("가입일", Format.fullDate(item.startDate))
            }
        } else if item.type == .free && item.freeDepositMode == .direct {
            detail("목표 금액", item.finalAmount > 0 ? Format.won(item.finalAmount) : "미설정")
            detail("남은 기간", remainingPeriodText)
            detail("연 이율", Format.rate(item.interestRate))
            detail("만기일", Format.fullDate(item.maturityDate))
        } else {
            detail("만기 금액", item.finalAmount > 0 ? Format.won(item.finalAmount) : "미설정")
            detail("월 납입", Format.compactWon(item.monthlyAmount))
            detail("연 이율", Format.rate(item.interestRate))
            if let next = status.nextDepositDate {
                detail("다음 납입", Format.shortDate(next))
            } else {
                detail("만기일", Format.fullDate(item.maturityDate))
            }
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
        if item.type == .deposit {
            HStack {
                if status.isMatured {
                    Label("만기 달성", systemImage: "checkmark.seal")
                        .foregroundStyle(CupertinoPalette.green).widgetAccentable()
                } else {
                    Label("남은 기간 \(Format.remainingPeriod(record.today, item.maturityDate))", systemImage: "clock")
                        .foregroundStyle(CupertinoPalette.green).widgetAccentable()
                }
                Spacer(minLength: 4)
                Text("만기일 \(Format.fullDate(item.maturityDate))").monospacedDigit()
            }
            .font(.caption.bold()).lineLimit(1).minimumScaleFactor(0.75).padding(10)
            .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
            .accessibilityElement(children: .combine)
        } else if item.type == .free && item.freeDepositMode == .direct {
            HStack {
                Label(status.isMatured ? "만기 달성" : "직접 입력 · 자유 납입", systemImage: status.isMatured ? "checkmark.seal" : "pencil.line")
                    .foregroundStyle(CupertinoPalette.green).widgetAccentable()
                Spacer(minLength: 4)
                Text("만기일 \(Format.fullDate(item.maturityDate))").monospacedDigit()
            }
            .font(.caption.bold()).lineLimit(1).minimumScaleFactor(0.75).padding(10)
            .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
            .accessibilityElement(children: .combine)
        } else if status.nextDepositDate != nil {
            let dates = record.upcomingDeposits
            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 6) {
                    Label("다가오는 납입", systemImage: "calendar").font(.caption.bold())
                    Spacer(minLength: 4)
                    if item.type == .youth && item.monthlyBenefit > 0 {
                        Text("정부 기여 월 \(Format.compactWon(item.monthlyBenefit))")
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(.secondary)
                            .lineLimit(1).minimumScaleFactor(0.75)
                    }
                }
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
        } else if item.isOpenEnded {
            HStack {
                Label("만기 없음 · 자유 납입", systemImage: "infinity")
                    .foregroundStyle(CupertinoPalette.green).widgetAccentable()
                Spacer(minLength: 4)
                Text("가입일 \(Format.fullDate(item.startDate))").monospacedDigit()
            }
            .font(.caption.bold()).lineLimit(1).minimumScaleFactor(0.75).padding(10)
            .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
            .accessibilityElement(children: .combine)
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
