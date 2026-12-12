package id.gayuh.musehub.studio.core

import java.util.Locale

data class DelegationDirective(
    val targetHandle: String,
    val taskPrompt: String
)

data class TechNeedDirective(
    val title: String,
    val detail: String
)

data class TechReadyDirective(
    val title: String,
    val detail: String
)

data class ParsedSkillDirective(
    val category: String,
    val title: String,
    val summary: String
)

data class ParsedProtocolOutput(
    val roleOverrides: Map<String, String> = emptyMap(),
    val delegations: List<DelegationDirective> = emptyList(),
    val techNeeds: List<TechNeedDirective> = emptyList(),
    val techApprovals: List<String> = emptyList(),
    val techReadies: List<TechReadyDirective> = emptyList(),
    val skills: List<ParsedSkillDirective> = emptyList(),
    val isFinal: Boolean = true,
    val cleanDisplayText: String = ""
)

object MuseProtocolParser {

    const val MAX_ENVELOPE_CHARS = 6500
    const val MAX_DELTA_CHARS = 790

    private val ROLE_TAG_REGEX = Regex("""\[MH_ROLE:(@?[a-zA-Z0-9._-]+)\](.*?)(?:\[/MH_ROLE\]|(?=\[MH_)|$)""", RegexOption.DOT_MATCHES_ALL)
    private val DEL_TAG_REGEX = Regex("""\[MH_DEL:(@?[a-zA-Z0-9._-]+)\](.*?)(?:\[/MH_DEL\]|(?=\[MH_)|$)""", RegexOption.DOT_MATCHES_ALL)
    private val TECH_NEED_REGEX = Regex("""\[MH_TECH_NEED(?::\s*([^\]]+))?\](.*?)(?:\[/MH_TECH_NEED\]|(?=\[MH_)|$)""", RegexOption.DOT_MATCHES_ALL)
    private val TECH_APPROVE_REGEX = Regex("""\[MH_TECH_APPROVE(?::\s*([^\]]+))?\]""", RegexOption.IGNORE_CASE)
    private val TECH_READY_REGEX = Regex("""\[MH_TECH_READY(?::\s*([^\]]+))?\](.*?)(?:\[/MH_TECH_READY\]|(?=\[MH_)|$)""", RegexOption.DOT_MATCHES_ALL)
    private val SKILL_TAG_REGEX = Regex("""\[MH_SKILL:\s*([^|\]]+)\|\s*([^\]]+)\](.*?)(?:\[/MH_SKILL\]|(?=\[MH_)|$)""", RegexOption.DOT_MATCHES_ALL)
    private val STRIP_ALL_MH_REGEX = Regex("""\[/?MH_[A-Z_]+(?::[^\]]*)?\]""")

    fun classifyComplexityTier(userPrompt: String): ComplexityTier {
        val lower = userPrompt.lowercase(Locale.ROOT)
        val wordCount = lower.split(Regex("\\s+")).count { it.isNotBlank() }
        val complexKeywords = listOf(
            "aplikasi", "sistem", "dashboard", "spaces", "arsitektur", "multi", "audit",
            "full", "deploy", "database", "scraper", "mcp", "pipeline", "integrasi", "website"
        )
        val specialistKeywords = listOf(
            "riset", "analisis", "kalender konten", "copywriting", "skrip", "bandingkan", "debug", "refactor"
        )
        return when {
            wordCount >= 35 || complexKeywords.count { lower.contains(it) } >= 2 -> ComplexityTier.TIER_3_FULL_MULTI_AGENT
            wordCount >= 16 || specialistKeywords.any { lower.contains(it) } || complexKeywords.any { lower.contains(it) } -> ComplexityTier.TIER_2_SINGLE_SPECIALIST
            else -> ComplexityTier.TIER_1_SOLO_DIRECT
        }
    }

