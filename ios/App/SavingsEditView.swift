import SwiftUI

struct SavingsEditView: View {
    private let deletionName: String
    let existing: Bool
    let today: CalendarDate
    let onSave: (Savings) -> Void
    let onDelete: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var draft: Savings
    @State private var rateText: String
    @State private var size = PreviewSize.medium
    @State private var confirmDelete = false

    private static let terms = [6, 12, 24, 36]
    private static let amountLimit: Int64 = 9_999_999_999_999

    static func initialRateText(for rate: Double) -> String {
        guard rate > 0, rate.isFinite else { return "" }
        let raw = String(rate)
        guard var decimal = Decimal(string: raw, locale: Format.us), !decimal.isNaN else {
            return Format.rateNumber(rate)
        }
        var rounded = Decimal()
        NSDecimalRound(&rounded, &decimal, 3, .plain)
        guard rounded > 0 else { return "" }
        return NSDecimalNumber(decimal: rounded).stringValue
    }

    init(item: Savings, existing: Bool, today: CalendarDate, onSave: @escaping (Savings) -> Void, onDelete: @escaping () -> Void) {
        deletionName = item.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "적금" : item.name
        self.existing = existing
        self.today = today
        self.onSave = onSave
        self.onDelete = onDelete
        var draft = item
        draft.currentAmount = SavingsCalculator.status(item, today).estimatedPrincipal
        draft.currentAmountDate = today
        _draft = State(initialValue: draft)
        _rateText = State(initialValue: Self.initialRateText(for: item.interestRate))
    }

    private var term: Int? { Self.terms.first { draft.startDate.plusMonths($0) == draft.maturityDate } }
    private var datesValid: Bool { draft.startDate < draft.maturityDate }
    private var canSave: Bool {
        datesValid && draft.finalAmount > 0 && draft.interestRate.isFinite && draft.interestRate >= 0
    }

