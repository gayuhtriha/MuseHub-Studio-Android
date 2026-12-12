package id.gayuh.musehub.studio.core

enum class MainDestination {
    STUDIO,
    ALUR,
    OTAK_SKILL,
    TIM_CLOUD
}

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

enum class LiveRelayEngineMode {
    WEBVIEW_MUSE_LIVE,
    STUDIO_FAST_RELAY
}

enum class ComplexityTier {
    TIER_1_SOLO_DIRECT,
    TIER_2_SINGLE_SPECIALIST,
    TIER_3_FULL_MULTI_AGENT
}

enum class ArtifactKind {
    SPACE,
    ARTIFACT,
    VM_TOOL
}

data class WebTabRuntimeState(
    val containerId: String,
    val currentUrl: String = "https://muse.ai/",
    val pageTitle: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val sentinelDetected: Boolean = false,
    val sentinelLabel: String = ""
)

data class SessionMessage(
    val id: String,
    val senderRole: String,
    val senderLabel: String,
    val sourceAccountHandle: String = "",
    val content: String,
    val timestamp: String
)

data class MuseAccount(
    val id: String,
    val containerId: String,
    val name: String,
    val handle: String,
    val email: String = "",
    val role: String = "Engineering Agent",
    val portalUrl: String = "https://muse.ai/",
    val accentColor: String = "blue",
    val avatarUrl: String = "",
    val status: String = "active",
    val isOrchestrator: Boolean = false,
    val systemPrompt: String = "",
    val memoryContext: String = "",
    val inheritGlobalDna: Boolean = true,
    val subscribedCapsuleIds: List<String> = emptyList(),
    val quickPrompts: List<String> = emptyList(),
    val messages: List<SessionMessage> = emptyList(),
    val lastActiveAt: String = "Baru saja",
    val cooldownUntilMs: Long = 0L,
    val cooldownReason: String = ""
)

