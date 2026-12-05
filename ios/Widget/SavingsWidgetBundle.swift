import SwiftUI
import WidgetKit

@main
struct SavingsWidgetBundle: WidgetBundle {
    var body: some Widget { SavingsPlaceholderWidget() }
}

private struct PlaceholderEntry: TimelineEntry { let date: Date }

private struct PlaceholderProvider: TimelineProvider {
    func placeholder(in context: Context) -> PlaceholderEntry { .init(date: .now) }
    func getSnapshot(in context: Context, completion: @escaping (PlaceholderEntry) -> Void) {
        completion(placeholder(in: context))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<PlaceholderEntry>) -> Void) {
        completion(Timeline(entries: [placeholder(in: context)], policy: .never))
    }
}

private struct SavingsPlaceholderWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "SavingsWidget", provider: PlaceholderProvider()) { _ in
            Label("내 적금", systemImage: "wonsign.circle")
                .foregroundStyle(CupertinoPalette.onGreenContainer)
                .containerBackground(CupertinoPalette.greenContainer, for: .widget)
        }
        .configurationDisplayName("적금 위젯")
        .description("적금 현황을 홈 화면에서 확인하세요.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}
