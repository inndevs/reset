import SwiftUI

/// Colours of the companion. `face` fills the inside of the ring on a surface and is nil on
/// the hero, where the backdrop shows through.
struct RiloPalette {
    let ring: Color
    let track: Color
    let face: Color?
    let eyes: Color
    let cheek: Color
    let shadow: Color

    static let hero = RiloPalette(
        ring: ResetColor.mint, track: ResetColor.mint.opacity(0.16), face: nil, eyes: ResetColor.heroInk,
        cheek: ResetColor.heroDawn, shadow: .black.opacity(0.22)
    )
    static let surface = RiloPalette(
        ring: ResetColor.accent, track: ResetColor.accentTrack, face: ResetColor.primaryContainer,
        eyes: ResetColor.onPrimaryContainer, cheek: ResetColor.surfaceCheek, shadow: ResetColor.ink.opacity(0.10)
    )
}

enum BubbleTail { case topEnd, start, none }

/// One playing or played celebration. `startedAt` lets a hero that scrolls back into view tell a played run from a fresh one.
struct CelebrationStamp: Hashable {
    let sessionId: UUID
    let seconds: Int64
    let startedAt: Date

    func millis(at now: Date) -> Double { now.timeIntervalSince(startedAt) * 1_000 }
}

struct CelebrationRun: Equatable {
    let key: CelebrationStamp
    let quiet: Bool
    let milestone: Milestone
    /// The cue that started the run.
    let cue: CompanionCue
    /// Set once the celebration has played.
    var over = false

    /// The cue to show: while `run` plays, the one that started it. Once a milestone is recorded as
    /// celebrated the live cue may move on at once, and the proud face and its line should last as
    /// long as the celebration does.
    static func cue(_ live: CompanionCue, during run: CelebrationRun?) -> CompanionCue {
        guard let run, !run.over else { return live }
        return run.cue
    }
}

/// The highest celebrated milestone per session, so a celebration plays once. Not part of a backup.
@MainActor
final class CelebratedStore: ObservableObject {
    static let key = "reset.celebrated"

    @Published private(set) var values: [UUID: Int64] = [:]
    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        let stored = defaults.dictionary(forKey: Self.key) ?? [:]
        for (id, seconds) in stored {
            if let id = UUID(uuidString: id), let seconds = seconds as? Int { values[id] = Int64(seconds) }
        }
    }

    func mark(_ sessionId: UUID, seconds: Int64) {
        guard seconds > values[sessionId] ?? 0 else { return }
        values[sessionId] = seconds
        persist()
    }

    func settle(records: [TrackerRecord], now: Date = .now) {
        let settled = Companion.settledCelebrations(records: records, now: now, celebrated: values)
        guard settled != values else { return }
        values = settled
        persist()
    }

    func clear() {
        values = [:]
        defaults.removeObject(forKey: Self.key)
    }

    private func persist() {
        defaults.set(Dictionary(uniqueKeysWithValues: values.map { ($0.key.uuidString, Int($0.value)) }), forKey: Self.key)
    }
}

extension View {
    /// Latches the first `cue` that asks for a celebration into `run`, confirms it with a haptic and
    /// records it as celebrated at once, so another screen or leaving the app midway cannot play it a
    /// second time. `announcement` is what VoiceOver says at that moment: the line on screen, if there is one.
    func celebrating(_ cue: CompanionCue, run: Binding<CelebrationRun?>, announcement: String? = nil) -> some View {
        modifier(CelebrationHost(cue: cue, run: run, announcement: announcement))
    }
}

private struct CelebrationHost: ViewModifier {
    struct Key: Equatable {
        let session: UUID?
        let seconds: Int64?
        let due: Bool
    }

    let cue: CompanionCue
    @Binding var run: CelebrationRun?
    let announcement: String?
    @EnvironmentObject private var celebrated: CelebratedStore