    var body: some View {
        let record = WidgetSavingsRecord(draft, today: today)
        let status = record.status
        let insight = SavingsScheduleInsight(draft, today: today)
        NavigationStack {
            Form {
                Section("위젯 미리보기") {
                    VStack(spacing: 16) {
                        Picker("위젯 크기", selection: $size) {
                            ForEach(PreviewSize.allCases, id: \.self) { Text(verbatim: $0.rawValue).tag($0) }
                        }
                        .pickerStyle(.segmented)
                        CupertinoWidgetPreviewCard(record: record, size: size)
                            .frame(maxWidth: .infinity)
                            .animation(.snappy(duration: 0.22), value: size)
                    }
                    .padding(.vertical, 4)
                    .listRowBackground(CupertinoPalette.greenContainer.opacity(0.6))
                }
                Section {
                    TextField("적금 이름", text: $draft.name)
                        .onChange(of: draft.name) { _, name in
                            if name.count > 30 { draft.name = String(name.prefix(30)) }
                        }
                    datePicker("시작일", date: draft.startDate) { date in
                        if let term { draft.maturityDate = date.plusMonths(term) }
                        draft.startDate = date
                    }
                    datePicker("만기일", date: draft.maturityDate) { draft.maturityDate = $0 }
                    Picker("적금 기간", selection: Binding(get: { term }, set: { months in
                        if let months { draft.maturityDate = draft.startDate.plusMonths(months) }
                    })) {
                        ForEach(Self.terms, id: \.self) { n in Text("\(n)개월").tag(Optional(n)) }
                        if term == nil { Text("직접").tag(nil as Int?) }
                    }
                    .pickerStyle(.segmented)
                } header: { Text("적금 정보") } footer: {
                    if datesValid {
                        Text("매월 \(draft.startDate.day)일 · 총 \(status.totalCount)회 납입" + (draft.startDate.day > 28 ? " · 없는 달은 말일" : ""))
                    } else {
                        Text("만기일을 시작일보다 뒤로 설정해 주세요.").foregroundStyle(CupertinoPalette.red)
                    }
                }
                Section {
                    AmountInput(label: "월 납입액", value: $draft.monthlyAmount)
                    AmountInput(label: "현재 금액", value: $draft.currentAmount)
                    let scheduled = SavingsCalculator.scheduledPrincipal(draft.startDate, draft.maturityDate, draft.monthlyAmount, today)
                    if datesValid && draft.monthlyAmount > 0 && scheduled != draft.currentAmount && scheduled <= Self.amountLimit {
                        Button { draft.currentAmount = scheduled } label: {
                            Label("일정대로 납입했다면 \(Format.won(scheduled))", systemImage: "calendar.badge.checkmark")
                        }
                        .font(.subheadline)
                    }
                } header: { Text("납입 금액") } footer: { Text("앞으로 납입일마다 현재 금액에 월 납입액이 더해져요.") }
                Section {
                    LabeledContent("연 이율") {
                        HStack(spacing: 4) {
                            TextField("", text: $rateText, prompt: Text("0"))
                                .keyboardType(.decimalPad).multilineTextAlignment(.trailing)
                                .onChange(of: rateText) { previous, input in
                                    let value = input.replacingOccurrences(of: ",", with: ".")
                                    if value.range(of: #"^[0-9]{0,3}(\.[0-9]{0,3})?$"#, options: .regularExpression) != nil {
                                        rateText = value
                                        draft.interestRate = Double(value) ?? 0
                                    } else {
                                        rateText = previous
                                    }
                                }
                            Text("%")
                        }
                    }
                    AmountInput(label: "만기 금액", value: $draft.finalAmount)
                    let estimate = SavingsCalculator.estimateFinalAmount(draft.monthlyAmount, draft.interestRate, status.totalCount)
                    if datesValid && draft.monthlyAmount > 0 && estimate != draft.finalAmount && (1...Self.amountLimit).contains(estimate) {
                        Button { draft.finalAmount = estimate } label: {
                            Label("단리·세후(15.4%) 예상 \(Format.won(estimate))", systemImage: "plus.circle")
                        }
                        .font(.subheadline)
                    }
                } header: { Text("만기 금액과 이율") } footer: {
                    if draft.finalAmount == 0 { Text("저장하려면 만기 금액을 입력해 주세요.") }
                }
                if datesValid {
                    Section("만기 예상") {
                        LabeledContent("총 납입 회차", value: "\(status.totalCount)회")
                        LabeledContent("예상 납입 원금", value: Format.won(status.principalAtMaturity))
                        LabeledContent("예상 세후 이자", value: Format.won(status.expectedInterest))
                            .foregroundStyle(CupertinoPalette.green)
                        milestoneSummary(insight.milestones)
                        upcomingScheduleSummary(insight)
                    }
                    .monospacedDigit()
                }
                if existing {
                    Section {
                        Button("적금 삭제", role: .destructive) { confirmDelete = true }
                            .frame(maxWidth: .infinity)
                    }
                }
            }
            .formStyle(.grouped)
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle(existing ? "적금 수정" : "적금 추가")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("취소") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("저장") {
                        var saved = draft
                        let saveDate = CalendarDate.today
                        saved.currentAmount = SavingsCalculator.status(draft, saveDate).estimatedPrincipal
                        saved.currentAmountDate = saveDate
                        let name = draft.name.trimmingCharacters(in: .whitespacesAndNewlines)
                        saved.name = name.isEmpty ? "적금" : name
                        onSave(saved)
                    }
                    .disabled(!canSave)
                }
            }
            .alert("적금을 삭제할까요?", isPresented: $confirmDelete) {
                Button("삭제", role: .destructive, action: onDelete)
                Button("취소", role: .cancel) {}
            } message: { Text("‘\(deletionName)’의 적금 기록이 삭제돼요.") }
            .onChange(of: today) { _, day in
                draft.currentAmount = SavingsCalculator.status(draft, day).estimatedPrincipal
                draft.currentAmountDate = day
            }
            .sensoryFeedback(.selection, trigger: term)
            .sensoryFeedback(.selection, trigger: size)
        }
    }

    private func milestoneSummary(_ milestones: [SavingsMilestone]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Label("목표 마일스톤", systemImage: "flag.checkered")
                .font(.subheadline.weight(.semibold))
            HStack(spacing: 8) {
                ForEach(milestones) { milestone in
                    VStack(spacing: 4) {
                        HStack(spacing: 2) {
                            if milestone.isReached {
                                Image(systemName: "checkmark.circle.fill")
                                    .font(.caption2)
                            }
                            Text(milestone.kind.title)
                                .font(.caption2.bold())
                                .lineLimit(1)
                                .minimumScaleFactor(0.75)
                        }
                        .foregroundStyle(milestone.isReached ? CupertinoPalette.onGreenContainer : CupertinoPalette.secondary)
                        Text(milestoneValueText(milestone))
                            .font(.caption2.weight(.semibold))
                            .lineLimit(1)
                            .minimumScaleFactor(0.75)
                            .foregroundStyle(milestone.isReached ? CupertinoPalette.onGreenContainer : CupertinoPalette.label)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .padding(.horizontal, 4)
                    .background(
                        milestone.isReached ? CupertinoPalette.greenContainer : CupertinoPalette.track.opacity(0.55),
                        in: .rect(cornerRadius: 10)
                    )
                    .accessibilityElement(children: .combine)
                }
            }
        }
        .padding(.vertical, 4)
    }

    private func milestoneValueText(_ milestone: SavingsMilestone) -> String {
        if milestone.isReached {
            return "달성"
        }
        if let date = milestone.expectedDate {
            return SavingsScheduleInsight.compactDate(date)
        }
        return "-"
    }

    private func upcomingScheduleSummary(_ insight: SavingsScheduleInsight) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline) {
                Label("다가오는 납입 일정", systemImage: "calendar")
                    .font(.subheadline.weight(.semibold))
                Spacer(minLength: 4)
                if insight.remainingDepositCount > 0 {
                    Text("남은 \(insight.remainingDepositCount)회")
                        .font(.caption)
                        .foregroundStyle(CupertinoPalette.secondary)
                }
            }
            if insight.upcomingDeposits.isEmpty {
                HStack(spacing: 6) {
                    Image(systemName: "checkmark.seal.fill")
                        .foregroundStyle(CupertinoPalette.green)
                    Text(insight.isMatured ? "만기 달성" : "예정된 납입 완료")
                        .font(.subheadline.weight(.medium))
                    Spacer(minLength: 4)
                    Text(Format.fullDate(draft.maturityDate))
                        .font(.caption)
                        .foregroundStyle(CupertinoPalette.secondary)
                }
                .accessibilityElement(children: .combine)
            } else {
                VStack(spacing: 6) {
                    ForEach(insight.upcomingDeposits) { deposit in
                        HStack(spacing: 8) {
                            Text("\(deposit.installment)회차")
                                .font(.caption2.bold())
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .foregroundStyle(CupertinoPalette.onGreenContainer)
                                .background(CupertinoPalette.greenContainer, in: .capsule)
                            Text(Format.fullDate(deposit.date))
                                .font(.subheadline.weight(.medium))
                            Spacer(minLength: 4)
                            if let projected = deposit.projectedAmount {
                                Text("누적 \(Format.compactWon(projected))")
                                    .font(.caption)
                                    .foregroundStyle(CupertinoPalette.secondary)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.75)
                            }
                        }
                        .accessibilityElement(children: .combine)
                    }
                    if insight.remainingDepositCount > insight.upcomingDeposits.count {
                        Text("외 \(insight.remainingDepositCount - insight.upcomingDeposits.count)회 납입 예정")
                            .font(.caption2)
                            .foregroundStyle(CupertinoPalette.secondary)
                            .frame(maxWidth: .infinity, alignment: .trailing)
                    }
                }
            }
        }
        .padding(.vertical, 4)
    }

    private func datePicker(_ label: String, date: CalendarDate, set: @escaping (CalendarDate) -> Void) -> some View {
        DatePicker(label, selection: Binding(get: { date.pickerDate }, set: { set(CalendarDate($0, in: .gmt)) }),
                   displayedComponents: .date)
            .environment(\.timeZone, .gmt)
            .environment(\.calendar, Calendar(identifier: .gregorian))
    }
}

private struct AmountInput: View {
    let label: String
    @Binding var value: Int64

    var body: some View {
        VStack(alignment: .trailing, spacing: 5) {
            HStack(spacing: 4) {
                Text(label).fixedSize(horizontal: true, vertical: false).accessibilityHidden(true)
                GroupedAmountField(label: label, value: $value)
                Text("원").accessibilityHidden(true)
            }
            Text(Format.koreanUnits(value))
                .font(.caption).foregroundStyle(CupertinoPalette.secondary)
        }
        .monospacedDigit()
    }
}
