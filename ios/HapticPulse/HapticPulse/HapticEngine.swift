import CoreHaptics
import UIKit

final class HapticEngine {
    static let shared = HapticEngine()

    private var engine: CHHapticEngine?
    private let impactLight = UIImpactFeedbackGenerator(style: .light)
    private let impactMedium = UIImpactFeedbackGenerator(style: .medium)
    private let impactHeavy = UIImpactFeedbackGenerator(style: .heavy)
    private let notification = UINotificationFeedbackGenerator()

    private init() {
        prepare()
    }

    func prepare() {
        impactLight.prepare()
        impactMedium.prepare()
        impactHeavy.prepare()
        notification.prepare()

        guard CHHapticEngine.capabilitiesForHardware().supportsHaptics else {
            return
        }

        do {
            engine = try CHHapticEngine()
            engine?.stoppedHandler = { [weak self] _ in
                self?.engine = nil
                self?.prepare()
            }
            try engine?.start()
        } catch {
            engine = nil
        }
    }

    func directionTap() {
        impactLight.impactOccurred(intensity: 0.45)
    }

    func coreNear() {
        playPattern(events: [
            pulse(time: 0.00, intensity: 0.42, sharpness: 0.95),
            pulse(time: 0.07, intensity: 0.42, sharpness: 0.95),
            pulse(time: 0.14, intensity: 0.72, sharpness: 0.98),
        ], fallback: { impactMedium.impactOccurred(intensity: 0.7) })
    }

    func coreMedium() {
        playPattern(events: [
            pulse(time: 0.00, intensity: 0.45, sharpness: 0.85),
        ], fallback: { impactLight.impactOccurred(intensity: 0.65) })
    }

    func hazardWarning() {
        playPattern(events: [
            pulse(time: 0.00, intensity: 0.95, sharpness: 0.25),
            pulse(time: 0.22, intensity: 1.00, sharpness: 0.18),
        ], fallback: { impactHeavy.impactOccurred(intensity: 1.0) })
    }

    func collected() {
        playPattern(events: [
            pulse(time: 0.00, intensity: 0.35, sharpness: 0.9),
            pulse(time: 0.06, intensity: 0.55, sharpness: 0.9),
            pulse(time: 0.14, intensity: 1.00, sharpness: 1.0),
        ], fallback: { notification.notificationOccurred(.success) })
    }

    func damaged() {
        playPattern(events: [
            pulse(time: 0.00, intensity: 1.00, sharpness: 0.12),
            pulse(time: 0.28, intensity: 0.95, sharpness: 0.12),
        ], fallback: { notification.notificationOccurred(.error) })
    }

    func gameOver() {
        playPattern(events: [
            pulse(time: 0.00, intensity: 0.85, sharpness: 0.18),
            pulse(time: 0.18, intensity: 0.55, sharpness: 0.22),
            pulse(time: 0.38, intensity: 1.00, sharpness: 0.16),
        ], fallback: { notification.notificationOccurred(.warning) })
    }

    private func pulse(time: TimeInterval, intensity: Float, sharpness: Float) -> CHHapticEvent {
        let intensityParam = CHHapticEventParameter(parameterID: .hapticIntensity, value: intensity)
        let sharpnessParam = CHHapticEventParameter(parameterID: .hapticSharpness, value: sharpness)
        return CHHapticEvent(eventType: .hapticTransient, parameters: [intensityParam, sharpnessParam], relativeTime: time)
    }

    private func playPattern(events: [CHHapticEvent], fallback: () -> Void) {
        guard let engine else {
            fallback()
            return
        }

        do {
            try engine.start()
            let pattern = try CHHapticPattern(events: events, parameters: [])
            let player = try engine.makePlayer(with: pattern)
            try player.start(atTime: 0)
        } catch {
            fallback()
        }
    }
}
