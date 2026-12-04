import SwiftUI

enum ResetColor {
    static let background = adaptive(lighter: 0xF5F4ED, darker: 0x101B17)
    static let card = adaptive(lighter: 0xFCFBF5, darker: 0x17251F)
    static let border = adaptive(lighter: 0xD9E1D6, darker: 0x34493E)
    static let accent = adaptive(lighter: 0x0D5946, darker: 0xA2E8D0)
    static let mint = color(0xA2E8D0)
    static let heroInk = color(0xF4FBF6)
    static let heroMuted = color(0xBDD4C9)
    static let hero = LinearGradient(
        colors: [color(0x173B31), color(0x122923), color(0x244C3D)],
        startPoint: .topLeading, endPoint: .bottomTrailing
    )

    static func color(_ hex: UInt32) -> Color { Color(uiColor: rgb(hex)) }

    static func swatch(_ value: String) -> Color {
        color(UInt32(value.dropFirst(), radix: 16) ?? 0x087A68)
    }

    static func trackerAccent(_ value: String) -> Color {
        let hex = UInt32(value.dropFirst(), radix: 16) ?? 0x087A68
        return Color(uiColor: UIColor { traits in
            let dark = traits.userInterfaceStyle == .dark
            let surface = luminance(dark ? 0x17251F : 0xFCFBF5)
            var channels = components(hex)
            let target = dark ? 1.0 : 0.0
            for _ in 0..<12 {
                let ink = luminance(channels)
                if (max(ink, surface) + 0.05) / (min(ink, surface) + 0.05) >= 4.5 { break }
                channels = channels.map { $0 + (target - $0) * 0.18 }
            }
            return UIColor(red: channels[0], green: channels[1], blue: channels[2], alpha: 1)
        })
    }

    private static func adaptive(lighter: UInt32, darker: UInt32) -> Color {
        Color(uiColor: UIColor { rgb($0.userInterfaceStyle == .dark ? darker : lighter) })
    }

    private static func rgb(_ hex: UInt32) -> UIColor {
        let channels = components(hex)
        return UIColor(red: channels[0], green: channels[1], blue: channels[2], alpha: 1)
    }

    private static func components(_ hex: UInt32) -> [Double] {
        [16, 8, 0].map { Double((hex >> $0) & 255) / 255 }
    }

    private static func luminance(_ hex: UInt32) -> Double { luminance(components(hex)) }

    private static func luminance(_ channels: [Double]) -> Double {
        zip(channels, [0.2126, 0.7152, 0.0722]).reduce(0) { result, channel in
            let (value, coefficient) = channel
            let linear = value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4)
            return result + linear * coefficient
        }
    }
}

extension View {
    func resetCard(padding: CGFloat = 17) -> some View {
        self.padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(ResetColor.card, in: RoundedRectangle(cornerRadius: 23))
            .overlay {
                RoundedRectangle(cornerRadius: 23).strokeBorder(ResetColor.border)
            }
    }

    func dataErrorAlert(_ isPresented: Binding<Bool>) -> some View {
        alert("data_error", isPresented: isPresented) {
            Button("tracker_dialog_ok", role: .cancel) {}
        }
    }
}

struct ResetScroll<Content: View>: View {
    @ViewBuilder var content: Content

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 14) { content }
                .frame(maxWidth: 700)
                .padding(.horizontal, 18)
                .padding(.vertical, 16)
                .frame(maxWidth: .infinity)
        }
        .background(ResetColor.background)
    }
}

struct TrackerBadge: View {
    let tracker: Tracker

    var body: some View {
        let accent = ResetColor.trackerAccent(tracker.color)
        Image(systemName: tracker.symbol)
            .font(.body.weight(.medium))
            .foregroundStyle(accent)
            .frame(width: 40, height: 40)
            .background(accent.opacity(0.13), in: RoundedRectangle(cornerRadius: 13))
            .accessibilityHidden(true)
    }
}

extension Category {
    var label: String { L10n.text("tracker_cat_\(iconKey)") }

