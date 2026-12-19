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
        var all = readForWrite()
        if let index = all.firstIndex(where: { $0.id == item.id }) { all[index] = item }
        else { all.append(item) }
        save(all)
    }

    func delete(id: String) {
        // 읽을 수 없는 데이터는 지울 항목도 알 수 없으므로 그대로 둔다.
        guard let all = SavingsJson.decodeOrNil(defaults.string(forKey: Self.key)) else { return }
        save(all.filter { $0.id != id })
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
