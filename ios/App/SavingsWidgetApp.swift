import SwiftUI

@main
struct SavingsWidgetApp: App {
    @StateObject private var store = SavingsStore()

    var body: some Scene {
        WindowGroup {
            SavingsListView(store: store)
                .tint(CupertinoPalette.green)
                .environment(\.locale, Locale(identifier: "ko_KR"))
        }
    }
}
