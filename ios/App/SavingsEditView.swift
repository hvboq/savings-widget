import SwiftUI

enum SavingsPreset: String, CaseIterable, Identifiable, Sendable {
    case youthFuture
    case youthLeap
    case housing
    case youthHousingDream
    case fixedDeposit1Y
    case freeInstallment

    var id: Self { self }

    var label: String {
        switch self {
        case .youthFuture: "청년미래적금"
        case .youthLeap: "청년도약계좌"
        case .housing: "주택청약"
        case .youthHousingDream: "청년주택드림"
        case .fixedDeposit1Y: "정기예금 1년"
        case .freeInstallment: "자유적금"
        }
    }

    var subtitle: String {
        switch self {
        case .youthFuture: "3년 · 월 50만 · 비과세"
        case .youthLeap: "5년 · 월 70만 · 비과세"
        case .housing: "만기 없음 · 월 10만"
        case .youthHousingDream: "만기 없음 · 월 25만 · 비과세"
        case .fixedDeposit1Y: "1년 · 연 3.5% · 일반과세"
        case .freeInstallment: "1년 · 직접 입력 · 목표 500만"
        }
    }

    var defaultName: String {
        switch self {
        case .youthFuture: "청년미래적금"
        case .youthLeap: "청년도약계좌"
        case .housing: "주택청약종합저축"
        case .youthHousingDream: "청년주택드림청약"
        case .fixedDeposit1Y: "정기예금 1년"
        case .freeInstallment: "자유적금"
        }
    }

    var type: SavingsType {
        switch self {
        case .youthFuture, .youthLeap: .youth
        case .housing, .youthHousingDream: .housing
        case .fixedDeposit1Y: .deposit
        case .freeInstallment: .free
        }
    }

    var months: Int? {
        switch self {
        case .youthFuture: 36
        case .youthLeap: 60
        case .housing, .youthHousingDream: nil
        case .fixedDeposit1Y, .freeInstallment: 12
        }
    }

    var monthlyAmount: Int64 {
        switch self {
        case .youthFuture: 500_000
        case .youthLeap: 700_000
        case .housing: 100_000
        case .youthHousingDream: 250_000
        case .fixedDeposit1Y, .freeInstallment: 0
        }
    }

    var initialCurrentAmount: Int64? {
        self == .fixedDeposit1Y ? 10_000_000 : nil
    }

    var finalAmount: Int64? {
        switch self {
        case .housing: 6_000_000
        case .youthHousingDream: 15_000_000
        case .freeInstallment: 5_000_000
        case .youthFuture, .youthLeap, .fixedDeposit1Y: nil
        }
    }

    var interestRate: Double? {
        self == .fixedDeposit1Y ? 3.5 : nil
    }

    var taxType: TaxType {
        switch self {
        case .youthFuture, .youthLeap, .youthHousingDream: .exempt
        case .housing: .skipped
        case .fixedDeposit1Y, .freeInstallment: .standard
        }
    }

    var hasMaturity: Bool {
        switch self {
        case .housing, .youthHousingDream: false
        case .youthFuture, .youthLeap, .fixedDeposit1Y, .freeInstallment: true
        }
    }

    var freeDepositMode: FreeDepositMode { .direct }

    var monthlyBenefit: Int64 {
        switch self {
        case .youthFuture: 30_000
        case .youthLeap: 33_000
        case .housing, .youthHousingDream, .fixedDeposit1Y, .freeInstallment: 0
        }
    }

