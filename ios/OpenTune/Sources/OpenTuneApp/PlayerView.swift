import SwiftUI
import OpenTuneCore

struct PlayerView: View {
    @EnvironmentObject private var player: AriyaPlayer

    var body: some View {
        VStack(spacing: 24) {
            Spacer()

            VStack(spacing: 8) {
                Text(player.currentTrack)
                    .font(.title2)
                    .fontWeight(.semibold)
                Text(player.currentArtist)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                Text(player.currentAlbum)
                    .font(.caption)
                    .foregroundStyle(.tertiary)
            }

            if let artworkURL = player.currentArtworkURL {
                AsyncImage(url: artworkURL) { image in
                    image
                        .resizable()
                        .aspectRatio(contentMode: .fit)
                } placeholder: {
                    RoundedRectangle(cornerRadius: 12)
                        .fill(Color.secondary.opacity(0.2))
                        .overlay(Image(systemName: "music.note"))
                }
                .frame(width: 240, height: 240)
                .clipShape(RoundedRectangle(cornerRadius: 16))
            } else {
                RoundedRectangle(cornerRadius: 16)
                    .fill(Color.secondary.opacity(0.2))
                    .frame(width: 240, height: 240)
                    .overlay(Image(systemName: "music.note").font(.system(size: 64)))
            }

            Slider(value: Binding(
                get: { player.progress },
                set: { player.seek(to: $0) }
            ), in: 0...max(player.duration, 1)) {
                Text("Progress")
            }
            .padding(.horizontal)

            HStack {
                Text(formatTime(player.progress))
                Spacer()
                Text(formatTime(player.duration))
            }
            .font(.caption2)
            .foregroundStyle(.secondary)
            .padding(.horizontal)

            Button(action: { player.togglePlayback() }) {
                Image(systemName: player.isPlaying ? "pause.circle.fill" : "play.circle.fill")
                    .font(.system(size: 44))
                    .foregroundStyle(.blue)
            }

            HStack(spacing: 30) {
                Button(action: {}) {
                    Image(systemName: "backward.fill")
                        .font(.title2)
                }
                Button(action: {}) {
                    Image(systemName: "forward.fill")
                        .font(.title2)
                }
            }
            .foregroundStyle(.blue)

            Spacer()
        }
        .padding()
        .navigationTitle("Now Playing")
    }

    private func formatTime(_ seconds: Double) -> String {
        guard seconds.isFinite else { return "--:--" }
        let total = Int(seconds)
        let minutes = total / 60
        let secs = total % 60
        return String(format: "%d:%02d", minutes, secs)
    }
}

#Preview {
    PlayerView()
        .environmentObject(AriyaPlayer.shared)
}
