import Foundation
import Combine

@MainActor
public final class SearchViewModel: ObservableObject {
    @Published public var query = ""
    @Published public private(set) var results: [Track] = []
    @Published public private(set) var isSearching = false
    @Published public private(set) var errorMessage: String?

    private let repository = MusicRepository.shared

    public init() {}

    public func search(localTracks: [Track]) {
        guard !query.isEmpty else {
            results = []
            return
        }
        results = repository.searchTracks(query: query)
    }

    public func clearResults() {
        results = []
        query = ""
    }

    public func searchOnline() async {
        guard !query.isEmpty else { return }
        isSearching = true
        defer { isSearching = false }

        do {
            let onlineResults = try await repository.searchOnline(query: query)
            results = onlineResults
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    public func toggleFavorite(for track: Track) {
        repository.toggleFavorite(trackId: track.id)
    }

    public func isFavorite(_ track: Track) -> Bool {
        return repository.isFavorite(trackId: track.id)
    }
}
