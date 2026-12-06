import SwiftUI
import UniformTypeIdentifiers

struct ResetSettingsView: View {
    @EnvironmentObject private var store: TrackerStore
    @EnvironmentObject private var celebrated: CelebratedStore
    @AppStorage("reset.theme") private var theme: ResetAppearance = .system
    @AppStorage("reset.compact") private var compact = false
    @AppStorage("reset.seconds") private var seconds = false
    @AppStorage("reset.estimates") private var estimates = true
    @AppStorage("reset.companion") private var companion = true
    @State private var showsExport = false
    @State private var showsImport = false
    @State private var showsRestore = false
    @State private var showsDelete = false
    @State private var showsMessage = false
    @State private var readingImport = false
    @State private var message = ""
    @State private var export: ExportRequest?
    @State private var pendingBackup: Data?

    var body: some View {
        List {
            Section("display_settings") {
                Picker("appearance", selection: $theme) {
                    ForEach(ResetAppearance.allCases, id: \.self) { Text($0.label).tag($0) }
                }
                Toggle("compact_dashboard", isOn: $compact)
                Toggle("show_seconds", isOn: $seconds)
                Toggle("show_estimates", isOn: $estimates)
                Toggle(L10n.text("settings_companion", L10n.text("rilo_name")), isOn: $companion)
                    .accessibilityIdentifier("settings.companion")
            }
            Section {
                Link(destination: URL(string: "https://inndevs.com/#contact")!) {
                    Label("contact_support", systemImage: "questionmark.circle")
                }
            }
            Section {
                Button("export_json", systemImage: "square.and.arrow.up") { prepareExport(asCSV: false) }
                Button("import_json", systemImage: "square.and.arrow.down") { showsImport = true }
                    .disabled(readingImport)
                Button("export_csv", systemImage: "tablecells") { prepareExport(asCSV: true) }
                if let privacyURL = URL(string: L10n.text("privacy_policy_url")) {
                    Link(destination: privacyURL) { Label("privacy_policy", systemImage: "hand.raised") }
                }
            } header: {
                Text("data_and_privacy")
            } footer: {
                Text("local_data_description")
            }
            Section("archived_trackers") {
                if store.archivedRecords.isEmpty {
                    Text("no_archived_trackers").foregroundStyle(.secondary)
                } else {
                    ForEach(store.archivedRecords) { record in
                        NavigationLink(value: record.id) {
                            HStack(spacing: 10) {
                                TrackerBadge(tracker: record.tracker)
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(record.tracker.name).font(.headline)
                                    if record.tracker.name != record.tracker.category.label {
                                        Text(record.tracker.category.label).font(.caption).foregroundStyle(.secondary)
                                    }
                                }
                            }.padding(.vertical, 4)
                        }
                    }
                }
            }
            Section {
                NavigationLink {
                    ResetAboutView()
                } label: {
                    Label("about", systemImage: "info.circle")
                }
            }
            Section {
                Button("delete_local_data", systemImage: "trash", role: .destructive) { showsDelete = true }
            }
        }
        .scrollContentBackground(.hidden)
        .background(ResetColor.background)
        .fileExporter(isPresented: $showsExport, document: export?.document,
                      contentType: export?.type ?? .json, defaultFilename: export?.name) { result in
            export = nil
            switch result {
            case .success: inform("export_completed")
            case .failure(let error) where (error as? CocoaError)?.code == .userCancelled: break
            case .failure: inform("export_error")
            }
        }
        .fileImporter(isPresented: $showsImport, allowedContentTypes: [.json, .plainText]) { result in
            switch result {
            case .success(let url): prepareImport(url)
            case .failure(let error) where (error as? CocoaError)?.code == .userCancelled: break
            case .failure: inform("import_error")
            }
        }
        .alert("restore_backup", isPresented: $showsRestore) {
            Button("restore", role: .destructive, action: restoreBackup)
            Button("cancel", role: .cancel) { pendingBackup = nil }
        } message: { Text("restore_backup_description") }
        .alert("delete_local_data", isPresented: $showsDelete) {
            Button("delete", role: .destructive, action: deleteLocalData)
            Button("cancel", role: .cancel) {}
        } message: { Text("delete_description") }
        .alert(message, isPresented: $showsMessage) {
            Button("tracker_dialog_ok", role: .cancel) {}
        }
    }

    private func prepareExport(asCSV: Bool) {
        do {
            let data = try asCSV ? store.exportCSV() : store.exportJSON()
            let type: UTType = asCSV ? .commaSeparatedText : .json
            export = ExportRequest(document: ResetFile(data: data), type: type, name: asCSV ? "reset-history" : "reset-backup")
            showsExport = true
        } catch { inform("export_error") }
    }

    private func prepareImport(_ url: URL) {
        readingImport = true
        Task {
            defer { readingImport = false }
            do {
                pendingBackup = try await Task.detached(priority: .userInitiated) {
                    let hasAccess = url.startAccessingSecurityScopedResource()
                    defer { if hasAccess { url.stopAccessingSecurityScopedResource() } }
                    return try Data(contentsOf: url)
                }.value
                showsRestore = true
            } catch { inform("import_error") }
        }
    }

    private func restoreBackup() {
        guard let data = pendingBackup else { return }
        defer { pendingBackup = nil }
        do {
            try store.importJSON(data)
            inform("import_completed")
        } catch { inform("import_error") }
    }

    private func deleteLocalData() {
        do {
            try store.deleteAll()
            theme = .system
            compact = false
            seconds = false
            estimates = true
            companion = true
            celebrated.clear()
            inform("data_deleted")
        } catch { inform("data_error") }
    }

    private func inform(_ key: String) {
        message = L10n.text(key)
        showsMessage = true
    }

    private struct ExportRequest {
        let document: ResetFile
        let type: UTType
        let name: String
    }
}

private struct ResetAboutView: View {
    @AppStorage("reset.companion") private var companion = true

    var body: some View {
        List {
            Section {
                VStack(spacing: 6) {
                    if companion {
                        RiloView(mood: .calm, palette: .surface, interactive: true).frame(width: 96, height: 96)
                    }
                    if let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String {
                        Text(L10n.text("app_version", version)).foregroundStyle(.secondary)
                    }
                }
                .frame(maxWidth: .infinity)
                .listRowBackground(Color.clear)
            }
            Section("recovery_sources") {
                ForEach(RecoveryCatalog.sources, id: \.url) { source in
                    Link(source.label, destination: source.url)
                }
            }
        }
        .scrollContentBackground(.hidden)
        .background(ResetColor.background)
        .navigationTitle(L10n.text("about"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
    }
}

private struct ResetFile: FileDocument {
    static var readableContentTypes: [UTType] { [.json, .commaSeparatedText] }
    let data: Data

    init(data: Data) { self.data = data }

    init(configuration: ReadConfiguration) throws {
        guard let data = configuration.file.regularFileContents else {
            throw CocoaError(.fileReadCorruptFile)
        }
        self.data = data
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}
