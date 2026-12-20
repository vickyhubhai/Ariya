import SwiftUI

struct OnlineSearchView: View {
    @ObservedObject var viewModel: SearchViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Group {
                if viewModel.isSearching {
                    ProgressView("Searching online...")
                } else if let error = viewModel.errorMessage, !error.isEmpty {
                    ContentUnavailableView(
                        "Search error",
                        systemImage: "exclamationmark.triangle",
                        description: Text(error)
                    )
                } else {
                    List(viewModel.results) { track in
                        TrackRowView(
                            track: track,
                            isFavorite: viewModel.isFavorite(track),
                            isPlaying: PlaybackManager.shared.currentTrack?.id == track.id && PlaybackManager.shared.isPlaying,
                            onPlay: {
                                PlaybackManager.shared.play(track: track)
                                dismiss()
                            },
                            onToggleFavorite: {
                                viewModel.toggleFavorite(for: track)
                            }
                        )
                    }
                }
            }
            .navigationTitle("Online Search")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}

#Preview {
    OnlineSearchView(viewModel: SearchViewModel())
}
