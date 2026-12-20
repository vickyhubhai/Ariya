import Foundation

public final class NetworkManager {
    public static let shared = NetworkManager()
    private let session = URLSession.shared

    private struct ITunesSearchResponse: Decodable {
        let results: [ITunesTrack]
    }

    private struct ITunesTrack: Decodable {
        let trackId: Int?
        let trackName: String?
        let artistName: String?
        let collectionName: String?
        let trackTimeMillis: Int?
        let artworkUrl100: String?
        let previewUrl: String?
    }

    private enum Endpoints {
        static let search = "https://itunes.apple.com/search"
        static let healthCheck = "https://itunes.apple.com/lookup?id=1"
    }

    private init() {}

    public func searchTracks(query: String) async throws -> [Track] {
        guard var components = URLComponents(string: Endpoints.search) else {
            throw NetworkError.invalidURL
        }
        components.queryItems = [
            URLQueryItem(name: "term", value: query),
            URLQueryItem(name: "media", value: "music"),
            URLQueryItem(name: "entity", value: "song"),
            URLQueryItem(name: "limit", value: "25"),
        ]

        guard let url = components.url else {
            throw NetworkError.invalidURL
        }

        let (data, response) = try await session.data(from: url)

        guard let httpResponse = response as? HTTPURLResponse,
              (200...299).contains(httpResponse.statusCode) else {
            throw NetworkError.invalidResponse
        }

        do {
            let decoded = try JSONDecoder().decode(ITunesSearchResponse.self, from: data)
            return decoded.results.compactMap { item in
                guard let title = item.trackName,
                      let artist = item.artistName else { return nil }
                let highResArtwork = item.artworkUrl100?
                    .replacingOccurrences(of: "100x100bb", with: "600x600bb")
                return Track(
                    id: String(item.trackId ?? abs(title.hashValue)),
                    title: title,
                    artist: artist,
                    album: item.collectionName,
                    duration: Double(item.trackTimeMillis ?? 0) / 1000.0,
                    artworkURL: highResArtwork.flatMap(URL.init(string:)),
                    streamURL: item.previewUrl.flatMap(URL.init(string:)),
                    source: .streaming
                )
            }
        } catch {
            throw NetworkError.decodingError(error)
        }
    }

    public func fetchStreamURL(for trackId: String) async throws -> URL? {
        guard var components = URLComponents(string: "https://itunes.apple.com/lookup") else {
            throw NetworkError.invalidURL
        }
        components.queryItems = [URLQueryItem(name: "id", value: trackId)]
        guard let url = components.url else {
            throw NetworkError.invalidURL
        }

        let (data, response) = try await session.data(from: url)
        guard let httpResponse = response as? HTTPURLResponse,
              (200...299).contains(httpResponse.statusCode) else {
            throw NetworkError.invalidResponse
        }

        let decoded = try JSONDecoder().decode(ITunesSearchResponse.self, from: data)
        return decoded.results.first?.previewUrl.flatMap(URL.init(string:))
    }

    public func checkConnectivity() async -> Bool {
        guard let url = URL(string: Endpoints.healthCheck) else { return false }
        var request = URLRequest(url: url)
        request.timeoutInterval = 5
        request.httpMethod = "HEAD"

        do {
            let (_, response) = try await session.data(for: request)
            guard let status = (response as? HTTPURLResponse)?.statusCode else { return false }
            return (200...399).contains(status)
        } catch {
            return false
        }
    }
}

public enum NetworkError: LocalizedError {
    case invalidURL
    case invalidResponse
    case decodingError(Error)
    case noConnection

    public var errorDescription: String? {
        switch self {
        case .invalidURL: return "Invalid URL"
        case .invalidResponse: return "Invalid server response"
        case .decodingError(let error): return "Failed to decode response: \(error.localizedDescription)"
        case .noConnection: return "No internet connection"
        }
    }
}
