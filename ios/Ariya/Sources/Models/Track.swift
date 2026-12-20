import Foundation

public struct Track: Identifiable, Codable, Equatable, Sendable {
    public let id: String
    public let title: String
    public let artist: String
    public let album: String?
    public let duration: TimeInterval
    public let artworkURL: URL?
    public let streamURL: URL?
    public let source: TrackSource
    public let addedAt: Date

    public init(
        id: String,
        title: String,
        artist: String,
        album: String? = nil,
        duration: TimeInterval = 0,
        artworkURL: URL? = nil,
        streamURL: URL? = nil,
        source: TrackSource = .local,
        addedAt: Date = Date()
    ) {
        self.id = id
        self.title = title
        self.artist = artist
        self.album = album
        self.duration = duration
        self.artworkURL = artworkURL
        self.streamURL = streamURL
        self.source = source
        self.addedAt = addedAt
    }

    public var formattedDuration: String {
        let total = Int(duration)
        let minutes = total / 60
        let seconds = total % 60
        return String(format: "%d:%02d", minutes, seconds)
    }
}

public enum TrackSource: String, Codable, Sendable, CaseIterable {
    case local = "local"
    case online = "online"
    case streaming = "streaming"
}

public struct Playlist: Identifiable, Codable, Equatable, Sendable {
    public let id: String
    public var name: String
    public var trackIds: [String]
    public let createdAt: Date
    public var isFavorite: Bool

    public init(
        id: String = UUID().uuidString,
        name: String,
        trackIds: [String] = [],
        createdAt: Date = Date(),
        isFavorite: Bool = false
    ) {
        self.id = id
        self.name = name
        self.trackIds = trackIds
        self.createdAt = createdAt
        self.isFavorite = isFavorite
    }
}

public struct PlaybackQueueItem: Identifiable, Sendable {
    public let id: String
    public let track: Track
    public let position: Int

    public init(id: String = UUID().uuidString, track: Track, position: Int) {
        self.id = id
        self.track = track
        self.position = position
    }
}

public enum PlaybackState: Equatable, Sendable {
    case stopped
    case playing
    case paused
    case buffering
    case error(String)
}
