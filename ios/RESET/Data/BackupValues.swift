import Foundation

enum BackupDate {
    private static let minimumMilliseconds: Int64 = -62_135_596_800_000
    private static let maximumMilliseconds: Int64 = 253_402_300_799_999
    private static let referenceMilliseconds: Int64 = 978_307_200_000

    static func atStoragePrecision(_ date: Date) throws -> Date {
        let milliseconds = date.timeIntervalSinceReferenceDate * 1_000
        let nearest = milliseconds.rounded()
        // Date's binary representation can place an exact millisecond just below its boundary.
        let rounded = abs(nearest - milliseconds) <= milliseconds.ulp ? nearest : floor(milliseconds)
        guard rounded >= Double(minimumMilliseconds - referenceMilliseconds),
              rounded <= Double(maximumMilliseconds - referenceMilliseconds) else {
            throw TrackerStoreError.invalidInput
        }
        return Date(timeIntervalSinceReferenceDate: rounded / 1_000)
    }

    static func parse(_ text: String) throws -> Date {
        let pattern = #/([0-9]{4})-([0-9]{2})-([0-9]{2})[Tt]([0-9]{2}):([0-9]{2}):([0-9]{2})(?:\.([0-9]{1,9}))?([Zz]|[+-][0-9]{2}:[0-9]{2}(?::[0-9]{2})?)/#
        guard let match = text.wholeMatch(of: pattern),
              let year = Int64(match.1), let month = Int(match.2), let day = Int(match.3),
              let hour = Int64(match.4), let minute = Int64(match.5), let second = Int64(match.6),
              year > 0, (1...12).contains(month), minute < 60, second < 60, hour < 24 else {
            throw TrackerStoreError.invalidBackup
        }

        let leapYear = year.isMultiple(of: 4) && (!year.isMultiple(of: 100) || year.isMultiple(of: 400))
        let monthLengths = [31, leapYear ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31]
        let fraction = match.7 ?? ""
        guard day >= 1, day <= monthLengths[month - 1], fraction.dropFirst(3).allSatisfy({ $0 == "0" }) else {
            throw TrackerStoreError.invalidBackup
        }

        let milliseconds = Int64((String(fraction) + "000").prefix(3)) ?? 0
        let precedingYears = year - 1
        let days = precedingYears * 365 + precedingYears / 4 - precedingYears / 100 + precedingYears / 400
            + Int64(monthLengths.prefix(month - 1).reduce(0, +) + day - 1) - 719_162
        let zoneOffset = try offsetSeconds(match.8)
        let seconds = days * 86_400 + hour * 3_600 + minute * 60 + second - zoneOffset
        let unixMilliseconds = seconds * 1_000 + milliseconds
        guard (minimumMilliseconds...maximumMilliseconds).contains(unixMilliseconds) else {
            throw TrackerStoreError.invalidBackup
        }
        return Date(timeIntervalSinceReferenceDate: Double(unixMilliseconds - referenceMilliseconds) / 1_000)
    }

    private static func offsetSeconds(_ offset: Substring) throws -> Int64 {
        if offset == "Z" || offset == "z" { return 0 }
        let parts = offset.dropFirst().split(separator: ":").compactMap { Int64($0) }
        let hour = parts[0]
        let minute = parts[1]
        let second = parts.count == 3 ? parts[2] : 0
        let total = hour * 3_600 + minute * 60 + second
        guard minute < 60, second < 60, total <= 18 * 3_600 else {
            throw TrackerStoreError.invalidBackup
        }
        return offset.first == "-" ? -total : total
    }

    static func format(_ date: Date) -> String {
        let unixMilliseconds = Int64((date.timeIntervalSinceReferenceDate * 1_000).rounded()) + referenceMilliseconds
        let milliseconds = (unixMilliseconds % 1_000 + 1_000) % 1_000
        var utcSeconds = time_t((unixMilliseconds - milliseconds) / 1_000)
        var parts = tm()
        gmtime_r(&utcSeconds, &parts)
        let whole = String(
            format: "%04d-%02d-%02dT%02d:%02d:%02d", parts.tm_year + 1_900, parts.tm_mon + 1,
            parts.tm_mday, parts.tm_hour, parts.tm_min, parts.tm_sec
        )
        let fraction = milliseconds == 0 ? "" : String(format: ".%03d", Int32(milliseconds))
        return whole + fraction + "Z"
    }
}

