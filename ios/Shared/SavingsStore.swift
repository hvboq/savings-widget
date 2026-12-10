import Foundation
import Observation
import WidgetKit

@MainActor
@Observable
final class SavingsStore {
    nonisolated static let suiteName = "group.com.hvboq.savingswidget"
    nonisolated private static let key = "savings_json"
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
        var all = getAll()
        if let index = all.firstIndex(where: { $0.id == item.id }) { all[index] = item }
        else { all.append(item) }
        save(all)
    }

    func delete(id: String) { save(getAll().filter { $0.id != id }) }

    private func save(_ all: [Savings]) {
        let raw = SavingsJson.encode(all)
        guard !raw.isEmpty else { return }
        defaults.set(raw, forKey: Self.key)
        items = all
        WidgetCenter.shared.reloadAllTimelines()
    }
}
