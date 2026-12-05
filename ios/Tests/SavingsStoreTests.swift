import XCTest
@testable import SavingsWidget

final class SavingsStoreTests: XCTestCase {
    private let suite = "SavingsStoreTests." + UUID().uuidString
    private var defaults: UserDefaults!
    private let item = Savings(id: "a", name: "첫 적금", startDate: CalendarDate(2026, 1, 31), maturityDate: CalendarDate(2027, 1, 31),
                               currentAmount: 100, currentAmountDate: CalendarDate(2026, 1, 31), monthlyAmount: 100, finalAmount: 1234, interestRate: 3)

    override func setUpWithError() throws { defaults = try XCTUnwrap(UserDefaults(suiteName: suite)) }
    override func tearDown() { defaults.removePersistentDomain(forName: suite) }

    func testLoadAllReadsLatestValueFromProvidedDefaults() {
        XCTAssertEqual(SavingsStore.loadAll(defaults: defaults), [])
        defaults.set(SavingsJson.encode([item]), forKey: "savings_json")
        XCTAssertEqual(SavingsStore.loadAll(defaults: defaults), [item])
        defaults.set("{damaged", forKey: "savings_json")
        XCTAssertEqual(SavingsStore.loadAll(defaults: defaults), [])
    }

    @MainActor func testUpsertPreservesOrderAndPersistsAcrossInstances() {
        let store = SavingsStore(defaults: defaults)
        XCTAssertTrue(store.getAll().isEmpty)
        var second = item
        second.id = "b"
        second.name = "두 번째"
        store.upsert(item)
        store.upsert(second)
        var edited = item
        edited.name = "수정"
        store.upsert(edited)
        XCTAssertEqual(store.items, [edited, second])
        XCTAssertEqual(store.getAll(), [edited, second])
        XCTAssertEqual(SavingsStore(defaults: defaults).items, [edited, second])
        XCTAssertEqual(SavingsJson.decode(defaults.string(forKey: "savings_json")), [edited, second])
    }

    @MainActor func testDeletionAndReadBeforeWrite() {
        let first = SavingsStore(defaults: defaults)
        let other = SavingsStore(defaults: defaults)
        first.upsert(item)
        var second = item
        second.id = "b"
        other.upsert(second)
        first.delete(id: "missing")
        XCTAssertEqual(first.getAll(), [item, second])
        first.delete(id: item.id)
        XCTAssertEqual(first.items, [second])
        first.delete(id: second.id)
        XCTAssertTrue(other.getAll().isEmpty)
    }

    @MainActor func testCorruptStoreRecoversOnNextWrite() {
        defaults.set("{damaged", forKey: "savings_json")
        let store = SavingsStore(defaults: defaults)
        XCTAssertTrue(store.items.isEmpty)
        XCTAssertTrue(store.getAll().isEmpty)
        store.upsert(item)
        XCTAssertEqual(store.getAll(), [item])
    }

    @MainActor func testUnencodableUpdatePreservesPreviousSavings() {
        let store = SavingsStore(defaults: defaults)
        store.upsert(item)
        var invalid = item
        invalid.interestRate = .nan
        store.upsert(invalid)
        XCTAssertEqual(store.items, [item])
        XCTAssertEqual(store.getAll(), [item])
    }
}