struct BackupDecimal: Codable, Equatable {
    private let text: String
    let value: Decimal

    init(_ value: Decimal) {
        self.value = value
        // Use the exponent explicitly so large, negative-scale Android values stay representable.
        if value.exponent > 0 {
            let sign = value.sign == .minus ? "-" : ""
            let exponent = min(value.exponent, 8)
            let zeros = String(repeating: "0", count: value.exponent - exponent)
            text = "\(sign)\(value.significand)\(zeros)E+\(exponent)"
        } else {
            text = value.description
        }
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        let text = try container.decode(String.self)
        guard Self.isValid(text), let value = Decimal(string: text, locale: Locale(identifier: "en_US_POSIX")) else {
            throw TrackerStoreError.invalidBackup
        }
        self.text = text
        self.value = value
    }

    func encode(to encoder: Encoder) throws {
        guard Self.isValid(text) else { throw TrackerStoreError.invalidInput }
        var container = encoder.singleValueContainer()
        try container.encode(text)
    }

    static func isValid(_ value: Decimal) -> Bool {
        isValid(Self(value).text)
    }

    private static func isValid(_ text: String) -> Bool {
        let pattern = #/([+-]?)([0-9]*)(?:\.([0-9]*))?(?:[eE]([+-]?[0-9]+))?/#
        guard let match = text.wholeMatch(of: pattern) else { return false }
        let fraction = match.3 ?? ""
        let digits = String(match.2) + fraction
        guard !digits.isEmpty, let exponent = Int(match.4 ?? "0"), (-12...text.utf8.count + 8).contains(exponent) else {
            return false
        }
        let precision = max(1, digits.drop(while: { $0 == "0" }).count)
        let scale = fraction.count - exponent
        return (match.1 != "-" || digits.allSatisfy { $0 == "0" }) && precision <= 32 && (-8...12).contains(scale)
    }
}

struct BackupDuration: Codable, Equatable {
    private let text: String
    let value: TimeInterval

    init(_ value: TimeInterval) {
        self.value = value
        if Self.isValid(value) {
            let nanoseconds = Int64((value * 1_000_000_000).rounded())
            let wholeSeconds = nanoseconds / 1_000_000_000
            let fraction = String(format: "%09lld", nanoseconds % 1_000_000_000)
            let significant = String(fraction.reversed().drop(while: { $0 == "0" }).reversed())
            text = significant.isEmpty ? "PT\(wholeSeconds)S" : "PT\(wholeSeconds).\(significant)S"
        } else {
            text = ""
        }
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        let text = try container.decode(String.self)
        let pattern = #/\+?P(?:([0-9]+)D)?(?:T(?:([0-9]+)H)?(?:([0-9]+)M)?(?:([0-9]+)(?:[.,]([0-9]{1,9}))?S)?)?/#
        guard let match = text.uppercased().wholeMatch(of: pattern),
              match.1 != nil || match.2 != nil || match.3 != nil || match.4 != nil,
              !text.uppercased().hasSuffix("T"),
              let days = Double(match.1 ?? "0"), let hours = Double(match.2 ?? "0"),
              let minutes = Double(match.3 ?? "0"),
              let seconds = Double("\(match.4 ?? "0").\(match.5 ?? "0")") else {
            throw TrackerStoreError.invalidBackup
        }
        let value = days * 86_400 + hours * 3_600 + minutes * 60 + seconds
        guard Self.isValid(value) else { throw TrackerStoreError.invalidBackup }
        self.text = text
        self.value = value
    }

    func encode(to encoder: Encoder) throws {
        guard Self.isValid(value) else { throw TrackerStoreError.invalidInput }
        var container = encoder.singleValueContainer()
        try container.encode(text)
    }

    static func isValid(_ seconds: TimeInterval) -> Bool {
        (0...86_400).contains(seconds)
    }
}
