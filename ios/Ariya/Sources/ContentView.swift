import SwiftUI

struct ContentView: View {
    var body: some View {
        TabView {
            LibraryView()
                .tabItem {
                    Image(systemName: "house.fill")
                    Text("Library")
                }

            SearchView()
                .tabItem {
                    Image(systemName: "magnifyingglass")
                    Text("Search")
                }

            PlayerView()
                .tabItem {
                    Image(systemName: "music.note.list")
                    Text("Player")
                }
        }
        .tint(.blue)
    }
}

#Preview {
    ContentView()
}
