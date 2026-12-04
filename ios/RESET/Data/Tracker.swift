import Foundation

enum Category: String, Codable, CaseIterable, Identifiable {
    case nicotine = "NICOTINE"
    case alcohol = "ALCOHOL"
    case cannabis = "CANNABIS"
    case caffeine = "CAFFEINE"
    case sugar = "SUGAR"
    case socialMedia = "SOCIAL_MEDIA"
    case gambling = "GAMBLING"
    case custom = "CUSTOM"

    var id: String { rawValue }
}

struct Tracker: Codable, Equatable, Identifiable {
    var id: UUID
    var name: String
    var category: Category
    var icon: String
    var color: String
    var createdAt: Date
    var targetAt: Date?
    var dailyConsumption: Double?
    var consumptionUnit: String?
    private var storedDailyCost: BackupDecimal?
    var currency: String?
    var sortOrder: Int
    var archivedAt: Date?
    private var storedDailyLostTime: BackupDuration?

    private enum CodingKeys: String, CodingKey {
        case id, name, category, icon, color, createdAt, targetAt, dailyConsumption, consumptionUnit
        case storedDailyCost = "dailyCost"
        case currency, sortOrder, archivedAt
        case storedDailyLostTime = "dailyLostTime"
    }

    var dailyCost: Decimal? {
        get { storedDailyCost?.value }
        set {
            if newValue != storedDailyCost?.value {
                storedDailyCost = newValue.map(BackupDecimal.init)
            }
        }
    }

    var dailyLostTime: TimeInterval? {
        get { storedDailyLostTime?.value }
        set {
            if newValue != storedDailyLostTime?.value {
                storedDailyLostTime = newValue.map(BackupDuration.init)
            }
        }
    }

    init(id: UUID, draft: TrackerDraft, createdAt: Date, sortOrder: Int) {
        self.id = id
        name = draft.name
        category = draft.category
        icon = draft.icon
        color = draft.color
        self.createdAt = createdAt
        targetAt = draft.targetAt
        dailyConsumption = draft.dailyConsumption
        consumptionUnit = draft.consumptionUnit
        storedDailyCost = draft.dailyCost.map(BackupDecimal.init)
        currency = draft.currency
        self.sortOrder = sortOrder
        storedDailyLostTime = draft.dailyLostTime.map(BackupDuration.init)
    }

    mutating func apply(_ draft: TrackerDraft) {
        name = draft.name
        category = draft.category
        icon = draft.icon
        color = draft.color
        targetAt = draft.targetAt
        dailyConsumption = draft.dailyConsumption
        consumptionUnit = draft.consumptionUnit
        dailyCost = draft.dailyCost
        currency = draft.currency
        dailyLostTime = draft.dailyLostTime
    }
}

struct AbstinenceSession: Codable, Equatable, Identifiable {
    var id: UUID
    var trackerId: UUID
    var startedAt: Date
    var endedAt: Date?
    var note: String?
}

struct Milestone: Codable, Equatable, Identifiable {
    var id: UUID
    var trackerId: UUID
    var durationSeconds: Int64
    var title: String
}

struct JournalEntry: Codable, Equatable, Identifiable {
    var id: UUID
    var trackerId: UUID
    var createdAt: Date
    var content: String
}

struct TrackerRecord: Codable, Equatable, Identifiable {
    var tracker: Tracker
    var sessions: [AbstinenceSession]
    var milestones: [Milestone]
    var journalEntries: [JournalEntry]

    var id: UUID { tracker.id }
    var activeSession: AbstinenceSession? { sessions.last { $0.endedAt == nil } }

    init(tracker: Tracker, sessions: [AbstinenceSession], milestones: [Milestone], journalEntries: [JournalEntry] = []) {
        self.tracker = tracker
        self.sessions = sessions
        self.milestones = milestones
        self.journalEntries = journalEntries
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        tracker = try container.decode(Tracker.self, forKey: .tracker)
        sessions = try container.decode([AbstinenceSession].self, forKey: .sessions)
        milestones = try container.decode([Milestone].self, forKey: .milestones)
        journalEntries = container.contains(.journalEntries) ? try container.decode([JournalEntry].self, forKey: .journalEntries) : []
    }
}

struct TrackerDraft {
    var name: String
    var category: Category
    var icon: String
    var color: String
    var startedAt: Date
    var targetAt: Date? = nil
    var dailyConsumption: Double? = nil
    var consumptionUnit: String? = nil
    var dailyCost: Decimal? = nil
    var currency: String? = nil
    var milestones = MilestoneDraft.defaults
    var dailyLostTime: TimeInterval? = nil
}

struct MilestoneDraft: Equatable {
    var durationSeconds: Int64
    var title: String

    static let defaults = [MilestoneDraft(durationSeconds: 43_200, title: "")] +
        [1, 3, 7, 14, 30, 60, 90, 180, 365, 730, 1_095, 1_460, 1_825].map {
            MilestoneDraft(durationSeconds: $0 * 86_400, title: "")
        }
}