    fun buildInvisiblePromptEnvelope(
        project: ProjectWorkspace,
        targetAccount: MuseAccount,
        roster: List<MuseAccount>,
        globalDna: String,
        obsidianRagPacket: String,
        topSkillsBlock: String,
        capabilitiesBlock: String,
        userBrief: String
    ): String {
        val tier = classifyComplexityTier(userBrief)
        val effectiveRole = project.projectRoleOverrides[targetAccount.containerId]?.takeIf { it.isNotBlank() }
            ?: targetAccount.role
        val rosterLines = roster.joinToString("\n") { acc ->
            val role = project.projectRoleOverrides[acc.containerId]?.takeIf { it.isNotBlank() } ?: acc.role
            val lead = if (acc.containerId == project.orchestratorContainerId || acc.isOrchestrator) " [ORCHESTRATOR]" else ""
            "- ${acc.containerId} · ${acc.name} (${acc.handle}) · Role: $role$lead"
        }

        val coreProtocol = buildString {
            appendLine("[MUSEHUB SWARM v1.3.0 · PROJECT: ${project.title}]")
            appendLine("Peran Aktif Kamu (${targetAccount.containerId} ${targetAccount.handle}): $effectiveRole")
            appendLine("Saran Triage Kompleksitas: ${tier.name}")
            appendLine("Aturan Triage: Tier 1 jawab langsung [MH_FINAL] (0 delegasi); Tier 2 delegasi 1 spesialis; Tier 3 multi-delegasi paralel + QA.")
            appendLine("Otonomi VM Muse: Kamu berjalan di Linux VM persisten (terminal, sub-agent internal paralel, CLI/agent-reach, Cloud Browser, renderer Spaces & Artifacts).")
            appendLine("Aturan Spaces & Artifacts: Bangun UI/dasbor/alat di Spaces (uji via Cloud Browser sebelum lapor) dan dokumen/kode panjang di Artifacts. Jangan bocorkan tag [MH_*] ke narasi user.")
            appendLine("Protokol Tag: [MH_ROLE:@handle] tugas [/MH_ROLE], [MH_DEL:@handle] instruksi [/MH_DEL], [MH_TECH_NEED: judul] detail [/MH_TECH_NEED], [MH_TECH_APPROVE: judul], [MH_TECH_READY: judul] bukti [/MH_TECH_READY], [MH_SKILL: kat | judul] ringkas [/MH_SKILL], [MH_FINAL].")
            appendLine("Roster Tim:")
            appendLine(rosterLines)
        }.trim()

        val existingSpaces = project.projectArtifacts
            .filter { it.kind == ArtifactKind.SPACE && it.spaceUrl.isNotBlank() }
            .takeLast(5)
        val revisionSpacesBlock = if (existingSpaces.isNotEmpty()) {
            buildString {
                appendLine("Spaces Terdaftar (revisi URL yang ada, JANGAN duplikasi):")
                existingSpaces.forEach { sp ->
                    appendLine("- ${sp.title} (${sp.versionLabel}): ${sp.spaceUrl}")
                }
            }.trim()
        } else ""

        val sections = mutableListOf(coreProtocol)
        if (revisionSpacesBlock.isNotBlank()) sections.add(revisionSpacesBlock)
        if (topSkillsBlock.isNotBlank()) sections.add(topSkillsBlock.trim())
        if (capabilitiesBlock.isNotBlank()) sections.add(capabilitiesBlock.trim())
        if (globalDna.isNotBlank()) sections.add("Global DNA:\n${globalDna.trim().take(700)}")
        if (obsidianRagPacket.isNotBlank()) sections.add(obsidianRagPacket.trim().take(900))
        sections.add("Brief Operator:\n${userBrief.trim()}")

        var assembled = sections.joinToString("\n\n")
        if (assembled.length > MAX_ENVELOPE_CHARS) {
            // Priority trimming: drop obsidianRagPacket first, then globalDna, then cap brief/skills
            val trimmedSections = mutableListOf(coreProtocol)
            if (revisionSpacesBlock.isNotBlank()) trimmedSections.add(revisionSpacesBlock.take(700))
            if (topSkillsBlock.isNotBlank()) trimmedSections.add(topSkillsBlock.take(900))
            if (capabilitiesBlock.isNotBlank()) trimmedSections.add(capabilitiesBlock.take(600))
            val remaining = (MAX_ENVELOPE_CHARS - trimmedSections.sumOf { it.length + 2 } - 64).coerceAtLeast(300)
            trimmedSections.add("Brief Operator:\n${userBrief.trim().take(remaining)}")
            assembled = trimmedSections.joinToString("\n\n").take(MAX_ENVELOPE_CHARS)
        }
        return assembled
    }