    func body(content: Content) -> some View {
        let due = cue.celebration != .none
        content
            .task(id: Key(session: cue.sessionId, seconds: cue.milestone?.durationSeconds, due: due)) {
                guard due, let session = cue.sessionId, let milestone = cue.milestone else { return }
                if let latched = run?.key, latched.sessionId == session, latched.seconds == milestone.durationSeconds { return }
                run = CelebrationRun(
                    key: CelebrationStamp(sessionId: session, seconds: milestone.durationSeconds, startedAt: .now),
                    quiet: cue.celebration == .quiet, milestone: milestone, cue: cue
                )
                // The animation, the burst and the haptic say nothing to VoiceOver.
                if let announcement { AccessibilityNotification.Announcement(announcement).post() }
                celebrated.mark(session, seconds: milestone.durationSeconds)
            }
            .task(id: run?.key) {
                guard let key = run?.key else { return }
                let left = celebrationMillis + 100 - key.millis(at: .now)
                if left > 0 { try? await Task.sleep(for: .milliseconds(Int(left))) }
                if !Task.isCancelled, run?.key == key { run?.over = true }
            }
            .sensoryFeedback(.success, trigger: run?.key)
    }
}

/// Rilo, the brand ring as a character. With `progress` the body is a progress ring that
/// starts at the tuft; without it the body is the open brand ring. A fresh `celebrateKey`
/// plays the milestone celebration once: the smile becomes the brand check and back.
/// `quiet` drops every hop. `greet` hops twice on entry; `interactive` hops on a tap.
///
/// One canvas, hidden from accessibility and never mirrored. Give it a square frame of at
/// least 32 points; below that it is the static brand mark.
struct RiloView: View {
    let mood: RiloMood
    var palette: RiloPalette = .hero
    var progress: Double? = nil
    var celebrateKey: CelebrationStamp? = nil
    var quiet = false
    var greet = false
    var interactive = false
    /// The ground shadow belongs to the standalone figure only.
    var grounded: Bool? = nil

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.scenePhase) private var scenePhase
    @State private var puppet = RiloPuppet()

    var body: some View {
        let paused = reduceMotion || scenePhase != .active
        let lively = !quiet && !reduceMotion
        TimelineView(.animation(minimumInterval: 1.0 / 30, paused: paused)) { timeline in
            Canvas { context, size in
                puppet.draw(
                    &context, size: size, mood: mood, palette: palette, grounded: grounded ?? (progress == nil),
                    target: progress.map { $0.isNaN ? 0 : min(max($0, 0), 1) }, key: celebrateKey, quiet: quiet,
                    now: paused ? .now : timeline.date, reduce: reduceMotion
                )
            }
        }
        .contentShape(Circle())
        .onTapGesture { if lively { puppet.hop(at: .now, lift: 0.05, tuft: 0.02, count: 1, seconds: 0.26) } }
        .allowsHitTesting(interactive)
        .onAppear { if greet && lively { puppet.hop(at: .now + 0.35, lift: 0.06, tuft: 0.03, count: 2, seconds: 0.64) } }
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityHidden(true)
    }
}

/// The hero ring: Rilo with `fraction` as its body, or the brand ring when `fraction` is
/// nil. `glyph` sits in a small badge at the bottom end. With the companion switched off
/// this is the plain progress ring with the glyph in its centre.
struct RiloRing: View {
    let fraction: Double?
    let mood: RiloMood
    var size: CGFloat = 104
    var celebrateKey: CelebrationStamp? = nil
    var quiet = false
    var glyph: String? = nil

    @AppStorage("reset.companion") private var companion = true

    var body: some View {
        if companion {
            RiloView(mood: mood, progress: fraction, celebrateKey: celebrateKey, quiet: quiet, grounded: false)
                .frame(width: size, height: size)
                .overlay(alignment: .bottomTrailing) {
                    if let glyph {
                        // Centred on the lower end of the ring, which spans the middle 69 % of the box.
                        Image(systemName: glyph)
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(ResetColor.mint)
                            .frame(width: 28, height: 28)
                            .background(ResetColor.heroRidgeFar, in: Circle())
                            .overlay { Circle().strokeBorder(ResetColor.heroSurface, lineWidth: 1.5) }
                            .padding([.bottom, .trailing], size * 0.11)
                            .accessibilityHidden(true)
                    }
                }
        } else {
            PlainRing(fraction: fraction ?? 1, size: size, glyph: glyph)
        }
    }
}

