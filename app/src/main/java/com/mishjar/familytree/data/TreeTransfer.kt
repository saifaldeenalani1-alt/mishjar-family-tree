package com.mishjar.familytree.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class ExportedTreePackage(
    val format: String = TreeTransfer.FORMAT_ID,
    val version: Int = TreeTransfer.CURRENT_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val tree: FamilyTree,
)

@Serializable
private data class StoredTreesWrapper(
    val version: Int = 1,
    val trees: List<FamilyTree> = emptyList(),
)

/**
 * Portable JSON serialization/deserialization for sharing editable family trees
 * between users (`.mishjar.json`).
 */
object TreeTransfer {

    const val FORMAT_ID = "mishjar-family-tree"
    const val CURRENT_VERSION = 1

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(tree: FamilyTree): String =
        json.encodeToString(
            ExportedTreePackage(
                format = FORMAT_ID,
                version = CURRENT_VERSION,
                exportedAt = System.currentTimeMillis(),
                tree = tree,
            ),
        )

    fun decode(rawJson: String): Result<FamilyTree> = runCatching {
        val cleaned = rawJson.trimStart('\uFEFF').trim()
        require(cleaned.isNotEmpty()) { "Empty tree file" }

        val parsed: FamilyTree = runCatching {
            val pkg = json.decodeFromString<ExportedTreePackage>(cleaned)
            require(pkg.format == FORMAT_ID || pkg.tree.persons.isNotEmpty() || pkg.tree.title.isNotBlank()) {
                "Unsupported package"
            }
            pkg.tree
        }.getOrElse {
            runCatching {
                json.decodeFromString<FamilyTree>(cleaned)
            }.getOrElse {
                val wrapper = json.decodeFromString<StoredTreesWrapper>(cleaned)
                wrapper.trees.firstOrNull() ?: error("No tree in file")
            }
        }

        val migrated = TreeOps.migrateLegacyTrunkAncestors(parsed)
        val now = System.currentTimeMillis()
        val finalTitle = migrated.title.trim().ifBlank { "مشجر مستورد" }
        migrated.copy(
            id = UUID.randomUUID().toString(),
            title = finalTitle,
            createdAt = now,
            updatedAt = now,
        )
    }
}