    func apply(to current: Savings) -> Savings {
        var next = current
        let nextMaturity: CalendarDate
        if let months {
            nextMaturity = current.startDate.plusMonths(months)
        } else if current.maturityDate > current.startDate {
            nextMaturity = current.maturityDate
        } else {
            nextMaturity = current.startDate.plusMonths(12)
        }
        let nextCurrent: Int64 = if let initialCurrentAmount, current.currentAmount <= 0 {
            initialCurrentAmount
        } else {
            current.currentAmount
        }
        let nextRate = interestRate ?? current.interestRate
        let nextFinal: Int64
        if let finalAmount {
            nextFinal = finalAmount
        } else if type == .deposit && nextCurrent > 0 {
            nextFinal = SavingsEditView.safeEstimateDepositFinalAmount(
                principal: nextCurrent,
                interestRate: nextRate,
                startDate: current.startDate,
                maturityDate: nextMaturity,
                taxRate: taxType.effectiveTaxRate
            ) ?? nextCurrent
        } else {
            nextFinal = 0
        }
        let trimmedName = current.name.trimmingCharacters(in: .whitespacesAndNewlines)
        let isDefaultOrPresetName = trimmedName.isEmpty ||
            trimmedName == "적금" ||
            trimmedName == "내 적금" ||
            SavingsType.allCases.contains { trimmedName == $0.title || trimmedName == $0.shortTitle } ||
            SavingsPreset.allCases.contains { trimmedName == $0.defaultName }
        next.name = isDefaultOrPresetName ? defaultName : current.name
        next.maturityDate = nextMaturity
        next.currentAmount = nextCurrent
        next.monthlyAmount = monthlyAmount
        next.finalAmount = nextFinal
        next.interestRate = nextRate
        next.type = type
        next.freeDepositMode = freeDepositMode
        next.taxType = taxType
        next.hasMaturity = hasMaturity
        next.monthlyBenefit = monthlyBenefit
        return next
    }
}

struct SavingsEditView: View {
    private let deletionName: String
    @State private var isExisting: Bool
    let today: CalendarDate
    let onSave: (Savings) -> Void
    let onDelete: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var draft: Savings
    @State private var rateText: String
    @State private var size = PreviewSize.medium
    @State private var confirmDelete = false
    @State private var presetsSkipped: Bool
    @State private var userEditedTaxType: Bool
    @FocusState private var rateFocused: Bool

    private static let terms = [6, 12, 24, 36]
    nonisolated private static let amountLimit: Int64 = 9_999_999_999_999

    static func moveStart(start: CalendarDate, maturity: CalendarDate, newStart: CalendarDate) -> CalendarDate {
        let months = (maturity.year - start.year) * 12 + (maturity.month - start.month)
        return months > 0 && start.plusMonths(months) == maturity ? newStart.plusMonths(months) : maturity
    }

    private static func exactInt64(_ value: Decimal, maxValue: Int64 = .max) -> Int64? {
        guard value >= Decimal(0), value <= Decimal(maxValue) else { return nil }
        return NSDecimalNumber(decimal: value).int64Value
    }

    static func safeScheduledPrincipal(
        startDate: CalendarDate,
        maturityDate: CalendarDate,
        monthlyAmount: Int64,
        today: CalendarDate,
        isOpenEnded: Bool = false
    ) -> Int64? {
        guard monthlyAmount > 0 else { return nil }
        let paidCount: Int
        if isOpenEnded {
            paidCount = SavingsCalculator.openEndedDepositDates(startDate).prefix { $0 <= today }.count
        } else {
            guard startDate < maturityDate else { return nil }
            paidCount = SavingsCalculator.depositDates(startDate, maturityDate).prefix { $0 <= today }.count
        }
        return exactInt64(Decimal(monthlyAmount) * Decimal(paidCount), maxValue: amountLimit)
    }

    static func safeEstimateFinalAmount(
        monthlyAmount: Int64,
        interestRate: Double,
        depositCount: Int,
        taxRate: Double = SavingsCalculator.INTEREST_TAX_RATE,
        monthlyBenefit: Int64 = 0
    ) -> Int64? {
        guard (1...amountLimit).contains(monthlyAmount),
              (0...amountLimit).contains(monthlyBenefit),
              depositCount > 0,
              interestRate.isFinite,
              interestRate >= 0,
              taxRate.isFinite,
              (0.0...1.0).contains(taxRate) else { return nil }
        let baseTotal = (Decimal(monthlyAmount) + Decimal(monthlyBenefit)) * Decimal(depositCount)
        guard baseTotal <= Decimal(amountLimit), let baseLong = exactInt64(baseTotal, maxValue: amountLimit) else { return nil }
        let estimate = SavingsCalculator.estimateFinalAmount(
            monthlyAmount,
            interestRate,
            depositCount,
            taxRate: taxRate,
            monthlyBenefit: monthlyBenefit
        )
        return (baseLong...amountLimit).contains(estimate) ? estimate : nil
    }

