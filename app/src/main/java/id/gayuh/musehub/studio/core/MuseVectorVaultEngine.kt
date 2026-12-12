package id.gayuh.musehub.studio.core

import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * On-device Obsidian Vector Memory & Knowledge Graph engine:
 * - 128-dim L2-normalized semantic vector hashing ($0/month, <2ms)
 * - [[WikiLink]] extraction & bidirectional backlink lookup
 * - Deterministic 2D Knowledge Graph layout for Canvas rendering.
 */
object MuseVectorVaultEngine {

    private const val DIM = 128
    private val WIKI_REGEX = Regex("\\[\\[([^\\]]+)\\]\\]")

    fun extractWikiLinks(content: String): List<String> {
        return WIKI_REGEX.findAll(content)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    fun embed128(text: String): FloatArray {
        val vec = FloatArray(DIM)
        val normalized = text.lowercase(Locale.ROOT)
        val tokens = normalized.split(Regex("[^a-z0-9_]+")).filter { it.length >= 2 }
        for (tok in tokens) {
            val idx = ((tok.hashCode() and 0x7fffffff) % DIM)
            vec[idx] += 1.0f
            if (tok.length >= 4) {
                for (i in 0..tok.length - 3) {
                    val tri = tok.substring(i, i + 3)
                    val gIdx = ((tri.hashCode() and 0x7fffffff) % DIM)
                    vec[gIdx] += 0.45f
                }
            }
        }
        var normSq = 0f
        for (v in vec) normSq += v * v
        val mag = sqrt(normSq)
        if (mag > 0f) {
            for (i in vec.indices) vec[i] /= mag
        }
        return vec
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        val len = minOf(a.size, b.size)
        for (i in 0 until len) dot += a[i] * b[i]
        return dot.coerceIn(0f, 1f)
    }

    fun searchSemantic(
        query: String,
        nodes: List<ObsidianMemoryNode>,
        scopeFilter: String = "ALL",
        activeContainerId: String = "",
        topK: Int = 20
    ): List<VectorSearchHit> {
        val filtered = nodes.filter { node ->
            when (scopeFilter) {
                "GLOBAL" -> node.scope == "GLOBAL"
                "SHARED_MUSE" -> node.scope == "SHARED_MUSE"
                "ACCOUNT" -> activeContainerId.isNotBlank() && node.sourceContainerId == activeContainerId
                else -> true
            }
        }
        val qClean = query.trim()
        if (qClean.isEmpty()) {
            return filtered
                .sortedByDescending { it.pinned }
                .take(topK)
                .map { VectorSearchHit(it, if (it.pinned) 100 else 88) }
        }
        val qVec = embed128(qClean)
        val qLower = qClean.lowercase(Locale.ROOT)
        return filtered.map { node ->
            val docVec = embed128("${node.title} ${node.tags.joinToString(" ")} ${node.content}")
            var sim = cosineSimilarity(qVec, docVec)
            if (node.title.lowercase(Locale.ROOT).contains(qLower)) sim = (sim + 0.25f).coerceAtMost(1f)
            if (node.pinned) sim = (sim + 0.08f).coerceAtMost(1f)
            VectorSearchHit(node, (sim * 100f).toInt().coerceIn(5, 100))
        }.sortedByDescending { it.scorePercent }.take(topK)
    }

    fun findBacklinks(target: ObsidianMemoryNode, allNodes: List<ObsidianMemoryNode>): List<ObsidianMemoryNode> {
        val tLower = target.title.trim().lowercase(Locale.ROOT)
        return allNodes.filter { other ->
            other.id != target.id && other.wikiLinks.any { it.trim().lowercase(Locale.ROOT) == tLower }
        }
    }

    fun buildObsidianVectorRagPacket(
        query: String,
        account: MuseAccount,
        globalDna: String,
        nodes: List<ObsidianMemoryNode>,
        topK: Int = 4
    ): String = buildString {
        appendLine("[MUSEHUB OBSIDIAN VECTOR RAG · ${account.containerId} (${account.name})]")
        if (globalDna.isNotBlank()) {
            appendLine("### Global Memory")
            appendLine(globalDna.take(1000))
        }
        val hits = searchSemantic(query, nodes, "ALL", account.containerId, topK)
        if (hits.isNotEmpty()) {
            appendLine("\n### Top-${hits.size} Memori Vektor Terkait")
            hits.forEach { hit ->
                appendLine("- [[${hit.node.title}]] (${hit.node.scope} · ${hit.scorePercent}%): ${hit.node.content.take(280)}")
            }
        }
    }.trim()

    fun buildKnowledgeGraph(
        accounts: List<MuseAccount>,
        nodes: List<ObsidianMemoryNode>
    ): Pair<List<GraphNodeItem>, List<GraphEdgeItem>> {
        val gNodes = mutableListOf<GraphNodeItem>()
        val gEdges = mutableListOf<GraphEdgeItem>()
        val hubId = "hub_global"
        gNodes.add(GraphNodeItem(hubId, "Global", "GLOBAL_HUB", 0.5f, 0.5f))

        val accIdByCid = HashMap<String, String>()
        val accCount = accounts.size.coerceAtLeast(1)
        accounts.forEachIndexed { idx, acc ->
            val angle = (2.0 * PI * idx) / accCount
            val x = (0.5 + 0.24 * cos(angle)).toFloat()
            val y = (0.5 + 0.24 * sin(angle)).toFloat()
            val gid = "acc_${acc.containerId}"
            accIdByCid[acc.containerId] = gid
            gNodes.add(GraphNodeItem(gid, acc.containerId, "ACCOUNT", x, y))
            gEdges.add(GraphEdgeItem(hubId, gid, isWikiLink = false))
        }

        val nodeCount = nodes.size.coerceAtLeast(1)
        val gidByTitle = HashMap<String, String>()
        nodes.forEachIndexed { idx, n ->
            val angle = (2.0 * PI * idx) / nodeCount + 0.35
            val r = if (n.scope == "GLOBAL") 0.34 else 0.42
            val x = (0.5 + r * cos(angle)).toFloat().coerceIn(0.08f, 0.92f)
            val y = (0.5 + r * sin(angle)).toFloat().coerceIn(0.08f, 0.92f)
            val gid = "node_${n.id}"
            gidByTitle[n.title.trim().lowercase(Locale.ROOT)] = gid
            gNodes.add(GraphNodeItem(gid, n.title, "MEMORY", x, y, refNodeId = n.id))
            val parentId = accIdByCid[n.sourceContainerId] ?: hubId
            gEdges.add(GraphEdgeItem(parentId, gid, isWikiLink = false))
        }

        nodes.forEach { n ->
            val fromGid = "node_${n.id}"
            n.wikiLinks.forEach { linkTitle ->
                val toGid = gidByTitle[linkTitle.trim().lowercase(Locale.ROOT)]
                if (toGid != null && toGid != fromGid) {
                    gEdges.add(GraphEdgeItem(fromGid, toGid, isWikiLink = true))
                }
            }
        }
        return gNodes to gEdges
    }
}
