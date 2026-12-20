import Foundation
import AVFoundation
import MediaPlayer
import Combine
import UIKit

@MainActor
public final class PlaybackManager: NSObject, ObservableObject {
    public static let shared = PlaybackManager()

    private let audioPlayer = AVPlayer()
    private let nowPlayingInfoCenter = MPNowPlayingInfoCenter.default()
    private let commandCenter = MPRemoteCommandCenter.shared()
    private let audioSession = AVAudioSession.sharedInstance()

    @Published public private(set) var state: PlaybackState = .stopped
    @Published public private(set) var currentTrack: Track?
    @Published public private(set) var progress: Double = 0
    @Published public private(set) var isPlaying: Bool = false
    @Published public private(set) var volume: Float = 1.0

    private var timeObserver: Any?
    private var itemStatusObserver: NSKeyValueObservation?
    private var playbackObserver: NSKeyValueObservation?
    private var cancellables = Set<AnyCancellable>()

    private override init() {
        super.init()
        setupAudioSession()
        setupRemoteCommandCenter()
        observePlayer()
    }

    private func setupAudioSession() {
        do {
            try audioSession.setCategory(.playback, mode: .default, options: [.allowAirPlay, .allowBluetooth])
            try audioSession.setActive(true)
        } catch {
            print("Failed to configure audio session: \(error)")
        }
    }

    private func setupRemoteCommandCenter() {
        commandCenter.playCommand.addTarget { [unowned self] _ in
            self.play()
            return .success
        }
        commandCenter.pauseCommand.addTarget { [unowned self] _ in
            self.pause()
            return .success
        }
        commandCenter.togglePlayPauseCommand.addTarget { [unowned self] _ in
            if self.isPlaying { self.pause() } else { self.play() }
            return .success
        }
        commandCenter.nextTrackCommand.addTarget { [unowned self] _ in
            NotificationCenter.default.post(name: .nextTrackRequested, object: nil)
            return .success
        }
        commandCenter.previousTrackCommand.addTarget { [unowned self] _ in
            NotificationCenter.default.post(name: .previousTrackRequested, object: nil)
            return .success
        }
        commandCenter.changePlaybackPositionCommand.addTarget { [unowned self] event in
            guard let event = event as? MPChangePlaybackPositionCommandEvent else { return .commandFailed }
            self.seek(to: event.positionTime)
            return .success
        }
    }

    private func observePlayer() {
        itemStatusObserver = audioPlayer.observe(\.currentItem?.status, options: .new) { [weak self] _, _ in
            Task { @MainActor in
                guard let self = self, let item = self.audioPlayer.currentItem, item.status == .readyToPlay else { return }
                self.state = .playing
                self.updateNowPlayingInfo()
            }
        }

        playbackObserver = audioPlayer.observe(\.timeControlStatus, options: .new) { [weak self] _, _ in
            Task { @MainActor in
                guard let self = self else { return }
                switch self.audioPlayer.timeControlStatus {
                case .playing:
                    self.isPlaying = true
                    self.state = .playing
                case .paused:
                    self.isPlaying = false
                    self.state = .paused
                case .waitingToPlayAtSpecifiedTime:
                    self.state = .buffering
                @unknown default:
                    break
                }
            }
        }

        timeObserver = audioPlayer.addPeriodicTimeObserver(forInterval: CMTime(seconds: 0.5, preferredTimescale: 600), queue: .main) { [weak self] time in
            Task { @MainActor in
                self?.progress = time.seconds
                self?.updateNowPlayingInfo()
            }
        }
    }

    public func play(track: Track) {
        guard let url = track.streamURL else {
            state = .error("No stream URL available")
            return
        }

        let item = AVPlayerItem(url: url)
        audioPlayer.replaceCurrentItem(with: item)
        currentTrack = track
        audioPlayer.play()
        isPlaying = true
        state = .playing
        updateNowPlayingInfo()
    }

    public func play() {
        audioPlayer.play()
        isPlaying = true
        state = .playing
        updateNowPlayingInfo()
    }

    public func pause() {
        audioPlayer.pause()
        isPlaying = false
        state = .paused
        updateNowPlayingInfo()
    }

    public func togglePlayback() {
        if isPlaying { pause() } else { play() }
    }

    public func seek(to seconds: Double) {
        let time = CMTime(seconds: seconds, preferredTimescale: 600)
        audioPlayer.seek(to: time)
    }

    public func stop() {
        audioPlayer.pause()
        audioPlayer.replaceCurrentItem(with: nil)
        currentTrack = nil
        isPlaying = false
        progress = 0
        state = .stopped
        nowPlayingInfoCenter.nowPlayingInfo = nil
    }

    public func setVolume(_ volume: Float) {
        self.volume = volume
        audioPlayer.volume = volume
    }

    private func updateNowPlayingInfo() {
        guard let track = currentTrack else { return }

        var info: [String: Any] = [
            MPMediaItemPropertyTitle: track.title,
            MPMediaItemPropertyArtist: track.artist,
            MPMediaItemPropertyAlbumTitle: track.album ?? "",
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: progress,
            MPMediaItemPropertyPlaybackDuration: track.duration,
        ]

        if let artworkURL = track.artworkURL {
            loadArtworkIfNeeded(from: artworkURL)
            if let image = cachedArtworkImage, cachedArtworkURL == artworkURL {
                info[MPMediaItemPropertyArtwork] = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
            }
        }

        nowPlayingInfoCenter.nowPlayingInfo = info
    }

    private var cachedArtworkURL: URL?
    private var cachedArtworkImage: UIImage?
    private var artworkTask: Task<Void, Never>?

    private func loadArtworkIfNeeded(from url: URL) {
        if cachedArtworkURL == url { return }
        cachedArtworkURL = url
        cachedArtworkImage = nil
        artworkTask?.cancel()
        artworkTask = Task { [weak self] in
            guard let (data, _) = try? await URLSession.shared.data(from: url),
                  let image = UIImage(data: data),
                  !Task.isCancelled else { return }
            await MainActor.run {
                guard let self = self, self.cachedArtworkURL == url else { return }
                self.cachedArtworkImage = image
                self.updateNowPlayingInfo()
            }
        }
    }

    deinit {
        artworkTask?.cancel()
        if let observer = timeObserver {
            audioPlayer.removeTimeObserver(observer)
        }
        itemStatusObserver?.invalidate()
        playbackObserver?.invalidate()
    }
}

extension Notification.Name {
    static let nextTrackRequested = Notification.Name("nextTrackRequested")
    static let previousTrackRequested = Notification.Name("previousTrackRequested")
}
