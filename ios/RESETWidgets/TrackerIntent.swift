import AppIntents

struct TrackerEntity: AppEntity {
    static let typeDisplayRepresentation = TypeDisplayRepresentation(
        name: LocalizedStringResource("widget_config_heading", defaultValue: "Choose a tracker")
    )
    static let defaultQuery = TrackerQuery()

    let id: String
    let name: String

    init(_ tracker: WidgetTracker) {
        id = tracker.id.uuidString
        name = tracker.name
    }

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: "\(name)")
    }
}

struct TrackerQuery: EntityQuery {
    func entities(for identifiers: [String]) async throws -> [TrackerEntity] {
        let trackers = WidgetSnapshot.read().map(TrackerEntity.init)
        return identifiers.compactMap { id in trackers.first { $0.id == id } }
    }

    func suggestedEntities() async throws -> [TrackerEntity] {
        WidgetSnapshot.read().map(TrackerEntity.init)
    }
}

struct TrackerIntent: WidgetConfigurationIntent {
    static let title = LocalizedStringResource("widget_config_heading", defaultValue: "Choose a tracker")

    @Parameter(title: LocalizedStringResource("widget_config_heading", defaultValue: "Choose a tracker"))
    var tracker: TrackerEntity?
}
