import SwiftUI

enum PreviewSize: String, CaseIterable {
    case small = "Small", medium = "Medium"
}

struct CupertinoWidgetPreviewCard: View {
    let item: Savings
    let status: SavingsStatus
    let size: PreviewSize

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .firstTextBaseline, spacing: 5) {
                Image(systemName: "wonsign.circle.fill").foregroundStyle(CupertinoPalette.green)
                Text(item.name.isEmpty ? "내 적금" : item.name)
                    .font(.subheadline.weight(.semibold)).lineLimit(1)
                Spacer(minLength: 0)
                if size == .medium { badge }
            }
            if size == .small { badge }
            Spacer(minLength: 2)
            Text(status.isMatured ? "만기 금액" : "현재 예상 금액")
                .font(.caption2.weight(.medium)).foregroundStyle(CupertinoPalette.secondary)
            Text(Format.won(status.displayAmount))
                .font(.system(size: size == .small ? 22 : 28, weight: .bold, design: .rounded))
                .lineLimit(1).minimumScaleFactor(0.55)
            ProgressView(value: status.progress).tint(CupertinoPalette.green)
            HStack {
                Text(Format.percent(status.progress))
                Spacer()
                Text("\(status.paidCount)/\(status.totalCount)회")
            }
            .font(.caption2.weight(.semibold))
            if size == .medium {
                HStack {
                    Text("월 \(Format.compactWon(item.monthlyAmount))")
                    Spacer()
                    if let next = status.nextDepositDate { Text("다음 납입 \(Format.shortDate(next))") }
                }
                .foregroundStyle(CupertinoPalette.secondary).font(.caption2)
            }
        }
        .monospacedDigit().foregroundStyle(CupertinoPalette.label)
        .padding(16)
        .frame(maxWidth: size == .small ? 164 : 344)
        .frame(height: 164)
        .background(CupertinoPalette.surface, in: .rect(cornerRadius: 23))
        .overlay { RoundedRectangle(cornerRadius: 23).strokeBorder(CupertinoPalette.separator.opacity(0.45)) }
        .dynamicTypeSize(...DynamicTypeSize.large)
        .accessibilityElement(children: .combine)
    }

    private var badge: some View {
        Text(Format.dDay(status.daysToMaturity))
            .font(.caption2.bold()).fixedSize()
            .padding(.horizontal, 7).padding(.vertical, 2)
            .foregroundStyle(CupertinoPalette.onGreenContainer)
            .background(CupertinoPalette.greenContainer, in: .capsule)
    }
}
