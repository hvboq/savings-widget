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

    @MainActor func testLegacyMissingIDsStayStableAndFirstMutationTargetsTheRightItem() throws {
        let encoded = SavingsJson.encode([item])
        let objects = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(encoded.utf8)) as? [[String: Any]])
        var legacyObject = try XCTUnwrap(objects.first)
        legacyObject.removeValue(forKey: "id")
        let legacy = String(decoding: try JSONSerialization.data(withJSONObject: legacyObject, options: [.sortedKeys]), as: UTF8.self)
        let candidate = try XCTUnwrap(SavingsJson.decode("[\(legacy)]").first?.id)
        XCTAssertNotNil(UUID(uuidString: candidate))
        var explicitItem = item
        explicitItem.id = candidate
        let explicit = String(SavingsJson.encode([explicitItem]).dropFirst().dropLast())
        let raw = "[\(legacy),\(explicit),\(legacy)]"
        defaults.set(raw, forKey: "savings_json")
        let store = SavingsStore(defaults: defaults)
        let items = store.items
        XCTAssertEqual(items.count, 3)
        XCTAssertEqual(items, SavingsStore.loadAll(defaults: defaults))
        XCTAssertEqual(items[1].id, candidate)
        XCTAssertEqual(Set(items.map(\.id)).count, 3)
        XCTAssertNotEqual(items[0].id, candidate)

        var edited = items[0]
        edited.name = "수정"
        store.upsert(edited)
        XCTAssertEqual(store.getAll(), [edited, items[1], items[2]])
        let saved = try XCTUnwrap(defaults.string(forKey: "savings_json"))
        let savedObjects = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(saved.utf8)) as? [[String: Any]])
        XCTAssertEqual(savedObjects[0].count, 9)

        defaults.set(raw, forKey: "savings_json")
        store.delete(id: items[0].id)
        XCTAssertEqual(store.getAll(), Array(items.dropFirst()))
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
        // 읽을 수 없는 데이터는 삭제 요청으로 지우지 않고, 저장 시 백업한 뒤 새 목록을 쓴다.
        store.delete(id: item.id)
        XCTAssertEqual(defaults.string(forKey: "savings_json"), "{damaged")
        store.upsert(item)
        XCTAssertEqual(store.getAll(), [item])
        XCTAssertEqual(defaults.string(forKey: SavingsStore.backupKey), "{damaged")
    }

    @MainActor func testUpsertSanitizesNameAndRejectsNegativeRateOrInvalidID() {
        let store = SavingsStore(defaults: defaults)
        var negative = item
        negative.interestRate = -1
        store.upsert(negative)
        XCTAssertTrue(store.items.isEmpty)

        var badID = item
        badID.id = "bad\u{202E}id"
        store.upsert(badID)
        XCTAssertTrue(store.items.isEmpty)

        var dirty = item
        dirty.name = "청년\u{202E}적금\u{0000}"
        store.upsert(dirty)
        XCTAssertEqual(store.getAll().first?.name, "청년적금")
        store.delete(id: "nonexistent")
        XCTAssertEqual(store.getAll().count, 1)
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
