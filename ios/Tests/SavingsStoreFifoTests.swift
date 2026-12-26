import Darwin
import XCTest
@testable import SavingsWidget

final class SavingsStoreFifoTests: XCTestCase {
    private let item = Savings(
        id: "fifo-test",
        name: "테스트 적금",
        startDate: CalendarDate(2026, 1, 31),
        maturityDate: CalendarDate(2027, 1, 31),
        currentAmount: 100,
        currentAmountDate: CalendarDate(2026, 1, 31),
        monthlyAmount: 100,
        finalAmount: 1234,
        interestRate: 3
    )

    private func makeTempDirectory() throws -> URL {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("SavingsStoreFifoTests-" + UUID().uuidString, isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock {
            try? FileManager.default.removeItem(at: dir)
        }
        return dir
    }

    private func makeFifo(at url: URL, mode: mode_t = 0o600) throws {
        let rc = url.path.withCString { Darwin.mkfifo($0, mode) }
        XCTAssertEqual(rc, 0, "mkfifo failed for \(url.path): errno=\(Darwin.errno)")
        XCTAssertEqual(try fileType(at: url), S_IFIFO)
    }

    private func fileType(at url: URL) throws -> mode_t {
        var st = stat()
        XCTAssertEqual(url.path.withCString { Darwin.lstat($0, &st) }, 0, "lstat failed for \(url.path)")
        return st.st_mode & S_IFMT
    }

    private func runBounded(timeout: TimeInterval = 2.0, _ block: @escaping @Sendable () -> Void) {
        let done = expectation(description: "operation completed without blocking")
        DispatchQueue.global(qos: .userInitiated).async {
            block()
            done.fulfill()
        }
        wait(for: [done], timeout: timeout)
    }

    @MainActor func testFileStoreDoesNotBlockOnFifoAtStorageURL() throws {
        let root = try makeTempDirectory()
        let storeDir = root.appendingPathComponent(SavingsStore.storageDirectoryName, isDirectory: true)
        try FileManager.default.createDirectory(at: storeDir, withIntermediateDirectories: true)
        let storageURL = storeDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        try makeFifo(at: storageURL)

        let legacySuite = "SavingsStoreFifoLegacy." + UUID().uuidString
        let legacy = try XCTUnwrap(UserDefaults(suiteName: legacySuite))
        defer { legacy.removePersistentDomain(forName: legacySuite) }
        let encodedLegacy = SavingsJson.encode([item])
        legacy.set(encodedLegacy, forKey: "savings_json")

        let loaded = SavingsStore.loadAll(storageURL: storageURL, legacyDefaults: legacy)
        XCTAssertEqual(loaded, [])

        runBounded {
            _ = SavingsStore.loadAll(storageURL: storageURL)
        }

        let store = SavingsStore(storageURL: storageURL, legacyDefaults: legacy)
        XCTAssertTrue(store.items.isEmpty)
        XCTAssertEqual(legacy.string(forKey: "savings_json"), encodedLegacy)

        store.upsert(item)
        store.delete(id: item.id)
        XCTAssertTrue(store.items.isEmpty)
        XCTAssertEqual(try fileType(at: storageURL), S_IFIFO)
        XCTAssertEqual(legacy.string(forKey: "savings_json"), encodedLegacy)
    }

    @MainActor func testFileStoreDoesNotBlockOnSymlinkToFifo() throws {
        let root = try makeTempDirectory()
        let targetFifo = root.appendingPathComponent("target.fifo", isDirectory: false)
        try makeFifo(at: targetFifo)

        // 리프 심볼릭 링크 -> FIFO
        let leafDir = root.appendingPathComponent("LeafToFifo", isDirectory: true)
        try FileManager.default.createDirectory(at: leafDir, withIntermediateDirectories: true)
        let leafURL = leafDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        try FileManager.default.createSymbolicLink(at: leafURL, withDestinationURL: targetFifo)

        runBounded {
            _ = SavingsStore.loadAll(storageURL: leafURL)
        }

        let leafStore = SavingsStore(storageURL: leafURL)
        XCTAssertTrue(leafStore.items.isEmpty)
        leafStore.delete(id: item.id)
        XCTAssertEqual(try fileType(at: leafURL), S_IFLNK)
        XCTAssertEqual(try fileType(at: targetFifo), S_IFIFO)

        // upsert는 대상 FIFO를 열지 않고 리프 심볼릭 링크 자체를 정규 파일로 교체한다.
        leafStore.upsert(item)
        XCTAssertEqual(leafStore.items, [item])
        XCTAssertEqual(try fileType(at: leafURL), S_IFREG)
        XCTAssertEqual(try fileType(at: targetFifo), S_IFIFO)

        // 디렉터리 심볼릭 링크 -> FIFO
        let linkedDir = root.appendingPathComponent("DirToFifo", isDirectory: true)
        try FileManager.default.createSymbolicLink(at: linkedDir, withDestinationURL: targetFifo)
        let dirLinkedURL = linkedDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)

        runBounded {
            _ = SavingsStore.loadAll(storageURL: dirLinkedURL)
        }
        let dirStore = SavingsStore(storageURL: dirLinkedURL)
        dirStore.upsert(item)
        dirStore.delete(id: item.id)
        XCTAssertTrue(dirStore.items.isEmpty)
        XCTAssertEqual(try fileType(at: linkedDir), S_IFLNK)
        XCTAssertEqual(try fileType(at: targetFifo), S_IFIFO)
    }

