import SwiftUI

struct LibraryView: View {
    @State private var tracks = [
        Track(title: "Track One", artist: "Artist A", album: "Album 1"),
        Track(title: "Track Two", artist: "Artist B", album: "Album 2"),
        Track(title: "Track Three", artist: "Artist C", album: "Album 3"),
    ]

    var body: some View {
        List(tracks) { track in
            HStack {
                Image(systemName: "music.note")
                    .foregroundStyle(.blue)
                    .frame(width: 40)
                VStack(alignment: .leading) {
                    Text(track.title).font(.headline)
                    Text(track.artist).font(.subheadline).foregroundStyle(.secondary)
                }
                Spacer()
            }
            .contentShape(Rectangle())
        }
        .navigationTitle("Library")
    }
}

struct Track: Identifiable {
    let id = UUID()
    let title: String
    let artist: String
    let album: String
}

#Preview {
    LibraryView()
}