    var iconKey: String { self == .socialMedia ? "social" : rawValue.lowercased() }

    var defaultColor: String {
        switch self {
        case .nicotine: return "#087A68"
        case .alcohol: return "#3269BA"
        case .cannabis: return "#7655A9"
        case .caffeine: return "#B0503A"
        case .sugar: return "#A16618"
        case .socialMedia: return "#984C77"
        case .gambling: return "#566C35"
        case .custom: return "#455976"
        }
    }

    var symbol: String {
        switch self {
        case .nicotine: return "lungs"
        case .alcohol: return "wineglass"
        case .cannabis: return "leaf"
        case .caffeine: return "cup.and.saucer"
        case .sugar: return "cube"
        case .socialMedia: return "bubble.left.and.bubble.right"
        case .gambling: return "dice"
        case .custom: return "sparkle"
        }
    }
}

extension Tracker {
    var symbol: String {
        Category.allCases.first(where: { $0.iconKey == icon })?.symbol ?? category.symbol
    }
}

extension RecoveryArea {
    var symbol: String {
        switch self {
        case .body: return "heart"
        case .brain: return "brain"
        case .mind: return "sparkle"
        }
    }

    var accent: Color {
        switch self {
        case .body: return ResetColor.trackerAccent("#B0503A")
        case .brain: return ResetColor.trackerAccent("#7655A9")
        case .mind: return ResetColor.trackerAccent("#3269BA")
        }
    }
}

enum TrackerFormat {
    static func elapsed(_ seconds: Int64, showSeconds: Bool = false) -> String {
        let days = seconds / 86_400
        let hours = seconds / 3_600 % 24
        let minutes = seconds / 60 % 60
        let base = days > 0 ? L10n.text("elapsed_compact", days, hours, minutes)
            : L10n.text("elapsed_compact_hours", hours, minutes)
        return showSeconds ? L10n.text("elapsed_with_seconds", base, seconds % 60) : base
    }

    static func duration(_ seconds: Int64) -> String {
        let units: [(Int64, String)] = [
            (31_536_000, "tracker_years"), (86_400, "tracker_days"), (3_600, "tracker_hours"),
            (60, "tracker_minutes"), (1, "tracker_seconds")
        ]
        let unit = units.first { seconds >= $0.0 && seconds.isMultiple(of: $0.0) }
        return L10n.text(unit?.1 ?? "tracker_seconds", Int(seconds / (unit?.0 ?? 1)))
    }

    static func milestone(_ milestone: Milestone) -> String {
        milestone.title.isEmpty ? duration(milestone.durationSeconds) : milestone.title
    }

    static func remaining(_ seconds: Int64) -> String {
        let limit = max(0, seconds)
        if limit >= 86_400 { return L10n.text("tracker_days_hours", limit / 86_400, limit / 3_600 % 24) }
        if limit >= 3_600 { return L10n.text("tracker_hours_mins", limit / 3_600, limit / 60 % 60) }
        if limit >= 60 { return L10n.text("tracker_mins", limit / 60) }
        return L10n.text("tracker_seconds", Int(limit))
    }

    static func money(_ amount: Decimal, currency: String) -> String {
        amount.formatted(.currency(code: currency))
    }

    static func consumption(_ amount: Double, unit: String?) -> String {
        let formatted = amount.formatted(.number.precision(.fractionLength(0...1)))
        return [formatted, unit].compactMap { $0 }.joined(separator: " ")
    }

    static func date(_ date: Date) -> String { date.formatted(date: .abbreviated, time: .shortened) }
}

struct AlcoholWithdrawalNotice: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("tracker_withdrawal_title", systemImage: "exclamationmark.triangle")
                .font(.headline)
                .accessibilityAddTraits(.isHeader)
            Text("tracker_withdrawal_body").font(.callout)
            if let source = URL(string: L10n.text("tracker_withdrawal_source_url")) {
                Link("tracker_withdrawal_source", destination: source)
                    .font(.callout.weight(.medium))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
