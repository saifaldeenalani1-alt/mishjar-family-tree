package com.mishjar.familytree.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.platform.LocalContext
import com.mishjar.familytree.MainViewModel
import com.mishjar.familytree.ui.editor.EditorScreen
import com.mishjar.familytree.ui.home.HomeScreen
import com.mishjar.familytree.update.UpdateScheduler

@Composable
fun AppRoot(viewModel: MainViewModel = viewModel()) {
    val trees by viewModel.trees.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val autoCheckUpdates by viewModel.autoUpdateCheck.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var openTreeId by rememberSaveable { mutableStateOf<String?>(null) }
    val openTree = trees.firstOrNull { it.id == openTreeId }

    LaunchedEffect(Unit) {
        UpdateScheduler.sync(context, autoCheckUpdates)
        if (autoCheckUpdates) viewModel.checkForUpdates(manual = false)
    }

    if (openTree == null) {
        if (openTreeId != null) {
            LaunchedEffect(openTreeId) { openTreeId = null }
        }
        HomeScreen(
            trees = trees,
            onCreateTree = { title, description ->
                val created = viewModel.createTree(title, description)
                openTreeId = created.id
            },
            onCreateSample = {
                val sample = viewModel.createSampleTree()
                openTreeId = sample.id
            },
            onOpenTree = { tree -> openTreeId = tree.id },
            onImportTree = { imported ->
                val saved = viewModel.importTree(imported)
                openTreeId = saved.id
            },
            onDeleteTree = { tree ->
                viewModel.deleteTree(tree.id)
                if (openTreeId == tree.id) openTreeId = null
            },
            updateState = updateState,
            autoCheckUpdates = autoCheckUpdates,
            onToggleAutoCheck = viewModel::setAutoUpdateCheck,
            onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
            onDownloadUpdate = viewModel::downloadUpdate,
            onInstallUpdate = viewModel::installUpdate,
            onDismissUpdate = viewModel::dismissUpdate,
        )
    } else {
        key(openTree.id) {
            EditorScreen(
                tree = openTree,
                onBack = { openTreeId = null },
                onUpdateTree = viewModel::updateTree,
                onImportTree = { imported ->
                    val saved = viewModel.importTree(imported)
                    openTreeId = saved.id
                },
                onDeleteTree = { tree ->
                    viewModel.deleteTree(tree.id)
                    openTreeId = null
                },
            )
        }
    }
}
