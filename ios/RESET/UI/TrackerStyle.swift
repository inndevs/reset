import SwiftUI

enum ResetColor {
    static let background = adaptive(lighter: 0xF5F4ED, darker: 0x101B17)
    static let card = adaptive(lighter: 0xFCFBF5, darker: 0x17251F)
    static let border = adaptive(lighter: 0xD9E1D6, darker: 0x34493E)
    static let accent = adaptive(lighter: 0x0D5946, darker: 0xA2E8D0)
    static let mint = color(0xA2E8D0)
    static let heroInk = color(0xF4FBF6)
    static let heroMuted = color(0xBDD4C9)
    static let heroSurface = color(0x122923)
    static let heroNight = color(0x0D1F1A)
    static let heroRidgeFar = color(0x1A4034)
    static let heroRidgeNear = color(0x0F241E)
    /// The one warm colour: Rilo's cheeks, the backdrop glow and celebration motes, never UI chrome.
    static let heroDawn = color(0xF2C28F)
    static let ink = adaptive(lighter: 0x172822, darker: 0xE4ECE7)
    static let primaryContainer = adaptive(lighter: 0xCEEDDF, darker: 0x214C3D)
    static let onPrimaryContainer = adaptive(lighter: 0x124534, darker: 0xD0F5E5)
    static let secondaryContainer = adaptive(lighter: 0xDFEDE1, darker: 0x2C403B)
    static let onSecondaryContainer = adaptive(lighter: 0x253F32, darker: 0xD4E9E2)
    static let surfaceHighest = adaptive(lighter: 0xDCE5DA, darker: 0x304338)
    static let accentTrack = adaptive(lighter: 0x0D5946, darker: 0xA2E8D0, lighterAlpha: 0.14, darkerAlpha: 0.16)
    static let surfaceCheek = adaptive(lighter: 0xF2C28F, darker: 0xF2C28F, lighterAlpha: 0.8, darkerAlpha: 0.9)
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

    /// `from` mixed toward `to` by `amount` between 0 and 1.
    static func blend(_ from: UInt32, _ to: UInt32, _ amount: Double) -> Color {
        let mixed = zip(components(from), components(to)).map { $0 + ($1 - $0) * min(max(amount, 0), 1) }
        return Color(red: mixed[0], green: mixed[1], blue: mixed[2])
    }

    private static func adaptive(lighter: UInt32, darker: UInt32, lighterAlpha: Double = 1, darkerAlpha: Double = 1) -> Color {
        Color(uiColor: UIColor { traits in
            let dark = traits.userInterfaceStyle == .dark
            return rgb(dark ? darker : lighter).withAlphaComponent(dark ? darkerAlpha : lighterAlpha)
        })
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

    /// For a sheet with unsaved input: a swipe cannot dismiss it, and Cancel asks before discarding.
    func discardConfirmation(_ isPresented: Binding<Bool>, isDirty: Bool, discard: @escaping () -> Void) -> some View {
        interactiveDismissDisabled(isDirty)
            .alert("discard_title", isPresented: isPresented) {
                Button("discard_confirm", role: .destructive, action: discard)
                Button("discard_keep", role: .cancel) {}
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

    /// The elapsed time in full words for VoiceOver, such as "3 days, 4 hours and 12 minutes".
    static func spokenElapsed(_ seconds: Int64, showSeconds: Bool = false) -> String {
        let seconds = max(0, seconds)
        let days = seconds / 86_400
        let hours = seconds / 3_600 % 24
        var parts: [String] = []
        if days > 0 { parts.append(L10n.text("tracker_days", Int(days))) }
        if days > 0 || hours > 0 { parts.append(L10n.text("tracker_hours", Int(hours))) }
        parts.append(L10n.text("tracker_minutes", Int(seconds / 60 % 60)))
        if showSeconds { parts.append(L10n.text("tracker_seconds", Int(seconds % 60))) }
        return parts.formatted(.list(type: .and))
    }

    /// `remaining` in full words for VoiceOver: the same two leading units.
    static func spokenRemaining(_ seconds: Int64) -> String {
        let limit = max(0, seconds)
        let parts: [String]
        if limit >= 86_400 { parts = [L10n.text("tracker_days", Int(limit / 86_400)), L10n.text("tracker_hours", Int(limit / 3_600 % 24))] }
        else if limit >= 3_600 { parts = [L10n.text("tracker_hours", Int(limit / 3_600)), L10n.text("tracker_minutes", Int(limit / 60 % 60))] }
        else if limit >= 60 { parts = [L10n.text("tracker_minutes", Int(limit / 60))] }
        else { parts = [L10n.text("tracker_seconds", Int(limit))] }
        return parts.formatted(.list(type: .and))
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
