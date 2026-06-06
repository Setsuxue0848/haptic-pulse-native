import SwiftUI
import Foundation
import Combine

private struct Point: Equatable {
    var x: CGFloat
    var y: CGFloat
}

private struct Hazard: Identifiable {
    let id = UUID()
    var point: Point
}

private enum Direction {
    case up
    case down
    case left
    case right
}

struct ContentView: View {
    private let world: CGFloat = 720
    private let playerRadius: CGFloat = 18
    private let coreRadius: CGFloat = 16
    private let hazardRadius: CGFloat = 44
    private let roundSeconds = 45

    @State private var running = false
    @State private var score = 0
    @State private var timeLeft = 45.0
    @State private var lives = 3
    @State private var player = Point(x: 360, y: 360)
    @State private var velocity = CGVector(dx: 0, dy: 0)
    @State private var core = Point.random(padding: 70, world: 720)
    @State private var hazards = [
        Hazard(point: .random(padding: 100, world: 720)),
        Hazard(point: .random(padding: 100, world: 720)),
        Hazard(point: .random(padding: 100, world: 720)),
    ]
    @State private var message = "用触觉寻找核心，避开裂隙。"
    @State private var lastTick = Date()
    @State private var lastSense = Date.distantPast
    @State private var dragStart: CGPoint?

    private let timer = Timer.publish(every: 1.0 / 60.0, on: .main, in: .common).autoconnect()
    private let haptics = HapticEngine.shared