/// The ring from before the companion: it starts at the top and holds the glyph in its centre.
private struct PlainRing: View {
    let fraction: Double
    let size: CGFloat
    let glyph: String?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown: Double?

    var body: some View {
        let target = fraction.isNaN ? 0 : min(max(fraction, 0), 1)
        ZStack {
            Circle().stroke(ResetColor.mint.opacity(0.16), lineWidth: 8)
            Circle().trim(from: 0, to: shown ?? target)
                .stroke(ResetColor.mint, style: StrokeStyle(lineWidth: 8, lineCap: .round))
                .rotationEffect(.degrees(-90))
            if let glyph {
                Image(systemName: glyph).font(.system(size: 26)).foregroundStyle(ResetColor.mint)
            }
        }
        .padding(4)
        .frame(width: size * 92 / 104, height: size * 92 / 104)
        .frame(width: size, height: size)
        .onChange(of: target, initial: true) { _, new in
            let rising = !reduceMotion && new - (shown ?? new) >= risingStep
            withAnimation(rising ? ResetMotion.settle : nil) { shown = new }
        }
        .accessibilityHidden(true)
    }
}

/// What Rilo says. Real text, so VoiceOver reads it. The tail points at Rilo above the end
/// (`.topEnd`, where the bubble fills the given width and sits at its end) or beside the start.
struct RiloBubble: View {
    let text: String
    var onHero = true
    var tail: BubbleTail = .topEnd
    /// A symbol in front of the line, for a cue about another tracker.
    var leading: String? = nil
    /// Nil for the greeting, which must never be cut.
    var lineLimit: Int? = 3

    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @Environment(\.layoutDirection) private var direction
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown = false

    var body: some View {
        HStack(spacing: 8) {
            if let leading {
                Image(systemName: leading).font(.system(size: 14, weight: .medium)).accessibilityHidden(true)
            }
            // Large text gets every line it needs: an ellipsis would cut what Rilo says.
            Text(text).font(.subheadline)
                .lineLimit(dynamicTypeSize >= .xxLarge ? nil : lineLimit)
                .multilineTextAlignment(.leading)
                .fixedSize(horizontal: false, vertical: true)
        }
        .foregroundStyle(onHero ? ResetColor.heroInk : ResetColor.onSecondaryContainer)
        .padding(.leading, tail == .start ? 12 + bubbleTail : 12)
        .padding(.top, tail == .topEnd ? 9 + bubbleTail : 9)
        .padding(.trailing, 12)
        .padding(.bottom, 9)
        .background {
            BubbleShape(tail: tail, rtl: direction == .rightToLeft)
                .fill(onHero ? AnyShapeStyle(ResetColor.mint.opacity(0.13)) : AnyShapeStyle(ResetColor.secondaryContainer))
        }
        .frame(maxWidth: tail == .topEnd ? .infinity : nil, alignment: .trailing)
        .opacity(shown ? 1 : 0)
        .offset(y: shown ? 0 : 6)
        .onAppear { withAnimation(reduceMotion ? nil : .easeOut(duration: 0.22)) { shown = true } }
    }
}

private struct BubbleShape: Shape {
    let tail: BubbleTail
    let rtl: Bool

    func path(in rect: CGRect) -> Path {
        let t = bubbleTail
        let tip = t / 4
        var body = rect
        switch tail {
        case .topEnd: body = CGRect(x: 0, y: t, width: rect.width, height: rect.height - t)
        case .start: body = CGRect(x: rtl ? 0 : t, y: 0, width: rect.width - t, height: rect.height)
        case .none: break
        }
        let corner = max(0, min(14, min(body.width, body.height) / 2))
        let rounded = Path(roundedRect: body, cornerRadius: corner)
        if tail == .none { return rounded }
        var pointer = Path()
        if tail == .topEnd {
            let inset = min(40, rect.width / 2)
            let x = rtl ? inset : rect.width - inset
            pointer.move(to: CGPoint(x: x - t, y: t + 1))
            pointer.addLine(to: CGPoint(x: x - tip, y: tip))
            pointer.addQuadCurve(to: CGPoint(x: x + tip, y: tip), control: CGPoint(x: x, y: 0))
            pointer.addLine(to: CGPoint(x: x + t, y: t + 1))
        } else {
            let y = min(22, rect.height / 2)
            let edge = rtl ? rect.width - t - 1 : t + 1
            let out: CGFloat = rtl ? 1 : -1
            pointer.move(to: CGPoint(x: edge, y: y - t))
            pointer.addLine(to: CGPoint(x: edge + out * (t + 1 - tip), y: y - tip))
            pointer.addQuadCurve(to: CGPoint(x: edge + out * (t + 1 - tip), y: y + tip), control: CGPoint(x: edge + out * (t + 1), y: y))
            pointer.addLine(to: CGPoint(x: edge, y: y + t))
        }
        pointer.closeSubpath()
        // A union, because overlapping outlines of opposite winding would otherwise cut a seam.
        return rounded.union(pointer)
    }
}

