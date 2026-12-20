import SwiftUI
import OpenTuneCore

@main
struct OpenTuneApp: App {
    @StateObject private var player = AriyaPlayer.shared

    init() {
        UITabBar.appearance().backgroundColor = UIColor.systemBackground
    }

    var body: some Scene {
        WindowGroup {
            TabView {
                NavigationStack {
                    LibraryView()
                }
                .tabItem {
                    Image(systemName: "house.fill")
                    Text("Library")
                }

                NavigationStack {
                    SearchView()
                }
                .tabItem {
                    Image(systemName: "magnifyingglass")
                    Text("Search")
                }

                NavigationStack {
                    PlayerView()
                        .environmentObject(player)
                }
                .tabItem {
                    Image(systemName: "music.note.list")
                    Text("Player")
                }
            }
        }
    }
}
