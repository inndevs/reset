import SwiftUI

/// The dawn behind a hero card. `light` runs from night (0) to first light (1) and is the
/// reward for progress; `seed` fixes the ridge line and stars, so every hero of one tracker
/// shows the same landscape. `horizon` is a fraction of the card height.
struct HeroScene: Equatable {
    var light: Double
    var seed: Int
    var horizon = 0.66
    var glowFromEnd: CGFloat = 74
    var live = true
}

/// Light for a tracker's own hero: mostly the age of the period on a log scale up to a year, partly the next milestone.
func detailLight(elapsedSeconds: Int64, milestoneFraction: Double) -> Double {
    let age = log10(1 + Double(max(elapsedSeconds, 0)) / 86_400) / log10(366)
    return min(max(0.15 + 0.85 * (0.6 * age + 0.4 * milestoneFraction), 0.15), 1)
}

extension UUID {
    /// The same on every launch, unlike `hashValue`.
    var stableSeed: Int {
        withUnsafeBytes(of: uuid) { bytes in bytes.reduce(17) { ($0 &* 31) &+ Int($1) } }
    }
}

enum ResetMotion {
    static let settle = Animation.timingCurve(0.2, 0, 0, 1, duration: 0.7)
}

let risingStep = 0.01

/// A value that eases upward over 700 ms and snaps on any decrease, so progress and light
/// never visibly drain. Steps too small to see snap as well.
struct Rising {
    private var from = 0.0
    private var to: Double?
    private var start = Date.distantPast
    private var eased = false
    private var hold = 0.0

    /// `dropHold` keeps the old value for a moment before a drop, for a ring that empties just before its celebration.
    mutating func value(_ target: Double, now: Date, reduce: Bool, dropHold: Double = 0) -> Double {
        guard let to else {
            self.to = target
            from = target
            return target
        }
        if target != to {
            let shown = current(now)
            let change = target - shown
            from = shown
            self.to = target
            start = now
            eased = !reduce && change >= risingStep
            hold = !reduce && change <= -risingStep ? dropHold : 0
        }
        return current(now)
    }

    private func current(_ now: Date) -> Double {
        guard let to else { return 0 }
        let t = now.timeIntervalSince(start)
        if eased { return t >= 0.7 ? to : from + (to - from) * Self.settle(max(t, 0) / 0.7) }
        return t < hold ? from : to
    }

    /// The cubic Bézier (0.2, 0, 0, 1), solved for x by bisection.
    private static func settle(_ x: Double) -> Double {
        func bezier(_ a: Double, _ b: Double, _ t: Double) -> Double {
            let u = 1 - t
            return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t
        }
        var low = 0.0
        var high = 1.0
        for _ in 0..<20 {
            let middle = (low + high) / 2
            if bezier(0.2, 0, middle) < x { low = middle } else { high = middle }
        }
        return bezier(0, 1, (low + high) / 2)
    }
}

/// Sky, stars, glow, two ridges and a reading scrim, back to front. A fresh `burstKey`
/// plays the milestone burst once. Decorative only, so it is hidden from accessibility.
struct HeroBackdrop: View {
    let scene: HeroScene
    var burstKey: CelebrationStamp? = nil

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.layoutDirection) private var direction
    @State private var landscape = Landscape()
    @State private var flare = 0.0

    var body: some View {
        let paused = !scene.live || reduceMotion || scenePhase != .active
        let rtl = direction == .rightToLeft
        TimelineView(.animation(minimumInterval: 1.0 / 30, paused: paused)) { timeline in
            Canvas { context, size in
                landscape.draw(&context, size: size, scene: scene, burst: reduceMotion ? nil : burstKey, rtl: rtl,
                               now: paused ? .now : timeline.date, still: paused, reduce: reduceMotion)
            }
        }
        .overlay {
            // Under Reduce Motion the burst is a short glow fade and nothing else.
            if flare > 0 {
                GeometryReader { geometry in
                    let w = geometry.size.width
                    let x = rtl ? scene.glowFromEnd : w - scene.glowFromEnd
                    RadialGradient(
                        stops: [.init(color: ResetColor.heroDawn, location: 0), .init(color: ResetColor.mint.opacity(0.35), location: 0.45),
                                .init(color: ResetColor.mint.opacity(0), location: 1)],
                        center: UnitPoint(x: w > 0 ? x / w : 0.5, y: scene.horizon), startRadius: 0, endRadius: max(0.55 * w, 1)
                    )
                }
                .opacity(flare)
                .environment(\.layoutDirection, .leftToRight)
            }
        }
        .onChange(of: burstKey) { _, key in
            guard reduceMotion, let key, key.millis(at: .now) < celebrationMillis else { return }
            flare = 0.2
            withAnimation(.linear(duration: 0.25)) { flare = 0 }
        }
        .accessibilityHidden(true)
    }
}