/// Everything Rilo needs between frames: the pose being left, the pose aimed for and the
/// running hops. All geometry is in a unit square with the origin at the top left; angles
/// are clockwise from three o'clock.
private final class RiloPuppet {
    private var aim: RiloMood?
    private var from = Pose.calm
    private var to = Pose.calm
    private var blendStart = Date.distantPast
    private var ring = Rising()
    private var birth: Date?
    private var breathPhase = 0.0
    private var lastSeconds = 0.0
    private var hopStart = Date.distantPast
    private var hopSeconds = 0.0
    private var hopLift = 0.0
    private var hopTuft = 0.0
    private var hopCount = 1.0
    private var shownSweep = brandSweep
    private var celebrateFrom = brandSweep
    private var fullCelebration = false
    private var celebrating = false

    func hop(at start: Date, lift: Double, tuft: Double, count: Double, seconds: Double) {
        guard start.timeIntervalSince(hopStart) > hopSeconds else { return }
        hopStart = start
        hopSeconds = seconds
        hopLift = lift
        hopTuft = tuft
        hopCount = count
    }

    func draw(_ context: inout GraphicsContext, size: CGSize, mood: RiloMood, palette: RiloPalette, grounded: Bool,
              target: Double?, key: CelebrationStamp?, quiet: Bool, now: Date, reduce: Bool) {
        let side = min(size.width, size.height)
        guard side > 0 else { return }
        let mark = side < 32
        let progressMode = target != nil && !mark

        if aim != mood {
            let t = aim == nil ? 1 : blend(now, reduce)
            for index in from.indices { from[index] += (to[index] - from[index]) * t }
            to = Pose.of(mood)
            if aim == nil { from = to }
            blendStart = aim == nil ? .distantPast : now
            aim = mood
        }
        let ringValue = target.map { ring.value($0, now: now, reduce: reduce, dropHold: 0.15) } ?? 0

        var time = 0.0
        if let key, !reduce, !mark {
            let millis = key.millis(at: now)
            if millis > 0 && millis < celebrationMillis { time = millis }
        }
        if time > 0 && !celebrating {
            celebrateFrom = shownSweep
            fullCelebration = !quiet
        }
        celebrating = time > 0

        let closing = ramp(time, fullCelebration ? 120 : 0, 520)
        let marking = ramp(time, 520, 900)
        let settling = ramp(time, 1_300, 1_800)
        let check = mark ? 1 : celebrating ? marking - settling : 0
        let alive = 1 - check

        let t = blend(now, reduce)
        var pose = Pose.mark
        for index in pose.indices {
            let value = from[index] + (to[index] - from[index]) * t
            pose[index] = value + (Pose.mark[index] - value) * check
        }

        if birth == nil { birth = now }
        let seconds = reduce || mark ? 0 : now.timeIntervalSince(birth ?? now)
        let breathSeconds = mood == .tender || mood == .sleepy ? 6.0 : 4.4
        breathPhase = (breathPhase + min(max(seconds - lastSeconds, 0), 0.25) / breathSeconds).truncatingRemainder(dividingBy: 1)
        lastSeconds = seconds
        let breath = (0.5 - 0.5 * cos(2 * .pi * breathPhase)) * alive

        var lift = 0.0
        var squash = 1.0
        var tuftLift = pose[Pose.tuftLift]
        let hop = hopSeconds > 0 && !reduce ? now.timeIntervalSince(hopStart) / hopSeconds : 1
        if hop >= 0 && hop < 1 {
            let v = (hop * hopCount).truncatingRemainder(dividingBy: 1)
            let arc = 4 * v * (1 - v)
            lift += hopLift * arc
            tuftLift += hopTuft * arc
            squash *= 1 + 0.035 * sin(2 * .pi * v)
        }
        if celebrating && fullCelebration {
            if time < 120 { squash *= lerp(1, 0.92, ramp(time, 0, 120)) }
            else if time < 260 { squash *= lerp(0.92, 1.04, ramp(time, 120, 260)) }
            else if time < 520 { squash *= lerp(1.04, 1, ramp(time, 260, 520)) }
            else if time < 680 { squash *= 1 - 0.04 * sin(.pi * (time - 520) / 160) }
            if time > 120 && time < 520 {
                let v = (time - 120) / 400
                lift += 0.08 * 4 * v * (1 - v)
            }
        }

        let base = progressMode ? 360 * ringValue : brandSweep
        let sweep: Double
        if !celebrating { sweep = base }
        else if time < 520 { sweep = lerp(celebrateFrom, 360, closing) }
        else if time < 1_300 { sweep = lerp(360, brandSweep, marking) }
        else { sweep = lerp(brandSweep, base, settling) }
        shownSweep = sweep

        context.translateBy(x: (size.width - side) / 2, y: (size.height - side) / 2)
        context.scaleBy(x: side, y: side)

        if grounded && side >= 72 {
            let shrink = max(1 - 3.5 * lift, 0)
            let oval = CGRect(x: 0.5 - 0.17 * shrink, y: 0.930 - 0.022, width: 0.34 * shrink, height: 0.044)
            context.fill(Path(ellipseIn: oval), with: .color(palette.shadow.opacity(shrink)))
        }

        var figure = context
        figure.translateBy(x: 0, y: -lift)
        figure.translateBy(x: 0.5, y: ground)
        figure.scaleBy(x: (1 + (1 - squash) * 0.7) * (1 - 0.010 * breath), y: squash * (1 + 0.025 * breath))
        figure.translateBy(x: -0.5, y: -ground)

        let round = StrokeStyle(lineWidth: ringStroke, lineCap: .round, lineJoin: .round)
        if celebrating && fullCelebration && time > 900 && time < 1_300 {
            let grow = (time - 900) / 400
            figure.stroke(circle(radius * (1 + 0.3 * grow)), with: .color(palette.ring.opacity(0.35 * (1 - grow))), lineWidth: 0.05)
        }
        if progressMode && alive > 0.01 {
            figure.stroke(circle(radius), with: .color(palette.track.opacity(alive)), lineWidth: ringStroke)
        }
        if sweep >= 359.5 { figure.stroke(circle(radius), with: .color(palette.ring), style: round) }
        else if sweep >= 0.5 { figure.stroke(arc(center, radius, brandStart, sweep), with: .color(palette.ring), style: round) }
        let gap = 360 - sweep
        let tuft = tuftSweep * min(max((gap - 30) / 16, 0), 1)
        if tuft >= 0.5 {
            let sway = 3 * sin(2 * .pi * seconds / 5.3) * alive
            let middle = brandStart - min(gap / 2, tuftFromStart) + pose[Pose.tuftAngle] + sway
            figure.stroke(arc(center, radius + tuftLift, middle - tuft / 2, tuft), with: .color(palette.ring), style: round)
        }

        if let face = palette.face, !mark {
            figure.fill(circle(faceRadius), with: .color(face))
        }

        var head = figure
        head.translateBy(x: 0.5, y: 0.5)
        head.rotate(by: .degrees(pose[Pose.tilt]))
        head.translateBy(x: -0.5, y: -0.5)

        let cheeks = min(max(pose[Pose.cheeks], 0), 1)
        if side >= 56 && cheeks > 0.01 {
            for x in [0.5 - cheekDX, 0.5 + cheekDX] {
                let oval = CGRect(x: x - cheekRX, y: cheekY - cheekRY, width: 2 * cheekRX, height: 2 * cheekRY)
                head.fill(Path(ellipseIn: oval), with: .color(palette.cheek.opacity(cheeks)))
            }
        }
        let shape = min(max(pose[Pose.eyeShape], -1), 1)
        let visible = min(max(pose[Pose.eyeAlpha], 0), 1)
        let open = (1 - abs(shape)) * visible
        let gazeX = pose[Pose.gazeX] + 0.012 * drift(seconds) * alive
        let eyeLine = eyeY + pose[Pose.gazeY]
        if open > 0.01 {
            // Arc eyes never blink, so the blink fades out as the eyes change shape.
            let lid = lerp(1, blink(seconds), min(max(1 - abs(shape) * 8, 0), 1) * alive)
            let half = max(eyeMin, eyeHeight * pose[Pose.eyeOpen] * lid) / 2
            for x in [0.5 - eyeDX, 0.5 + eyeDX] {
                let eye = CGRect(x: x + gazeX - eyeWidth / 2, y: eyeLine - half, width: eyeWidth, height: 2 * half)
                head.fill(Path(roundedRect: eye, cornerRadius: min(eyeWidth / 2, half)), with: .color(palette.eyes.opacity(open)))
            }
        }
        for (alpha, start) in [(max(shape, 0) * visible, 200.0), (max(-shape, 0) * visible, 20.0)] where alpha > 0.01 {
            for x in [0.5 - eyeDX, 0.5 + eyeDX] {
                let eye = arc(CGPoint(x: x + gazeX, y: eyeLine + arcEyeDrop), arcEyeRadius, start, 140)
                head.stroke(eye, with: .color(palette.eyes.opacity(alpha)),
                            style: StrokeStyle(lineWidth: arcEyeStroke, lineCap: .round, lineJoin: .round))
            }
        }

        let k = pose[Pose.sharpness]
        let p0 = CGPoint(x: pose[Pose.mouth], y: pose[Pose.mouth + 1])
        let p1 = CGPoint(x: pose[Pose.mouth + 2], y: pose[Pose.mouth + 3])
        let p2 = CGPoint(x: pose[Pose.mouth + 4], y: pose[Pose.mouth + 5])
        var mouth = Path()
        mouth.move(to: p0)
        mouth.addLine(to: CGPoint(x: lerp(p1.x, p0.x, k), y: lerp(p1.y, p0.y, k)))
        mouth.addQuadCurve(to: CGPoint(x: lerp(p1.x, p2.x, k), y: lerp(p1.y, p2.y, k)), control: p1)
        mouth.addLine(to: p2)
        head.stroke(mouth, with: .color(palette.ring),
                    style: StrokeStyle(lineWidth: pose[Pose.mouthStroke], lineCap: .round, lineJoin: .round))
    }

