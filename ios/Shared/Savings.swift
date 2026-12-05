import Foundation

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
}

extension Savings {
    init(from decoder: Decoder) throws {
        let values = try decoder.container(keyedBy: CodingKeys.self)
        if values.contains(.id) { id = try values.decode(String.self, forKey: .id) }
        name = try values.decode(String.self, forKey: .name)
        startDate = try values.decode(CalendarDate.self, forKey: .startDate)
        maturityDate = try values.decode(CalendarDate.self, forKey: .maturityDate)
        currentAmount = try values.decode(Int64.self, forKey: .currentAmount)
        currentAmountDate = try values.decode(CalendarDate.self, forKey: .currentAmountDate)
        monthlyAmount = try values.decode(Int64.self, forKey: .monthlyAmount)
        finalAmount = try values.decode(Int64.self, forKey: .finalAmount)
        interestRate = try values.decode(Double.self, forKey: .interestRate)
    }
}

enum SavingsJson {
    static func encode(_ items: [Savings]) -> String {
        guard let data = try? JSONEncoder().encode(items) else { return "" }
        return String(decoding: data, as: UTF8.self)
    }

    static func decode(_ raw: String?) -> [Savings] {
        guard let raw else { return [] }
        return (try? JSONDecoder().decode([Savings].self, from: Data(raw.utf8))) ?? []
    }
}
