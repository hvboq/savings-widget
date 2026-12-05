import Foundation
import Combine
import WidgetKit

final class SavingsStore: ObservableObject {
    static let suiteName = "group.com.hvboq.savingswidget"
    private static let key = "savings_json"
    private let defaults: UserDefaults
    @Published private(set) var items: [Savings]

    init(defaults: UserDefaults = UserDefaults(suiteName: SavingsStore.suiteName) ?? .standard) {
        self.defaults = defaults
        items = Self.loadAll(defaults: defaults)
    }

    static func loadAll(defaults: UserDefaults = UserDefaults(suiteName: SavingsStore.suiteName) ?? .standard) -> [Savings] {
        SavingsJson.decode(defaults.string(forKey: key))
    }

    func getAll() -> [Savings] { Self.loadAll(defaults: defaults) }

    @MainActor func upsert(_ item: Savings) {
        var all = getAll()
        if let index = all.firstIndex(where: { $0.id == item.id }) { all[index] = item }
        else { all.append(item) }
        save(all)
    }

    @MainActor func delete(id: String) { save(getAll().filter { $0.id != id }) }

    @MainActor private func save(_ all: [Savings]) {
        let raw = SavingsJson.encode(all)
        guard !raw.isEmpty else { return }
        defaults.set(raw, forKey: Self.key)
        items = all
        WidgetCenter.shared.reloadAllTimelines()
    }
}