    /// A spring with damping 0.7 and stiffness 180 from 0 to 1.
    private func blend(_ now: Date, _ reduce: Bool) -> Double {
        let t = now.timeIntervalSince(blendStart)
        if reduce || t > 2 { return 1 }
        if t <= 0 { return 0 }
        let omega = 180.0.squareRoot()
        let damped = omega * (1 - 0.49).squareRoot()
        return 1 - exp(-0.7 * omega * t) * (cos(damped * t) + 0.7 * omega / damped * sin(damped * t))
    }
}

private func circle(_ radius: Double) -> Path {
    Path(ellipseIn: CGRect(x: 0.5 - radius, y: 0.5 - radius, width: 2 * radius, height: 2 * radius))
}

/// Clockwise on screen from `start`: in the flipped coordinate space that is `clockwise: false`.
private func arc(_ center: CGPoint, _ radius: Double, _ start: Double, _ sweep: Double) -> Path {
    Path { $0.addArc(center: center, radius: radius, startAngle: .degrees(start), endAngle: .degrees(start + sweep), clockwise: false) }
}

private func lerp(_ from: Double, _ to: Double, _ t: Double) -> Double { from + (to - from) * t }

/// Smoothstep of `value` between `from` and `to`.
private func ramp(_ value: Double, _ from: Double, _ to: Double) -> Double {
    let x = min(max((value - from) / (to - from), 0), 1)
    return x * x * (3 - 2 * x)
}

