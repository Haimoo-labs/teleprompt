// swift-tools-version: 5.9
import PackageDescription
let package = Package(name: "PromptCore", platforms: [.iOS(.v17), .macOS(.v13)],
    products: [.library(name: "PromptCore", targets: ["PromptCore"])],
    targets: [.target(name: "PromptCore"), .testTarget(name: "PromptCoreTests", dependencies: ["PromptCore"])])
