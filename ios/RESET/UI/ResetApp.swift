import SwiftUI

@main
struct ResetApp: App {
    @StateObject private var store = TrackerStore(didChange: ResetWidgetSync.publish)
    @AppStorage("reset.theme") private var theme: ResetAppearance = .system

    var body: some Scene {
        WindowGroup {
            ResetRoot()
                .environmentObject(store)
                .tint(ResetColor.accent)
                .preferredColorScheme(theme.colorScheme)
        }
    }
}

enum ResetAppearance: String, CaseIterable {
    case system, light, dark

    var label: String {
        switch self {
        case .system: return L10n.text("system_theme")
        case .light: return L10n.text("light_theme")
        case .dark: return L10n.text("dark_theme")
        }
    }

    var colorScheme: ColorScheme? {
        switch self {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }
}

private struct ResetRoot: View {
    private enum Section: String {
        case dashboard, statistics, timeline, settings

        var title: String { L10n.text("tab_\(rawValue)") }
    }

    @EnvironmentObject private var store: TrackerStore
    @State private var section: Section = .dashboard
    @State private var path: [UUID] = []
    @State private var showsEditor = false
    @State private var showsReorder = false

    var body: some View {
        NavigationStack(path: $path) {
            Group {
                if store.loadError == nil {
                    tabs
                } else {
                    ContentUnavailableView {
                        Label("RESET", systemImage: "exclamationmark.triangle")
                    } description: {
                        Text("data_error")
                    } actions: {
                        Button("retry") { try? store.reload() }
                            .buttonStyle(.borderedProminent)
                    }
                }
            }
            .background(ResetColor.background)
            .navigationTitle(section == .dashboard ? "RESET" : section.title)
            .navigationBarTitleDisplayMode(.inline)
            .navigationDestination(for: UUID.self) { id in
                if let record = store.records.first(where: { $0.id == id }) {
                    TrackerDetailView(record: record)
                        .toolbar(.hidden, for: .tabBar)
                } else {
                    ContentUnavailableView(L10n.text("tracker_unavailable"), systemImage: "tray")
                }
            }
            .toolbar {
                if section == .dashboard && store.loadError == nil {
                    ToolbarItem(placement: .principal) {
                        HStack(spacing: 8) {
                            Image("ResetMark")
                                .resizable().scaledToFit().frame(width: 27, height: 27)
                                .accessibilityHidden(true)
                            Text("RESET").font(.headline.weight(.bold)).tracking(3)
                                .accessibilityAddTraits(.isHeader)
                        }
                    }
                    ToolbarItemGroup(placement: .topBarTrailing) {
                        if store.activeRecords.count > 1 {
                            Button {
                                showsReorder = true
                            } label: {
                                Label("reorder_trackers_ios", systemImage: "arrow.up.arrow.down")
                            }
                        }
                        Button {
                            showsEditor = true
                        } label: {
                            Label("add_tracker", systemImage: "plus")
                        }
                        .accessibilityIdentifier("dashboard.addTracker")
                    }
                }
            }
        }
        .sheet(isPresented: $showsEditor) {
            TrackerEditorView(record: nil)
        }
        .sheet(isPresented: $showsReorder) {
            TrackerOrderView(records: store.activeRecords)
        }
        .onOpenURL(perform: openWidget)
    }

    private var tabs: some View {
        TabView(selection: $section) {
            DashboardView(addTracker: { showsEditor = true })
                .tabItem { Label("tab_dashboard", systemImage: "house") }
                .tag(Section.dashboard)
            StatisticsView()
                .tabItem { Label("tab_statistics", systemImage: "chart.bar.xaxis") }
                .tag(Section.statistics)
            TrackerTimelineView()
                .tabItem { Label("tab_timeline", systemImage: "calendar") }
                .tag(Section.timeline)
            ResetSettingsView()
                .tabItem { Label("tab_settings", systemImage: "gearshape") }
                .tag(Section.settings)
        }
    }

    private func openWidget(_ url: URL) {
        guard url.scheme == "inndevs-reset" else { return }
        if url.host == "dashboard" {
            section = .dashboard
            path = []
        } else if url.host == "tracker",
                  let id = UUID(uuidString: url.lastPathComponent),
                  store.activeRecords.contains(where: { $0.id == id }) {
            section = .dashboard
            path = [id]
        }
    }
}

private struct TrackerOrderView: View {
    @EnvironmentObject private var store: TrackerStore
    @Environment(\.dismiss) private var dismiss
    @State private var records: [TrackerRecord]
    @State private var showsError = false

    init(records: [TrackerRecord]) {
        _records = State(initialValue: records)
    }

    var body: some View {
        NavigationStack {
            List {
                ForEach(records) { record in
                    Label(record.tracker.name, systemImage: record.tracker.symbol)
                }
                .onMove { records.move(fromOffsets: $0, toOffset: $1) }
            }
            .environment(\.editMode, .constant(.active))
            .navigationTitle(L10n.text("reorder_trackers_ios"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("save") {
                        do {
                            try store.reorder(records.map(\.id))
                            dismiss()
                        } catch {
                            showsError = true
                        }
                    }
                }
            }
            .dataErrorAlert($showsError)
        }
    }
}
