import SwiftUI

struct SavingsListView: View {
    @ObservedObject var store: SavingsStore
    @Environment(\.scenePhase) private var scenePhase
    @State private var today = CalendarDate.today
    @State private var filter = SavingsFilter.all
    @State private var sortOrder = SavingsSortOrder.stored
    @State private var editor: Savings?
    @State private var deletion: Savings?
    @State private var saves = 0
    @State private var deletes = 0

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
        item.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "적금" : item.name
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
                            Button { editor = record.savings } label: { SavingsRow(record: record) }
                                .buttonStyle(.plain)
                                .accessibilityHint("두 번 탭하여 적금 수정")
                                .listRowInsets(EdgeInsets(top: 16, leading: 18, bottom: 16, trailing: 18))
                                .listRowBackground(CupertinoPalette.surface)
                                .swipeActions {
                                    Button(role: .destructive) { deletion = record.savings } label: {
                                        Label("삭제", systemImage: "trash")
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
                                    store.upsert(saved)
                                    if filter != .all { filter = saved.maturityDate <= today ? .matured : .active }
                                    saves += 1
                                    editor = nil
                                }, onDelete: {
                                    store.delete(id: item.id)
                                    deletes += 1
                                    editor = nil
                                })
                    .id(item.id)
            }
            .alert("적금을 삭제할까요?", isPresented: Binding(get: { deletion != nil }, set: { if !$0 { deletion = nil } }),
                   presenting: deletion) { item in
                Button("삭제", role: .destructive) { store.delete(id: item.id); deletes += 1 }
                Button("취소", role: .cancel) {}
            } message: { Text("‘\(Self.deletionDisplayName(for: $0))’의 적금 기록이 삭제돼요.") }
        }
        .onOpenURL { url in
            today = .today
            Self.applyDeepLink(url, items: store.items, today: today, editor: &editor, deletion: &deletion)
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
        .background(CupertinoPalette.surface, in: .rect(cornerRadius: 22))
    }
}

private struct SavingsRow: View {
    let record: SavingsSnapshot

    var body: some View {
        let s = record.savings
        let status = record.status
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                Text(s.name).font(.headline)
                Spacer(minLength: 4)
                Text(Format.dDay(status.daysToMaturity))
                    .font(.caption.bold()).fixedSize()
                    .padding(.horizontal, 9).padding(.vertical, 4)
                    .foregroundStyle(CupertinoPalette.onGreenContainer)
                    .background(CupertinoPalette.greenContainer, in: .capsule)
            }
            Text(status.isMatured ? "만기 금액" : "현재 예상 금액")
                .font(.caption).foregroundStyle(CupertinoPalette.secondary)
            Text(Format.won(status.displayAmount))
                .font(.system(.title2, design: .rounded, weight: .bold))
                .lineLimit(1).minimumScaleFactor(0.6)
            ProgressView(value: SavingsWidgetSupport.clampedProgress(status.progress))
                .accessibilityLabel("적금 진행률")
            HStack(alignment: .firstTextBaseline) {
                Text("\(Format.percent(status.progress)) · \(status.paidCount)/\(status.totalCount)회")
                Spacer(minLength: 6)
                Text("목표 \(Format.compactWon(s.finalAmount))")
            }
            .font(.footnote.weight(.medium))
            Text("월 \(Format.compactWon(s.monthlyAmount)) · 연 \(Format.rate(s.interestRate))")
                .font(.footnote).foregroundStyle(CupertinoPalette.secondary)
            if let next = status.nextDepositDate {
                Label("다음 납입 \(Format.shortDate(next))", systemImage: "calendar")
                    .font(.caption).foregroundStyle(CupertinoPalette.secondary)
            }
        }
        .monospacedDigit().foregroundStyle(CupertinoPalette.label)
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
    }
}