/// The seeded parts of a backdrop, rebuilt only when the seed, the size or the direction changes.
private final class Landscape {
    private struct Star { let x, y, radius, alpha, period, phase: Double }
    private struct Mote { let x, radius, rise, phase, start, duration: Double; let warm: Bool }
    private struct Key: Equatable { let seed: Int; let size: CGSize; let horizon: Double; let rtl: Bool }

    private var key: Key?
    private var far = Path()
    private var near = Path()
    private var stars: [Star] = []
    private var motes: [Mote] = []
    private var light = Rising()
    private var birth: Date?

    func draw(_ context: inout GraphicsContext, size: CGSize, scene: HeroScene, burst: CelebrationStamp?, rtl: Bool,
              now: Date, still: Bool, reduce: Bool) {
        let w = size.width
        let h = size.height
        guard w > 0, h > 0 else { return }
        let horizonY = scene.horizon * h
        let next = Key(seed: scene.seed, size: size, horizon: scene.horizon, rtl: rtl)
        if key != next {
            key = next
            build(seed: scene.seed, w: w, h: h, horizonY: horizonY, rtl: rtl)
        }
        let level = light.value(scene.light.isNaN ? 0 : min(max(scene.light, 0), 1), now: now, reduce: reduce)
        if birth == nil { birth = now }
        let seconds = still ? 0 : now.timeIntervalSince(birth ?? now)
        let played = burst.map { $0.millis(at: now) }.flatMap { $0 >= 0 && $0 < burstMillis ? $0 : nil }
        let frame = Path(CGRect(origin: .zero, size: size))

        let sky = Gradient(stops: [
            .init(color: ResetColor.heroNight, location: 0), .init(color: ResetColor.heroSurface, location: 0.45),
            .init(color: ResetColor.blend(0x122923, 0x1E4A3C, level), location: 1)
        ])
        context.fill(frame, with: .linearGradient(sky, startPoint: .zero, endPoint: CGPoint(x: 0, y: h)))

        let visibility = pow(1 - level, 1.5)
        if visibility > 0.01 {
            for star in stars {
                let twinkle = 0.10 * sin(2 * .pi * seconds / star.period + star.phase)
                let dot = CGRect(x: star.x - star.radius, y: star.y - star.radius, width: 2 * star.radius, height: 2 * star.radius)
                context.fill(Path(ellipseIn: dot), with: .color(ResetColor.heroInk.opacity(min(max((star.alpha + twinkle) * visibility, 0), 1))))
            }
        }

        let glowX = rtl ? scene.glowFromEnd : w - scene.glowFromEnd
        let glowRadius = max(0.55 * w, 1)
        let breath = 1 + 0.1 * sin(2 * .pi * seconds / 5.2)
        let glow = Gradient(stops: [
            .init(color: ResetColor.heroDawn.opacity(breath * (0.04 + 0.18 * level)), location: 0),
            .init(color: ResetColor.mint.opacity(breath * (0.05 + 0.07 * level)), location: 0.45),
            .init(color: ResetColor.mint.opacity(0), location: 1)
        ])
        context.fill(frame, with: .radialGradient(glow, center: CGPoint(x: glowX, y: horizonY + 14 - level * 28),
                                                  startRadius: 0, endRadius: glowRadius))
        if let played {
            let extra = min(played / 140, 1) * pow(1 - played / burstMillis, 2)
            let flare = Gradient(stops: [
                .init(color: ResetColor.heroDawn.opacity(0.20 * extra), location: 0),
                .init(color: ResetColor.mint.opacity(0.35 * 0.20 * extra), location: 0.45),
                .init(color: ResetColor.mint.opacity(0), location: 1)
            ])
            context.fill(frame, with: .radialGradient(flare, center: CGPoint(x: glowX, y: horizonY), startRadius: 0, endRadius: glowRadius))
        }

        context.fill(far, with: .color(ResetColor.heroRidgeFar))
        context.fill(near, with: .color(ResetColor.heroRidgeNear))

        if let played {
            for mote in motes {
                let p = (played - mote.start) / mote.duration
                guard p > 0, p < 1 else { continue }
                let eased = 1 - (1 - p) * (1 - p)
                let alpha = 0.9 * min(p / 0.2, 1) * min((1 - p) / 0.5, 1)
                let x = mote.x + 8 * sin(2 * .pi * p + mote.phase)
                let y = horizonY - mote.rise * eased
                let dot = CGRect(x: x - mote.radius, y: y - mote.radius, width: 2 * mote.radius, height: 2 * mote.radius)
                context.fill(Path(ellipseIn: dot), with: .color((mote.warm ? ResetColor.heroDawn : ResetColor.mint).opacity(alpha)))
            }
            if played < bandMillis {
                let travel = played / bandMillis
                let bandWidth = 0.4 * w
                let left = -bandWidth + travel * 1.8 * w
                let x = rtl ? w - left - bandWidth : left
                var band = context
                band.blendMode = .plusLighter
                band.opacity = sin(.pi * travel)
                band.translateBy(x: x + bandWidth / 2, y: h / 2)
                band.rotate(by: .degrees(rtl ? -30 : 30))
                band.translateBy(x: -(x + bandWidth / 2), y: -h / 2)
                let shine = Gradient(colors: [.white.opacity(0), .white.opacity(0.08), .white.opacity(0)])
                band.fill(Path(CGRect(x: x, y: -h, width: bandWidth, height: 3 * h)),
                          with: .linearGradient(shine, startPoint: CGPoint(x: x, y: 0), endPoint: CGPoint(x: x + bandWidth, y: 0)))
            }
        }

        let scrim = Gradient(colors: [ResetColor.heroSurface.opacity(0.55), ResetColor.heroSurface.opacity(0)])
        context.fill(frame, with: .linearGradient(scrim, startPoint: CGPoint(x: rtl ? w : 0, y: 0),
                                                  endPoint: CGPoint(x: rtl ? 0.4 * w : 0.6 * w, y: 0)))
    }

