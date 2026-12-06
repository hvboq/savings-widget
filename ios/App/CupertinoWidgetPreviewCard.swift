import SwiftUI

enum PreviewSize: String, CaseIterable {
    case small = "Small", medium = "Medium", large = "Large"

    var maxWidth: CGFloat {
        switch self {
        case .small: 164
        case .medium, .large: 344
        }
    }

    var height: CGFloat {
        switch self {
        case .small, .medium: 164
        case .large: 344
        }
    }
}

struct CupertinoWidgetPreviewCard: View {
    let record: WidgetSavingsRecord
    let size: PreviewSize

    init(record: WidgetSavingsRecord, size: PreviewSize) {
        self.record = record
        self.size = size
    }

    init(item: Savings, today: CalendarDate, size: PreviewSize) {
        self.init(record: WidgetSavingsRecord(item, today: today), size: size)
    }

    private var item: Savings { record.savings }
    private var status: SavingsStatus { record.status }
    private var day: String { Format.dDay(status.daysToMaturity) }
    private var percent: String { Format.percent(status.progress) }
    private var amountLabel: String { status.isMatured ? "만기 금액" : "현재 예상 금액" }

    var body: some View {
        content
            .monospacedDigit()
            .foregroundStyle(CupertinoPalette.label)
            .padding(16)
            .frame(maxWidth: size.maxWidth)
            .frame(height: size.height)
            .background(CupertinoPalette.surface, in: .rect(cornerRadius: 23))
            .overlay {
                RoundedRectangle(cornerRadius: 23)
                    .strokeBorder(CupertinoPalette.separator.opacity(0.45))
            }
            .dynamicTypeSize(...DynamicTypeSize.large)
            .accessibilityElement(children: .combine)
    }

    @ViewBuilder private var content: some View {
        switch size {
        case .small:
            summary
        case .medium:
            HStack(spacing: 12) {
                summary
                details
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .padding(8)
                    .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
            }
        case .large:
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
                .padding(10)
                .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
                Spacer(minLength: 0)
                schedule
            }
        }
    }

    private var summary: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 4) {
                Text(record.name)
                    .font(.subheadline.weight(.semibold))
                    .lineLimit(1)
                Spacer(minLength: 0)
                badge
            }
            if size != .large { Spacer(minLength: 2) }
            Text(amountLabel)
                .font(.caption2)
                .foregroundStyle(CupertinoPalette.secondary)
            Text(Format.won(status.displayAmount))
                .font(.system(size == .large ? .largeTitle : .title2, design: .rounded, weight: .bold))
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.55)
            progressBar.padding(.vertical, 2)
            Text("\(percent) · \(status.paidCount)/\(status.totalCount)회")
                .font(.caption2.weight(.semibold))
                .monospacedDigit()
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private var progressBar: some View {
        let clamped = SavingsWidgetSupport.clampedProgress(status.progress)
        return GeometryReader { proxy in
            ZStack(alignment: .leading) {
                Capsule().fill(CupertinoPalette.track)
                Capsule().fill(CupertinoPalette.green)
                    .frame(width: max(0, proxy.size.width) * clamped)
            }
        }
        .frame(height: 6)
        .accessibilityHidden(true)
    }

    private var badge: some View {
        Text(day)
            .font(.caption2.bold())
            .monospacedDigit()
            .lineLimit(1)
            .foregroundStyle(CupertinoPalette.onGreenContainer)
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(CupertinoPalette.greenContainer, in: .capsule)
            .fixedSize()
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
            Text(label).foregroundStyle(CupertinoPalette.secondary).fixedSize()
            Spacer(minLength: 0)
            Text(value).bold().minimumScaleFactor(0.55)
        }
        .font(.caption2)
        .monospacedDigit()
        .lineLimit(1)
    }

    private func metric(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(label).font(.caption2).foregroundStyle(CupertinoPalette.secondary)
            Text(value)
                .font(.subheadline.bold())
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.55)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder private var schedule: some View {
        if status.nextDepositDate != nil {
            let dates = record.upcomingDeposits
            VStack(alignment: .leading, spacing: 5) {
                Label("다가오는 납입", systemImage: "calendar")
                    .font(.caption.bold())
                HStack(spacing: 8) {
                    ForEach(dates.indices, id: \.self) { index in
                        VStack(spacing: 1) {
                            Text("\(index + 1)회차")
                                .font(.caption2)
                                .foregroundStyle(CupertinoPalette.secondary)
                            Text(Format.shortDate(dates[index]))
                                .font(.subheadline.weight(.semibold))
                        }
                        .monospacedDigit()
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 4)
                        .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 6))
                    }
                }
            }
        } else {
            HStack {
                Label(status.isMatured ? "만기 달성" : "납입 완료", systemImage: "checkmark.seal")
                    .foregroundStyle(CupertinoPalette.green)
                Spacer(minLength: 4)
                Text("만기일 \(Format.fullDate(item.maturityDate))")
                    .monospacedDigit()
            }
            .font(.caption.bold())
            .padding(10)
            .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
        }
    }
}
