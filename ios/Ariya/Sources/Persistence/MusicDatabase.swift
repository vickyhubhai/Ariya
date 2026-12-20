import Foundation

public final class MusicDatabase {
    public static let shared = MusicDatabase()
    private let userDefaults = UserDefaults(suiteName: "group.com.ariya.music") ?? UserDefaults.standard

    private enum Keys {
        static let tracks = "ariya_saved_tracks"
        static let playlists = "ariya_playlists"
        static let favorites = "ariya_favorite_track_ids"
        static let settings = "ariya_settings"
    }

    private init() {}

    public func saveTracks(_ tracks: [Track]) {
        if let data = try? JSONEncoder().encode(tracks) {
            userDefaults.set(data, forKey: Keys.tracks)
        }
    }

    public func loadTracks() -> [Track] {
        guard let data = userDefaults.data(forKey: Keys.tracks),
              let tracks = try? JSONDecoder().decode([Track].self, from: data) else {
            return []
        }
        return tracks
    }

    public func savePlaylists(_ playlists: [Playlist]) {
        if let data = try? JSONEncoder().encode(playlists) {
            userDefaults.set(data, forKey: Keys.playlists)
        }
    }

    public func loadPlaylists() -> [Playlist] {
        guard let data = userDefaults.data(forKey: Keys.playlists),
              let playlists = try? JSONDecoder().decode([Playlist].self, from: data) else {
            return []
        }
        return playlists
    }

    public func saveFavoriteTrackIds(_ ids: Set<String>) {
        userDefaults.set(Array(ids), forKey: Keys.favorites)
    }

    public func loadFavoriteTrackIds() -> Set<String> {
        guard let ids = userDefaults.array(forKey: Keys.favorites) as? [String] else {
            return []
        }
        return Set(ids)
    }

    public func toggleFavorite(trackId: String) -> Bool {
        var favorites = loadFavoriteTrackIds()
        if favorites.contains(trackId) {
            favorites.remove(trackId)
        } else {
            favorites.insert(trackId)
        }
        saveFavoriteTrackIds(favorites)
        return favorites.contains(trackId)
    }

    public func isFavorite(trackId: String) -> Bool {
        return loadFavoriteTrackIds().contains(trackId)
    }

    public func saveSetting<T: Codable>(_ value: T, forKey key: String) {
        if let data = try? JSONEncoder().encode(value) {
            userDefaults.set(data, forKey: key)
        }
    }

    public func loadSetting<T: Codable>(forKey key: String, as type: T.Type) -> T? {
        guard let data = userDefaults.data(forKey: key),
              let value = try? JSONDecoder().decode(T.self, from: data) else {
            return nil
        }
        return value
    }

    public func removeSetting(forKey key: String) {
        userDefaults.removeObject(forKey: key)
    }

    public func sync() {
        userDefaults.synchronize()
    }
}
