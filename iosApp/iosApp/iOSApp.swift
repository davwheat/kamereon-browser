import Shared
import SwiftUI

@main
struct iOSApp: App {
    init() {
        MainViewControllerKt.startKamereon()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
