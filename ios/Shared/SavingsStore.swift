import Darwin
import Foundation
import Observation
import WidgetKit

@MainActor
@Observable
final class SavingsStore {
    nonisolated static let suiteName = "group.com.hvboq.savingswidget"
    nonisolated private static let key = "savings_json"
    nonisolated static let backupKey = "savings_json_unreadable_backup"
    nonisolated static let storageDirectoryName = "SavingsWidget"
    nonisolated static let storageFileName = "savings_json.json"
    nonisolated static let backupFileName = "savings_json_unreadable_backup.json"

    private enum Backend {
        case file(storageURL: URL, baseRoot: URL, legacyDefaults: UserDefaults?)
        case defaults(UserDefaults)
    }

    private enum DirectoryCheckResult {
        case ok
        case missing
        case symlink
        case temporarilyUnavailable
    }

    private enum FileReadState {
        case loaded([Savings])
        case missing
        case corrupt(Data)
        case oversized(Data)
        case leafSymlink
        case directorySymlink
        case temporarilyUnavailable
    }

    private enum LegacyReadState {
        case missing
        case valid([Savings])
        case corruptString(String)
        case nonString(Data)
    }

    enum LoadResult: Equatable, Sendable {
        case loaded([Savings])
        case temporarilyUnavailable

        var items: [Savings] {
            switch self {
            case .loaded(let items): items
            case .temporarilyUnavailable: []
            }
        }

        var isTemporarilyUnavailable: Bool {
            if case .temporarilyUnavailable = self { return true }
            return false
        }
    }

    private let backend: Backend
    private(set) var items: [Savings]

    /// App Group 컨테이너가 있을 때만 보호 파일 경로를 반환하고, 미서명 시뮬레이터 등에서는 nil을 반환해 UserDefaults를 사용한다.
    nonisolated static func defaultStorageURL() -> URL? {
        defaultStorageLocation()?.storageURL
    }

