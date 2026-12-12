package id.gayuh.musehub.studio

import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.core.MuseVectorVaultEngine
import id.gayuh.musehub.studio.core.ObsidianMemoryNode
import id.gayuh.musehub.studio.core.SharedCortexState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MuseCortexEngineTest {

    @Test
    fun containerIdIncrementsCleanly() {
        val accs = listOf(
            MuseAccount("1", "CTR-01", "Main", "@main"),
            MuseAccount("2", "CTR-02", "R&D", "@rd")
        )
        assertEquals("CTR-03", MuseCortexEngine.nextContainerId(accs))
        assertEquals("CTR_02", MuseCortexEngine.toWebViewProfileName("CTR-02"))
    }

    @Test
    fun vectorVaultExtractsWikiLinksAndRanksSemanticMatch() {
        val n1 = ObsidianMemoryNode(
            id = "n1",
            title = "Arsitektur Auth",
            content = "Memakai PBKDF2 SHA-256 dan cookie HttpOnly terhubung ke [[Cloud Sync KV]].",
            scope = "GLOBAL",
            sourceContainerId = "GLOBAL",
            wikiLinks = MuseVectorVaultEngine.extractWikiLinks("terhubung ke [[Cloud Sync KV]]")
        )
        val n2 = ObsidianMemoryNode(
            id = "n2",
            title = "Resep Kopi",
            content = "Air 92 derajat celcius untuk pour over.",
            scope = "SHARED_MUSE",
            sourceContainerId = "CTR-01"
        )
        assertEquals(listOf("Cloud Sync KV"), n1.wikiLinks)
        val hits = MuseVectorVaultEngine.searchSemantic("keamanan auth PBKDF2", listOf(n2, n1))
        assertEquals("n1", hits.first().node.id)
        assertTrue(hits.first().scorePercent >= hits.last().scorePercent)
    }

    @Test
    fun quotaFailoverSelectsNextActiveAccount() {
        val a1 = MuseAccount("1", "CTR-01", "Main", "@main")
        val a2 = MuseAccount("2", "CTR-02", "R&D", "@rd")
        val plan = MuseCortexEngine.planQuotaFailover(listOf(a1, a2), "1", 30, "Rate limit", SharedCortexState())
        assertNotNull(plan.nextActiveAccount)
        assertEquals("CTR-02", plan.nextActiveAccount?.containerId)
    }
}
