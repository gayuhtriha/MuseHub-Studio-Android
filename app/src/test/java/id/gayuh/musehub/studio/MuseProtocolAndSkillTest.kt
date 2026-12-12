package id.gayuh.musehub.studio

import id.gayuh.musehub.studio.core.ArtifactKind
import id.gayuh.musehub.studio.core.ComplexityTier
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseProtocolParser
import id.gayuh.musehub.studio.core.MuseSkillEngine
import id.gayuh.musehub.studio.core.ObsidianMemoryNode
import id.gayuh.musehub.studio.core.ProjectArtifact
import id.gayuh.musehub.studio.core.ProjectChatMessage
import id.gayuh.musehub.studio.core.ProjectWorkspace
import id.gayuh.musehub.studio.core.SkillVaultItem
import id.gayuh.musehub.studio.core.WorkspaceSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MuseProtocolAndSkillTest {

    @Test
    fun `adaptive complexity triage classifies tier 1, 2, and 3 accurately`() {
        assertEquals(ComplexityTier.TIER_1_SOLO_DIRECT, MuseProtocolParser.classifyComplexityTier("Buatkan caption singkat kopi pagi"))
        assertEquals(ComplexityTier.TIER_2_SINGLE_SPECIALIST, MuseProtocolParser.classifyComplexityTier("Lakukan riset tren konten media sosial bulan ini"))
        assertEquals(ComplexityTier.TIER_3_FULL_MULTI_AGENT, MuseProtocolParser.classifyComplexityTier("Bangun sistem aplikasi dashboard Spaces dengan database, scraper otomatis, dan audit keamanan lengkap"))
    }

    @Test
    fun `invisible prompt envelope stays within 6500 chars and delta injection stays under 800 chars`() {
        val acc = MuseAccount("a1", "CTR-01", "Utama", "@utama", role = "Orchestrator", isOrchestrator = true)
        val proj = ProjectWorkspace(
            id = "p1",
            title = "Kalkulator",
            projectArtifacts = listOf(ProjectArtifact("sp1", "p1", "Kalkulator Space", ArtifactKind.SPACE, 1, "v1", "CTR-02", spaceUrl = "https://preview.muse.ai/abc"))
        )
        val huge = "X".repeat(12000)
        val env = MuseProtocolParser.buildInvisiblePromptEnvelope(proj, acc, listOf(acc), huge, huge, huge, huge, huge)
        assertTrue(env.length <= MuseProtocolParser.MAX_ENVELOPE_CHARS)
        assertTrue(env.contains("https://preview.muse.ai/abc"))

        val delta = MuseProtocolParser.buildDeltaContextInjection(proj, acc, "Revisi tombol hitung " + "Y".repeat(1500))
        assertTrue(delta.length <= MuseProtocolParser.MAX_DELTA_CHARS)
    }

    @Test
    fun `tolerant parser handles implicit closing, exclusive priority, and strips MH tags for UI`() {
        val raw = """
            [MH_ROLE:@teknis] Fokus build Spaces [/MH_ROLE]
            [MH_DEL:@teknis] Bangun aplikasi kalkulator di Spaces
            [MH_SKILL: teknis | Spaces Debug] Selalu cek Cloud Browser sebelum lapor [/MH_SKILL]
            [MH_FINAL] Jawaban sementara yang harus diabaikan karena masih ada delegasi.
        """.trimIndent()
        val parsed = MuseProtocolParser.parseProtocolResponse(raw)
        assertFalse(parsed.isFinal)
        assertEquals(1, parsed.delegations.size)
        assertEquals("@teknis", parsed.delegations[0].targetHandle)
        assertEquals("Fokus build Spaces", parsed.roleOverrides["@teknis"])
        assertEquals(1, parsed.skills.size)
        assertFalse(parsed.cleanDisplayText.contains("[MH_"))

        val direct = MuseProtocolParser.parseProtocolResponse("Ini ringkasan langsung untuk user.")
        assertTrue(direct.isFinal)
    }

    @Test
    fun `skill engine deduplicates similar skills above 0_88 cosine, redacts secrets, and auto-archives low confidence`() {
        val s1 = MuseSkillEngine.upsertSkill(
            emptyList(),
            "teknis",
            "Build Spaces App",
            "Gunakan preview.muse.ai dan uji Cloud Browser Bearer sk-1234567890abcdefghij",
            "CTR-02"
        )
        assertEquals(1, s1.size)
        assertFalse(s1[0].summary.contains("sk-1234567890"))
        assertTrue(s1[0].summary.contains("[REDACTED"))

        val s2 = MuseSkillEngine.upsertSkill(
            s1,
            "teknis",
            "Build Spaces App",
            "Gunakan preview.muse.ai dan uji Cloud Browser",
            "CTR-02"
        )
        assertEquals(1, s2.size)
        assertEquals(2, s2[0].version)

        val penalized = MuseSkillEngine.applyFeedbackToSkills(
            listOf(SkillVaultItem("sk-low", "umum", "Buruk", "Ringkas", "CTR-03", confidenceScore = 0.40f)),
            "CTR-03",
            positive = false
        )
        assertTrue(penalized[0].archived)
    }

    @Test
    fun `failover orchestrator, payload pruner under 650KB, and fast reindex work cleanly`() {
        val now = System.currentTimeMillis()
        val accounts = listOf(
            MuseAccount("1", "CTR-01", "Utama", "@utama", status = "cooldown", cooldownUntilMs = now + 60_000L, isOrchestrator = true),
            MuseAccount("2", "CTR-05", "Ekstra", "@ekstra", status = "active")
        )
        val backup = MuseSkillEngine.findFailoverOrchestrator(accounts, "CTR-01", now)
        assertNotNull(backup)
        assertEquals("CTR-05", backup?.containerId)

        val bigMessages = (1..120).map {
            ProjectChatMessage("m$it", "p1", "user", "Anda", displayContent = "Pesan panjang ".repeat(800))
        }
        val hugeSnap = WorkspaceSnapshot(
            accounts = accounts,
            projectWorkspaces = listOf(ProjectWorkspace("p1", "Besar", chatMessages = bigMessages)),
            obsidianNodes = listOf(ObsidianMemoryNode("o1", "Arsitektur", "[[Swarm]] aktif"))
        )
        val pruned = MuseSkillEngine.pruneForCloudSync(hugeSnap)
        assertTrue(pruned.projectWorkspaces[0].chatMessages.size < 120)
        val reindexMs = MuseSkillEngine.reindexObsidianAndSkills(pruned)
        assertTrue(reindexMs < 50L)
    }
}
