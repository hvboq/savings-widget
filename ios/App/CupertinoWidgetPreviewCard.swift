import SwiftUI

enum PreviewSize: String, CaseIterable, Sendable {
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
    private var badgeText: String { record.badgeText }
    private var percent: String { Format.percent(status.progress) }
    private var amountLabel: String { record.widgetAmountLabel }
    private var remainingPeriodText: String {
        record.remainingPeriodLabel
    }

    var body: some View {
        content
            .monospacedDigit()
            .foregroundStyle(CupertinoPalette.label)
            .padding(16)
            .frame(maxWidth: size.maxWidth)
            .frame(height: size.height)
            .background(CupertinoPalette.surface, in: .rect(cornerRadius: 22, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .strokeBorder(CupertinoPalette.separator.opacity(0.45), lineWidth: 0.5)
            }
            .shadow(color: .black.opacity(0.08), radius: 10, y: 4)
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
                largeMetrics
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
                .lineLimit(1)
            Text(Format.won(status.displayAmount))
                .font(.system(size == .large ? .largeTitle : .title2, design: .rounded, weight: .bold))
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.55)
            progressBar.padding(.vertical, 2)
            Text("\(percent) · \(record.progressFooterDetail)")
                .font(.caption2.weight(.semibold))
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.7)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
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
        Text(badgeText)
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
        if item.type == .deposit {
            HStack {
                if status.isMatured {
                    Label("만기 달성", systemImage: "checkmark.seal")
                        .foregroundStyle(CupertinoPalette.green)
                } else {
                    Label("남은 기간 \(Format.remainingPeriod(record.today, item.maturityDate))", systemImage: "clock")
                        .foregroundStyle(CupertinoPalette.green)
                }
                Spacer(minLength: 4)
                Text("만기일 \(Format.fullDate(item.maturityDate))")
                    .monospacedDigit()
            }
            .font(.caption.bold())
            .lineLimit(1)
            .minimumScaleFactor(0.75)
            .padding(10)
            .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
        } else if item.type == .free && item.freeDepositMode == .direct {
            HStack {
                Label(status.isMatured ? "만기 달성" : "직접 입력 · 자유 납입", systemImage: status.isMatured ? "checkmark.seal" : "pencil.line")
                    .foregroundStyle(CupertinoPalette.green)
                Spacer(minLength: 4)
                Text("만기일 \(Format.fullDate(item.maturityDate))")
                    .monospacedDigit()
            }
            .font(.caption.bold())
            .lineLimit(1)
            .minimumScaleFactor(0.75)
            .padding(10)
            .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
        } else if status.nextDepositDate != nil {
            let dates = record.upcomingDeposits
            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 6) {
                    Label("다가오는 납입", systemImage: "calendar")
                        .font(.caption.bold())
                    Spacer(minLength: 4)
                    if item.type == .youth && item.monthlyBenefit > 0 {
                        Text("정부 기여 월 \(Format.compactWon(item.monthlyBenefit))")
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(CupertinoPalette.secondary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.75)
                    }
                }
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
        } else if item.isOpenEnded {
            HStack {
                Label("만기 없음 · 자유 납입", systemImage: "infinity")
                    .foregroundStyle(CupertinoPalette.green)
                Spacer(minLength: 4)
                Text("가입일 \(Format.fullDate(item.startDate))")
                    .monospacedDigit()
            }
            .font(.caption.bold())
            .lineLimit(1)
            .minimumScaleFactor(0.75)
            .padding(10)
            .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
        } else {
            HStack {
                if status.isMatured {
                    Label("만기 달성", systemImage: "checkmark.seal")
                        .foregroundStyle(CupertinoPalette.green)
                } else if item.monthlyAmount == 0 {
                    Label("남은 기간 \(Format.remainingPeriod(record.today, item.maturityDate))", systemImage: "clock")
                        .foregroundStyle(CupertinoPalette.green)
                } else {
                    Label("납입 완료", systemImage: "checkmark.seal")
                        .foregroundStyle(CupertinoPalette.green)
                }
                Spacer(minLength: 4)
                Text("만기일 \(Format.fullDate(item.maturityDate))")
                    .monospacedDigit()
            }
            .font(.caption.bold())
            .lineLimit(1)
            .minimumScaleFactor(0.75)
            .padding(10)
            .background(.quaternary.opacity(0.5), in: .rect(cornerRadius: 12))
        }
    }
}
