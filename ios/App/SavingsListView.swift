import SwiftUI

struct SavingsListView: View {
    var store: SavingsStore
    @Environment(\.scenePhase) private var scenePhase
    @State private var today = CalendarDate.today
    @State private var filter = SavingsFilter.all
    @State private var sortOrder = SavingsSortOrder.stored
    @State private var editor: Savings?
    @State private var deletion: Savings?
    @State private var persistenceError: String?
    @State private var saves = 0
    @State private var deletes = 0
    @State private var pendingDeepLinkTask: Task<Void, Never>?
    @State private var pendingErrorTask: Task<Void, Never>?

    enum DeepLinkEffect: Equatable {
        case ignored
        case openNew
        case openSavings(Savings)
        case showPortfolio
    }

    static func newSavings(on today: CalendarDate) -> Savings {
        Savings(name: "", startDate: today, maturityDate: today.plusMonths(12),
                currentAmount: 0, currentAmountDate: today, monthlyAmount: 0, finalAmount: 0, interestRate: 0)
    }

    static func deletionDisplayName(for item: Savings) -> String {
        let sanitized = Savings.sanitizeDisplayText(item.name)
        return sanitized.isEmpty ? "적금" : sanitized
    }

    static func resolveDeepLink(_ url: URL, items: [Savings]) -> DeepLinkEffect {
        guard let route = SavingsDeepLink(url: url) else { return .ignored }
        switch route {
        case .add:
            return .openNew
        case .portfolio:
            return .showPortfolio
        case .savings(let id):
            guard let item = items.first(where: { $0.id == id }) else { return .ignored }
            return .openSavings(item)
        }
    }

    @discardableResult
    static func applyDeepLink(
        _ url: URL,
        items: [Savings],
        today: CalendarDate,
        editor: inout Savings?,
        deletion: inout Savings?
    ) -> Bool {
        switch resolveDeepLink(url, items: items) {
        case .ignored:
            return false
        case .openNew:
            deletion = nil
            editor = newSavings(on: today)
            return true
        case .showPortfolio:
            deletion = nil
            editor = nil
            return true
        case .openSavings(let item):
            deletion = nil
            editor = item
            return true
        }
    }

    private func add() {
        editor = Self.newSavings(on: today)
    }