    nonisolated private static func defaultStorageLocation() -> (storageURL: URL, baseRoot: URL)? {
        guard let container = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: suiteName) else {
            return nil
        }
        let storageURL = container
            .appendingPathComponent("Library", isDirectory: true)
            .appendingPathComponent("Application Support", isDirectory: true)
            .appendingPathComponent(storageDirectoryName, isDirectory: true)
            .appendingPathComponent(storageFileName, isDirectory: false)
        return (storageURL, container)
    }

    /// 프로덕션 기본 저장소. App Group이 가능하면 보호 파일 백엔드, 아니면 UserDefaults 백엔드를 사용한다.
    init() {
        if let location = Self.defaultStorageLocation() {
            let legacy = UserDefaults(suiteName: Self.suiteName)
            backend = .file(storageURL: location.storageURL, baseRoot: location.baseRoot, legacyDefaults: legacy)
            items = Self.migrateIfNeededAndLoad(
                storageURL: location.storageURL,
                baseRoot: location.baseRoot,
                legacyDefaults: legacy
            )
        } else {
            let defaults = UserDefaults(suiteName: Self.suiteName) ?? .standard
            backend = .defaults(defaults)
            items = Self.loadAll(defaults: defaults)
        }
    }

    /// 기존 UserDefaults 기반 테스트 및 폴백용 생성자.
    init(defaults: UserDefaults) {
        backend = .defaults(defaults)
        items = Self.loadAll(defaults: defaults)
    }

    /// 보호 파일 백엔드 전용 테스트 및 의존성 주입 생성자.
    init(storageURL: URL, legacyDefaults: UserDefaults? = nil) {
        let baseRoot = Self.customBaseRoot(for: storageURL)
        backend = .file(storageURL: storageURL, baseRoot: baseRoot, legacyDefaults: legacyDefaults)
        items = Self.migrateIfNeededAndLoad(storageURL: storageURL, baseRoot: baseRoot, legacyDefaults: legacyDefaults)
    }

    nonisolated static func loadAll() -> [Savings] {
        loadAllForWidget().items
    }

    nonisolated static func loadAllForWidget() -> LoadResult {
        if let location = defaultStorageLocation() {
            return loadResult(
                storageURL: location.storageURL,
                baseRoot: location.baseRoot,
                legacyDefaults: UserDefaults(suiteName: suiteName)
            )
        }
        return .loaded(loadAll(defaults: UserDefaults(suiteName: suiteName) ?? .standard))
    }

    nonisolated static func loadAll(defaults: UserDefaults) -> [Savings] {
        SavingsJson.decode(defaults.string(forKey: key))
    }

    nonisolated static func loadAll(storageURL: URL, legacyDefaults: UserDefaults? = nil) -> [Savings] {
        loadAll(storageURL: storageURL, baseRoot: customBaseRoot(for: storageURL), legacyDefaults: legacyDefaults)
    }

    nonisolated static func loadAllForWidget(storageURL: URL, legacyDefaults: UserDefaults? = nil) -> LoadResult {
        loadResult(storageURL: storageURL, baseRoot: customBaseRoot(for: storageURL), legacyDefaults: legacyDefaults)
    }

    nonisolated private static func loadAll(storageURL: URL, baseRoot: URL, legacyDefaults: UserDefaults?) -> [Savings] {
        loadResult(storageURL: storageURL, baseRoot: baseRoot, legacyDefaults: legacyDefaults).items
    }

    nonisolated private static func loadResult(storageURL: URL, baseRoot: URL, legacyDefaults: UserDefaults?) -> LoadResult {
        switch coordinateRead(storageURL: storageURL, baseRoot: baseRoot) {
        case .loaded(let loaded):
            return .loaded(loaded)
        case .missing:
            guard case .valid(let legacyItems) = readLegacyState(legacyDefaults) else { return .loaded([]) }
            return .loaded(legacyItems)
        case .corrupt, .oversized, .leafSymlink, .directorySymlink:
            return .loaded([])
        case .temporarilyUnavailable:
            return .temporarilyUnavailable
        }
    }

    func reload() {
        items = getAll()
    }

    func getAll() -> [Savings] {
        switch backend {
        case .file(let storageURL, let baseRoot, let legacyDefaults):
            Self.loadAll(storageURL: storageURL, baseRoot: baseRoot, legacyDefaults: legacyDefaults)
        case .defaults(let defaults):
            Self.loadAll(defaults: defaults)
        }
    }

    @discardableResult
    func upsert(_ item: Savings) -> Bool {
        guard item.hasValidMonetaryAmounts, item.interestRate.isFinite, item.interestRate >= 0, Savings.isValidID(item.id) else { return false }
        var sanitized = item
        sanitized.name = Savings.stripControlAndBidi(item.name)

        switch backend {
        case .defaults(let defaults):
            let (existing, pendingBackup) = readDefaultsForWrite(defaults)
            let updated = Self.merging(sanitized, into: existing)
            return saveToDefaults(updated, defaults: defaults, pendingBackup: pendingBackup)
        case .file(let storageURL, let baseRoot, let legacyDefaults):
            guard let updated = Self.coordinateUpsert(
                sanitized,
                storageURL: storageURL,
                baseRoot: baseRoot,
                legacyDefaults: legacyDefaults
            ) else { return false }
            items = updated
            WidgetCenter.shared.reloadAllTimelines()
            return true
        }
    }

    @discardableResult
    func delete(id: String) -> Bool {
        switch backend {
        case .defaults(let defaults):
            // 읽을 수 없는 데이터는 지울 항목도 알 수 없으므로 그대로 둔다.
            guard let all = SavingsJson.decodeOrNil(defaults.string(forKey: Self.key)) else { return false }
            let filtered = all.filter { $0.id != id }
            guard filtered.count != all.count else { return false }
            return saveToDefaults(filtered, defaults: defaults)
        case .file(let storageURL, let baseRoot, let legacyDefaults):
            guard let updated = Self.coordinateDelete(
                id: id,
                storageURL: storageURL,
                baseRoot: baseRoot,
                legacyDefaults: legacyDefaults
            ) else { return false }
            items = updated
            WidgetCenter.shared.reloadAllTimelines()
            return true
        }
    }

    /// 읽을 수 없는 기존 데이터는 인코딩 성공 후 백업 키로 옮겨 복구할 수 있게 둔다.
    private func readDefaultsForWrite(_ defaults: UserDefaults) -> ([Savings], String?) {
        let raw = defaults.string(forKey: Self.key)
        if let items = SavingsJson.decodeOrNil(raw) { return (items, nil) }
        return ([], raw)
    }

    @discardableResult
    private func saveToDefaults(_ all: [Savings], defaults: UserDefaults, pendingBackup: String? = nil) -> Bool {
        let raw = SavingsJson.encode(all)
        guard !raw.isEmpty else { return false }
        if let pendingBackup { defaults.set(pendingBackup, forKey: Self.backupKey) }
        defaults.set(raw, forKey: Self.key)
        items = all
        WidgetCenter.shared.reloadAllTimelines()
        return true
    }

    // MARK: - Protected File Backend Helpers

    nonisolated private static func customBaseRoot(for storageURL: URL) -> URL {
        storageURL.deletingLastPathComponent().deletingLastPathComponent()
    }

    nonisolated private static func backupFileURL(for storageURL: URL) -> URL {
        storageURL.deletingLastPathComponent().appendingPathComponent(backupFileName, isDirectory: false)
    }

    nonisolated private static func merging(_ item: Savings, into existing: [Savings]) -> [Savings] {
        var updated = existing
        if let index = updated.firstIndex(where: { $0.id == item.id }) {
            updated[index] = item
        } else {
            updated.append(item)
        }
        return updated
    }

    nonisolated private static func readLegacyState(_ defaults: UserDefaults?) -> LegacyReadState {
        guard let defaults, let object = defaults.object(forKey: key) else { return .missing }
        if let raw = object as? String {
            if let decoded = SavingsJson.decodeOrNil(raw) {
                return .valid(decoded)
            }
            return .corruptString(raw)
        }
        if let data = object as? Data {
            return .nonString(data)
        }
        return .nonString(Data(String(describing: object).utf8))
    }

    nonisolated private static func cappedBackupData(from data: Data) -> Data {
        if data.count <= SavingsJson.maxPayloadBytes { return data }
        return Data(data.prefix(SavingsJson.maxPayloadBytes))
    }

    nonisolated private static func cappedBackupData(from raw: String) -> Data {
        cappedBackupData(from: Data(raw.utf8))
    }

    nonisolated private static func migrateIfNeededAndLoad(
        storageURL: URL,
        baseRoot: URL,
        legacyDefaults: UserDefaults?
    ) -> [Savings] {
        guard let legacyDefaults, legacyDefaults.object(forKey: key) != nil else {
            return loadAll(storageURL: storageURL, baseRoot: baseRoot, legacyDefaults: legacyDefaults)
        }
        var coordinatorError: NSError?
        var result: [Savings] = []
        let coordinator = NSFileCoordinator(filePresenter: nil)
        coordinator.coordinate(writingItemAt: storageURL, options: .forReplacing, error: &coordinatorError) { _ in
            switch readFileStateUnlocked(at: storageURL, baseRoot: baseRoot) {
            case .loaded(let existing):
                result = existing
            case .missing:
                switch readLegacyState(legacyDefaults) {
                case .valid(let legacyItems):
                    let encoded = SavingsJson.encode(legacyItems)
                    guard !encoded.isEmpty else {
                        result = []
                        return
                    }
                    if atomicWriteUnlocked(
                        data: Data(encoded.utf8),
                        to: storageURL,
                        baseRoot: baseRoot
                    ) {
                        legacyDefaults.removeObject(forKey: key)
                    }
                    result = legacyItems
                case .corruptString, .nonString, .missing:
                    result = []
                }
            case .corrupt, .oversized, .leafSymlink, .directorySymlink, .temporarilyUnavailable:
                result = []
            }
        }
        if coordinatorError != nil {
            return []
        }
        return result
    }

    nonisolated private static func coordinateRead(storageURL: URL, baseRoot: URL) -> FileReadState {
        var coordinatorError: NSError?
        var state: FileReadState = .temporarilyUnavailable
        let coordinator = NSFileCoordinator(filePresenter: nil)
        coordinator.coordinate(readingItemAt: storageURL, options: [], error: &coordinatorError) { _ in
            state = readFileStateUnlocked(at: storageURL, baseRoot: baseRoot)
        }
        if coordinatorError != nil {
            return .temporarilyUnavailable
        }
        return state
    }

    nonisolated private static func coordinateUpsert(
        _ item: Savings,
        storageURL: URL,
        baseRoot: URL,
        legacyDefaults: UserDefaults?
    ) -> [Savings]? {
        var coordinatorError: NSError?
        var committed: [Savings]?
        let coordinator = NSFileCoordinator(filePresenter: nil)
        coordinator.coordinate(writingItemAt: storageURL, options: .forReplacing, error: &coordinatorError) { _ in
            let state = readFileStateUnlocked(at: storageURL, baseRoot: baseRoot)
            switch state {
            case .temporarilyUnavailable, .directorySymlink:
                return
            case .loaded(let current):
                let updated = merging(item, into: current)
                let encoded = SavingsJson.encode(updated)
                guard !encoded.isEmpty else { return }
                guard atomicWriteUnlocked(data: Data(encoded.utf8), to: storageURL, baseRoot: baseRoot) else { return }
                committed = updated
            case .corrupt(let rawBytes), .oversized(let rawBytes):
                let updated = [item]
                let encoded = SavingsJson.encode(updated)
                guard !encoded.isEmpty else { return }
                if !writeBackupIfNeeded(data: rawBytes, storageURL: storageURL, baseRoot: baseRoot) {
                    return
                }
                guard atomicWriteUnlocked(data: Data(encoded.utf8), to: storageURL, baseRoot: baseRoot) else { return }
                committed = updated
            case .leafSymlink:
                let legacyState = readLegacyState(legacyDefaults)
                let updated: [Savings]
                let backupData: Data?
                switch legacyState {
                case .valid(let legacyItems):
                    updated = merging(item, into: legacyItems)
                    backupData = nil
                case .corruptString(let raw):
                    updated = [item]
                    backupData = cappedBackupData(from: raw)
                case .nonString(let data):
                    updated = [item]
                    backupData = cappedBackupData(from: data)
                case .missing:
                    updated = [item]
                    backupData = nil
                }
                let encoded = SavingsJson.encode(updated)
                guard !encoded.isEmpty else { return }
                if let backupData, !writeBackupIfNeeded(data: backupData, storageURL: storageURL, baseRoot: baseRoot) {
                    return
                }
                // POSIX rename은 대상 파일을 따라가지 않고 리프 심볼릭 링크 자체를 정규 파일로 원자적 교체한다.
                guard atomicWriteUnlocked(data: Data(encoded.utf8), to: storageURL, baseRoot: baseRoot) else { return }
                if case .missing = legacyState {
                    // no-op
                } else {
                    legacyDefaults?.removeObject(forKey: key)
                }
                committed = updated
            case .missing:
                let legacyState = readLegacyState(legacyDefaults)
                let updated: [Savings]
                let backupData: Data?
                let shouldRemoveLegacy: Bool
                switch legacyState {
                case .missing:
                    updated = [item]
                    backupData = nil
                    shouldRemoveLegacy = false
                case .valid(let legacyItems):
                    updated = merging(item, into: legacyItems)
                    backupData = nil
                    shouldRemoveLegacy = true
                case .corruptString(let raw):
                    updated = [item]
                    backupData = cappedBackupData(from: raw)
                    shouldRemoveLegacy = true
                case .nonString(let data):
                    updated = [item]
                    backupData = cappedBackupData(from: data)
                    shouldRemoveLegacy = true
                }
                let encoded = SavingsJson.encode(updated)
                guard !encoded.isEmpty else { return }
                if let backupData, !writeBackupIfNeeded(data: backupData, storageURL: storageURL, baseRoot: baseRoot) {
                    return
                }
                guard atomicWriteUnlocked(data: Data(encoded.utf8), to: storageURL, baseRoot: baseRoot) else { return }
                if shouldRemoveLegacy {
                    legacyDefaults?.removeObject(forKey: key)
                }
                committed = updated
            }
        }
        if coordinatorError != nil {
            return nil
        }
        return committed
    }

    nonisolated private static func coordinateDelete(
        id: String,
        storageURL: URL,
        baseRoot: URL,
        legacyDefaults: UserDefaults?
    ) -> [Savings]? {
        var coordinatorError: NSError?
        var committed: [Savings]?
        let coordinator = NSFileCoordinator(filePresenter: nil)
        coordinator.coordinate(writingItemAt: storageURL, options: .forReplacing, error: &coordinatorError) { _ in
            switch readFileStateUnlocked(at: storageURL, baseRoot: baseRoot) {
            case .loaded(let current):
                let filtered = current.filter { $0.id != id }
                guard filtered.count != current.count else { return }
                let encoded = SavingsJson.encode(filtered)
                guard !encoded.isEmpty else { return }
                guard atomicWriteUnlocked(data: Data(encoded.utf8), to: storageURL, baseRoot: baseRoot) else { return }
                committed = filtered
            case .missing:
                guard case .valid(let legacyItems) = readLegacyState(legacyDefaults) else { return }
                let filtered = legacyItems.filter { $0.id != id }
                guard filtered.count != legacyItems.count else { return }
                let encoded = SavingsJson.encode(filtered)
                guard !encoded.isEmpty else { return }
                guard atomicWriteUnlocked(data: Data(encoded.utf8), to: storageURL, baseRoot: baseRoot) else { return }
                legacyDefaults?.removeObject(forKey: key)
                committed = filtered
            case .corrupt, .oversized, .leafSymlink, .directorySymlink, .temporarilyUnavailable:
                return
            }
        }
        if coordinatorError != nil {
            return nil
        }
        return committed
    }

    nonisolated private static func writeBackupIfNeeded(data: Data, storageURL: URL, baseRoot: URL) -> Bool {
        let capped = cappedBackupData(from: data)
        guard !capped.isEmpty else { return true }
        return atomicWriteUnlocked(data: capped, to: backupFileURL(for: storageURL), baseRoot: baseRoot)
    }

    // MARK: - POSIX Safe I/O

    /// 기준 루트 아래의 컴포넌트들만 검사해 macOS 시스템 심볼릭 링크(/var -> /private/var) 오탐을 피한다.
    nonisolated private static func componentsToInspect(baseRoot: URL, dirURL: URL) -> [URL] {
        let baseComponents = baseRoot.standardized.pathComponents
        let dirComponents = dirURL.standardized.pathComponents
        guard dirComponents.count > baseComponents.count,
              Array(dirComponents.prefix(baseComponents.count)) == baseComponents else {
            return [dirURL]
        }
        var current = baseRoot
        var urls: [URL] = []
        for component in dirComponents.dropFirst(baseComponents.count) {
            current = current.appendingPathComponent(component, isDirectory: true)
            urls.append(current)
        }
        return urls
    }

    nonisolated private static func checkDirectories(baseRoot: URL, dirURL: URL) -> DirectoryCheckResult {
        let urls = componentsToInspect(baseRoot: baseRoot, dirURL: dirURL)
        for url in urls {
            var st = stat()
            let statResult = url.path.withCString { Darwin.lstat($0, &st) }
            if statResult != 0 {
                switch Darwin.errno {
                case ENOENT:
                    return .missing
                case ELOOP:
                    return .symlink
                case EACCES, EPERM:
                    return .temporarilyUnavailable
                default:
                    return .temporarilyUnavailable
                }
            }
            let fileType = st.st_mode & S_IFMT
            if fileType == S_IFLNK {
                return .symlink
            }
            if fileType != S_IFDIR {
                return .temporarilyUnavailable
            }
        }

        // dirURL 자체의 읽기/검색 권한(예: BFU 시뮬레이션 0o000)을 확인한다.
        let dirFD = dirURL.path.withCString {
            Darwin.open($0, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC)
        }
        if dirFD < 0 {
            switch Darwin.errno {
            case ENOENT:
                return .missing
            case ELOOP:
                return .symlink
            case EACCES, EPERM:
                return .temporarilyUnavailable
            default:
                return .temporarilyUnavailable
            }
        }
        _ = Darwin.close(dirFD)
        return .ok
    }

    nonisolated private static func ensureProtectedDirectory(baseRoot: URL, dirURL: URL) -> Bool {
        let check = checkDirectories(baseRoot: baseRoot, dirURL: dirURL)
        switch check {
        case .symlink, .temporarilyUnavailable:
            return false
        case .missing:
            let urls = componentsToInspect(baseRoot: baseRoot, dirURL: dirURL)
            for url in urls {
                var st = stat()
                let statResult = url.path.withCString { Darwin.lstat($0, &st) }
                if statResult != 0 {
                    guard Darwin.errno == ENOENT else { return false }
                    let mkdirResult = url.path.withCString { Darwin.mkdir($0, 0o700) }
                    if mkdirResult != 0 && Darwin.errno != EEXIST {
                        return false
                    }
                    var afterStat = stat()
                    guard url.path.withCString({ Darwin.lstat($0, &afterStat) }) == 0 else {
                        return false
                    }
                    guard (afterStat.st_mode & S_IFMT) == S_IFDIR else {
                        return false
                    }
                } else {
                    let fileType = st.st_mode & S_IFMT
                    if fileType == S_IFLNK || fileType != S_IFDIR {
                        return false
                    }
                }
            }
        case .ok:
            break
        }

        let dirFD = dirURL.path.withCString {
            Darwin.open($0, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC)
        }
        guard dirFD >= 0 else { return false }
        let chmodResult = Darwin.fchmod(dirFD, 0o700)
        _ = Darwin.close(dirFD)
        guard chmodResult == 0 else { return false }

        applyProtectionAndExcludeFromBackup(to: dirURL)
        return true
    }

    nonisolated private static func applyProtectionAndExcludeFromBackup(to url: URL) {
        var mutableURL = url
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? mutableURL.setResourceValues(values)
        try? FileManager.default.setAttributes(
            [.protectionKey: FileProtectionType.completeUntilFirstUserAuthentication],
            ofItemAtPath: url.path
        )
    }

    nonisolated private static func readFileStateUnlocked(at storageURL: URL, baseRoot: URL) -> FileReadState {
        let dirURL = storageURL.deletingLastPathComponent()
        switch checkDirectories(baseRoot: baseRoot, dirURL: dirURL) {
        case .missing:
            return .missing
        case .symlink:
            return .directorySymlink
        case .temporarilyUnavailable:
            return .temporarilyUnavailable
        case .ok:
            break
        }

        var fd: Int32 = -1
        while true {
            fd = storageURL.path.withCString {
                Darwin.open($0, O_RDONLY | O_NOFOLLOW | O_CLOEXEC | O_NONBLOCK)
            }
            if fd < 0 && Darwin.errno == EINTR { continue }
            break
        }
        if fd < 0 {
            switch Darwin.errno {
            case ENOENT:
                return .missing
            case ELOOP:
                return .leafSymlink
            case EACCES, EPERM:
                return .temporarilyUnavailable
            default:
                return .temporarilyUnavailable
            }
        }
        defer { _ = Darwin.close(fd) }

        var st = stat()
        guard Darwin.fstat(fd, &st) == 0 else {
            return .temporarilyUnavailable
        }
        // FIFO/장치/디렉터리 등 일반 파일이 아닌 대상의 블로킹 및 오작동을 방지한다.
        guard (st.st_mode & S_IFMT) == S_IFREG else {
            return .temporarilyUnavailable
        }

        let maxBytes = SavingsJson.maxPayloadBytes
        var data = Data()
        var buffer = [UInt8](repeating: 0, count: 65_536)
        while data.count <= maxBytes {
            let remaining = (maxBytes + 1) - data.count
            let toRead = min(buffer.count, remaining)
            let bytesRead = buffer.withUnsafeMutableBytes { rawBuffer -> Int in
                guard let base = rawBuffer.baseAddress else { return -1 }
                return Darwin.read(fd, base, toRead)
            }
            if bytesRead < 0 {
                if Darwin.errno == EINTR { continue }
                return .temporarilyUnavailable
            }
            if bytesRead == 0 {
                break
            }
            data.append(buffer, count: bytesRead)
        }

        if data.count > maxBytes {
            return .oversized(Data(data.prefix(maxBytes)))
        }
        if data.isEmpty {
            return .loaded([])
        }
        guard let raw = String(bytes: data, encoding: .utf8),
              let decoded = SavingsJson.decodeOrNil(raw) else {
            return .corrupt(data)
        }
        return .loaded(decoded)
    }

    nonisolated private static func atomicWriteUnlocked(data: Data, to targetURL: URL, baseRoot: URL) -> Bool {
        let dirURL = targetURL.deletingLastPathComponent()
        guard ensureProtectedDirectory(baseRoot: baseRoot, dirURL: dirURL) else {
            return false
        }

        let tmpName = ".\(targetURL.lastPathComponent).tmp-\(UUID().uuidString.lowercased())"
        let tmpURL = dirURL.appendingPathComponent(tmpName, isDirectory: false)
        let fd = tmpURL.path.withCString {
            Darwin.open($0, O_CREAT | O_EXCL | O_WRONLY | O_NOFOLLOW | O_CLOEXEC, 0o600)
        }
        guard fd >= 0 else { return false }

        var fdClosed = false
        var shouldUnlink = true
        defer {
            if !fdClosed {
                _ = Darwin.close(fd)
            }
            if shouldUnlink {
                tmpURL.path.withCString { _ = Darwin.unlink($0) }
            }
        }

        guard Darwin.fchmod(fd, 0o600) == 0 else {
            return false
        }

        let wroteAll = data.withUnsafeBytes { rawBuffer -> Bool in
            guard !rawBuffer.isEmpty else { return true }
            guard let base = rawBuffer.baseAddress else { return false }
            var totalWritten = 0
            while totalWritten < rawBuffer.count {
                let result = Darwin.write(fd, base.advanced(by: totalWritten), rawBuffer.count - totalWritten)
                if result < 0 {
                    if Darwin.errno == EINTR { continue }
                    return false
                }
                if result == 0 {
                    return false
                }
                totalWritten += result
            }
            return true
        }
        guard wroteAll else { return false }
        guard fsyncFD(fd) else { return false }

        fdClosed = true
        guard Darwin.close(fd) == 0 else { return false }

        applyProtectionAndExcludeFromBackup(to: tmpURL)

        let renameResult = tmpURL.path.withCString { src in
            targetURL.path.withCString { dst in
                Darwin.rename(src, dst)
            }
        }
        guard renameResult == 0 else { return false }
        shouldUnlink = false

        let dirFD = dirURL.path.withCString {
            Darwin.open($0, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC)
        }
        if dirFD >= 0 {
            _ = fsyncFD(dirFD)
            _ = Darwin.close(dirFD)
        }
        return true
    }

    nonisolated private static func fsyncFD(_ fd: Int32) -> Bool {
        while true {
            let result = Darwin.fsync(fd)
            if result == 0 { return true }
            if Darwin.errno == EINTR { continue }
            return false
        }
    }
}
