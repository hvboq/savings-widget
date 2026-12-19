import Foundation

/// A proleptic Gregorian date. Only the UI converts it to an instant.
struct CalendarDate: Hashable, Comparable, Codable, Sendable {
    static let minYear = -999_999_999
    static let maxYear = 999_999_999
    static let minDate = CalendarDate(minYear, 1, 1)
    static let maxDate = CalendarDate(maxYear, 12, 31)

    let year: Int
    let month: Int
    let day: Int

    init(_ year: Int, _ month: Int, _ day: Int) {
        precondition((Self.minYear...Self.maxYear).contains(year) &&
                     (1...12).contains(month) &&
                     (1...Self.monthLength(year, month)).contains(day))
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

    func addingMonthsIfValid(_ months: Int) -> Self? {
        let (yearMonths, mulOverflow) = year.multipliedReportingOverflow(by: 12)
        guard !mulOverflow else { return nil }
        let (baseIndex, baseOverflow) = yearMonths.addingReportingOverflow(month - 1)
        guard !baseOverflow else { return nil }
        let (index, addOverflow) = baseIndex.addingReportingOverflow(months)
        guard !addOverflow else { return nil }
        let adjusted: Int
        if index < 0 {
            let (shifted, subOverflow) = index.subtractingReportingOverflow(11)
            guard !subOverflow else { return nil }
            adjusted = shifted
        } else {
            adjusted = index
        }
        let y = adjusted / 12
        guard (Self.minYear...Self.maxYear).contains(y) else { return nil }
        let m = index - y * 12 + 1
        return Self(y, m, min(day, Self.monthLength(y, m)))
    }

    func plusMonths(_ months: Int) -> Self {
        if let valid = addingMonthsIfValid(months) {
            return valid
        }
        return months >= 0 ? Self.maxDate : Self.minDate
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

    func plusDays(_ days: Int) -> Self {
        let (rawZ, overflow) = ordinal.addingReportingOverflow(days)
        let minOrdinal = Self.minDate.ordinal
        let maxOrdinal = Self.maxDate.ordinal
        let z: Int
        if overflow {
            z = days >= 0 ? maxOrdinal : minOrdinal
        } else {
            z = min(max(rawZ, minOrdinal), maxOrdinal)
        }
        let era = (z >= 0 ? z : z - 146_096) / 146_097
        let doe = z - era * 146_097
        let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146_096) / 365
        let doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        let mp = (5 * doy + 2) / 153
        let day = doy - (153 * mp + 2) / 5 + 1
        let month = mp + (mp < 10 ? 3 : -9)
        let year = yoe + era * 400 + (month <= 2 ? 1 : 0)
        return Self(year, month, day)
    }

    init(_ instant: Date, in timeZone: TimeZone) {
        let epochSeconds = instant.timeIntervalSince1970
        guard instant.timeIntervalSinceReferenceDate.isFinite, epochSeconds.isFinite else {
            self.init(1970, 1, 1)
            return
        }
        let localSeconds = epochSeconds + Double(timeZone.secondsFromGMT(for: instant))
        guard localSeconds.isFinite else {
            self.init(1970, 1, 1)
            return
        }
        let dayDouble = floor(localSeconds / 86_400.0)
        // ISO 연도 범위(±999,999,999년) 밖이거나 정수 변환 불가 시 안전하게 폴백한다.
        guard dayDouble >= -365_242_500_000.0, dayDouble <= 365_242_500_000.0 else {
            self.init(1970, 1, 1)
            return
        }
        // proleptic Gregorian(ISO 8601) 역산: BCE·1582년 이전 날짜도 율리우스력 보정 없이 정확히 복원한다.
        let z = Int(dayDouble) + 719_468
        let era = (z >= 0 ? z : z - 146_096) / 146_097
        let doe = z - era * 146_097
        let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146_096) / 365
        let doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        let mp = (5 * doy + 2) / 153
        let day = doy - (153 * mp + 2) / 5 + 1
        let month = mp + (mp < 10 ? 3 : -9)
        let year = yoe + era * 400 + (month <= 2 ? 1 : 0)
        guard (-999_999_999...999_999_999).contains(year),
              (1...12).contains(month),
              (1...Self.monthLength(year, month)).contains(day) else {
            self.init(1970, 1, 1)
            return
        }
        self.init(year, month, day)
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
