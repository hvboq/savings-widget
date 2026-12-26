import Foundation

enum SavingsType: String, CaseIterable, Codable, Sendable, Identifiable {
    case regular = "regular"
    case free = "free"
    case deposit = "deposit"
    case housing = "housing"
    case youth = "youth"

    var id: Self { self }

    var title: String {
        switch self {
        case .regular: "정기적금"
        case .free: "자유적금"
        case .deposit: "정기예금"
        case .housing: "주택청약"
        case .youth: "청년·정책적금"
        }
    }

    var shortTitle: String {
        switch self {
        case .regular: "정기적금"
        case .free: "자유적금"
        case .deposit: "정기예금"
        case .housing: "주택청약"
        case .youth: "청년·정책"
        }
    }
}

enum FreeDepositMode: String, CaseIterable, Codable, Sendable, Identifiable {
    case direct = "direct"
    case scheduled = "scheduled"

    var id: Self { self }

    var title: String {
        switch self {
        case .direct: "직접 입력"
        case .scheduled: "정기적금 방식"
        }
    }
}

enum TaxType: String, CaseIterable, Codable, Sendable, Identifiable {
    case standard = "standard"
    case preferential = "preferential"
    case exempt = "exempt"
    case skipped = "skipped"

    var id: Self { self }

    var shortTitle: String {
        switch self {
        case .standard: "일반"
        case .preferential: "세금우대"
        case .exempt: "비과세"
        case .skipped: "스킵"
        }
    }

    var title: String {
        switch self {
        case .standard: "일반과세 (15.4%)"
        case .preferential: "세금우대 (9.5%)"
        case .exempt: "비과세 (0%)"
        case .skipped: "선택 안 함"
        }
    }

    var effectiveTaxRate: Double {
        switch self {
        case .standard: SavingsCalculator.INTEREST_TAX_RATE
        case .preferential: SavingsCalculator.PREFERENTIAL_TAX_RATE
        case .exempt, .skipped: 0.0
        }
    }

    var isSkipped: Bool { self == .skipped }
}

struct Savings: Identifiable, Equatable, Codable, Sendable {
    var id = UUID().uuidString.lowercased()
    var name: String
    var startDate: CalendarDate
    var maturityDate: CalendarDate
    var currentAmount: Int64
    var currentAmountDate: CalendarDate
    var monthlyAmount: Int64
    var finalAmount: Int64
    var interestRate: Double
    var type: SavingsType = .regular
    var freeDepositMode: FreeDepositMode = .direct
    var taxType: TaxType = .standard
    var hasMaturity: Bool = true
    var monthlyBenefit: Int64 = 0

    var isOpenEnded: Bool { type == .housing && !hasMaturity }

    var hasValidMonetaryAmounts: Bool {
        currentAmount >= 0 && monthlyAmount >= 0 && finalAmount >= 0 && monthlyBenefit >= 0
    }

    var usesAutoMonthlyAccrual: Bool {
        switch type {
        case .deposit: false
        case .free: freeDepositMode == .scheduled
        case .regular, .housing, .youth: true
        }
    }
}

extension Savings {
    static let maxIDUTF8Bytes = 128

    static func isDisallowedControlOrBidiScalar(_ scalar: Unicode.Scalar) -> Bool {
        let value = scalar.value
        return value < 0x20 ||
            (0x7F...0x9F).contains(value) ||
            value == 0x061C ||
            value == 0x200E ||
            value == 0x200F ||
            (0x2028...0x202E).contains(value) ||
            (0x2066...0x2069).contains(value)
    }

    static func stripControlAndBidi(_ text: String) -> String {
        String(String.UnicodeScalarView(text.unicodeScalars.filter { !isDisallowedControlOrBidiScalar($0) }))
    }

