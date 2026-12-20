import Foundation
import Combine

@MainActor
public final class PlayerViewModel: NSObject, ObservableObject {
    @Published public private(set) var currentTrack: Track?
    @Published public private(set) var isPlaying = false
    @Published public private(set) var progress: Double = 0
    @Published public private(set) var duration: Double = 0
    @Published public private(set) var errorMessage: String?

    private let playbackManager = PlaybackManager.shared

    public override init() {
        super.init()
        currentTrack = playbackManager.currentTrack
        isPlaying = playbackManager.isPlaying
        progress = playbackManager.progress
        duration = currentTrack?.duration ?? 0

        NotificationCenter.default.addObserver(
            self,
            selector: #selector(trackChanged),
            name: .nextTrackRequested,
            object: nil
        )
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(trackChanged),
            name: .previousTrackRequested,
            object: nil
        )
    }

    @objc private func trackChanged() {
        currentTrack = playbackManager.currentTrack
        isPlaying = playbackManager.isPlaying
        progress = playbackManager.progress
        duration = currentTrack?.duration ?? 0
    }

    public func play(track: Track) {
        playbackManager.play(track: track)
        currentTrack = track
        isPlaying = true
        duration = track.duration
        errorMessage = nil
    }

    public func playPause() {
        playbackManager.togglePlayback()
        isPlaying = playbackManager.isPlaying
    }

    public func seek(to seconds: Double) {
        playbackManager.seek(to: seconds)
        progress = seconds
    }

    public func stop() {
        playbackManager.stop()
        currentTrack = nil
        isPlaying = false
        progress = 0
        duration = 0
    }

    public func setVolume(_ volume: Float) {
        playbackManager.setVolume(volume)
    }

    public func formatTime(_ seconds: Double) -> String {
        guard seconds.isFinite else { return "--:--" }
        let total = Int(seconds)
        let minutes = total / 60
        let secs = total % 60
        return String(format: "%d:%02d", minutes, secs)
    }
}
