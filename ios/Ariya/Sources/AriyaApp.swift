import SwiftUI
import UIKit

@main
struct AriyaApp: App {
    @StateObject private var playbackManager = PlaybackManager.shared

    init() {
        UITabBar.appearance().backgroundColor = UIColor.systemBackground
        UINavigationBar.appearance().tintColor = UIColor.systemBlue
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(playbackManager)
        }
    }
}