    static func sanitizeDisplayText(_ text: String) -> String {
        stripControlAndBidi(text).trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func isValidID(_ id: String) -> Bool {
        !id.isEmpty &&
            id.utf8.count <= maxIDUTF8Bytes &&
            !id.unicodeScalars.contains(where: isDisallowedControlOrBidiScalar)
    }

    enum CodingKeys: String, CodingKey {
        case id, name, startDate, maturityDate, currentAmount, currentAmountDate
        case monthlyAmount, finalAmount, interestRate
        case type, freeDepositMode, taxType, hasMaturity, monthlyBenefit
    }

    init(from decoder: Decoder) throws {
        let values = try decoder.container(keyedBy: CodingKeys.self)
        // "id": null은 Android coerceInputValues와 동일하게 누락된 ID로 취급해 결정적 UUID를 부여한다.
        if let decodedID = try values.decodeIfPresent(String.self, forKey: .id) {
            id = decodedID
        }
        guard Self.isValidID(id) else {
            throw DecodingError.dataCorruptedError(forKey: .id, in: values, debugDescription: "Invalid savings id")
        }
        name = Self.stripControlAndBidi(try values.decode(String.self, forKey: .name))
        startDate = try values.decode(CalendarDate.self, forKey: .startDate)
        maturityDate = try values.decode(CalendarDate.self, forKey: .maturityDate)
        currentAmount = try values.decode(Int64.self, forKey: .currentAmount)
        guard currentAmount >= 0 else {
            throw DecodingError.dataCorruptedError(forKey: .currentAmount, in: values, debugDescription: "Invalid currentAmount")
        }
        currentAmountDate = try values.decode(CalendarDate.self, forKey: .currentAmountDate)
        monthlyAmount = try values.decode(Int64.self, forKey: .monthlyAmount)
        guard monthlyAmount >= 0 else {
            throw DecodingError.dataCorruptedError(forKey: .monthlyAmount, in: values, debugDescription: "Invalid monthlyAmount")
        }
        finalAmount = try values.decode(Int64.self, forKey: .finalAmount)
        guard finalAmount >= 0 else {
            throw DecodingError.dataCorruptedError(forKey: .finalAmount, in: values, debugDescription: "Invalid finalAmount")
        }
        interestRate = try values.decode(Double.self, forKey: .interestRate)
        guard interestRate.isFinite, interestRate >= 0 else {
            throw DecodingError.dataCorruptedError(forKey: .interestRate, in: values, debugDescription: "Invalid interestRate")
        }
        // 알 수 없는 유형·과세안 문자열(상위 버전 데이터) 및 null은 Android coerceInputValues와 같이 기본값으로 읽고,
        // 비문자열 타입 불일치(숫자·불리언·배열·객체)는 손상 데이터(DecodingError.typeMismatch)로 거부한다.
        type = try Self.decodeEnumOrDefault(SavingsType.self, from: values, forKey: .type, default: .regular)
        freeDepositMode = try Self.decodeEnumOrDefault(FreeDepositMode.self, from: values, forKey: .freeDepositMode, default: .direct)
        taxType = try Self.decodeEnumOrDefault(TaxType.self, from: values, forKey: .taxType, default: .standard)
        hasMaturity = try values.decodeIfPresent(Bool.self, forKey: .hasMaturity) ?? true
        monthlyBenefit = try values.decodeIfPresent(Int64.self, forKey: .monthlyBenefit) ?? 0
        guard monthlyBenefit >= 0 else {
            throw DecodingError.dataCorruptedError(forKey: .monthlyBenefit, in: values, debugDescription: "Invalid monthlyBenefit")
        }
    }

    private static func decodeEnumOrDefault<T: RawRepresentable & Decodable>(
        _ type: T.Type,
        from values: KeyedDecodingContainer<CodingKeys>,
        forKey key: CodingKeys,
        default defaultValue: T
    ) throws -> T where T.RawValue == String {
        guard values.contains(key) else { return defaultValue }
        if try values.decodeNil(forKey: key) { return defaultValue }
        let raw = try values.decode(String.self, forKey: key)
        return T(rawValue: raw) ?? defaultValue
    }

    func encode(to encoder: Encoder) throws {
        var container = encoder.container(keyedBy: CodingKeys.self)
        try container.encode(id, forKey: .id)
        try container.encode(name, forKey: .name)
        try container.encode(startDate, forKey: .startDate)
        try container.encode(maturityDate, forKey: .maturityDate)
        try container.encode(currentAmount, forKey: .currentAmount)
        try container.encode(currentAmountDate, forKey: .currentAmountDate)
        try container.encode(monthlyAmount, forKey: .monthlyAmount)
        try container.encode(finalAmount, forKey: .finalAmount)
        try container.encode(interestRate, forKey: .interestRate)
        if type != .regular { try container.encode(type, forKey: .type) }
        if freeDepositMode != .direct { try container.encode(freeDepositMode, forKey: .freeDepositMode) }
        if taxType != .standard { try container.encode(taxType, forKey: .taxType) }
        if !hasMaturity { try container.encode(hasMaturity, forKey: .hasMaturity) }
        if monthlyBenefit != 0 { try container.encode(monthlyBenefit, forKey: .monthlyBenefit) }
    }
}

enum SavingsJson {
    static let maxItemCount = 1_000
    static let maxPayloadBytes = 1_048_576
    static let maxNestingDepth = 16