/// Eye openness from 1 to 0.1: a 9.4 s cycle with one blink and one double blink.
private func blink(_ seconds: Double) -> Double {
    let t = seconds.truncatingRemainder(dividingBy: 9.4)
    return min(blinkAt(t - 3.1), min(blinkAt(t - 7.2), blinkAt(t - 7.46)))
}

private func blinkAt(_ since: Double) -> Double {
    if since < 0 || since >= 0.22 { return 1 }
    if since < 0.07 { return 1 - 0.9 * since / 0.07 }
    if since < 0.11 { return 0.1 }
    return 0.1 + 0.9 * (since - 0.11) / 0.11
}

/// Sideways glance from -1 to 1: a 12 s cycle that looks one way at 5 s and the other at 10 s.
private func drift(_ seconds: Double) -> Double {
    let t = seconds.truncatingRemainder(dividingBy: 12)
    return glance(t - 5) - glance(t - 10)
}

private func glance(_ since: Double) -> Double {
    if since <= 0 || since >= 1.6 { return 0 }
    if since < 0.2 { return ramp(since, 0, 0.2) }
    if since < 1.4 { return 1 }
    return 1 - ramp(since, 1.4, 1.6)
}

/// Seventeen floats per pose, so moods blend value by value.
private enum Pose {
    static let eyeOpen = 0, eyeShape = 1, gazeX = 2, gazeY = 3, mouth = 4, sharpness = 10, mouthStroke = 11
    static let tuftLift = 12, tuftAngle = 13, tilt = 14, cheeks = 15, eyeAlpha = 16

