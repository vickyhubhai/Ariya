import SwiftUI
import UIKit

struct PlayerView: View {
    @StateObject private var playbackManager = PlaybackManager.shared
    @StateObject private var viewModel = PlayerViewModel()
    private let remoteCommandManager = RemoteCommandManager.shared
    @State private var sliderValue: Double = 0
    @State private var isSeeking = false
    @State private var showingQueue = false

    var body: some View {
        NavigationStack {
            ZStack {
                Color(.systemBackground).ignoresSafeArea()

                VStack(spacing: 0) {
                    if let track = playbackManager.currentTrack {
                        artworkView

                        VStack(spacing: 8) {
                            Text(track.title)
                                .font(.title2)
                                .fontWeight(.semibold)
                                .lineLimit(1)
                            Text(track.artist)
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                            if let album = track.album {
                                Text(album)
                                    .font(.caption)
                                    .foregroundStyle(.tertiary)
                            }
                        }
                        .padding(.top, 16)

                        Spacer()

                        progressBarView

                        HStack(spacing: 30) {
                            Button(action: {
                                NotificationCenter.default.post(name: .previousTrackRequested, object: nil)
                            }) {
                                Image(systemName: "backward.fill")
                                    .font(.title2)
                                    .foregroundStyle(.blue)
                            }

                            Button(action: {
                                viewModel.playPause()
                            }) {
                                Image(systemName: playbackManager.isPlaying ? "pause.circle.fill" : "play.circle.fill")
                                    .font(.system(size: 56))
                                    .foregroundStyle(.blue)
                            }

                            Button(action: {
                                NotificationCenter.default.post(name: .nextTrackRequested, object: nil)
                            }) {
                                Image(systemName: "forward.fill")
                                    .font(.title2)
                                    .foregroundStyle(.blue)
                            }
                        }
                        .padding(.vertical, 24)

                        HStack(spacing: 40) {
                            Button(action: {}) {
                                Image(systemName: "shuffle")
                                    .font(.title2)
                                    .foregroundStyle(.secondary)
                            }

                            Button(action: { showingQueue = true }) {
                                Image(systemName: "list.bullet")
                                    .font(.title2)
                                    .foregroundStyle(.blue)
                            }

                            Button(action: {
                                if let track = playbackManager.currentTrack {
                                    _ = MusicRepository.shared.toggleFavorite(trackId: track.id)
                                }
                            }) {
                                Image(systemName: playbackManager.currentTrack.map { MusicRepository.shared.isFavorite(trackId: $0.id) ? "heart.fill" : "heart" } ?? "heart")
                                    .font(.title2)
                                    .foregroundStyle(.red)
                            }
                        }
                        .padding(.bottom, 30)

                        Spacer()
                    } else {
                        emptyStateView
                    }
                }
            }
            .navigationTitle("Now Playing")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(action: { showingQueue = true }) {
                        Image(systemName: "list.bullet")
                    }
                }
            }
            .sheet(isPresented: $showingQueue) {
                QueueView()
            }
            .onAppear {
                configureRemoteCommands()
            }
        }
    }

    private var artworkView: some View {
        Group {
            if let track = playbackManager.currentTrack, let artworkURL = track.artworkURL {
                AsyncImage(url: artworkURL) { image in
                    image
                        .resizable()
                        .aspectRatio(contentMode: .fit)
                } placeholder: {
                    RoundedRectangle(cornerRadius: 16)
                        .fill(Color.secondary.opacity(0.15))
                        .overlay(Image(systemName: "music.note").font(.system(size: 64)))
                }
                .frame(width: 240, height: 240)
                .clipShape(RoundedRectangle(cornerRadius: 16))
                .shadow(radius: 8)
            } else {
                RoundedRectangle(cornerRadius: 16)
                    .fill(Color.secondary.opacity(0.15))
                    .frame(width: 240, height: 240)
                    .overlay(Image(systemName: "music.note").font(.system(size: 64)))
            }
        }
        .padding(.top, 40)
    }

    private var progressBarView: some View {
        VStack(spacing: 8) {
            HStack {
                Text(viewModel.formatTime(playbackManager.progress))
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                Spacer()
                Text(viewModel.formatTime(playbackManager.currentTrack?.duration ?? 0))
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            .padding(.horizontal)

            Slider(
                value: Binding(
                    get: { playbackManager.progress },
                    set: { newValue in
                        if !isSeeking {
                            playbackManager.seek(to: newValue)
                        }
                    }
                ),
                in: 0...max(playbackManager.currentTrack?.duration ?? 1, 1),
                onEditingChanged: { seeking in
                    isSeeking = seeking
                    if !seeking {
                        playbackManager.seek(to: playbackManager.progress)
                    }
                }
            )
            .padding(.horizontal)
            .tint(.blue)
        }
    }

    private var emptyStateView: some View {
        ContentUnavailableView(
            "Nothing Playing",
            systemImage: "music.note",
            description: Text("Select a track from your library to start playback")
        )
    }

    private func configureRemoteCommands() {
        remoteCommandManager.configure(
            onPlay: { playbackManager.play() },
            onPause: { playbackManager.pause() },
            onTogglePlayPause: { playbackManager.togglePlayback() },
            onNextTrack: {
                NotificationCenter.default.post(name: .nextTrackRequested, object: nil)
            },
            onPreviousTrack: {
                NotificationCenter.default.post(name: .previousTrackRequested, object: nil)
            },
            onSeek: { position in
                playbackManager.seek(to: position)
            }
        )
    }
}

struct QueueView: View {
    @StateObject private var playbackManager = PlaybackManager.shared
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Group {
                if let track = playbackManager.currentTrack {
                    List {
                        Section("Now Playing") {
                            TrackRowView(
                                track: track,
                                isPlaying: playbackManager.isPlaying,
                                onPlay: { playbackManager.play() },
                                onToggleFavorite: {}
                            )
                        }
                    }
                } else {
                    ContentUnavailableView("Queue is empty", systemImage: "list.bullet")
                }
            }
            .navigationTitle("Playback Queue")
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
    PlayerView()
}