    nonisolated static func safeEstimateDepositFinalAmount(
        principal: Int64,
        interestRate: Double,
        startDate: CalendarDate,
        maturityDate: CalendarDate,
        taxRate: Double = SavingsCalculator.INTEREST_TAX_RATE
    ) -> Int64? {
        guard (1...amountLimit).contains(principal),
              startDate < maturityDate,
              interestRate.isFinite,
              interestRate >= 0,
              taxRate.isFinite,
              (0.0...1.0).contains(taxRate) else { return nil }
        let estimate = SavingsCalculator.estimateDepositFinalAmount(
            principal,
            interestRate,
            startDate: startDate,
            maturityDate: maturityDate,
            taxRate: taxRate
        )
        return (principal...amountLimit).contains(estimate) ? estimate : nil
    }

    static func autoSkippedFinalAmount(for item: Savings) -> Int64? {
        guard item.startDate < item.maturityDate, item.monthlyAmount > 0 else { return nil }
        let totalCount = SavingsCalculator.depositDates(item.startDate, item.maturityDate).count
        guard totalCount > 0 else { return nil }
        let benefit = item.type == .youth ? max(0, item.monthlyBenefit) : 0
        let total = (Decimal(item.monthlyAmount) + Decimal(benefit)) * Decimal(totalCount)
        guard total > Decimal(0) else { return nil }
        return exactInt64(total, maxValue: amountLimit)
    }

    static func canSave(_ item: Savings) -> Bool {
        let datesValid = item.isOpenEnded || item.startDate < item.maturityDate
        guard datesValid,
              item.currentAmount >= 0,
              item.monthlyAmount >= 0,
              item.monthlyBenefit >= 0,
              item.finalAmount >= 0,
              item.interestRate.isFinite,
              item.interestRate >= 0 else { return false }
        switch item.type {
        case .regular, .youth:
            return item.finalAmount > 0 || (item.taxType.isSkipped && item.monthlyAmount > 0 && autoSkippedFinalAmount(for: item) != nil)
        case .deposit:
            return item.currentAmount > 0 || item.finalAmount > 0
        case .free, .housing:
            return true
        }
    }

    static func normalizedForSave(_ item: Savings) -> Savings {
        var result = item
        switch item.type {
        case .deposit:
            result.monthlyAmount = 0
            result.monthlyBenefit = 0
            result.hasMaturity = true
            result.freeDepositMode = .direct
            if result.finalAmount == 0 {
                result.finalAmount = result.currentAmount
            }
        case .free:
            if result.freeDepositMode == .direct {
                result.monthlyAmount = 0
            }
            result.monthlyBenefit = 0
            result.hasMaturity = true
        case .housing:
            result.monthlyBenefit = 0
            result.freeDepositMode = .direct
        case .regular:
            result.monthlyBenefit = 0
            result.hasMaturity = true
            result.freeDepositMode = .direct
            if result.finalAmount == 0 && result.taxType.isSkipped {
                result.finalAmount = autoSkippedFinalAmount(for: result) ?? 0
            }
        case .youth:
            result.hasMaturity = true
            result.freeDepositMode = .direct
            if result.finalAmount == 0 && result.taxType.isSkipped {
                result.finalAmount = autoSkippedFinalAmount(for: result) ?? 0
            }
        }
        return result
    }

    static func safeRebasedPrincipal(for item: Savings, from fromDate: CalendarDate, to toDate: CalendarDate) -> Int64? {
        guard item.isOpenEnded || item.startDate < item.maturityDate,
              item.currentAmount >= 0,
              item.monthlyAmount >= 0 else { return nil }
        guard item.usesAutoMonthlyAccrual else { return item.currentAmount }
        let dates = item.isOpenEnded
            ? SavingsCalculator.openEndedDepositDates(item.startDate)
            : SavingsCalculator.depositDates(item.startDate, item.maturityDate)
        let sinceBase = dates.filter { $0 > fromDate && $0 <= toDate }.count
        let exact = Decimal(item.currentAmount) + Decimal(item.monthlyAmount) * Decimal(sinceBase)
        return exactInt64(exact)
    }

    static func safePrincipalAtMaturity(estimatedPrincipal: Int64, remainingCount: Int, monthlyAmount: Int64) -> Int64 {
        let clampedRemaining = max(0, remainingCount)
        let exact = Decimal(estimatedPrincipal) + Decimal(max(0, monthlyAmount)) * Decimal(clampedRemaining)
        let bounded = min(max(exact, Decimal(Int64.min)), Decimal(Int64.max))
        return NSDecimalNumber(decimal: bounded).int64Value
    }

