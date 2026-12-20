import Foundation
import SwiftUI
import Combine

@MainActor
public final class LibraryViewModel: ObservableObject {
    @Published public private(set) var tracks: [Track] = []
    @Published public private(set) var playlists: [Playlist] = []
    @Published public private(set) var isLoading = false
    @Published public private(set) var errorMessage: String?

    private let repository = MusicRepository.shared

    public init() {
        loadData()
    }

    public func loadData() {
        tracks = repository.tracks
        playlists = repository.playlists
    }

    public func play(track: Track) {
        PlaybackManager.shared.play(track: track)
    }

    public func addTrack(_ track: Track) {
        repository.addTrack(track)
        tracks = repository.tracks
    }

    public func refresh() {
        repository.loadTracks()
        repository.loadPlaylists()
        tracks = repository.tracks
        playlists = repository.playlists
    }

    public func deleteTrack(at offsets: IndexSet) {
        for index in offsets {
            let track = tracks[index]
            repository.removeTrack(withId: track.id)
        }
        tracks.remove(atOffsets: offsets)
    }

    public func toggleFavorite(for track: Track) {
        let isNowFavorite = repository.toggleFavorite(trackId: track.id)
        errorMessage = isNowFavorite ? "Added to favorites" : "Removed from favorites"
    }

    public func isFavorite(_ track: Track) -> Bool {
        return repository.isFavorite(trackId: track.id)
    }

    public var favoriteTracks: [Track] {
        return repository.favoriteTracks
    }
}