    @MainActor func testFileStoreDoesNotBlockOnFifoAtDirectoryURL() throws {
        let root = try makeTempDirectory()
        let fifoDir = root.appendingPathComponent(SavingsStore.storageDirectoryName, isDirectory: true)
        try makeFifo(at: fifoDir, mode: 0o700)
        let storageURL = fifoDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)

        let legacySuite = "SavingsStoreFifoDirLegacy." + UUID().uuidString
        let legacy = try XCTUnwrap(UserDefaults(suiteName: legacySuite))
        defer { legacy.removePersistentDomain(forName: legacySuite) }
        let encodedLegacy = SavingsJson.encode([item])
        legacy.set(encodedLegacy, forKey: "savings_json")

        runBounded {
            let scopedLegacy = UserDefaults(suiteName: legacySuite)
            _ = SavingsStore.loadAll(storageURL: storageURL, legacyDefaults: scopedLegacy)
        }

        let store = SavingsStore(storageURL: storageURL, legacyDefaults: legacy)
        XCTAssertTrue(store.items.isEmpty)
        store.upsert(item)
        store.delete(id: item.id)
        XCTAssertTrue(store.items.isEmpty)
        XCTAssertEqual(try fileType(at: fifoDir), S_IFIFO)
        XCTAssertEqual(legacy.string(forKey: "savings_json"), encodedLegacy)
    }

    @MainActor func testFileStoreReplacesFifoAtBackupFileURLWithoutBlocking() throws {
        let root = try makeTempDirectory()
        let storeDir = root.appendingPathComponent(SavingsStore.storageDirectoryName, isDirectory: true)
        try FileManager.default.createDirectory(at: storeDir, withIntermediateDirectories: true)
        let storageURL = storeDir.appendingPathComponent(SavingsStore.storageFileName, isDirectory: false)
        let backupURL = storeDir.appendingPathComponent(SavingsStore.backupFileName, isDirectory: false)

        let corruptData = Data("{corrupt".utf8)
        try corruptData.write(to: storageURL)
        try makeFifo(at: backupURL)

        let store = SavingsStore(storageURL: storageURL)
        XCTAssertTrue(store.items.isEmpty)
        store.upsert(item)

        XCTAssertEqual(store.items, [item])
        XCTAssertEqual(try fileType(at: backupURL), S_IFREG)
        XCTAssertEqual(try Data(contentsOf: backupURL), corruptData)
        XCTAssertEqual(SavingsStore.loadAll(storageURL: storageURL), [item])
    }
}