    private func build(seed: Int, w: Double, h: Double, horizonY: Double, rtl: Bool) {
        var ridges = SeededRandom(seed: seed)
        far = ridge(&ridges, base: horizonY, amplitude: 9, w: w, h: h, rtl: rtl)
        near = ridge(&ridges, base: horizonY + 16, amplitude: 12, w: w, h: h, rtl: rtl)
        var sky = SeededRandom(seed: seed ^ 0x5747)
        stars = (0..<12).map { _ in
            let fromStart = 0.35 + 0.65 * sky.next()
            return Star(x: (rtl ? 1 - fromStart : fromStart) * w, y: 0.55 * sky.next() * h, radius: 0.6 + 0.7 * sky.next(),
                        alpha: 0.12 + 0.33 * sky.next(), period: 3 + 4 * sky.next(), phase: 2 * .pi * sky.next())
        }
        var dust = SeededRandom(seed: seed ^ 0x304D)
        motes = (0..<16).map { _ in
            Mote(x: (0.06 + 0.88 * dust.next()) * w, radius: 1.5 + 1.5 * dust.next(), rise: 50 + 60 * dust.next(),
                 phase: 2 * .pi * dust.next(), start: 100 + 600 * dust.next(), duration: 600 + 200 * dust.next(),
                 warm: dust.next() < 0.6)
        }
    }

    /// A ridge filled to the bottom. Sampled along the reading direction, so right-to-left layouts mirror it.
    private func ridge(_ random: inout SeededRandom, base: Double, amplitude: Double, w: Double, h: Double, rtl: Bool) -> Path {
        let f1 = 0.8 + 0.6 * random.next()
        let f2 = 2.1 + 1.2 * random.next()
        let p1 = 2 * .pi * random.next()
        let p2 = 2 * .pi * random.next()
        var path = Path()
        path.move(to: CGPoint(x: 0, y: h))
        var x = 0.0
        while true {
            let along = (rtl ? w - x : x) / w
            let wave = 0.6 * sin(2 * .pi * along * f1 + p1) + 0.4 * sin(2 * .pi * along * f2 + p2)
            path.addLine(to: CGPoint(x: x, y: base - amplitude * wave))
            if x >= w { break }
            x = min(x + 8, w)
        }
        path.addLine(to: CGPoint(x: w, y: h))
        path.closeSubpath()
        return path
    }
}

/// SplitMix64: the same landscape for the same seed on every launch.
private struct SeededRandom {
    private var state: UInt64

    init(seed: Int) { state = UInt64(bitPattern: Int64(seed)) }

    mutating func next() -> Double {
        state &+= 0x9E37_79B9_7F4A_7C15
        var z = state
        z = (z ^ (z >> 30)) &* 0xBF58_476D_1CE4_E5B9
        z = (z ^ (z >> 27)) &* 0x94D0_49BB_1331_11EB
        z ^= z >> 31
        return Double(z >> 11) / Double(1 << 53)
    }
}

extension View {
    /// The dark card that leads a screen. With a `scene` it shows the dawn backdrop instead of the
    /// plain gradient, and a fresh `burstKey` plays the milestone burst once. The faint border keeps
    /// its edge in dark mode, where the card nearly matches the background.
    func heroStyle(scene: HeroScene? = nil, burstKey: CelebrationStamp? = nil) -> some View {
        let shape = RoundedRectangle(cornerRadius: 29)
        return foregroundStyle(ResetColor.heroInk)
            .padding(22)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background {
                if let scene { HeroBackdrop(scene: scene, burstKey: burstKey) } else { ResetColor.hero }
            }
            .clipShape(shape)
            .overlay { shape.strokeBorder(ResetColor.mint.opacity(0.10)) }
            .contentShape(shape)
    }