    var body: some View {
        let records = store.items.map { SavingsSnapshot($0, today: today) }
        let filtered = sortOrder.sort(records.filter { filter.matches($0) })
        NavigationStack {
            List {
                if records.isEmpty {
                    Section {
                        emptyPortfolio
                            .listRowBackground(Color.clear)
                            .listRowInsets(EdgeInsets())
                    }
                } else {
                    Section {
                        SavingsSummaryCard(summary: PortfolioSummary(records, today: today), today: today)
                            .listRowBackground(Color.clear)
                            .listRowInsets(EdgeInsets())
                    }
                    Section {
                        VStack(spacing: 10) {
                            Picker("진행 상태", selection: $filter) {
                                ForEach(SavingsFilter.allCases) { Text($0.rawValue).tag($0) }
                            }
                            .pickerStyle(.segmented)
                            if sortOrder != .stored {
                                HStack(spacing: 6) {
                                    Label("\(sortOrder.rawValue)으로 정렬됨", systemImage: sortOrder.systemImage)
                                        .font(.caption.weight(.medium))
                                        .foregroundStyle(CupertinoPalette.secondary)
                                    Spacer(minLength: 4)
                                    Button("기본순") { sortOrder = .stored }
                                        .font(.caption.weight(.semibold))
                                }
                                .padding(.horizontal, 4)
                            }
                        }
                        .listRowBackground(Color.clear)
                        .listRowInsets(EdgeInsets())
                    }
                    if filtered.isEmpty {
                        ContentUnavailableView(filter == .matured ? "만기된 적금이 없어요" : "진행 중인 적금이 없어요",
                                               systemImage: "tray")
                            .listRowBackground(Color.clear)
                    }
                    ForEach(filtered) { record in
                        Section {
                            Button { editor = record.savings } label: { SavingsRow(record: record, today: today) }
                                .buttonStyle(.plain)
                                .accessibilityHint("두 번 탭하여 적금 수정")
                                .listRowInsets(EdgeInsets(top: 16, leading: 18, bottom: 16, trailing: 18))
                                .listRowBackground(CupertinoPalette.surface)
                                .swipeActions {
                                    Button(role: .destructive) { deletion = record.savings } label: {
                                        Label("삭제", systemImage: "trash")
                                    }
                                }
                                .contextMenu {
                                    Button { editor = record.savings } label: {
                                        Label("적금 수정", systemImage: "pencil")
                                    }
                                    Button(role: .destructive) { deletion = record.savings } label: {
                                        Label("적금 삭제", systemImage: "trash")
                                    }
                                }
                        }
                    }
                }
                Section {
                    Label("홈 화면을 길게 눌러 ‘적금 위젯’을 추가하세요. 위젯을 길게 누르면 편집 메뉴를 열 수 있어요.",
                          systemImage: "square.grid.2x2")
                        .font(.footnote)
                        .foregroundStyle(CupertinoPalette.secondary)
                        .listRowInsets(EdgeInsets(top: 8, leading: 4, bottom: 12, trailing: 4))
                        .listRowBackground(Color.clear)
                }
            }
            .listStyle(.insetGrouped)
            .listSectionSpacing(14)
            .scrollContentBackground(.hidden)
            .background(CupertinoPalette.grouped)
            .animation(.snappy(duration: 0.24), value: filter)
            .animation(.snappy(duration: 0.24), value: sortOrder)
            .navigationTitle("내 적금")
            .navigationBarTitleDisplayMode(.large)
            .toolbar {
                if !records.isEmpty {
                    ToolbarItem(placement: .topBarTrailing) {
                        Menu {
                            Picker("정렬 기준", selection: $sortOrder) {
                                ForEach(SavingsSortOrder.allCases) { order in
                                    Label(order.rawValue, systemImage: order.systemImage).tag(order)
                                }
                            }
                        } label: {
                            Label("정렬", systemImage: sortOrder == .stored ? "arrow.up.arrow.down.circle" : "arrow.up.arrow.down.circle.fill")
                        }
                        .accessibilityLabel("적금 정렬")
                        .accessibilityValue(sortOrder.rawValue)
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("적금 추가", systemImage: "plus", action: add)
                }
            }
            .sheet(item: $editor) { item in
                SavingsEditView(item: item, existing: store.items.contains { $0.id == item.id }, today: today,
                                onSave: { saved in
                                    guard store.upsert(saved) else { return false }
                                    let refreshedToday = CalendarDate.today
                                    today = refreshedToday
                                    if filter != .all {
                                        filter = SavingsCalculator.status(saved, refreshedToday).isMatured ? .matured : .active
                                    }
                                    saves += 1
                                    editor = nil
                                    return true
                                }, onDelete: {
                                    guard store.delete(id: item.id) else { return false }
                                    deletes += 1
                                    editor = nil
                                    return true
                                })
                    .id(item.id)
            }
            .alert("적금을 삭제할까요?", isPresented: Binding(get: { deletion != nil }, set: { if !$0 { deletion = nil } }),
                   presenting: deletion) { item in
                Button("삭제", role: .destructive) {
                    if store.delete(id: item.id) {
                        deletes += 1
                    } else {
                        pendingErrorTask?.cancel()
                        pendingErrorTask = Task { @MainActor in
                            await Task.yield()
                            guard !Task.isCancelled else { return }
                            pendingErrorTask = nil
                            persistenceError = "삭제하지 못했어요"
                        }
                    }
                }
                Button("취소", role: .cancel) {}
            } message: { Text("‘\(Self.deletionDisplayName(for: $0))’의 적금 기록이 삭제돼요.") }
            .alert(
                persistenceError ?? "",
                isPresented: Binding(get: { persistenceError != nil }, set: { if !$0 { persistenceError = nil } })
            ) {
                Button("확인", role: .cancel) {}
            } message: {
                Text("잠시 후 다시 시도해 주세요.")
            }
        }
        .onOpenURL { url in
            guard SavingsDeepLink(url: url) != nil else { return }
            store.reload()
            let currentToday = CalendarDate.today
            let hadDeletion = deletion != nil
            var nextEditor = editor
            var nextDeletion = deletion
            guard Self.applyDeepLink(
                url,
                items: store.items,
                today: currentToday,
                editor: &nextEditor,
                deletion: &nextDeletion
            ) else { return }
            today = currentToday
            pendingDeepLinkTask?.cancel()
            pendingDeepLinkTask = nil
            if hadDeletion, let targetEditor = nextEditor {
                deletion = nil
                pendingDeepLinkTask = Task { @MainActor in
                    await Task.yield()
                    guard !Task.isCancelled else { return }
                    editor = targetEditor
                }
            } else {
                deletion = nextDeletion
                editor = nextEditor
            }
        }
        .onDisappear {
            pendingDeepLinkTask?.cancel()
            pendingDeepLinkTask = nil
            pendingErrorTask?.cancel()
            pendingErrorTask = nil
        }
        .onChange(of: scenePhase) { _, phase in if phase == .active { today = .today } }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.significantTimeChangeNotification)) { _ in today = .today }
        .sensoryFeedback(.success, trigger: saves)
        .sensoryFeedback(.warning, trigger: deletes)
        .sensoryFeedback(.selection, trigger: filter)
        .sensoryFeedback(.selection, trigger: sortOrder)
    }

    private var emptyPortfolio: some View {
        VStack(spacing: 12) {
            ZStack {
                RoundedRectangle(cornerRadius: 15).fill(CupertinoPalette.greenContainer)
                    .frame(width: 150, height: 91).rotationEffect(.degrees(-12)).offset(y: -6)
                ZStack(alignment: .leading) {
                    RoundedRectangle(cornerRadius: 15).fill(CupertinoPalette.green.gradient)
                    CoinLines().foregroundStyle(Color.white.opacity(0.33))
                    Image(systemName: "wonsign.circle")
                        .font(.system(size: 42, weight: .light)).padding(.leading, 19)
                        .foregroundStyle(.white)
                }
                .frame(width: 155, height: 94)
                .clipShape(.rect(cornerRadius: 15))
                .rotationEffect(.degrees(5))
            }
            .frame(height: 150)
            .accessibilityHidden(true)
            Text("첫 적금을 등록해 보세요")
                .font(.title2.bold())
            Text("납입할 때마다 쌓이는 원금과\n만기까지 남은 날을 확인할 수 있어요.")
                .font(.subheadline).multilineTextAlignment(.center)
                .foregroundStyle(CupertinoPalette.secondary)
            Button(action: add) {
                Label("적금 추가", systemImage: "plus").font(.headline)
                    .foregroundStyle(CupertinoPalette.surface)
            }
                .buttonStyle(.borderedProminent).buttonBorderShape(.capsule)
                .controlSize(.large).padding(.top, 8)
        }
        .padding(.horizontal, 16).padding(.vertical, 34)
        .frame(maxWidth: .infinity)
        .background(CupertinoPalette.surface, in: .rect(cornerRadius: 22, style: .continuous))
    }
}

