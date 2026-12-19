import Foundation
import Observation
import WidgetKit

@MainActor
@Observable
final class SavingsStore {
    nonisolated static let suiteName = "group.com.hvboq.savingswidget"
    nonisolated private static let key = "savings_json"
    nonisolated static let backupKey = "savings_json_unreadable_backup"
    private let defaults: UserDefaults
    private(set) var items: [Savings]

    init(defaults: UserDefaults = UserDefaults(suiteName: SavingsStore.suiteName) ?? .standard) {
        self.defaults = defaults
        items = Self.loadAll(defaults: defaults)
    }

    nonisolated static func loadAll(defaults: UserDefaults = UserDefaults(suiteName: SavingsStore.suiteName) ?? .standard) -> [Savings] {
        SavingsJson.decode(defaults.string(forKey: key))
    }

    func getAll() -> [Savings] { Self.loadAll(defaults: defaults) }

    func upsert(_ item: Savings) {
        guard item.interestRate.isFinite, item.interestRate >= 0, Savings.isValidID(item.id) else { return }
        var sanitized = item
        sanitized.name = Savings.stripControlAndBidi(item.name)
        var all = readForWrite()
        if let index = all.firstIndex(where: { $0.id == sanitized.id }) { all[index] = sanitized }
        else { all.append(sanitized) }
        save(all)
    }

    func delete(id: String) {
        // 읽을 수 없는 데이터는 지울 항목도 알 수 없으므로 그대로 둔다.
        guard let all = SavingsJson.decodeOrNil(defaults.string(forKey: Self.key)) else { return }
        let filtered = all.filter { $0.id != id }
        guard filtered.count != all.count else { return }
        save(filtered)
    }

    /// 읽을 수 없는 기존 데이터는 덮어쓰기 전에 백업 키로 옮겨 복구할 수 있게 둔다.
    private func readForWrite() -> [Savings] {
        let raw = defaults.string(forKey: Self.key)
        if let items = SavingsJson.decodeOrNil(raw) { return items }
        if let raw { defaults.set(raw, forKey: Self.backupKey) }
        return []
    }

    private func save(_ all: [Savings]) {
        let raw = SavingsJson.encode(all)
        guard !raw.isEmpty else { return }
        defaults.set(raw, forKey: Self.key)
        items = all
        WidgetCenter.shared.reloadAllTimelines()
    }
}
