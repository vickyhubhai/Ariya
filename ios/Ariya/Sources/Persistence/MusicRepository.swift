import Foundation
import Combine

@MainActor
public final class MusicRepository: ObservableObject {
    public static let shared = MusicRepository()
    private let database = MusicDatabase.shared
    private let networkManager = NetworkManager.shared

    @Published public private(set) var tracks: [Track] = []
    @Published public private(set) var playlists: [Playlist] = []
    @Published public private(set) var isLoading = false
    @Published public private(set) var errorMessage: String?

    private init() {
        tracks = database.loadTracks()
        playlists = database.loadPlaylists()
    }

    // MARK: - Tracks

    public func loadTracks() {
        tracks = database.loadTracks()
    }

    public func addTrack(_ track: Track) {
        tracks.append(track)
        database.saveTracks(tracks)
    }

    public func removeTrack(withId id: String) {
        tracks.removeAll { $0.id == id }
        database.saveTracks(tracks)
    }

    public func searchTracks(query: String) -> [Track] {
        guard !query.isEmpty else { return tracks }
        return tracks.filter {
            $0.title.localizedCaseInsensitiveContains(query) ||
            $0.artist.localizedCaseInsensitiveContains(query) ||
            $0.album?.localizedCaseInsensitiveContains(query) == true
        }
    }

    public func getTrack(withId id: String) -> Track? {
        return tracks.first { $0.id == id }
    }

    public func toggleFavorite(trackId: String) -> Bool {
        return database.toggleFavorite(trackId: trackId)
    }

    public func isFavorite(trackId: String) -> Bool {
        return database.isFavorite(trackId: trackId)
    }

    public var favoriteTracks: [Track] {
        let favoriteIds = database.loadFavoriteTrackIds()
        return tracks.filter { favoriteIds.contains($0.id) }
    }

    // MARK: - Playlists

    public func loadPlaylists() {
        playlists = database.loadPlaylists()
    }

    public func createPlaylist(name: String) {
        let playlist = Playlist(name: name)
        playlists.append(playlist)
        database.savePlaylists(playlists)
    }

    public func deletePlaylist(withId id: String) {
        playlists.removeAll { $0.id == id }
        database.savePlaylists(playlists)
    }

    public func addTrackToPlaylist(trackId: String, playlistId: String) {
        guard let index = playlists.firstIndex(where: { $0.id == playlistId }),
              !playlists[index].trackIds.contains(trackId) else { return }
        playlists[index].trackIds.append(trackId)
        database.savePlaylists(playlists)
    }

    public func removeTrackFromPlaylist(trackId: String, playlistId: String) {
        guard let index = playlists.firstIndex(where: { $0.id == playlistId }) else { return }
        playlists[index].trackIds.removeAll { $0 == trackId }
        database.savePlaylists(playlists)
    }

    public func getPlaylist(withId id: String) -> Playlist? {
        return playlists.first { $0.id == id }
    }

    public func getTracksInPlaylist(_ playlist: Playlist) -> [Track] {
        return playlist.trackIds.compactMap { getTrack(withId: $0) }
    }

    // MARK: - Network

    public func searchOnline(query: String) async throws -> [Track] {
        isLoading = true
        defer { isLoading = false }
        do {
            let results = try await networkManager.searchTracks(query: query)
            return results
        } catch {
            errorMessage = error.localizedDescription
            throw error
        }
    }

    public func fetchTrackStreamURL(for trackId: String) async throws -> URL? {
        return try await networkManager.fetchStreamURL(for: trackId)
    }
}
