package com.mishjar.familytree.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class StoredData(
    val version: Int = 1,
    val trees: List<FamilyTree> = emptyList(),
)

/**
 * Local, offline persistence for all family trees. Writes are atomic (temp file + rename)
 * and serialized through a mutex so rapid edits cannot corrupt the store.
 */
class TreeRepository(context: Context) {

    private val appContext = context.applicationContext
    private val file = File(appContext.filesDir, "mishjar_trees.json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()

    private val _trees = MutableStateFlow<List<FamilyTree>>(emptyList())
    val trees: StateFlow<List<FamilyTree>> = _trees.asStateFlow()

    // Reading the store on the main thread made startup slow (and risky) for big
    // files, so it runs on IO while the UI shows an empty list for a few frames.
    private val loadJob = scope.launch {
        val loaded = load()
        _trees.update { current ->
            if (current.isEmpty()) loaded else loaded.filter { saved -> current.none { it.id == saved.id } } + current
        }
    }

    fun add(tree: FamilyTree) {
        commit(_trees.value + tree)
    }

    fun update(tree: FamilyTree) {
        val current = _trees.value
        if (current.none { it.id == tree.id }) return
        commit(current.map { if (it.id == tree.id) tree else it })
    }

    fun delete(treeId: String) {
        commit(_trees.value.filterNot { it.id == treeId })
    }

    fun addAll(trees: List<FamilyTree>) {
        val current = _trees.value
        val existing = current.map { it.id }.toSet()
        commit(current + trees.filterNot { it.id in existing })
    }

    private fun commit(trees: List<FamilyTree>) {
        _trees.value = trees
        val snapshot = trees
        scope.launch {
            // Never overwrite the stored file with a partial list before it is loaded.
            loadJob.join()
            writeMutex.withLock { persist(snapshot) }
        }
    }

    private fun persist(trees: List<FamilyTree>) {
        runCatching {
            val parent = file.parentFile ?: appContext.filesDir
            parent.mkdirs()
            val temp = File(parent, "${file.name}.tmp")
            temp.writeText(json.encodeToString(StoredData(trees = trees)))
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
        }
    }

    private fun load(): List<FamilyTree> {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<StoredData>(file.readText()).trees.map {
                TreeOps.migrateLegacyTrunkAncestors(it)
            }
        }.getOrElse { emptyList() }
    }
}
