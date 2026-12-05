import AppIntents

struct SavingsAppEntity: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "적금"
    static let defaultQuery = SavingsEntityQuery()

    let id: String
    let name: String
    var displayRepresentation: DisplayRepresentation { DisplayRepresentation(title: "\(name)") }

    init(_ savings: Savings) {
        id = savings.id
        name = savings.name.isEmpty ? "내 적금" : savings.name
    }
}

struct SavingsEntityQuery: EntityQuery {
    func entities(for identifiers: [String]) async throws -> [SavingsAppEntity] {
        let items = SavingsStore().getAll()
        return identifiers.compactMap { id in items.first { $0.id == id }.map(SavingsAppEntity.init) }
    }

    func suggestedEntities() async throws -> [SavingsAppEntity] {
        SavingsStore().getAll().map(SavingsAppEntity.init)
    }

    func defaultResult() async -> SavingsAppEntity? {
        SavingsStore().getAll().first.map(SavingsAppEntity.init)
    }
}

struct SelectSavingsIntent: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "적금 선택"
    static let description = IntentDescription("위젯에 표시할 적금을 선택하세요. 비워 두면 첫 번째 적금이 표시돼요.")

    @Parameter(title: "적금") var savings: SavingsAppEntity?
}