    /// A timer tile on the hero: faint glass with a highlight along its top edge.
    func glassTile() -> some View {
        let shape = RoundedRectangle(cornerRadius: 14)
        return background(ResetColor.heroInk.opacity(0.07), in: shape)
            .overlay {
                shape.strokeBorder(LinearGradient(colors: [.white.opacity(0.16), .white.opacity(0)], startPoint: .top, endPoint: .center))
            }
    }
}

/// Replaces every linear progress view: a rounded track and a fill that lightens toward its
/// head. It grows over 700 ms, snaps down and mirrors in right-to-left layouts. `glow` adds a
/// head dot with a soft halo that may draw outside the bar. Without a `label` it is hidden
/// from accessibility, for bars whose row already says the same.
struct ResetProgressBar: View {
    let fraction: Double
    let color: Color
    var track: Color = ResetColor.surfaceHighest
    var height: CGFloat = 6
    var glow = false
    var label: String? = nil

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.layoutDirection) private var direction
    @State private var shown: Double?

    var body: some View {
        let target = fraction.isNaN ? 0 : min(max(fraction, 0), 1)
        let value = shown ?? target
        GeometryReader { geometry in
            let w = geometry.size.width
            let length = value > 0 && w > 0 ? max(value * w, min(height, w)) : 0
            let head = length - height / 2
            Capsule().fill(track)
                .overlay(alignment: .leading) {
                    if length > 0 {
                        Capsule().fill(color)
                            .overlay(Capsule().fill(LinearGradient(colors: [.white.opacity(0), .white.opacity(0.25)], startPoint: .leading, endPoint: .trailing)))
                            .frame(width: length)
                    }
                }
                // Overlays, so the halo can spill over the bar without changing its height.
                .overlay(alignment: .leading) {
                    if glow && length > 0 {
                        Circle().fill(RadialGradient(colors: [.white.opacity(0.30), .white.opacity(0)], center: .center, startRadius: 0, endRadius: 10))
                            .frame(width: 20, height: 20)
                            .offset(x: head - 10)
                    }
                }
                .overlay(alignment: .leading) {
                    if glow && length > 0 {
                        Circle().fill(color).overlay(Circle().fill(.white.opacity(0.25)))
                            .frame(width: height + 2, height: height + 2)
                            .offset(x: head - (height + 2) / 2)
                    }
                }
        }
        .frame(height: height)
        // Laid out left to right and flipped as a whole, so offsets mirror too.
        .environment(\.layoutDirection, .leftToRight)
        .scaleEffect(x: direction == .rightToLeft ? -1 : 1, y: 1)
        .onChange(of: target, initial: true) { _, new in
            let rising = !reduceMotion && shown != nil && new - (shown ?? new) >= risingStep
            withAnimation(rising ? ResetMotion.settle : nil) { shown = new }
        }
        .accessibilityElement()
        .accessibilityLabel(Text(label ?? ""))
        .accessibilityValue(Text(target.formatted(.percent.precision(.fractionLength(0)))))
        .accessibilityHidden(label == nil)
    }
}

/// A period at a glance: abstinent stretches in `color` on a `track` of gaps, with each restart
/// as a thin `notch` in the colour of the card behind. Hidden from accessibility; the rows
/// above it carry the same facts as text.
struct PeriodRibbonBar: View {
    let ribbon: PeriodRibbon
    let color: Color
    var track: Color = ResetColor.surfaceHighest
    var notch: Color = ResetColor.card

    @Environment(\.layoutDirection) private var direction

    var body: some View {
        let rtl = direction == .rightToLeft
        Canvas { context, size in
            let w = size.width
            let h = size.height
            context.clip(to: Path(roundedRect: CGRect(origin: .zero, size: size), cornerRadius: 6))
            context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(track))
            for stretch in ribbon.stretches {
                let start = min(max(stretch.lowerBound, 0), 1) * w
                let length = max(min(max(stretch.upperBound, 0), 1) * w - start, 1.5)
                context.fill(Path(CGRect(x: rtl ? w - start - length : start, y: 0, width: length, height: h)), with: .color(color))
            }
            for restart in ribbon.restarts {
                let at = min(max(restart, 0), 1)
                context.fill(Path(CGRect(x: (rtl ? 1 - at : at) * w - 1, y: 0, width: 2, height: h)), with: .color(notch))
            }
        }
        .frame(height: 12)
        .accessibilityHidden(true)
    }
}

private let burstMillis = 1_600.0
private let bandMillis = 900.0