    private struct DecodedSavings: Decodable {
        let item: Savings
        let hasID: Bool

        init(from decoder: Decoder) throws {
            let container = try decoder.container(keyedBy: Savings.CodingKeys.self)
            hasID = (try? container.decodeNil(forKey: .id)) == false
            item = try Savings(from: decoder)
        }
    }

    /// 파싱 전에 JSON 중첩 깊이, 최상위 배열, 괄호 정합성 및 각 적금 객체 내 중복 키를 선형 스캔으로 검증한다.
    static func validateJsonStructure(_ raw: String, maxDepth: Int = maxNestingDepth) -> Bool {
        let bytes = Array(raw.utf8)
        let n = bytes.count
        var i = 0
        func isWs(_ b: UInt8) -> Bool { b == 0x20 || b == 0x09 || b == 0x0D || b == 0x0A }
        while i < n && isWs(bytes[i]) { i += 1 }
        guard i < n && bytes[i] == 0x5B else { return false } // '['

        var isObjectAtDepth = [Bool](repeating: false, count: maxDepth + 1)
        var depth = 0
        var finished = false
        var inDepth2Object = false
        var expectingKey = false
        var awaitingValueAfterComma = false
        var seenKeys = Set<String>()

        while i < n {
            let b = bytes[i]
            if finished {
                guard isWs(b) else { return false }
                i += 1
                continue
            }
            switch b {
            case 0x22: // '"'
                awaitingValueAfterComma = false
                let readKey = inDepth2Object && depth == 2 && expectingKey
                var keyBytes: [UInt8] = []
                i += 1
                var closed = false
                while i < n {
                    let ch = bytes[i]
                    if ch == 0x5C { // '\\'
                        i += 1
                        guard i < n else { return false }
                        let esc = bytes[i]
                        if esc == 0x75 { // 'u'
                            guard i + 4 < n, let u1 = parseHex4(bytes, start: i + 1) else { return false }
                            i += 5
                            if (0xD800...0xDBFF).contains(u1) {
                                guard i + 5 < n, bytes[i] == 0x5C, bytes[i + 1] == 0x75,
                                      let u2 = parseHex4(bytes, start: i + 2),
                                      (0xDC00...0xDFFF).contains(u2) else { return false }
                                i += 6
                                if readKey {
                                    let scalarValue = 0x10000 + ((UInt32(u1 - 0xD800) << 10) | UInt32(u2 - 0xDC00))
                                    guard let scalar = Unicode.Scalar(scalarValue) else { return false }
                                    keyBytes.append(contentsOf: String(scalar).utf8)
                                }
                            } else if (0xDC00...0xDFFF).contains(u1) {
                                return false
                            } else if readKey {
                                guard let scalar = Unicode.Scalar(u1) else { return false }
                                keyBytes.append(contentsOf: String(scalar).utf8)
                            }
                        } else {
                            let unescaped: UInt8
                            switch esc {
                            case 0x22: unescaped = 0x22
                            case 0x5C: unescaped = 0x5C
                            case 0x2F: unescaped = 0x2F
                            case 0x62: unescaped = 0x08
                            case 0x66: unescaped = 0x0C
                            case 0x6E: unescaped = 0x0A
                            case 0x72: unescaped = 0x0D
                            case 0x74: unescaped = 0x09
                            default: return false
                            }
                            if readKey { keyBytes.append(unescaped) }
                            i += 1
                        }
                    } else if ch == 0x22 {
                        closed = true
                        i += 1
                        break
                    } else if ch < 0x20 {
                        return false
                    } else {
                        if readKey { keyBytes.append(ch) }
                        i += 1
                    }
                }
                guard closed else { return false }
                if readKey {
                    guard let key = String(bytes: keyBytes, encoding: .utf8),
                          seenKeys.insert(key).inserted else { return false }
                    expectingKey = false
                }
            case 0x7B, 0x5B: // '{', '['
                awaitingValueAfterComma = false
                depth += 1
                guard depth <= maxDepth else { return false }
                let isObject = b == 0x7B
                isObjectAtDepth[depth] = isObject
                if depth == 2 && isObject {
                    inDepth2Object = true
                    expectingKey = true
                    seenKeys.removeAll(keepingCapacity: true)
                }
                i += 1
            case 0x7D, 0x5D: // '}', ']'
                guard !awaitingValueAfterComma, depth > 0, isObjectAtDepth[depth] == (b == 0x7D) else { return false }
                if depth == 2 && b == 0x7D {
                    inDepth2Object = false
                    expectingKey = false
                    seenKeys.removeAll(keepingCapacity: true)
                }
                depth -= 1
                if depth == 0 { finished = true }
                i += 1
            case 0x2C: // ','
                guard !awaitingValueAfterComma else { return false }
                awaitingValueAfterComma = true
                if inDepth2Object && depth == 2 {
                    expectingKey = true
                }
                i += 1
            default:
                if !isWs(b) {
                    awaitingValueAfterComma = false
                }
                i += 1
            }
        }
        return finished && depth == 0
    }

