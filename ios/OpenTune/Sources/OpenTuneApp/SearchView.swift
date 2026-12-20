import SwiftUI

struct SearchView: View {
    @State private var query = ""
    @State private var results: [Track] = []

    var body: some View {
        NavigationStack {
            VStack {
                TextField("Search tracks...", text: $query)
                    .textFieldStyle(.roundedBorder)
                    .padding()

                List(results) { track in
                    HStack {
                        Image(systemName: "magnifyingglass")
                            .frame(width: 40)
                        VStack(alignment: .leading) {
                            Text(track.title).font(.headline)
                            Text(track.artist).font(.subheadline).foregroundStyle(.secondary)
                        }
                        Spacer()
                    }
                }

                if results.isEmpty && !query.isEmpty {
                    ContentUnavailableView("No results", systemImage: "magnifyingglass")
                }
            }
            .navigationTitle("Search")
            .searchable(text: $query, prompt: "Search for tracks")
            .onChange(of: query) { oldValue, newValue in
                if newValue.isEmpty {
                    results = []
                } else {
                    results = [
                        Track(title: "\(newValue) Result 1", artist: "Artist A", album: "Album 1"),
                        Track(title: "\(newValue) Result 2", artist: "Artist B", album: "Album 2"),
                    ]
                }
            }
        }
    }
}

#Preview {
    SearchView()
}
