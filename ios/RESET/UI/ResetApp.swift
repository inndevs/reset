import SwiftUI
import UniformTypeIdentifiers

@main
struct ResetApp: App {
    @StateObject private var store = TrackerStore(didChange: ResetWidgetSync.publish)
    @StateObject private var celebrated = CelebratedStore()
    @AppStorage("reset.theme") private var theme: ResetAppearance = .system

    var body: some Scene {
        WindowGroup {
            ResetRoot()
                .environmentObject(store)
                .environmentObject(celebrated)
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

/// What "Delete local data" resets besides the trackers: the display settings and the celebrated milestones.
@MainActor
enum ResetPreferences {
    static let keys = ["reset.theme", "reset.compact", "reset.seconds", "reset.estimates", "reset.companion"]

    /// Removing a key returns its `@AppStorage` to the default.
    static func clear(celebrated: CelebratedStore, defaults: UserDefaults = .standard) {
        keys.forEach(defaults.removeObject(forKey:))
        celebrated.clear()
    }
}

private struct ResetRoot: View {
    private enum Section: String {
        case dashboard, statistics, timeline, settings

        var title: String { L10n.text("tab_\(rawValue)") }
    }

    private struct EditorRequest: Identifiable {
        let id = UUID()
        let category: Category?
    }

    @EnvironmentObject private var store: TrackerStore
    @EnvironmentObject private var celebrated: CelebratedStore
    @Environment(\.scenePhase) private var scenePhase
    @State private var section: Section = .dashboard
    @State private var path: [UUID] = []
    @State private var editor: EditorRequest?
    @State private var showsReorder = false
    private let minute = Timer.publish(every: 60, on: .main, in: .common).autoconnect()

    var body: some View {
        NavigationStack(path: $path) {
            Group {
                if store.loadError == nil {
                    tabs
                } else {
                    LoadFailureView()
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
                            editor = EditorRequest(category: nil)
                        } label: {
                            Label("add_tracker", systemImage: "plus")
                        }
                        .accessibilityIdentifier("dashboard.addTracker")
                    }
                }
            }
        }
        .sheet(item: $editor) { request in
            TrackerEditorView(record: nil, category: request.category)
        }
        .sheet(isPresented: $showsReorder) {
            TrackerOrderView(records: store.activeRecords)
        }
        .onOpenURL(perform: openWidget)
        // Milestones that are old news must not all celebrate at once after an update or a restore.
        .onChange(of: store.records, initial: true) { settle() }
        .onChange(of: scenePhase) { settle() }
        .onReceive(minute) { _ in settle() }
    }

    private func settle() {
        if store.loadError == nil { celebrated.settle(records: store.records) }
    }

    private var tabs: some View {
        TabView(selection: $section) {
            DashboardView(addTracker: { editor = EditorRequest(category: $0) })
                .tabItem { Label("tab_dashboard", systemImage: "house") }
                .tag(Section.dashboard)
            StatisticsView(addTracker: { editor = EditorRequest(category: nil) })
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

/// Shown when the stored trackers cannot be read. Retrying alone would be a dead end, so a
/// backup can be restored or the device data cleared. The unreadable file can be exported
/// first, as it is: clearing removes it for good.
private struct LoadFailureView: View {
    @EnvironmentObject private var store: TrackerStore
    @EnvironmentObject private var celebrated: CelebratedStore
    @State private var showsImport = false
    @State private var showsExport = false
    @State private var showsDelete = false
    @State private var unreadable: ResetFile?
    @State private var failure: String?

    var body: some View {
        ContentUnavailableView {
            Label("RESET", systemImage: "exclamationmark.triangle")
        } description: {
            Text("data_error")
        } actions: {
            Button("retry") { try? store.reload() }
                .buttonStyle(.borderedProminent)
                .accessibilityIdentifier("loadFailure.retry")
            Button("import_json", systemImage: "square.and.arrow.down") { showsImport = true }
                .accessibilityIdentifier("loadFailure.import")
            Button("export_json", systemImage: "square.and.arrow.up") {
                do {
                    unreadable = ResetFile(data: try store.unreadableData())
                    showsExport = true
                } catch { failure = L10n.text("export_error") }
            }
            .accessibilityIdentifier("loadFailure.export")
            Button("delete_local_data", systemImage: "trash", role: .destructive) { showsDelete = true }
                .accessibilityIdentifier("loadFailure.delete")
        }
        .fileImporter(isPresented: $showsImport, allowedContentTypes: [.json, .plainText]) { result in
            guard case .success(let url) = result else { return }
            let hasAccess = url.startAccessingSecurityScopedResource()
            defer { if hasAccess { url.stopAccessingSecurityScopedResource() } }
            do {
                try store.recover(with: Data(contentsOf: url))
            } catch { failure = L10n.text("import_error") }
        }
        .fileExporter(isPresented: $showsExport, document: unreadable, contentType: .json,
                      defaultFilename: "reset-unreadable") { result in
            unreadable = nil
            if case .failure(let error) = result, (error as? CocoaError)?.code != .userCancelled {
                failure = L10n.text("export_error")
            }
        }
        .alert("delete_local_data", isPresented: $showsDelete) {
            Button("delete", role: .destructive) {
                do {
                    try store.recover()
                    ResetPreferences.clear(celebrated: celebrated)
                } catch { failure = L10n.text("data_error") }
            }
            Button("cancel", role: .cancel) {}
        } message: { Text("delete_description") }
        .alert(failure ?? "", isPresented: .init(get: { failure != nil }, set: { if !$0 { failure = nil } })) {
            Button("tracker_dialog_ok", role: .cancel) {}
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