    private static func parseHex4(_ bytes: [UInt8], start: Int) -> UInt16? {
        var acc: UInt16 = 0
        for offset in 0..<4 {
            let c = bytes[start + offset]
            let digit: UInt16
            switch c {
            case 0x30...0x39: digit = UInt16(c - 0x30)
            case 0x61...0x66: digit = UInt16(c - 0x61 + 10)
            case 0x41...0x46: digit = UInt16(c - 0x41 + 10)
            default: return nil
            }
            acc = (acc << 4) | digit
        }
        return acc
    }

    private static func isJsonWhitespace(_ byte: UInt8) -> Bool {
        byte == 0x20 || byte == 0x09 || byte == 0x0D || byte == 0x0A
    }

    static func encode(_ items: [Savings]) -> String {
        guard items.count <= maxItemCount,
              items.allSatisfy({
                  $0.hasValidMonetaryAmounts &&
                  $0.interestRate.isFinite &&
                  $0.interestRate >= 0 &&
                  Savings.isValidID($0.id)
              }),
              Set(items.map(\.id)).count == items.count else { return "" }
        let sanitized = items.map { item -> Savings in
            let cleanName = Savings.stripControlAndBidi(item.name)
            guard cleanName != item.name else { return item }
            var copy = item
            copy.name = cleanName
            return copy
        }
        guard let data = try? JSONEncoder().encode(sanitized),
              data.count <= maxPayloadBytes else { return "" }
        return String(decoding: data, as: UTF8.self)
    }

    static func decode(_ raw: String?) -> [Savings] { decodeOrNil(raw) ?? [] }

    /// 저장값이 없거나 비어 있으면 빈 배열, 읽을 수 없으면 nil을 돌려준다.
    static func decodeOrNil(_ raw: String?) -> [Savings]? {
        guard let raw else { return [] }
        // RFC 8259 JSON 공백(SP/HTAB/CR/LF)만으로 빈 문자열을 판정해 비-JSON 공백 문자를 손상으로 거부한다.
        if raw.utf8.allSatisfy(isJsonWhitespace) { return [] }
        guard raw.utf8.count <= maxPayloadBytes, validateJsonStructure(raw) else { return nil }
        guard let decoded = try? JSONDecoder().decode([DecodedSavings].self, from: Data(raw.utf8)),
              decoded.count <= maxItemCount else { return nil }
        let explicit = decoded.filter(\.hasID).map(\.item.id)
        var usedIDs = Set(explicit)
        guard usedIDs.count == explicit.count else { return nil }
        // 첫 저장에서 ID가 기록되기 전까지 같은 순서의 읽기마다 동일한 ID를 사용한다.
        return decoded.enumerated().map { index, entry in
            var item = entry.item
            if !entry.hasID {
                var candidate = UInt64(index)
                repeat {
                    item.id = String(format: "00000000-0000-4000-8000-%012llx", candidate)
                    candidate += 1
                } while !usedIDs.insert(item.id).inserted
            }
            return item
        }
    }
}
