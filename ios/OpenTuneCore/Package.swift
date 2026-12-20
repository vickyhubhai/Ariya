// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "OpenTuneCore",
    platforms: [
        .iOS(.v16),
        .macOS(.v13)
    ],
    products: [
        .library(
            name: "OpenTuneCore",
            targets: ["OpenTuneCore"]),
    ],
    dependencies: [],
    targets: [
        .target(
            name: "OpenTuneCore",
            dependencies: []),
        .testTarget(
            name: "OpenTuneCoreTests",
            dependencies: ["OpenTuneCore"]),
    ]
)
