import Foundation

enum Format {
    static let us = Locale(identifier: "en_US")

    static func grouped(_ value: Int64) -> String { value.formatted(.number.locale(us)) }
    static func won(_ amount: Int64) -> String { grouped(amount) + "원" }

    static func compactWon(_ amount: Int64) -> String {
        amount >= 10_000 && amount.isMultiple(of: 10_000) ? grouped(amount / 10_000) + "만원" : won(amount)
    }

    static func koreanUnits(_ amount: Int64) -> String {
        guard amount != 0 else { return "0원" }
        // Kotlin abs(Long.MIN_VALUE) overflows, leaving all three positive units empty.
        guard amount != .min else { return "-원" }
        let value = abs(amount)
        let eok = value / 100_000_000
        let man = (value / 10_000) % 10_000
        let remainder = value % 10_000
        var parts: [String] = []
        if eok > 0 { parts.append(grouped(eok) + "억") }
        if man > 0 { parts.append(grouped(man) + "만") }
        if remainder > 0 { parts.append(grouped(remainder)) }
        return (amount < 0 ? "-" : "") + parts.joined(separator: " ") + "원"
    }

    static func rateNumber(_ number: Double) -> String {
        guard number.isFinite else { return "" }
        // Match BigDecimal.valueOf: use the printed decimal, including for ties like 1.005.
        let raw = String(number)
        if abs(number) < 0.005 { return "0" }
        if abs(number) >= 1e18 {
            let parts = raw.lowercased().split(separator: "e")
            if parts.count == 2, let exponent = Int(parts[1]) {
                let mantissa = parts[0].split(separator: ".")
                let fraction = mantissa.count > 1 ? String(mantissa[1]) : ""
                return String(mantissa[0]) + fraction + String(repeating: "0", count: exponent - fraction.count)
            }
        }
        guard var decimal = Decimal(string: raw, locale: us) else { return raw }
        var rounded = Decimal()
        NSDecimalRound(&rounded, &decimal, 2, .plain)
        return NSDecimalNumber(decimal: rounded).stringValue
    }

    static func rate(_ value: Double) -> String { rateNumber(value) + "%" }
    static func percent(_ progress: Double) -> String {
        let value = floor(progress * 100 + 1e-9)
        return "\(Int32(value.isNaN ? 0 : min(max(value, Double(Int32.min)), Double(Int32.max))))%"
    }

    static func dDay(_ days: Int) -> String { days > 0 ? "D-\(days)" : days == 0 ? "D-Day" : "만기" }
    static func shortDate(_ date: CalendarDate) -> String { "\(date.month)/\(date.day)" }
    static func fullDate(_ date: CalendarDate) -> String { String(format: "%04ld.%02ld.%02ld", date.year, date.month, date.day) }
}