    fun buildDeltaContextInjection(
        project: ProjectWorkspace,
        targetAccount: MuseAccount,
        newBriefOrMessage: String
    ): String {
        val effectiveRole = project.projectRoleOverrides[targetAccount.containerId]?.takeIf { it.isNotBlank() }
            ?: targetAccount.role
        val spacesHint = project.projectArtifacts
            .filter { it.kind == ArtifactKind.SPACE && it.spaceUrl.isNotBlank() }
            .takeLast(2)
            .joinToString("; ") { "${it.title}=${it.spaceUrl}" }
        val delta = buildString {
            append("[DELTA · ${project.title} · Role:$effectiveRole]")
            if (spacesHint.isNotBlank()) append(" [Spaces:$spacesHint]")
            append(" ")
            append(newBriefOrMessage.trim())
        }
        return delta.take(MAX_DELTA_CHARS)
    }

    fun parseProtocolResponse(rawText: String): ParsedProtocolOutput {
        val roles = LinkedHashMap<String, String>()
        ROLE_TAG_REGEX.findAll(rawText).forEach { m ->
            val handle = MuseCortexEngine.normalizeHandle(m.groupValues[1])
            val body = m.groupValues[2].trim()
            if (handle.isNotBlank() && body.isNotBlank()) roles[handle] = body
        }

        val delegations = DEL_TAG_REGEX.findAll(rawText).mapNotNull { m ->
            val handle = MuseCortexEngine.normalizeHandle(m.groupValues[1])
            val body = m.groupValues[2].trim()
            if (handle.isNotBlank() && body.isNotBlank()) DelegationDirective(handle, body) else null
        }.toList()

        val techNeeds = TECH_NEED_REGEX.findAll(rawText).mapNotNull { m ->
            val title = m.groupValues[1].trim().ifBlank { "Kebutuhan Teknis VM" }
            val detail = m.groupValues[2].trim()
            if (detail.isNotBlank() || m.groupValues[1].isNotBlank()) TechNeedDirective(title, detail) else null
        }.toList()

        val techApprovals = TECH_APPROVE_REGEX.findAll(rawText).mapNotNull { m ->
            m.groupValues[1].trim().ifBlank { "Izin Teknis VM" }
        }.toList()

        val techReadies = TECH_READY_REGEX.findAll(rawText).mapNotNull { m ->
            val title = m.groupValues[1].trim().ifBlank { "Tool VM Terpasang" }
            val detail = m.groupValues[2].trim()
            TechReadyDirective(title, detail)
        }.toList()

        val skills = SKILL_TAG_REGEX.findAll(rawText).mapNotNull { m ->
            val cat = m.groupValues[1].trim().ifBlank { "umum" }
            val title = m.groupValues[2].trim()
            val summary = m.groupValues[3].trim()
            if (title.isNotBlank() && summary.isNotBlank()) ParsedSkillDirective(cat, title, summary) else null
        }.toList()

        // Exclusive priority: [MH_DEL] or [MH_TECH_NEED] overrides [MH_FINAL]; if neither exists -> treat as [MH_FINAL]
        val hasPendingWork = delegations.isNotEmpty() || techNeeds.isNotEmpty()
        val isFinal = !hasPendingWork

        return ParsedProtocolOutput(
            roleOverrides = roles,
            delegations = delegations,
            techNeeds = techNeeds,
            techApprovals = techApprovals,
            techReadies = techReadies,
            skills = skills,
            isFinal = isFinal,
            cleanDisplayText = stripProtocolTagsForUi(rawText)
        )
    }

    fun stripProtocolTagsForUi(rawText: String): String {
        return rawText
            .replace(STRIP_ALL_MH_REGEX, "")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }
}