    static let calm: [Double] = [1, 0, 0, 0, 0.44, 0.585, 0.50, 0.630, 0.56, 0.585, 1, 0.034, 0, 0, 0, 0.55, 1]
    static let eager: [Double] = [1.12, 0, -0.02, -0.015, 0.455, 0.595, 0.50, 0.622, 0.545, 0.595, 1, 0.034, 0.03, 0, -5, 0.62, 1]
    static let proud: [Double] = [1, 1, 0, 0, 0.43, 0.575, 0.50, 0.665, 0.57, 0.575, 1, 0.040, 0.03, 0, 0, 1, 1]
    static let tender: [Double] = [0.85, 0, 0, 0.01, 0.45, 0.59, 0.50, 0.622, 0.55, 0.59, 1, 0.034, 0, -4, 6, 0.85, 1]
    static let sleepy: [Double] = [1, -1, 0, 0, 0.47, 0.605, 0.50, 0.617, 0.53, 0.605, 1, 0.030, 0, -8, 0, 0.42, 1]
    /// The app icon: no eyes, and the mouth drawn as the brand check. A pose of the renderer, not a mood.
    static let mark: [Double] = [1, 0, 0, 0, 0.387, 0.500, 0.463, 0.577, 0.622, 0.415, 0.08, 0.083, 0, 0, 0, 0, 0]

    static func of(_ mood: RiloMood) -> [Double] {
        switch mood {
        case .calm: return calm
        case .eager: return eager
        case .proud: return proud
        case .tender: return tender
        case .sleepy: return sleepy
        }
    }
}

// The brand mark scaled to a ring radius of 0.30, see brand/reset-mark.svg.
private let center = CGPoint(x: 0.5, y: 0.5)
private let radius = 0.30
private let ringStroke = 0.090
private let brandStart = 255.0
private let brandSweep = 291.0
private let tuftSweep = 14.0
private let tuftFromStart = 34.5
private let ground = 0.845
private let faceRadius = 0.258
private let eyeDX = 0.092
private let eyeY = 0.47
private let eyeWidth = 0.058
private let eyeHeight = 0.094
private let eyeMin = 0.012
private let arcEyeRadius = 0.040
private let arcEyeStroke = 0.032
private let arcEyeDrop = 0.012
private let cheekDX = 0.172
private let cheekY = 0.562
private let cheekRX = 0.040
private let cheekRY = 0.027
private let bubbleTail: CGFloat = 8
let celebrationMillis = 1_800.0