    static func safeExpectedInterest(finalAmount: Int64, projectedPrincipal: Int64) -> Int64 {
        guard finalAmount > projectedPrincipal else { return 0 }
        let diff = Decimal(finalAmount) - Decimal(projectedPrincipal)
        let bounded = min(max(diff, Decimal(0)), Decimal(Int64.max))
        return NSDecimalNumber(decimal: bounded).int64Value
    }

    private static func rebaseDraftIfNeeded(_ draft: inout Savings, to targetDate: CalendarDate) {
        guard targetDate > draft.currentAmountDate else { return }
        guard let rebased = safeRebasedPrincipal(for: draft, from: draft.currentAmountDate, to: targetDate),
              rebased <= amountLimit else { return }
        draft.currentAmount = rebased
        draft.currentAmountDate = targetDate
    }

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

    static func isValidRateInput(_ text: String) -> Bool {
        text.range(of: #"\A[0-9]{0,3}(\.[0-9]{0,3})?\z"#, options: .regularExpression) != nil
    }

    static func sanitizeRateChange(previous: String, input: String) -> String {
        let value = input.replacingOccurrences(of: ",", with: ".")
        if isValidRateInput(value) {
            return value
        }
        let isPureDeletion = value.count < previous.count &&
            value.filter({ $0 == "." }).count <= 1 &&
            value.allSatisfy { ($0.isASCII && $0.isNumber) || $0 == "." }
        if isPureDeletion {
            return value
        }
        return isValidRateInput(previous) ? previous : ""
    }

    static func taxDescription(for taxType: TaxType) -> String {
        switch taxType {
        case .standard: "일반과세 15.4% 공제"
        case .preferential: "세금우대 9.5% 공제"
        case .exempt: "비과세(이자소득세 0%)"
        case .skipped: "과세 계산을 건너뛰고 원금·직접 입력 기준으로 계산해요."
        }
    }

    private static func estimateSuggestionLabel(taxType: TaxType, estimate: Int64) -> String {
        switch taxType {
        case .standard: "단리·세후(15.4%) 예상 \(Format.won(estimate))"
        case .preferential: "단리·세금우대(9.5%) 예상 \(Format.won(estimate))"
        case .exempt: "단리·비과세 예상 \(Format.won(estimate))"
        case .skipped: "단리 예상(과세 미적용) \(Format.won(estimate))"
        }
    }

    init(item: Savings, existing: Bool, today: CalendarDate, onSave: @escaping (Savings) -> Void, onDelete: @escaping () -> Void) {
        let trimmedName = item.name.trimmingCharacters(in: .whitespacesAndNewlines)
        deletionName = trimmedName.isEmpty ? "적금" : trimmedName
        _isExisting = State(initialValue: existing)
        _presetsSkipped = State(initialValue: existing)
        _userEditedTaxType = State(initialValue: existing)
        self.today = today
        self.onSave = onSave
        self.onDelete = onDelete
        var draft = item
        let initialRate = Self.initialRateText(for: item.interestRate)
        draft.interestRate = Double(initialRate) ?? 0
        Self.rebaseDraftIfNeeded(&draft, to: today)
        _draft = State(initialValue: draft)
        _rateText = State(initialValue: initialRate)
    }

    private var term: Int? { Self.terms.first { draft.startDate.plusMonths($0) == draft.maturityDate } }
    private var datesValid: Bool { draft.isOpenEnded || draft.startDate < draft.maturityDate }
    private var effectiveDraft: Savings {
        var item = draft
        if item.type == .deposit || (item.type == .free && item.freeDepositMode == .direct) {
            item.monthlyAmount = 0
        }
        if item.type != .youth {
            item.monthlyBenefit = 0
        }
        if item.type != .housing {
            item.hasMaturity = true
        }
        if item.type != .free {
            item.freeDepositMode = .direct
        }
        return item
    }
    private var canSave: Bool { Self.canSave(effectiveDraft) }

    private func selectType(_ newType: SavingsType) {
        guard draft.type != newType else { return }
        draft.type = newType
        if !isExisting {
            if newType == .housing {
                draft.hasMaturity = false
            }
            if newType == .youth && !userEditedTaxType {
                draft.taxType = .exempt
            }
        }
        if newType != .housing {
            draft.hasMaturity = true
        }
    }

    private func applyPreset(_ preset: SavingsPreset) {
        let applied = preset.apply(to: draft)
        draft = applied
        rateText = Self.initialRateText(for: applied.interestRate)
        userEditedTaxType = true
    }

    var body: some View {
        let previewDraft = effectiveDraft
        let record = WidgetSavingsRecord(previewDraft, today: today)
        let status = record.status
        let insight = SavingsScheduleInsight(previewDraft, today: today)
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
                    if presetsSkipped {
                        HStack {
                            Text("빠른 프리셋")
                                .font(.subheadline)
                                .foregroundStyle(CupertinoPalette.secondary)
                            Spacer()
                            Button("프리셋 보기") { presetsSkipped = false }
                                .font(.subheadline.weight(.semibold))
                        }
                    } else {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(SavingsPreset.allCases) { preset in
                                    Button {
                                        applyPreset(preset)
                                    } label: {
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(preset.label)
                                                .font(.subheadline.weight(.semibold))
                                                .foregroundStyle(CupertinoPalette.label)
                                                .lineLimit(1)
                                            Text(preset.subtitle)
                                                .font(.caption2)
                                                .foregroundStyle(CupertinoPalette.secondary)
                                                .lineLimit(1)
                                        }
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 8)
                                        .frame(minHeight: 48)
                                        .background(CupertinoPalette.grouped, in: .rect(cornerRadius: 12))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(.vertical, 2)
                        }
                    }
                } header: {
                    if !presetsSkipped {
                        HStack {
                            Text("빠른 프리셋 (선택)")
                            Spacer()
                            Button("건너뛰기") { presetsSkipped = true }
                                .font(.caption.weight(.semibold))
                                .textCase(nil)
                        }
                    }
                }
                Section("유형 선택") {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(SavingsType.allCases) { option in
                                let selected = draft.type == option
                                Button {
                                    selectType(option)
                                } label: {
                                    Text(option.title)
                                        .font(.subheadline.weight(selected ? .semibold : .medium))
                                        .foregroundStyle(selected ? CupertinoPalette.surface : CupertinoPalette.label)
                                        .lineLimit(1)
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, 8)
                                        .frame(minHeight: 40)
                                        .background(
                                            selected ? CupertinoPalette.green : CupertinoPalette.grouped,
                                            in: .capsule
                                        )
                                }
                                .buttonStyle(.plain)
                                .accessibilityAddTraits(selected ? .isSelected : [])
                            }
                        }
                        .padding(.vertical, 2)
                    }
                }
                Section {
                    TextField("적금 이름", text: $draft.name)
                        .onChange(of: draft.name) { _, name in
                            if name.count > 30 { draft.name = String(name.prefix(30)) }
                        }
                    if draft.type == .free {
                        Picker("납입 방식", selection: $draft.freeDepositMode) {
                            ForEach(FreeDepositMode.allCases) { mode in
                                Text(mode.title).tag(mode)
                            }
                        }
                        .pickerStyle(.segmented)
                    }
                    if draft.type == .housing {
                        Toggle("만기·목표일 설정", isOn: Binding(
                            get: { draft.hasMaturity },
                            set: { enabled in
                                draft.hasMaturity = enabled
                                if enabled && draft.maturityDate <= draft.startDate {
                                    draft.maturityDate = draft.startDate.plusMonths(12)
                                }
                            }
                        ))
                    }
                    datePicker("시작일", date: draft.startDate) { date in
                        draft.maturityDate = Self.moveStart(start: draft.startDate, maturity: draft.maturityDate, newStart: date)
                        draft.startDate = date
                    }
                    if !previewDraft.isOpenEnded {
                        datePicker("만기일", date: draft.maturityDate) { draft.maturityDate = $0 }
                        Picker("적금 기간", selection: Binding(get: { term }, set: { months in
                            if let months { draft.maturityDate = draft.startDate.plusMonths(months) }
                        })) {
                            ForEach(Self.terms, id: \.self) { n in Text("\(n)개월").tag(Optional(n)) }
                            if term == nil { Text("직접").tag(nil as Int?) }
                        }
                        .pickerStyle(.segmented)
                    }
                } header: { Text("적금 정보") } footer: {
                    if !datesValid {
                        Text("만기일을 시작일보다 뒤로 설정해 주세요.").foregroundStyle(CupertinoPalette.red)
                    } else if previewDraft.isOpenEnded {
                        Text("매월 \(draft.startDate.day)일 납입 · 만기 없음")
                    } else if draft.type == .deposit {
                        if draft.maturityDate <= today {
                            Text(Format.remainingPeriod(today, draft.maturityDate))
                        } else {
                            Text("남은 기간 \(Format.remainingPeriod(today, draft.maturityDate))")
                        }
                    } else if draft.type == .free && draft.freeDepositMode == .direct {
                        if draft.maturityDate <= today {
                            Text("만기일 \(Format.fullDate(draft.maturityDate)) · \(Format.remainingPeriod(today, draft.maturityDate))")
                        } else {
                            Text("만기일 \(Format.fullDate(draft.maturityDate)) · 남은 기간 \(Format.remainingPeriod(today, draft.maturityDate))")
                        }
                    } else {
                        Text("매월 \(draft.startDate.day)일 · 총 \(status.totalCount)회 납입" + (draft.startDate.day > 28 ? " · 없는 달은 말일" : ""))
                    }
                }
                Section {
                    let showMonthly = draft.type != .deposit && !(draft.type == .free && draft.freeDepositMode == .direct)
                    if showMonthly {
                        AmountInput(label: "월 납입액", value: $draft.monthlyAmount)
                    }
                    AmountInput(
                        label: draft.type == .deposit ? "예치 원금" : "현재 금액",
                        value: Binding(
                            get: { draft.currentAmount },
                            set: { newValue in
                                guard newValue != draft.currentAmount else { return }
                                draft.currentAmount = newValue
                                draft.currentAmountDate = max(draft.currentAmountDate, today)
                            }
                        )
                    )
                    if draft.type == .youth {
                        AmountInput(label: "월 정부기여금 (선택)", value: $draft.monthlyBenefit)
                    }
                    if previewDraft.usesAutoMonthlyAccrual,
                       let scheduled = Self.safeScheduledPrincipal(
                           startDate: draft.startDate,
                           maturityDate: draft.maturityDate,
                           monthlyAmount: draft.monthlyAmount,
                           today: today,
                           isOpenEnded: previewDraft.isOpenEnded
                       ), scheduled != draft.currentAmount {
                        Button {
                            draft.currentAmount = scheduled
                            draft.currentAmountDate = max(draft.currentAmountDate, today)
                        } label: {
                            Label("일정대로 납입했다면 \(Format.won(scheduled))", systemImage: "calendar.badge.checkmark")
                        }
                        .font(.subheadline)
                    }
                } header: { Text("납입 금액") } footer: {
                    if draft.type == .deposit {
                        Text("거치식 정기예금은 월 자동 납입 없이 예치 원금을 유지해요.")
                    } else if draft.type == .free && draft.freeDepositMode == .direct {
                        Text("자동 납입 없이 입금할 때마다 현재 금액을 직접 수정해요.")
                    } else {
                        Text("앞으로 납입일마다 현재 금액에 월 납입액이 더해져요.")
                    }
                }
                Section {
                    LabeledContent("연 이율") {
                        HStack(spacing: 4) {
                            TextField("", text: $rateText, prompt: Text("0"))
                                .keyboardType(.decimalPad)
                                .multilineTextAlignment(.trailing)
                                .focused($rateFocused)
                                .onChange(of: rateText) { previous, input in
                                    let sanitized = Self.sanitizeRateChange(previous: previous, input: input)
                                    if rateText != sanitized {
                                        rateText = sanitized
                                    }
                                    draft.interestRate = Double(sanitized) ?? 0
                                }
                            Text("%")
                        }
                    }
                    VStack(alignment: .leading, spacing: 6) {
                        Picker("이자 과세", selection: Binding(
                            get: { draft.taxType },
                            set: { newTax in
                                draft.taxType = newTax
                                userEditedTaxType = true
                            }
                        )) {
                            ForEach(TaxType.allCases) { tax in
                                Text(tax.shortTitle).tag(tax)
                            }
                        }
                        .pickerStyle(.segmented)
                        Text(Self.taxDescription(for: draft.taxType))
                            .font(.caption)
                            .foregroundStyle(CupertinoPalette.secondary)
                    }
                    .padding(.vertical, 2)
                    let finalLabel: String = {
                        if previewDraft.isOpenEnded { return "목표 금액 (선택)" }
                        if draft.type == .free { return "목표·만기 금액 (선택)" }
                        return "만기 금액"
                    }()
                    AmountInput(label: finalLabel, value: $draft.finalAmount)
                    if datesValid {
                        let estimate: Int64? = {
                            if draft.type == .deposit {
                                return Self.safeEstimateDepositFinalAmount(
                                    principal: draft.currentAmount,
                                    interestRate: draft.interestRate,
                                    startDate: draft.startDate,
                                    maturityDate: draft.maturityDate,
                                    taxRate: draft.taxType.effectiveTaxRate
                                )
                            }
                            if !previewDraft.isOpenEnded && previewDraft.usesAutoMonthlyAccrual && previewDraft.monthlyAmount > 0 {
                                return Self.safeEstimateFinalAmount(
                                    monthlyAmount: previewDraft.monthlyAmount,
                                    interestRate: draft.interestRate,
                                    depositCount: status.totalCount,
                                    taxRate: draft.taxType.effectiveTaxRate,
                                    monthlyBenefit: previewDraft.monthlyBenefit
                                )
                            }
                            return nil
                        }()
                        if let estimate, estimate != draft.finalAmount {
                            Button { draft.finalAmount = estimate } label: {
                                Label(Self.estimateSuggestionLabel(taxType: draft.taxType, estimate: estimate), systemImage: "plus.circle")
                            }
                            .font(.subheadline)
                        }
                    }
                } header: { Text("만기 금액과 이율") } footer: {
                    if datesValid && !canSave {
                        if draft.type == .deposit && draft.currentAmount <= 0 && draft.finalAmount <= 0 {
                            Text("저장하려면 예치 원금 또는 만기 금액을 입력해 주세요.")
                        } else if (draft.type == .regular || draft.type == .youth) && draft.finalAmount <= 0 {
                            if draft.taxType.isSkipped {
                                Text("과세 스킵 시 월 납입액(총 원금 13자리 이하) 또는 만기 금액을 입력해 주세요.")
                            } else {
                                Text("저장하려면 만기 금액을 입력해 주세요.")
                            }
                        } else {
                            Text("금액과 이율을 확인해 주세요.").foregroundStyle(CupertinoPalette.red)
                        }
                    }
                }
                if datesValid {
                    Section(previewDraft.isOpenEnded ? "청약 요약" : "만기 예상") {
                        if draft.type == .deposit {
                            let safeInterest = Self.safeExpectedInterest(
                                finalAmount: previewDraft.finalAmount,
                                projectedPrincipal: status.estimatedPrincipal
                            )
                            LabeledContent("예치 원금", value: Format.won(status.estimatedPrincipal))
                            LabeledContent(
                                "남은 기간",
                                value: status.isMatured ? "만기 완료" : Format.remainingPeriod(today, previewDraft.maturityDate)
                            )
                            LabeledContent(
                                "예상 세후 이자",
                                value: previewDraft.finalAmount > 0 ? Format.won(safeInterest) : "만기 금액 입력 전"
                            )
                            .foregroundStyle(previewDraft.finalAmount > 0 ? CupertinoPalette.green : CupertinoPalette.secondary)
                            if !insight.milestones.isEmpty {
                                milestoneSummary(insight.milestones, isOpenEnded: false)
                            }
                        } else if draft.type == .free && draft.freeDepositMode == .direct {
                            let safeInterest = Self.safeExpectedInterest(
                                finalAmount: previewDraft.finalAmount,
                                projectedPrincipal: status.estimatedPrincipal
                            )
                            LabeledContent("현재 금액", value: Format.won(status.estimatedPrincipal))
                            LabeledContent(
                                "남은 기간",
                                value: status.isMatured ? "만기 완료" : Format.remainingPeriod(today, previewDraft.maturityDate)
                            )
                            LabeledContent(
                                "예상 세후 이자",
                                value: previewDraft.finalAmount > 0 ? Format.won(safeInterest) : "목표 금액 미설정"
                            )
                            .foregroundStyle(previewDraft.finalAmount > 0 ? CupertinoPalette.green : CupertinoPalette.secondary)
                            if !insight.milestones.isEmpty {
                                milestoneSummary(insight.milestones, isOpenEnded: false)
                            }
                        } else if previewDraft.isOpenEnded {
                            LabeledContent("현재 납입 원금", value: Format.won(status.estimatedPrincipal))
                            LabeledContent("누적 납입 회차", value: "\(status.paidCount)회")
                            if !insight.milestones.isEmpty {
                                milestoneSummary(insight.milestones, isOpenEnded: true)
                            }
                            if previewDraft.monthlyAmount > 0 {
                                upcomingScheduleSummary(insight, isOpenEnded: true)
                            }
                        } else {
                            let projectedPrincipal = Self.safePrincipalAtMaturity(
                                estimatedPrincipal: status.estimatedPrincipal,
                                remainingCount: status.totalCount - status.paidCount,
                                monthlyAmount: previewDraft.monthlyAmount
                            )
                            let safeInterest = Self.safeExpectedInterest(
                                finalAmount: previewDraft.finalAmount,
                                projectedPrincipal: projectedPrincipal
                            )
                            LabeledContent("총 납입 회차", value: "\(status.totalCount)회")
                            LabeledContent("예상 납입 원금", value: Format.won(projectedPrincipal))
                            if draft.type == .youth && previewDraft.monthlyBenefit > 0 {
                                let totalBenefit = NSDecimalNumber(
                                    decimal: min(
                                        Decimal(previewDraft.monthlyBenefit) * Decimal(status.totalCount),
                                        Decimal(Int64.max)
                                    )
                                ).int64Value
                                LabeledContent("예상 정부기여금", value: Format.won(totalBenefit))
                            }
                            LabeledContent(
                                "예상 세후 이자",
                                value: previewDraft.finalAmount > 0 ? Format.won(safeInterest) : "만기 금액 입력 전"
                            )
                            .foregroundStyle(previewDraft.finalAmount > 0 ? CupertinoPalette.green : CupertinoPalette.secondary)
                            if !insight.milestones.isEmpty {
                                milestoneSummary(insight.milestones, isOpenEnded: false)
                            }
                            if !(draft.type == .housing && previewDraft.monthlyAmount <= 0) {
                                upcomingScheduleSummary(insight, isOpenEnded: false)
                            }
                        }
                    }
                    .monospacedDigit()
                    .contentTransition(.numericText())
                }
                if isExisting {
                    Section {
                        Button("적금 삭제", role: .destructive) { confirmDelete = true }
                            .frame(maxWidth: .infinity)
                    }
                }
            }
            .formStyle(.grouped)
            .scrollDismissesKeyboard(.interactively)
            .toolbar {
                ToolbarItemGroup(placement: .keyboard) {
                    if rateFocused {
                        Spacer()
                        Button("완료") { rateFocused = false }
                            .fontWeight(.semibold)
                    }
                }
            }
            .navigationTitle(isExisting ? "적금 수정" : "적금 추가")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("취소") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("저장") {
                        var saved = Self.normalizedForSave(effectiveDraft)
                        let saveDate = CalendarDate.today
                        Self.rebaseDraftIfNeeded(&saved, to: saveDate)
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
                Self.rebaseDraftIfNeeded(&draft, to: day)
            }
            .sensoryFeedback(.selection, trigger: term)
            .sensoryFeedback(.selection, trigger: size)
            .sensoryFeedback(.selection, trigger: draft.type)
            .sensoryFeedback(.selection, trigger: draft.taxType)
        }
    }

    private func milestoneSummary(_ milestones: [SavingsMilestone], isOpenEnded: Bool) -> some View {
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
                            Text(isOpenEnded && milestone.kind == .maturity ? "목표" : milestone.kind.title)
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
        if milestone.isReached && milestone.kind != .maturity {
            return "달성"
        }
        if let date = milestone.expectedDate {
            return SavingsScheduleInsight.compactDate(date)
        }
        return milestone.isReached ? "달성" : "-"
    }

    private func upcomingScheduleSummary(_ insight: SavingsScheduleInsight, isOpenEnded: Bool) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline) {
                Label("다가오는 납입 일정", systemImage: "calendar")
                    .font(.subheadline.weight(.semibold))
                Spacer(minLength: 4)
                if isOpenEnded {
                    Text("매월 \(draft.startDate.day)일")
                        .font(.caption)
                        .foregroundStyle(CupertinoPalette.secondary)
                } else if insight.remainingDepositCount > 0 {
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
                    if !isOpenEnded {
                        Text(Format.fullDate(draft.maturityDate))
                            .font(.caption)
                            .foregroundStyle(CupertinoPalette.secondary)
                    }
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
                    if !isOpenEnded && insight.remainingDepositCount > insight.upcomingDeposits.count {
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
