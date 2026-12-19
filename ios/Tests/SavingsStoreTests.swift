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

    @MainActor func testNonStringStoredValueIsHandledSafely() {
        // 숫자 타입은 UserDefaults.string(forKey:)가 문자열("123")로 변환하므로 손상 데이터와 동일하게 취급한다.
        defaults.set(123, forKey: "savings_json")
        let numStore = SavingsStore(defaults: defaults)
        XCTAssertTrue(numStore.items.isEmpty)
        XCTAssertEqual(SavingsStore.loadAll(defaults: defaults), [])
        numStore.delete(id: item.id)
        XCTAssertEqual(defaults.string(forKey: "savings_json"), "123")
        numStore.upsert(item)
        XCTAssertEqual(numStore.getAll(), [item])
        XCTAssertEqual(defaults.string(forKey: SavingsStore.backupKey), "123")

        // Data 타입은 string(forKey:)가 nil이므로 빈 목록으로 읽고 다음 저장 시 정상 복구한다.
        defaults.removeObject(forKey: SavingsStore.backupKey)
        defaults.set(Data([0x01, 0x02, 0x03]), forKey: "savings_json")
        let dataStore = SavingsStore(defaults: defaults)
        XCTAssertTrue(dataStore.items.isEmpty)
        XCTAssertEqual(SavingsStore.loadAll(defaults: defaults), [])
        dataStore.delete(id: item.id)
        XCTAssertTrue(dataStore.items.isEmpty)
        dataStore.upsert(item)
        XCTAssertEqual(dataStore.getAll(), [item])
    }

    @MainActor func testOversizedPayloadBacksUpOnUpsertAndBlocksOversizedWrite() {
        let hugePayload = "[" + String(repeating: " ", count: SavingsJson.maxPayloadBytes + 16) + "]"
        defaults.set(hugePayload, forKey: "savings_json")
        let store = SavingsStore(defaults: defaults)
        XCTAssertTrue(store.items.isEmpty)
        XCTAssertEqual(SavingsStore.loadAll(defaults: defaults), [])
        store.delete(id: item.id)
        XCTAssertEqual(defaults.string(forKey: "savings_json"), hugePayload)

        store.upsert(item)
        XCTAssertEqual(store.getAll(), [item])
        XCTAssertEqual(defaults.string(forKey: SavingsStore.backupKey), hugePayload)

        var hugeNameItem = item
        hugeNameItem.id = "huge"
        hugeNameItem.name = String(repeating: "가", count: 400_000) // ~1.2 MB UTF-8
        store.upsert(hugeNameItem)
        XCTAssertEqual(store.items, [item])
        XCTAssertEqual(store.getAll(), [item])
    }

    @MainActor func testExceedingMaxItemCountIsHandledSafelyOnReadAndWrite() {
        let single = String(SavingsJson.encode([item]).dropFirst().dropLast())
        let tooManyRaw = "[" + (0...SavingsJson.maxItemCount).map { idx in
            single.replacingOccurrences(of: #""id":"a""#, with: #""id":"id-\#(idx)""#)
        }.joined(separator: ",") + "]"
        defaults.set(tooManyRaw, forKey: "savings_json")

        let store = SavingsStore(defaults: defaults)
        XCTAssertTrue(store.items.isEmpty)
        XCTAssertEqual(SavingsStore.loadAll(defaults: defaults), [])
        store.delete(id: "id-0")
        XCTAssertEqual(defaults.string(forKey: "savings_json"), tooManyRaw)

        store.upsert(item)
        XCTAssertEqual(store.getAll(), [item])
        XCTAssertEqual(defaults.string(forKey: SavingsStore.backupKey), tooManyRaw)

        // 저장소에 이미 maxItemCount건이 채워진 상태에서 추가 저장 시 기존 데이터를 보존한다.
        let maxItems = (0..<SavingsJson.maxItemCount).map { idx -> Savings in
            var copy = item
            copy.id = "id-\(idx)"
            return copy
        }
        defaults.set(SavingsJson.encode(maxItems), forKey: "savings_json")
        let fullStore = SavingsStore(defaults: defaults)
        XCTAssertEqual(fullStore.items.count, SavingsJson.maxItemCount)
        var extra = item
        extra.id = "id-overflow"
        fullStore.upsert(extra)
        XCTAssertEqual(fullStore.items.count, SavingsJson.maxItemCount)
        XCTAssertEqual(fullStore.getAll().count, SavingsJson.maxItemCount)
    }

    @MainActor func testDeeplyNestedPayloadBacksUpOnUpsertAndRefusesDelete() {
        let nestingBomb = String(repeating: "[", count: 2_000) + String(repeating: "]", count: 2_000)
        defaults.set(nestingBomb, forKey: "savings_json")
        let store = SavingsStore(defaults: defaults)
        XCTAssertTrue(store.items.isEmpty)
        XCTAssertEqual(SavingsStore.loadAll(defaults: defaults), [])
        store.delete(id: item.id)
        XCTAssertEqual(defaults.string(forKey: "savings_json"), nestingBomb)

        store.upsert(item)
        XCTAssertEqual(store.getAll(), [item])
        XCTAssertEqual(defaults.string(forKey: SavingsStore.backupKey), nestingBomb)
    }
}