data class ProjectArtifact(
    val id: String,
    val projectId: String,
    val title: String,
    val kind: ArtifactKind = ArtifactKind.ARTIFACT,
    val versionNumber: Int = 1,
    val versionLabel: String = "v1",
    val sourceContainerId: String = "CTR-01",
    val authorName: String = "",
    val content: String = "",
    val spaceUrl: String = "",
    val feedbackScore: Int = 0,
    val updatedAt: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class ProjectChatMessage(
    val id: String,
    val projectId: String,
    val senderRole: String,
    val senderName: String,
    val senderContainerId: String = "",
    val displayContent: String,
    val rawContent: String = displayContent,
    val timestamp: String = "",
    val attachmentLabels: List<String> = emptyList()
)

data class ProjectWorkspace(
    val id: String,
    val title: String,
    val status: String = "idle",
    val activeStepLabel: String = "",
    val orchestratorContainerId: String = "",
    val projectSessionUrls: Map<String, String> = emptyMap(),
    val projectRoleOverrides: Map<String, String> = emptyMap(),
    val projectArtifacts: List<ProjectArtifact> = emptyList(),
    val chatMessages: List<ProjectChatMessage> = emptyList(),
    val turnCount: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class SkillVaultItem(
    val id: String,
    val category: String,
    val title: String,
    val summary: String,
    val sourceContainerId: String = "",
    val confidenceScore: Float = 0.72f,
    val version: Int = 1,
    val archived: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class CapabilityEntry(
    val id: String,
    val containerId: String,
    val kind: String = "CLI",
    val name: String,
    val usageNote: String = "",
    val verified: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class DomSelectorConfig(
    val version: Int = 1,
    val chatInput: String = "",
    val sendButton: String = "",
    val stopButton: String = "",
    val assistantBubble: String = "",
    val thinkingExclude: String = "",
    val artifactPanel: String = "",
    val sentinelDialog: String = ""
)

data class TurnLeaseToken(
    val projectId: String,
    val turnId: String,
    val containerId: String,
    val expectedThreadUrl: String,
    val issuedAtMs: Long = System.currentTimeMillis()
)

data class BridgeMessage(
    val id: String,
    val senderType: String,
    val accountId: String = "",
    val senderName: String,
    val senderHandle: String = "",
    val targetAccountHandle: String = "",
    val content: String,
    val timestamp: String
)

data class BridgeChannel(
    val id: String,
    val name: String,
    val topic: String = "",
    val participantIds: List<String> = emptyList(),
    val autoSyncMemory: Boolean = true,
    val messages: List<BridgeMessage> = emptyList(),
    val updatedAt: String = ""
)

data class LiveCommsTurn(
    val id: String,
    val roundNumber: Int,
    val engineLabel: String,
    val fromContainerId: String,
    val fromName: String,
    val fromHandle: String,
    val toContainerId: String,
    val toName: String,
    val toHandle: String,
    val content: String,
    val timestamp: String
)

data class ObsidianMemoryNode(
    val id: String,
    val title: String,
    val content: String,
    val scope: String = "GLOBAL",
    val sourceContainerId: String = "GLOBAL",
    val tags: List<String> = emptyList(),
    val wikiLinks: List<String> = emptyList(),
    val pinned: Boolean = false,
    val updatedAt: String = ""
)

data class CoordinationTask(
    val id: String,
    val title: String,
    val brief: String = "",
    val assignedContainerId: String = "CTR-01",
    val reviewerContainerId: String = "",
    val status: String = "todo",
    val priority: String = "normal",
    val resultSummary: String = "",
    val updatedAt: String = ""
)

data class SharedArtifactItem(
    val id: String,
    val title: String,
    val kind: String = "Keputusan",
    val sourceContainerId: String = "CTR-01",
    val content: String,
    val updatedAt: String = ""
)

data class ProjectCapsule(
    val id: String,
    val name: String,
    val summary: String = "",
    val architecturePatterns: String = "",
    val workflowRules: String = "",
    val lessonsLearned: String = "",
    val updatedAt: String = ""
)

data class EpisodicEntry(
    val id: String,
    val timestamp: String,
    val sourceContainerId: String,
    val sourceAccountName: String = "",
    val summary: String
)

data class SharedCortexState(
    val globalDna: String = "",
    val projectCapsules: List<ProjectCapsule> = emptyList(),
    val episodicBus: List<EpisodicEntry> = emptyList()
)

data class PromptTemplate(
    val id: String,
    val title: String,
    val category: String = "Custom",
    val content: String
)

data class NoteChecklistItem(
    val id: String,
    val text: String,
    val done: Boolean = false
)

data class OperatorNote(
    val id: String,
    val title: String,
    val content: String,
    val category: String = "ide",
    val tags: List<String> = emptyList(),
    val checklist: List<NoteChecklistItem> = emptyList(),
    val pinned: Boolean = false,
    val createdAt: String = "",
    val updatedAt: String = ""
)

data class WorkspaceSnapshot(
    val version: String = "5.4",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val updatedAtIso: String = "",
    val syncNotesToCloud: Boolean = false,
    val layoutMode: Int = 1,
    val accounts: List<MuseAccount> = emptyList(),
    val projectWorkspaces: List<ProjectWorkspace> = emptyList(),
    val skillVault: List<SkillVaultItem> = emptyList(),
    val capabilityLedger: List<CapabilityEntry> = emptyList(),
    val domSelectors: DomSelectorConfig = DomSelectorConfig(),
    val bridges: List<BridgeChannel> = emptyList(),
    val liveCommsTurns: List<LiveCommsTurn> = emptyList(),
    val obsidianNodes: List<ObsidianMemoryNode> = emptyList(),
    val coordinationTasks: List<CoordinationTask> = emptyList(),
    val sharedArtifacts: List<SharedArtifactItem> = emptyList(),
    val sharedCortex: SharedCortexState = SharedCortexState(),
    val promptTemplates: List<PromptTemplate> = MuseCortexEngine.defaultPromptTemplates(),
    val operatorNotes: List<OperatorNote> = emptyList()
)

data class FailoverPlan(
    val updatedAccounts: List<MuseAccount>,
    val updatedCortex: SharedCortexState,
    val nextActiveAccount: MuseAccount?,
    val handoffPacket: String,
    val message: String
)

data class VectorSearchHit(
    val node: ObsidianMemoryNode,
    val scorePercent: Int
)

data class GraphNodeItem(
    val id: String,
    val label: String,
    val kind: String,
    val normX: Float,
    val normY: Float,
    val refNodeId: String? = null
)

data class GraphEdgeItem(
    val fromId: String,
    val toId: String,
    val isWikiLink: Boolean = false
)
