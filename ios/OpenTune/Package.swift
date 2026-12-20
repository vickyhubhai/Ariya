// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "OpenTune",
    platforms: [
        .iOS(.v16),
        .macOS(.v13)
    ],
    products: [
        .app(name: "OpenTune", targets: ["OpenTuneApp"]),
    ],
    dependencies: [
        .package(path: "../OpenTuneCore"),
    ],
    targets: [
        .target(
            name: "OpenTuneApp",
            dependencies: ["OpenTuneCore"],
            resources: [
                .process("Resources")
            ]),
        .testTarget(
            name: "OpenTuneAppTests",
            dependencies: ["OpenTuneApp"]),
    ]
)
