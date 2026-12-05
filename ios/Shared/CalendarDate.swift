import Foundation

/// A proleptic Gregorian date. Only the UI converts it to an instant.
struct CalendarDate: Hashable, Comparable, Codable, Sendable {
    let year: Int
    let month: Int
    let day: Int

    init(_ year: Int, _ month: Int, _ day: Int) {
        precondition((1...12).contains(month) && (1...Self.monthLength(year, month)).contains(day))
        self.year = year
        self.month = month
        self.day = day
    }

    private static func monthLength(_ year: Int, _ month: Int) -> Int {
        switch month {
        case 2: return year.isMultiple(of: 4) && (!year.isMultiple(of: 100) || year.isMultiple(of: 400)) ? 29 : 28
        case 4, 6, 9, 11: return 30
        default: return 31
        }
    }

    static func < (lhs: Self, rhs: Self) -> Bool {
        (lhs.year, lhs.month, lhs.day) < (rhs.year, rhs.month, rhs.day)
    }

    func plusMonths(_ months: Int) -> Self {
        let index = year * 12 + month - 1 + months
        let y = (index < 0 ? index - 11 : index) / 12
        let m = index - y * 12 + 1
        return Self(y, m, min(day, Self.monthLength(y, m)))
    }

    // Count days from March 1 of year zero using complete 400-year Gregorian cycles.
    private var ordinal: Int {
        let y = month <= 2 ? year - 1 : year
        let era = (y < 0 ? y - 399 : y) / 400
        let withinEra = y - era * 400
        let m = month + (month > 2 ? -3 : 9)
        return era * 146_097 + withinEra * 365 + withinEra / 4 - withinEra / 100 + (153 * m + 2) / 5 + day - 1
    }

    func days(until date: Self) -> Int { date.ordinal - ordinal }

    init(_ instant: Date, in timeZone: TimeZone) {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        let parts = calendar.dateComponents([.year, .month, .day], from: instant)
        self.init(parts.year!, parts.month!, parts.day!)
    }

    static var today: Self { Self(Date(), in: .current) }

    // The date pickers also use UTC. Even a DST transition cannot move a selection.
    var pickerDate: Date {
        Date(timeIntervalSince1970: Double(Self(1970, 1, 1).days(until: self)) * 86_400 + 43_200)
    }

    var isoString: String {
        let digits = String(abs(year))
        let yearString = (year < 0 ? "-" : year > 9999 ? "+" : "") + String(repeating: "0", count: max(0, 4 - digits.count)) + digits
        return yearString + String(format: "-%02d-%02d", month, day)
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        let raw = try container.decode(String.self)
        let parts = raw.split(separator: "-", omittingEmptySubsequences: false)
        let negative = parts.first?.isEmpty == true
        let fields = parts.dropFirst(negative ? 1 : 0)
        guard fields.count == 3, let y = Int(fields[fields.startIndex]),
              let m = Int(fields[fields.startIndex + 1]), let d = Int(fields[fields.startIndex + 2]),
              (0...999_999_999).contains(y), (1...12).contains(m),
              (1...Self.monthLength(negative ? -y : y, m)).contains(d) else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "Invalid ISO calendar date")
        }
        self.init(negative ? -y : y, m, d)
        guard isoString == raw else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "Expected ISO yyyy-MM-dd")
        }
    }

    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(isoString)
    }
}