private struct SavingsRow: View {
    let record: SavingsSnapshot
    let today: CalendarDate

    var body: some View {
        let s = record.savings
        let status = record.status
        let widgetRecord = WidgetSavingsRecord(s, today: today)
        let amountLabel: String = {
            if status.isMatured && (s.type == .regular || s.finalAmount > 0) {
                return "만기 금액"
            }
            switch s.type {
            case .deposit: return "정기예금 · 예치 원금"
            case .regular: return "현재 예상 금액"
            case .free, .housing, .youth:
                return "\(s.type.shortTitle) · \(s.usesAutoMonthlyAccrual ? "현재 예상 금액" : "현재 금액")"
            }
        }()
        let targetText: String = {
            if s.type == .deposit {
                return s.finalAmount > 0 ? "만기 \(Format.compactWon(s.finalAmount))" : "원금 \(Format.compactWon(s.currentAmount))"
            }
            if s.finalAmount <= 0 && (s.isOpenEnded || s.type == .free) {
                return "목표 미설정"
            }
            return "목표 \(Format.compactWon(s.finalAmount))"
        }()
        let metaText: String = {
            if s.type == .deposit {
                return s.taxType.isSkipped ? "연 \(Format.rate(s.interestRate))" : "연 \(Format.rate(s.interestRate)) · \(s.taxType.shortTitle)"
            }
            if s.type == .free && s.freeDepositMode == .direct {
                return "자유 납입 · 연 \(Format.rate(s.interestRate))"
            }
            if s.isOpenEnded && s.monthlyAmount <= 0 {
                return "자유 납입 · 연 \(Format.rate(s.interestRate))"
            }
            if s.type == .youth && s.monthlyBenefit > 0 {
                return "월 \(Format.compactWon(s.monthlyAmount)) (+\(Format.compactWon(s.monthlyBenefit))) · 연 \(Format.rate(s.interestRate))"
            }
            return "월 \(Format.compactWon(s.monthlyAmount)) · 연 \(Format.rate(s.interestRate))"
        }()
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                let title = Savings.sanitizeDisplayText(s.name)
                Text(title.isEmpty ? "내 적금" : String(title.prefix(WidgetSavingsRecord.maxDisplayNameLength))).font(.headline).lineLimit(1)
                Spacer(minLength: 4)
                Text(widgetRecord.badgeText)
                    .font(.caption.bold()).fixedSize()
                    .padding(.horizontal, 9).padding(.vertical, 4)
                    .foregroundStyle(CupertinoPalette.onGreenContainer)
                    .background(CupertinoPalette.greenContainer, in: .capsule)
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.tertiary)
                    .accessibilityHidden(true)
            }
            Text(amountLabel)
                .font(.caption).foregroundStyle(CupertinoPalette.secondary).lineLimit(1)
            Text(Format.won(status.displayAmount))
                .font(.system(.title2, design: .rounded, weight: .bold))
                .contentTransition(.numericText())
                .lineLimit(1).minimumScaleFactor(0.6)
            ProgressView(value: SavingsWidgetSupport.clampedProgress(status.progress))
                .accessibilityLabel("적금 진행률")
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text("\(Format.percent(status.progress)) · \(widgetRecord.progressFooterDetail)")
                    .lineLimit(1).minimumScaleFactor(0.75)
                Spacer(minLength: 6)
                Text(targetText)
                    .lineLimit(1).minimumScaleFactor(0.75)
            }
            .font(.footnote.weight(.medium))
            Divider()
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(metaText)
                    .lineLimit(1).minimumScaleFactor(0.75)
                Spacer(minLength: 4)
                if let next = status.nextDepositDate {
                    Text("다음 납입 \(Format.shortDate(next))").fixedSize()
                } else if s.isOpenEnded {
                    Text("만기 없음").fixedSize()
                } else {
                    Text("만기 \(Format.shortDate(s.maturityDate))").fixedSize()
                }
            }
            .font(.footnote).foregroundStyle(CupertinoPalette.secondary)
        }
        .monospacedDigit().foregroundStyle(CupertinoPalette.label)
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
    }
}
