import Foundation
import AVFoundation
import MediaPlayer

/// Shared core music playback logic for Ariya on iOS/macOS.
public final class AriyaPlayer: ObservableObject {
    public static let shared = AriyaPlayer()

    private let audioPlayer = AVPlayer()
    private let nowPlayingInfoCenter = MPNowPlayingInfoCenter.default()
    private let commandCenter = MPRemoteCommandCenter.shared()

    @Published public private(set) var isPlaying = false
    @Published public private(set) var currentTrack: String = ""
    @Published public private(set) var currentArtist: String = ""
    @Published public private(set) var currentAlbum: String = ""
    @Published public private(set) var currentArtworkURL: URL? = nil
    @Published public private(set) var progress: Double = 0
    @Published public private(set) var duration: Double = 0

    private var timeObserver: Any?
    private var itemStatusObserver: NSKeyValueObservation?

    private init() {
        setupRemoteCommandCenter()
        setupAudioSession()
        observePlayerItem()
    }

    private func setupAudioSession() {
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, mode: .default, options: [.allowAirPlay, .allowBluetooth])
            try AVAudioSession.sharedInstance().setActive(true)
        } catch {
            print("Failed to setup audio session: \(error)")
        }
    }

    private func setupRemoteCommandCenter() {
        commandCenter.playCommand.addTarget { [unowned self] event in
            self.play()
            return .success
        }
        commandCenter.pauseCommand.addTarget { [unowned self] event in
            self.pause()
            return .success
        }
        commandCenter.nextTrackCommand.addTarget { [unowned self] event in
            return .success
        }
        commandCenter.previousTrackCommand.addTarget { [unowned self] event in
            return .success
        }
    }

    private func observePlayerItem() {
        itemStatusObserver = audioPlayer.observe(\.currentItem?.status, options: .new) { [weak self] player, change in
            guard let self = self, let item = player.currentItem, item.status == .readyToPlay else { return }
            self.duration = item.duration.seconds
            self.updateNowPlayingInfo()
        }

        timeObserver = audioPlayer.addPeriodicTimeObserver(forInterval: CMTime(seconds: 0.5, preferredTimescale: 600), queue: .main) { [weak self] time in
            guard let self = self else { return }
            self.progress = time.seconds
        }
    }

    public func play(url: URL, title: String, artist: String, album: String, artworkURL: URL? = nil) {
        let item = AVPlayerItem(url: url)
        audioPlayer.replaceCurrentItem(with: item)
        currentTrack = title
        currentArtist = artist
        currentAlbum = album
        currentArtworkURL = artworkURL
        play()
        updateNowPlayingInfo()
    }

    public func play() {
        audioPlayer.play()
        isPlaying = true
        updateNowPlayingInfo()
    }

    public func pause() {
        audioPlayer.pause()
        isPlaying = false
        updateNowPlayingInfo()
    }

    public func togglePlayback() {
        if isPlaying { pause() } else { play() }
    }

    public func seek(to seconds: Double) {
        let time = CMTime(seconds: seconds, preferredTimescale: 600)
        audioPlayer.seek(to: time)
    }

    public func setVolume(_ volume: Float) {
        audioPlayer.volume = volume
    }

    private func updateNowPlayingInfo() {
        var nowPlayingInfo: [String: Any] = [
            MPMediaItemPropertyTitle: currentTrack,
            MPMediaItemPropertyArtist: currentArtist,
            MPMediaItemPropertyAlbumTitle: currentAlbum,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: progress,
            MPMediaItemPropertyPlaybackDuration: duration,
        ]

        if let artworkURL = currentArtworkURL {
            if let data = try? Data(contentsOf: artworkURL),
               let image = UIImage(data: data) {
                nowPlayingInfo[MPMediaItemPropertyArtwork] = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
            }
        }

        nowPlayingInfoCenter.nowPlayingInfo = nowPlayingInfo
    }

    public var isConnectedToCarPlay: Bool {
        return CPApplication.shared?.carPlayWindow != nil
    }
}
