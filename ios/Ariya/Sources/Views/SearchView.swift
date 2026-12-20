import SwiftUI

struct SearchView: View {
    @StateObject private var viewModel = SearchViewModel()
    @StateObject private var libraryViewModel = LibraryViewModel()
    @State private var showingOnlineSearch = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                SearchBar(text: $viewModel.query, onSearch: {
                    viewModel.search(localTracks: libraryViewModel.tracks)
                })

                Divider()

                HStack {
                    Text("Local Library")
                        .font(.headline)
                        .padding(.leading)
                    Spacer()
                    Button("Online Search") {
                        showingOnlineSearch = true
                    }
                    .font(.subheadline)
                    .foregroundStyle(.blue)
                    .padding(.trailing)
                }

                if viewModel.query.isEmpty {
                    ContentUnavailableView(
                        "Search tracks",
                        systemImage: "magnifyingglass",
                        description: Text("Enter a search term to find music in your library")
                    )
                } else if viewModel.results.isEmpty {
                    ContentUnavailableView(
                        "No results",
                        systemImage: "magnifyingglass",
                        description: Text("No tracks matching \"\(viewModel.query)\"")
                    )
                } else {
                    List(viewModel.results) { track in
                        TrackRowView(
                            track: track,
                            isFavorite: viewModel.isFavorite(track),
                            isPlaying: PlaybackManager.shared.currentTrack?.id == track.id && PlaybackManager.shared.isPlaying,
                            onPlay: {
                                PlaybackManager.shared.play(track: track)
                            },
                            onToggleFavorite: {
                                viewModel.toggleFavorite(for: track)
                            }
                        )
                    }
                }

                if viewModel.isSearching {
                    ProgressView()
                        .padding()
                }

                if let error = viewModel.errorMessage, !error.isEmpty {
                    Text(error)
                        .foregroundStyle(.red)
                        .font(.caption)
                        .padding()
                }

                Spacer()
            }
            .navigationTitle("Search")
            .sheet(isPresented: $showingOnlineSearch) {
                OnlineSearchView(viewModel: viewModel)
            }
        }
    }
}

struct SearchBar: View {
    @Binding var text: String
    let onSearch: () -> Void

    var body: some View {
        HStack {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(.secondary)
            TextField("Search tracks...", text: $text, onCommit: onSearch)
            if !text.isEmpty {
                Button(action: { text = "" }) {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(.thinMaterial)
        .cornerRadius(10)
        .padding()
    }
}

#Preview {
    SearchView()
}
