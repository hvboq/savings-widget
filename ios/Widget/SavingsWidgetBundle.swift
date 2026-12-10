import SwiftUI
import WidgetKit

@main
struct SavingsWidgetBundle: WidgetBundle {
    var body: some Widget {
        SavingsSingleWidget()
        SavingsPortfolioWidget()
    }
}

#Preview("납입 일정", as: .systemLarge) {
    SavingsSingleWidget()
} timeline: {
    SavingsEntry.sample()
    SavingsEntry(date: .now, savings: nil)
}

#Preview("잠금 화면", as: .accessoryRectangular) {
    SavingsSingleWidget()
} timeline: {
    SavingsEntry.sample()
}

#Preview("포트폴리오", as: .systemMedium) {
    SavingsPortfolioWidget()
} timeline: {
    PortfolioEntry.sample()
}
