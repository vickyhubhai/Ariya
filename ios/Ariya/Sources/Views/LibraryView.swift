import SwiftUI

struct LibraryView: View {
    @StateObject private var viewModel = LibraryViewModel()
    @StateObject private var playbackManager = PlaybackManager.shared
    @State private var showingAddTrack = false
    @State private var newTrackTitle = ""
    @State private var newTrackArtist = ""

    var body: some View {
        NavigationStack {
            Group {
                if viewModel.tracks.isEmpty {
                    ContentUnavailableView(
                        "No tracks",
                        systemImage: "music.note",
                        description: Text("Add tracks to build your library")
                    )
                } else {
                    List {
                        Section("Your Library") {
                            ForEach(viewModel.tracks) { track in
                                TrackRowView(
                                    track: track,
                                    isFavorite: viewModel.isFavorite(track),
                                    isPlaying: playbackManager.currentTrack?.id == track.id && playbackManager.isPlaying,
                                    onPlay: {
                                        PlaybackManager.shared.play(track: track)
                                    },
                                    onToggleFavorite: {
                                        viewModel.toggleFavorite(for: track)
                                    }
                                )
                                .swipeActions {
                                    Button(role: .destructive) {
                                        viewModel.deleteTrack(at: IndexSet(integer: viewModel.tracks.firstIndex(where: { $0.id == track.id })!))
                                    } label: {
                                        Label("Delete", systemImage: "trash")
                                    }
                                }
                            }
                        }

                        Section("Favorites") {
                            if viewModel.favoriteTracks.isEmpty {
                                Text("No favorite tracks")
                                    .foregroundStyle(.secondary)
                                    .font(.subheadline)
                            } else {
                                ForEach(viewModel.favoriteTracks) { track in
                                    TrackRowView(
                                        track: track,
                                        isFavorite: viewModel.isFavorite(track),
                                        isPlaying: playbackManager.currentTrack?.id == track.id && playbackManager.isPlaying,
                                        onPlay: {
                                            viewModel.play(track: track)
                                        },
                                        onToggleFavorite: {
                                            viewModel.toggleFavorite(for: track)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    .listStyle(.insetGrouped)
                }
            }
            .navigationTitle("Ariya Library")
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button {
                        showingAddTrack = true
                    } label: {
                        Image(systemName: "plus")
                    }
                }
            }
            .alert("Add Track", isPresented: $showingAddTrack) {
                TextField("Title", text: $newTrackTitle)
                TextField("Artist", text: $newTrackArtist)
                Button("Add", action: addTrack)
                Button("Cancel", role: .cancel) {}
            } message: {
                Text("Add a local track to your library")
            }
            .overlay {
                if let error = viewModel.errorMessage, !error.isEmpty {
                    Text(error)
                        .foregroundStyle(.red)
                        .padding()
                        .background(.thinMaterial)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                }
            }
        }
    }

    private func addTrack() {
        guard !newTrackTitle.isEmpty, !newTrackArtist.isEmpty else { return }
        let track = Track(
            id: UUID().uuidString,
            title: newTrackTitle,
            artist: newTrackArtist,
            source: .local
        )
        viewModel.addTrack(track)
        newTrackTitle = ""
        newTrackArtist = ""
    }
}

struct TrackRowView: View {
    let track: Track
    var isFavorite: Bool = false
    let isPlaying: Bool
    let onPlay: () -> Void
    let onToggleFavorite: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: isFavorite ? "star.fill" : "music.note")
                .foregroundStyle(isFavorite ? .yellow : .blue)
                .frame(width: 30)

            VStack(alignment: .leading, spacing: 2) {
                Text(track.title)
                    .font(.body)
                    .fontWeight(.medium)
                    .lineLimit(1)
                Text(track.artist)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                if let album = track.album {
                    Text(album)
                        .font(.caption)
                        .foregroundStyle(.tertiary)
                }
            }

            Spacer()

            HStack(spacing: 16) {
                Button(action: onToggleFavorite) {
                    Image(systemName: isFavorite ? "star.fill" : "star")
                        .foregroundStyle(.yellow)
                }
                .buttonStyle(.plain)

                Button(action: onPlay) {
                    Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                        .foregroundStyle(.white)
                        .frame(width: 32, height: 32)
                        .background(isPlaying ? Color.blue : Color.blue.opacity(0.8))
                        .clipShape(Circle())
                }
                .buttonStyle(.plain)
            }
        }
        .contentShape(Rectangle())
        .onTapGesture {
            onPlay()
        }
    }
}

#Preview {
    LibraryView()
}