    var body: some View {
        ZStack {
            LinearGradient(colors: [Color(red: 0.04, green: 0.07, blue: 0.08), Color(red: 0.10, green: 0.09, blue: 0.05)], startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()

            VStack(spacing: 12) {
                header
                arena
                controls
            }
            .padding()
        }
        .onReceive(timer) { now in
            let dt = min(0.04, now.timeIntervalSince(lastTick))
            lastTick = now
            update(dt: dt, now: now)
        }
        .onAppear {
            haptics.prepare()
        }
    }

    private var header: some View {
        HStack(alignment: .bottom) {
            VStack(alignment: .leading, spacing: 3) {
                Text("Native haptics")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(.mint)
                Text("脉冲潜行")
                    .font(.system(size: 34, weight: .black))
            }
            Spacer()
            HStack(spacing: 7) {
                stat("分数", "\(score)")
                stat("时间", "\(max(0, Int(ceil(timeLeft))))")
                stat("能量", "\(lives)")
            }
        }
        .foregroundStyle(.white)
    }

    private func stat(_ title: String, _ value: String) -> some View {
        VStack(spacing: 2) {
            Text(title).font(.caption2).foregroundStyle(.secondary)
            Text(value).font(.headline.weight(.black)).foregroundStyle(.yellow)
        }
        .frame(width: 54, height: 46)
        .background(.white.opacity(0.06), in: RoundedRectangle(cornerRadius: 8))
        .overlay(RoundedRectangle(cornerRadius: 8).stroke(.white.opacity(0.12)))
    }

    private var arena: some View {
        GeometryReader { proxy in
            let side = min(proxy.size.width, proxy.size.height)
            ZStack {
                Canvas { context, size in
                    let scale = side / world
                    var context = context
                    context.scaleBy(x: scale, y: scale)
                    drawGame(context: context)
                }
                .frame(width: side, height: side)
                .background(Color(red: 0.03, green: 0.07, blue: 0.07))
                .clipShape(RoundedRectangle(cornerRadius: 8))
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(.white.opacity(0.16)))
                .gesture(dragGesture)

                if !running {
                    VStack(spacing: 12) {
                        Text(message)
                            .font(.callout)
                            .foregroundStyle(.white.opacity(0.9))
                            .multilineTextAlignment(.center)
                        Button(score == 0 ? "开始" : "再来一局", action: startGame)
                            .font(.headline.weight(.black))
                            .foregroundStyle(.black)
                            .frame(maxWidth: .infinity, minHeight: 48)
                            .background(LinearGradient(colors: [.mint, .green], startPoint: .leading, endPoint: .trailing), in: RoundedRectangle(cornerRadius: 8))
                    }
                    .padding(18)
                    .frame(width: min(340, side * 0.86))
                    .background(.black.opacity(0.72), in: RoundedRectangle(cornerRadius: 8))
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(.mint.opacity(0.55)))
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .frame(maxHeight: 560)
    }

    private var controls: some View {
        HStack(spacing: 14) {
            VStack(spacing: 6) {
                Button("↑") { setDirection(.up) }
                HStack(spacing: 6) {
                    Button("←") { setDirection(.left) }
                    Button("→") { setDirection(.right) }
                }
                Button("↓") { setDirection(.down) }
            }
            .buttonStyle(PadButtonStyle())

            VStack(spacing: 8) {
                Button("测试触觉") { haptics.collected() }
                    .buttonStyle(ActionButtonStyle())
                Text("iOS 使用 Core Haptics 触觉节奏")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
    }

    private var dragGesture: some Gesture {
        DragGesture(minimumDistance: 18)
            .onChanged { value in
                if dragStart == nil {
                    dragStart = value.startLocation
                }
                let dx = value.location.x - (dragStart?.x ?? value.startLocation.x)
                let dy = value.location.y - (dragStart?.y ?? value.startLocation.y)
                guard hypot(dx, dy) > 22 else { return }
                setDirection(abs(dx) > abs(dy) ? (dx > 0 ? .right : .left) : (dy > 0 ? .down : .up))
                dragStart = value.location
            }
            .onEnded { _ in dragStart = nil }
    }

    private func startGame() {
        running = true
        score = 0
        timeLeft = Double(roundSeconds)
        lives = 3
        player = Point(x: world / 2, y: world / 2)
        velocity = .zero
        core = .random(padding: 70, world: world)
        hazards = [
            Hazard(point: .random(padding: 100, world: world)),
            Hazard(point: .random(padding: 100, world: world)),
            Hazard(point: .random(padding: 100, world: world)),
        ]
        haptics.collected()
    }

    private func setDirection(_ direction: Direction) {
        guard running else { return }
        let speed: CGFloat = 210
        switch direction {
        case .up: velocity = CGVector(dx: 0, dy: -speed)
        case .down: velocity = CGVector(dx: 0, dy: speed)
        case .left: velocity = CGVector(dx: -speed, dy: 0)
        case .right: velocity = CGVector(dx: speed, dy: 0)
        }
        haptics.directionTap()
    }

    private func update(dt: TimeInterval, now: Date) {
        guard running else { return }
        let step = CGFloat(dt)
        timeLeft -= dt
        if timeLeft <= 0 {
            endGame("时间到。你的最终分数是 \(score)。")
            return
        }

        player.x = clamp(player.x + velocity.dx * step, playerRadius, world - playerRadius)
        player.y = clamp(player.y + velocity.dy * step, playerRadius, world - playerRadius)
        velocity.dx *= 0.988
        velocity.dy *= 0.988

        for index in hazards.indices {
            hazards[index].point.x += sin(now.timeIntervalSince1970 + Double(hazards[index].point.y)) * 0.22
            hazards[index].point.y += cos(now.timeIntervalSince1970 + Double(hazards[index].point.x)) * 0.22
            if player.distance(to: hazards[index].point) < playerRadius + hazardRadius * 0.72 {
                lives -= 1
                haptics.damaged()
                player = Point(x: world / 2, y: world / 2)
                velocity = .zero
                if lives <= 0 {
                    endGame("能量耗尽。你的最终分数是 \(score)。")
                }
                break
            }
        }

        if player.distance(to: core) < playerRadius + coreRadius {
            score += 1
            timeLeft = min(Double(roundSeconds), timeLeft + 3.2)
            haptics.collected()
            placeCore()
            if score % 3 == 0 && hazards.count < 6 {
                hazards.append(Hazard(point: .random(padding: 100, world: world)))
            }
        }

        sense(now: now)
    }

    private func sense(now: Date) {
        guard now.timeIntervalSince(lastSense) > 0.43 else { return }
        lastSense = now
        let coreDistance = player.distance(to: core)
        let hazardDistance = hazards.map { player.distance(to: $0.point) }.min() ?? .greatestFiniteMagnitude

        if hazardDistance < 94 {
            haptics.hazardWarning()
        } else if coreDistance < 76 {
            haptics.coreNear()
        } else if coreDistance < 260 {
            haptics.coreMedium()
        }
    }

    private func placeCore() {
        var next = Point.random(padding: 70, world: world)
        var attempts = 0
        while attempts < 80 && hazards.contains(where: { $0.point.distance(to: next) < 130 }) {
            next = .random(padding: 70, world: world)
            attempts += 1
        }
        core = next
    }

    private func endGame(_ text: String) {
        running = false
        message = text
        haptics.gameOver()
    }

    private func drawGame(context: GraphicsContext) {
        var context = context
        context.fill(Path(CGRect(x: 0, y: 0, width: world, height: world)), with: .linearGradient(Gradient(colors: [Color(red: 0.03, green: 0.07, blue: 0.07), Color(red: 0.09, green: 0.08, blue: 0.04)]), startPoint: .zero, endPoint: CGPoint(x: world, y: world)))

        for i in stride(from: CGFloat(60), through: world - 1, by: 60) {
            var line = Path()
            line.move(to: CGPoint(x: i, y: 0))
            line.addLine(to: CGPoint(x: i, y: world))
            line.move(to: CGPoint(x: 0, y: i))
            line.addLine(to: CGPoint(x: world, y: i))
            context.stroke(line, with: .color(.white.opacity(0.08)), lineWidth: 1)
        }

        for hazard in hazards {
            context.fill(Path(ellipseIn: CGRect(x: hazard.point.x - hazardRadius * 1.8, y: hazard.point.y - hazardRadius * 1.8, width: hazardRadius * 3.6, height: hazardRadius * 3.6)), with: .radialGradient(Gradient(colors: [.red.opacity(0.5), .red.opacity(0.0)]), center: CGPoint(x: hazard.point.x, y: hazard.point.y), startRadius: 2, endRadius: hazardRadius * 1.8))
            context.stroke(Path(ellipseIn: CGRect(x: hazard.point.x - hazardRadius, y: hazard.point.y - hazardRadius, width: hazardRadius * 2, height: hazardRadius * 2)), with: .color(.red.opacity(0.7)), lineWidth: 2)
        }

        context.fill(Path(ellipseIn: CGRect(x: core.x - coreRadius, y: core.y - coreRadius, width: coreRadius * 2, height: coreRadius * 2)), with: .color(.mint))
        context.stroke(Path(ellipseIn: CGRect(x: core.x - 32, y: core.y - 32, width: 64, height: 64)), with: .color(.green.opacity(0.7)), lineWidth: 2)

        context.fill(Path(ellipseIn: CGRect(x: player.x - playerRadius, y: player.y - playerRadius, width: playerRadius * 2, height: playerRadius * 2)), with: .color(.white))
        context.stroke(Path(ellipseIn: CGRect(x: player.x - playerRadius - 8, y: player.y - playerRadius - 8, width: (playerRadius + 8) * 2, height: (playerRadius + 8) * 2)), with: .color(.mint), lineWidth: 3)
    }

    private func clamp(_ value: CGFloat, _ minValue: CGFloat, _ maxValue: CGFloat) -> CGFloat {
        min(max(value, minValue), maxValue)
    }
}

private struct PadButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.title2.weight(.black))
            .frame(width: 56, height: 50)
            .background(.white.opacity(configuration.isPressed ? 0.18 : 0.09), in: RoundedRectangle(cornerRadius: 8))
            .overlay(RoundedRectangle(cornerRadius: 8).stroke(.white.opacity(0.16)))
            .foregroundStyle(.white)
    }
}

private struct ActionButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline.weight(.bold))
            .frame(maxWidth: .infinity, minHeight: 48)
            .background(.white.opacity(configuration.isPressed ? 0.18 : 0.09), in: RoundedRectangle(cornerRadius: 8))
            .overlay(RoundedRectangle(cornerRadius: 8).stroke(.white.opacity(0.16)))
            .foregroundStyle(.white)
    }
}

private extension Point {
    static func random(padding: CGFloat, world: CGFloat) -> Point {
        Point(
            x: padding + CGFloat.random(in: 0...(world - padding * 2)),
            y: padding + CGFloat.random(in: 0...(world - padding * 2))
        )
    }

    func distance(to other: Point) -> CGFloat {
        hypot(x - other.x, y - other.y)
    }
}
