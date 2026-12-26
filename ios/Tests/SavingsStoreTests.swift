import Darwin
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

    // MARK: - Protected File Backend Tests

    private func makeTempDirectory() throws -> URL {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("SavingsStoreFileTests-" + UUID().uuidString, isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock {
            Self.restorePermissionsRecursively(at: dir)
            try? FileManager.default.removeItem(at: dir)
        }
        return dir
    }

    private static func restorePermissionsRecursively(at root: URL) {
        _ = root.path.withCString { Darwin.chmod($0, 0o700) }
        guard let entries = try? FileManager.default.contentsOfDirectory(
            at: root,
            includingPropertiesForKeys: [.isDirectoryKey, .isSymbolicLinkKey],
            options: []
        ) else { return }
        for entry in entries {
            var st = stat()
            guard entry.path.withCString({ Darwin.lstat($0, &st) }) == 0 else { continue }
            let type = st.st_mode & S_IFMT
            if type == S_IFLNK { continue }
            if type == S_IFDIR {
                restorePermissionsRecursively(at: entry)
            } else if type == S_IFREG {
                _ = entry.path.withCString { Darwin.chmod($0, 0o600) }
            }
        }
    }

    private func posixPermissions(at url: URL) throws -> mode_t {
        var st = stat()
        XCTAssertEqual(url.path.withCString { Darwin.lstat($0, &st) }, 0, "lstat failed for \(url.path)")
        return st.st_mode & 0o777
    }

    @MainActor func testFileStoreMigratesValidLegacyOnceAndSetsProtectionFlags() throws {
        let root = try makeTempDirectory()
        let storeDir = root.appendingPathComponent("SavingsWidget", isDirectory: true)
        let storageURL = storeDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        let legacySuite = "SavingsStoreLegacy." + UUID().uuidString
        let legacy = try XCTUnwrap(UserDefaults(suiteName: legacySuite))
        defer { legacy.removePersistentDomain(forName: legacySuite) }

        let encoded = SavingsJson.encode([item])
        legacy.set(encoded, forKey: "savings_json")

        // 읽기 전용 loadAll은 레거시 데이터를 읽지만 파일 생성이나 레거시 삭제는 하지 않는다.
        XCTAssertEqual(SavingsStore.loadAll(storageURL: storageURL, legacyDefaults: legacy), [item])
        XCTAssertFalse(FileManager.default.fileExists(atPath: storageURL.path))
        XCTAssertEqual(legacy.string(forKey: "savings_json"), encoded)

        // 앱 시작(init) 시 1회 마이그레이션하고 레거시 키를 제거한다.
        let store = SavingsStore(storageURL: storageURL, legacyDefaults: legacy)
        XCTAssertEqual(store.items, [item])
        XCTAssertTrue(FileManager.default.fileExists(atPath: storageURL.path))
        XCTAssertNil(legacy.object(forKey: "savings_json"))

        // 권한(0o700/0o600)과 백업 제외 속성을 검증한다.
        XCTAssertEqual(try posixPermissions(at: storeDir), 0o700)
        XCTAssertEqual(try posixPermissions(at: storageURL), 0o600)
        let dirValues = try storeDir.resourceValues(forKeys: [.isExcludedFromBackupKey])
        let fileValues = try storageURL.resourceValues(forKeys: [.isExcludedFromBackupKey])
        XCTAssertEqual(dirValues.isExcludedFromBackup, true)
        XCTAssertEqual(fileValues.isExcludedFromBackup, true)

        // reload()로 파일 변경을 최신 상태로 반영한다.
        var updated = item
        updated.name = "외부 수정"
        try Data(SavingsJson.encode([updated]).utf8).write(to: storageURL)
        store.reload()
        XCTAssertEqual(store.items, [updated])
    }

    @MainActor func testFileStorePreservesCorruptAndNonStringLegacyUntilUpsert() throws {
        let root = try makeTempDirectory()
        let storeDir = root.appendingPathComponent("SavingsWidget", isDirectory: true)
        let storageURL = storeDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        let backupURL = storeDir.appendingPathComponent(SavingsStore.backupFileName, isDirectory: false)
        let legacySuite = "SavingsStoreCorruptLegacy." + UUID().uuidString
        let legacy = try XCTUnwrap(UserDefaults(suiteName: legacySuite))
        defer { legacy.removePersistentDomain(forName: legacySuite) }

        // 손상 문자열 레거시 데이터
        legacy.set("{corrupt-legacy", forKey: "savings_json")
        XCTAssertEqual(SavingsStore.loadAll(storageURL: storageURL, legacyDefaults: legacy), [])
        let store = SavingsStore(storageURL: storageURL, legacyDefaults: legacy)
        XCTAssertTrue(store.items.isEmpty)
        XCTAssertEqual(legacy.string(forKey: "savings_json"), "{corrupt-legacy")
        XCTAssertFalse(FileManager.default.fileExists(atPath: storageURL.path))

        store.delete(id: item.id)
        XCTAssertEqual(legacy.string(forKey: "savings_json"), "{corrupt-legacy")
        XCTAssertFalse(FileManager.default.fileExists(atPath: storageURL.path))

        store.upsert(item)
        XCTAssertEqual(store.items, [item])
        XCTAssertEqual(try String(contentsOf: backupURL, encoding: .utf8), "{corrupt-legacy")
        XCTAssertEqual(try posixPermissions(at: backupURL), 0o600)
        XCTAssertNil(legacy.object(forKey: "savings_json"))
        XCTAssertNil(legacy.object(forKey: SavingsStore.backupKey))

        // 비문자열(Data) 레거시 데이터
        let rawDir = root.appendingPathComponent("NonStringStore", isDirectory: true)
        let rawStorageURL = rawDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        let rawBackupURL = rawDir.appendingPathComponent(SavingsStore.backupFileName, isDirectory: false)
        let rawBytes = Data([0xDE, 0xAD, 0xBE, 0xEF])
        legacy.set(rawBytes, forKey: "savings_json")

        let nonStringStore = SavingsStore(storageURL: rawStorageURL, legacyDefaults: legacy)
        XCTAssertTrue(nonStringStore.items.isEmpty)
        XCTAssertEqual(legacy.data(forKey: "savings_json"), rawBytes)
        nonStringStore.delete(id: item.id)
        XCTAssertEqual(legacy.data(forKey: "savings_json"), rawBytes)

        nonStringStore.upsert(item)
        XCTAssertEqual(nonStringStore.items, [item])
        XCTAssertEqual(try Data(contentsOf: rawBackupURL), rawBytes)
        XCTAssertNil(legacy.object(forKey: "savings_json"))
    }

    @MainActor func testFileStorePreservesCorruptInvalidUTF8AndOversizedFilesOnReadAndDelete() throws {
        let root = try makeTempDirectory()
        let cases: [(String, Data, Data)] = [
            ("corrupt-json", Data("{damaged".utf8), Data("{damaged".utf8)),
            ("invalid-utf8", Data([0xFF, 0xFE, 0x80, 0x00]), Data([0xFF, 0xFE, 0x80, 0x00])),
            (
                "oversized",
                Data(repeating: 0x41, count: SavingsJson.maxPayloadBytes + 128),
                Data(repeating: 0x41, count: SavingsJson.maxPayloadBytes)
            )
        ]

        for (label, payload, expectedBackup) in cases {
            let storeDir = root.appendingPathComponent(label, isDirectory: true)
            try FileManager.default.createDirectory(at: storeDir, withIntermediateDirectories: true)
            let storageURL = storeDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
            let backupURL = storeDir.appendingPathComponent(SavingsStore.backupFileName, isDirectory: false)
            try payload.write(to: storageURL)

            XCTAssertEqual(SavingsStore.loadAll(storageURL: storageURL), [], label)
            let store = SavingsStore(storageURL: storageURL)
            XCTAssertTrue(store.items.isEmpty, label)
            XCTAssertEqual(try Data(contentsOf: storageURL), payload, label)

            store.delete(id: item.id)
            XCTAssertEqual(try Data(contentsOf: storageURL), payload, label)
            XCTAssertFalse(FileManager.default.fileExists(atPath: backupURL.path), label)

            store.upsert(item)
            XCTAssertEqual(store.items, [item], label)
            XCTAssertEqual(SavingsStore.loadAll(storageURL: storageURL), [item], label)
            XCTAssertEqual(try Data(contentsOf: backupURL), expectedBackup, label)
            XCTAssertEqual(try posixPermissions(at: backupURL), 0o600, label)
            XCTAssertEqual(try backupURL.resourceValues(forKeys: [.isExcludedFromBackupKey]).isExcludedFromBackup, true, label)
        }
    }

    @MainActor func testFileStoreRejectsDirectorySymlinkAndUnlinksLeafSymlinkSafely() throws {
        let root = try makeTempDirectory()
        let outsideDir = root.appendingPathComponent("outside", isDirectory: true)
        try FileManager.default.createDirectory(at: outsideDir, withIntermediateDirectories: true)
        let outsideSentinel = outsideDir.appendingPathComponent("sentinel.json", isDirectory: false)
        let sentinelData = Data(SavingsJson.encode([item]).utf8)
        try sentinelData.write(to: outsideSentinel)

        // 리프 심볼릭 링크: 읽기/삭제 시 외부 파일과 링크를 보존하고, upsert 시 링크만 제거한다.
        let leafDir = root.appendingPathComponent("leafDir", isDirectory: true)
        try FileManager.default.createDirectory(at: leafDir, withIntermediateDirectories: true)
        let leafStorageURL = leafDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        try FileManager.default.createSymbolicLink(at: leafStorageURL, withDestinationURL: outsideSentinel)

        XCTAssertEqual(SavingsStore.loadAll(storageURL: leafStorageURL), [])
        let leafStore = SavingsStore(storageURL: leafStorageURL)
        XCTAssertTrue(leafStore.items.isEmpty)
        leafStore.delete(id: item.id)
        XCTAssertEqual(try Data(contentsOf: outsideSentinel), sentinelData)
        XCTAssertEqual(try FileManager.default.destinationOfSymbolicLink(atPath: leafStorageURL.path), outsideSentinel.path)

        var replacement = item
        replacement.id = "leaf-replacement"
        leafStore.upsert(replacement)
        XCTAssertEqual(leafStore.items, [replacement])
        XCTAssertEqual(try Data(contentsOf: outsideSentinel), sentinelData)
        var leafStat = stat()
        XCTAssertEqual(leafStorageURL.path.withCString { Darwin.lstat($0, &leafStat) }, 0)
        XCTAssertEqual(leafStat.st_mode & S_IFMT, S_IFREG)

        // 디렉터리 심볼릭 링크: 읽기/삭제/쓰기 모두 차단하고 외부 대상 파일을 건드리지 않는다.
        let outsideStoreFile = outsideDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        try sentinelData.write(to: outsideStoreFile)
        let linkDir = root.appendingPathComponent("linkedDir", isDirectory: true)
        try FileManager.default.createSymbolicLink(at: linkDir, withDestinationURL: outsideDir)
        let dirLinkedURL = linkDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)

        XCTAssertEqual(SavingsStore.loadAll(storageURL: dirLinkedURL), [])
        let dirLinkStore = SavingsStore(storageURL: dirLinkedURL)
        dirLinkStore.delete(id: item.id)
        dirLinkStore.upsert(replacement)
        XCTAssertTrue(dirLinkStore.items.isEmpty)
        XCTAssertEqual(try Data(contentsOf: outsideStoreFile), sentinelData)
        var dirStat = stat()
        XCTAssertEqual(linkDir.path.withCString { Darwin.lstat($0, &dirStat) }, 0)
        XCTAssertEqual(dirStat.st_mode & S_IFMT, S_IFLNK)
    }

    @MainActor func testFileStorePreservesDataWhenFileOrDirectoryIsTemporarilyUnavailable() throws {
        // root(UID 0) 환경에서는 0o000 권한이 EACCES를 유발하지 않으므로 건너뛴다.
        try XCTSkipIf(Darwin.geteuid() == 0, "BFU 권한 시뮬레이션은 비루트 사용자에서 실행해야 합니다.")

        let root = try makeTempDirectory()
        let storeDir = root.appendingPathComponent("SavingsWidget", isDirectory: true)
        let storageURL = storeDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        let store = SavingsStore(storageURL: storageURL)
        store.upsert(item)
        XCTAssertEqual(store.items, [item])

        var second = item
        second.id = "second"

        // 파일 0o000 상태
        XCTAssertEqual(storageURL.path.withCString { Darwin.chmod($0, 0o000) }, 0)
        defer {
            _ = storeDir.path.withCString { Darwin.chmod($0, 0o700) }
            _ = storageURL.path.withCString { Darwin.chmod($0, 0o600) }
        }
        XCTAssertEqual(SavingsStore.loadAll(storageURL: storageURL), [])
        store.delete(id: item.id)
        store.upsert(second)
        XCTAssertEqual(store.items, [item])
        XCTAssertEqual(storageURL.path.withCString { Darwin.chmod($0, 0o600) }, 0)
        XCTAssertEqual(SavingsStore.loadAll(storageURL: storageURL), [item])

        // 부모 디렉터리 0o000 상태
        XCTAssertEqual(storeDir.path.withCString { Darwin.chmod($0, 0o000) }, 0)
        XCTAssertEqual(SavingsStore.loadAll(storageURL: storageURL), [])
        store.delete(id: item.id)
        store.upsert(second)
        XCTAssertEqual(store.items, [item])
        XCTAssertEqual(storeDir.path.withCString { Darwin.chmod($0, 0o700) }, 0)
        store.reload()
        XCTAssertEqual(store.items, [item])
    }

    @MainActor func testUpsertRejectsNegativeMonetaryAmountsInDefaultsAndFileBackends() throws {
        let negativeCases: [(String, (inout Savings) -> Void)] = [
            ("currentAmount", { $0.currentAmount = -1 }),
            ("monthlyAmount", { $0.monthlyAmount = -1 }),
            ("finalAmount", { $0.finalAmount = -1 }),
            ("monthlyBenefit", { $0.monthlyBenefit = -1 })
        ]

        // UserDefaults 백엔드
        let defaultsStore = SavingsStore(defaults: defaults)
        for (label, mutate) in negativeCases {
            var invalid = item
            mutate(&invalid)
            defaultsStore.upsert(invalid)
            XCTAssertTrue(defaultsStore.items.isEmpty, "defaults initial \(label)")
            XCTAssertNil(defaults.string(forKey: "savings_json"), "defaults raw \(label)")
        }
        defaultsStore.upsert(item)
        XCTAssertEqual(defaultsStore.items, [item])
        for (label, mutate) in negativeCases {
            var invalid = item
            mutate(&invalid)
            defaultsStore.upsert(invalid)
            XCTAssertEqual(defaultsStore.items, [item], "defaults update \(label)")
            XCTAssertEqual(defaultsStore.getAll(), [item], "defaults persisted \(label)")
        }

        // 보호 파일 백엔드
        let root = try makeTempDirectory()
        let storeDir = root.appendingPathComponent("NegativeGuard", isDirectory: true)
        let storageURL = storeDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        let fileStore = SavingsStore(storageURL: storageURL)
        for (label, mutate) in negativeCases {
            var invalid = item
            mutate(&invalid)
            fileStore.upsert(invalid)
            XCTAssertTrue(fileStore.items.isEmpty, "file initial \(label)")
            XCTAssertFalse(FileManager.default.fileExists(atPath: storageURL.path), "file not created \(label)")
        }
        fileStore.upsert(item)
        XCTAssertEqual(fileStore.items, [item])
        for (label, mutate) in negativeCases {
            var invalid = item
            mutate(&invalid)
            fileStore.upsert(invalid)
            XCTAssertEqual(fileStore.items, [item], "file update \(label)")
            XCTAssertEqual(SavingsStore.loadAll(storageURL: storageURL), [item], "file persisted \(label)")
        }
    }

    @MainActor func testUpsertAndDeleteReturnPersistenceResult() throws {
        let defaultsStore = SavingsStore(defaults: defaults)
        var invalid = item
        invalid.interestRate = -1
        XCTAssertFalse(defaultsStore.upsert(invalid))
        XCTAssertFalse(defaultsStore.delete(id: item.id))
        XCTAssertTrue(defaultsStore.upsert(item))
        XCTAssertFalse(defaultsStore.delete(id: "missing"))

        var hugeName = item
        hugeName.id = "huge"
        hugeName.name = String(repeating: "가", count: 400_000)
        XCTAssertFalse(defaultsStore.upsert(hugeName))
        XCTAssertTrue(defaultsStore.delete(id: item.id))

        defaults.set("{damaged", forKey: "savings_json")
        XCTAssertFalse(defaultsStore.delete(id: item.id))
        XCTAssertTrue(defaultsStore.upsert(item))

        let root = try makeTempDirectory()
        let storeDir = root.appendingPathComponent("ResultFileStore", isDirectory: true)
        let storageURL = storeDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        let fileStore = SavingsStore(storageURL: storageURL)
        XCTAssertFalse(fileStore.delete(id: item.id))
        XCTAssertTrue(fileStore.upsert(item))
        XCTAssertFalse(fileStore.delete(id: "missing"))

        // 손상 파일에서는 삭제가 실패하고 기존 파일을 보존한다.
        try Data("{damaged".utf8).write(to: storageURL)
        XCTAssertFalse(fileStore.delete(id: item.id))
        XCTAssertTrue(fileStore.upsert(item))
        XCTAssertTrue(fileStore.delete(id: item.id))

        // 권한 오류(BFU 시뮬레이션)에서는 저장/삭제 모두 false를 반환한다.
        try XCTSkipIf(Darwin.geteuid() == 0, "BFU 권한 시뮬레이션은 비루트 사용자에서 실행해야 합니다.")
        XCTAssertTrue(fileStore.upsert(item))
        XCTAssertEqual(storageURL.path.withCString { Darwin.chmod($0, 0o000) }, 0)
        defer {
            _ = storeDir.path.withCString { Darwin.chmod($0, 0o700) }
            _ = storageURL.path.withCString { Darwin.chmod($0, 0o600) }
        }
        var second = item
        second.id = "second"
        XCTAssertFalse(fileStore.upsert(second))
        XCTAssertFalse(fileStore.delete(id: item.id))
        XCTAssertEqual(fileStore.items, [item])
    }

    @MainActor func testLoadAllForWidgetDistinguishesLoadedAndUnavailableStates() throws {
        let root = try makeTempDirectory()
        let storeDir = root.appendingPathComponent("WidgetLoadStore", isDirectory: true)
        let storageURL = storeDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        let legacySuite = "SavingsStoreWidgetLoad." + UUID().uuidString
        let legacy = try XCTUnwrap(UserDefaults(suiteName: legacySuite))
        defer { legacy.removePersistentDomain(forName: legacySuite) }

        // 누락 파일(레거시 없음/유효)
        XCTAssertEqual(SavingsStore.loadAllForWidget(storageURL: storageURL, legacyDefaults: legacy), .loaded([]))
        legacy.set(SavingsJson.encode([item]), forKey: "savings_json")
        XCTAssertEqual(SavingsStore.loadAllForWidget(storageURL: storageURL, legacyDefaults: legacy), .loaded([item]))

        // 정상 저장 파일
        let store = SavingsStore(storageURL: storageURL, legacyDefaults: legacy)
        XCTAssertEqual(store.items, [item])
        XCTAssertEqual(SavingsStore.loadAllForWidget(storageURL: storageURL), .loaded([item]))

        // 손상/크기 초과/심볼릭 링크는 일시적 장애가 아닌 빈 상태로 취급한다.
        try Data("{damaged".utf8).write(to: storageURL)
        XCTAssertEqual(SavingsStore.loadAllForWidget(storageURL: storageURL), .loaded([]))
        try Data(repeating: 0x41, count: SavingsJson.maxPayloadBytes + 128).write(to: storageURL)
        XCTAssertEqual(SavingsStore.loadAllForWidget(storageURL: storageURL), .loaded([]))

        let outsideDir = root.appendingPathComponent("outside", isDirectory: true)
        try FileManager.default.createDirectory(at: outsideDir, withIntermediateDirectories: true)
        let outsideFile = outsideDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        try Data(SavingsJson.encode([item]).utf8).write(to: outsideFile)
        try FileManager.default.removeItem(at: storageURL)
        try FileManager.default.createSymbolicLink(at: storageURL, withDestinationURL: outsideFile)
        XCTAssertEqual(SavingsStore.loadAllForWidget(storageURL: storageURL), .loaded([]))

        let linkDir = root.appendingPathComponent("linkedDir", isDirectory: true)
        try FileManager.default.createSymbolicLink(at: linkDir, withDestinationURL: outsideDir)
        let dirLinkedURL = linkDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        XCTAssertEqual(SavingsStore.loadAllForWidget(storageURL: dirLinkedURL), .loaded([]))

        // 파일/디렉터리 접근 불가(0o000)는 일시적 장애로 구분한다.
        try XCTSkipIf(Darwin.geteuid() == 0, "BFU 권한 시뮬레이션은 비루트 사용자에서 실행해야 합니다.")
        try FileManager.default.removeItem(at: storageURL)
        XCTAssertTrue(store.upsert(item))
        XCTAssertEqual(storageURL.path.withCString { Darwin.chmod($0, 0o000) }, 0)
        defer {
            _ = storeDir.path.withCString { Darwin.chmod($0, 0o700) }
            _ = storageURL.path.withCString { Darwin.chmod($0, 0o600) }
        }
        let fileUnavailable = SavingsStore.loadAllForWidget(storageURL: storageURL)
        XCTAssertEqual(fileUnavailable, .temporarilyUnavailable)
        XCTAssertTrue(fileUnavailable.isTemporarilyUnavailable)
        XCTAssertEqual(fileUnavailable.items, [])

        XCTAssertEqual(storageURL.path.withCString { Darwin.chmod($0, 0o600) }, 0)
        XCTAssertEqual(storeDir.path.withCString { Darwin.chmod($0, 0o000) }, 0)
        let dirUnavailable = SavingsStore.loadAllForWidget(storageURL: storageURL)
        XCTAssertEqual(dirUnavailable, .temporarilyUnavailable)
        XCTAssertTrue(dirUnavailable.isTemporarilyUnavailable)
    }
}
