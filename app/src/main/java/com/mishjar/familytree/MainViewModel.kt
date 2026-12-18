package com.mishjar.familytree

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.SampleData
import com.mishjar.familytree.data.TreeRepository
import com.mishjar.familytree.update.ReleaseInfo
import com.mishjar.familytree.update.UpdateChecker
import com.mishjar.familytree.update.UpdateDownloader
import com.mishjar.familytree.update.UpdatePreferences
import com.mishjar.familytree.update.UpdateScheduler
import com.mishjar.familytree.update.UpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TreeRepository(application)
    private val updatePrefs = UpdatePreferences(application)

    val trees: StateFlow<List<FamilyTree>> = repository.trees

    val autoUpdateCheck = MutableStateFlow(updatePrefs.autoCheck)
    private val _updateState = MutableStateFlow(UpdateState(lastCheckAt = updatePrefs.lastCheckAt))
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    fun createTree(title: String, description: String): FamilyTree {
        val tree = FamilyTree(title = title.trim(), description = description.trim())
        repository.add(tree)
        return tree
    }

    fun createSampleTree(): FamilyTree {
        val sample = SampleData.heritageTree()
        // Replace a previously deleted sample instead of duplicating it.
        repository.delete(sample.id)
        repository.add(sample)
        return sample
    }

    fun updateTree(tree: FamilyTree) {
        repository.update(tree.copy(updatedAt = System.currentTimeMillis()))
    }

    fun importTree(tree: FamilyTree): FamilyTree {
        repository.add(tree)
        return tree
    }

    fun deleteTree(treeId: String) {
        repository.delete(treeId)
    }

    /** Checks GitHub for a newer release. [manual] checks show their result in the settings dialog. */
    fun checkForUpdates(manual: Boolean) {
        if (_updateState.value.checking) return
        _updateState.update {
            it.copy(checking = true, manual = manual, error = false, upToDate = false)
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                UpdateChecker.fetchLatestRelease(BuildConfig.UPDATE_REPO)
            }
            val now = System.currentTimeMillis()
            updatePrefs.lastCheckAt = now
            result.fold(
                onSuccess = { release: ReleaseInfo? ->
                    when {
                        release == null -> _updateState.value =
                            UpdateState(error = true, manual = manual, lastCheckAt = now)
                        UpdateChecker.isNewer(release.version, BuildConfig.VERSION_NAME) &&
                            (manual || release.version != updatePrefs.skippedVersion) ->
                            _updateState.value = UpdateState(release = release, manual = manual, lastCheckAt = now)
                        else -> _updateState.value = UpdateState(upToDate = true, manual = manual, lastCheckAt = now)
                    }
                },
                onFailure = {
                    _updateState.value = UpdateState(error = true, manual = manual, lastCheckAt = now)
                },
            )
        }
    }

    fun dismissUpdate() {
        _updateState.value.release?.let { updatePrefs.skippedVersion = it.version }
        _updateState.value = UpdateState(lastCheckAt = updatePrefs.lastCheckAt)
    }

    fun downloadUpdate() {
        val release = _updateState.value.release ?: return
        if (_updateState.value.downloading) return
        if (release.apkUrl.isNullOrBlank()) {
            _updateState.value = _updateState.value.copy(downloadError = true)
            return
        }
        _updateState.update { it.copy(downloading = true, downloadProgress = 0, downloadError = false) }
        viewModelScope.launch {
            val result = UpdateDownloader.downloadApk(getApplication(), release) { progress ->
                _updateState.update { it.copy(downloadProgress = progress) }
            }
            result.fold(
                onSuccess = { file ->
                    _updateState.update {
                        it.copy(
                            downloading = false,
                            downloadProgress = 100,
                            downloadedApkPath = file.absolutePath,
                            downloadError = false,
                        )
                    }
                },
                onFailure = {
                    _updateState.update { it.copy(downloading = false, downloadError = true) }
                },
            )
        }
    }

    fun installUpdate() {
        val path = _updateState.value.downloadedApkPath ?: return
        UpdateDownloader.installApk(getApplication(), path)
    }

    fun clearUpdateDownloadError() {
        _updateState.update { it.copy(downloadError = false) }
    }

    fun setAutoUpdateCheck(enabled: Boolean) {
        updatePrefs.autoCheck = enabled
        autoUpdateCheck.value = enabled
        UpdateScheduler.sync(getApplication(), enabled)
    }
}
