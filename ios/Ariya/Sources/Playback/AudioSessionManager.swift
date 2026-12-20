import Foundation
import AVFoundation
import Combine

@MainActor
public final class AudioSessionManager: NSObject, ObservableObject {
    public static let shared = AudioSessionManager()
    private let audioSession = AVAudioSession.sharedInstance()

    @Published public private(set) var isActive = false
    @Published public private(set) var routeDescription: AVAudioSessionRouteDescription?

    private override init() {
        super.init()
        do {
            try audioSession.setCategory(.playback, mode: .default, options: [.allowAirPlay, .allowBluetooth])
            try audioSession.setActive(true)
            isActive = true
            routeDescription = audioSession.currentRoute
            NotificationCenter.default.addObserver(
                self,
                selector: #selector(routeChanged),
                name: AVAudioSession.routeChangeNotification,
                object: audioSession
            )
        } catch {
            print("Failed to setup audio session: \(error)")
        }
    }

    @objc private func routeChanged(_ notification: Notification) {
        routeDescription = audioSession.currentRoute
    }

    public func requestRecordPermission() async -> Bool {
        return await withCheckedContinuation { continuation in
            audioSession.requestRecordPermission { granted in
                continuation.resume(returning: granted)
            }
        }
    }
}
