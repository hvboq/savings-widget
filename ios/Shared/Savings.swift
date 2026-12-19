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

    static func isValidID(_ id: String) -> Bool {
        !id.isEmpty &&
            id.utf8.count <= maxIDUTF8Bytes &&
            !id.unicodeScalars.contains(where: { $0.value < 0x20 || $0.value == 0x7F })
    }

    enum CodingKeys: String, CodingKey {
        case id, name, startDate, maturityDate, currentAmount, currentAmountDate
        case monthlyAmount, finalAmount, interestRate
        case type, freeDepositMode, taxType, hasMaturity, monthlyBenefit
    }

    init(from decoder: Decoder) throws {
        let values = try decoder.container(keyedBy: CodingKeys.self)
        if values.contains(.id) { id = try values.decode(String.self, forKey: .id) }
        guard Self.isValidID(id) else {
            throw DecodingError.dataCorruptedError(forKey: .id, in: values, debugDescription: "Invalid savings id")
        }
        name = try values.decode(String.self, forKey: .name)
        startDate = try values.decode(CalendarDate.self, forKey: .startDate)
        maturityDate = try values.decode(CalendarDate.self, forKey: .maturityDate)
        currentAmount = try values.decode(Int64.self, forKey: .currentAmount)
        currentAmountDate = try values.decode(CalendarDate.self, forKey: .currentAmountDate)
        monthlyAmount = try values.decode(Int64.self, forKey: .monthlyAmount)
        finalAmount = try values.decode(Int64.self, forKey: .finalAmount)
        interestRate = try values.decode(Double.self, forKey: .interestRate)
        guard interestRate.isFinite else {
            throw DecodingError.dataCorruptedError(forKey: .interestRate, in: values, debugDescription: "Non-finite interestRate")
        }
        // 알 수 없는 유형·과세안 값(상위 버전 데이터)은 Android coerceInputValues와 같이 기본값으로 읽는다.
        type = (try? values.decodeIfPresent(SavingsType.self, forKey: .type)) ?? .regular
        freeDepositMode = (try? values.decodeIfPresent(FreeDepositMode.self, forKey: .freeDepositMode)) ?? .direct
        taxType = (try? values.decodeIfPresent(TaxType.self, forKey: .taxType)) ?? .standard
        hasMaturity = try values.decodeIfPresent(Bool.self, forKey: .hasMaturity) ?? true
        monthlyBenefit = try values.decodeIfPresent(Int64.self, forKey: .monthlyBenefit) ?? 0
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
    private struct DecodedSavings: Decodable {
        let item: Savings
        let hasID: Bool

        init(from decoder: Decoder) throws {
            hasID = try decoder.container(keyedBy: Savings.CodingKeys.self).contains(.id)
            item = try Savings(from: decoder)
        }
    }

    static func encode(_ items: [Savings]) -> String {
        guard items.allSatisfy({ $0.interestRate.isFinite && Savings.isValidID($0.id) }),
              Set(items.map(\.id)).count == items.count,
              let data = try? JSONEncoder().encode(items) else { return "" }
        return String(decoding: data, as: UTF8.self)
    }

    static func decode(_ raw: String?) -> [Savings] { decodeOrNil(raw) ?? [] }

    /// 저장값이 없거나 비어 있으면 빈 배열, 읽을 수 없으면 nil을 돌려준다.
    static func decodeOrNil(_ raw: String?) -> [Savings]? {
        guard let raw, !raw.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return [] }
        guard let decoded = try? JSONDecoder().decode([DecodedSavings].self, from: Data(raw.utf8)) else { return nil }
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
