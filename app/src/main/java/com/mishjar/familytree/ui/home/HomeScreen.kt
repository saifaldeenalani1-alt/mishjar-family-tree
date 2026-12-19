package com.mishjar.familytree.ui.home

import android.Manifest
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mishjar.familytree.BuildConfig
import com.mishjar.familytree.R
import com.mishjar.familytree.data.DateUtils
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeTransfer
import com.mishjar.familytree.export.TreeExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.mishjar.familytree.ui.components.GoldOrnamentDivider
import com.mishjar.familytree.ui.components.HeritageBackground
import com.mishjar.familytree.ui.components.LogoBadge
import com.mishjar.familytree.ui.components.MishjarMark
import com.mishjar.familytree.ui.components.generationsLabel
import com.mishjar.familytree.ui.components.personsLabel
import com.mishjar.familytree.ui.theme.CardCream
import com.mishjar.familytree.ui.theme.CreamDeep
import com.mishjar.familytree.ui.theme.DeepGreen
import com.mishjar.familytree.ui.theme.DeepGreenDark
import com.mishjar.familytree.ui.theme.Divider
import com.mishjar.familytree.ui.theme.Gold
import com.mishjar.familytree.ui.theme.GoldLight
import com.mishjar.familytree.ui.theme.GoldSoft
import com.mishjar.familytree.ui.theme.Ink
import com.mishjar.familytree.ui.theme.InkFaint
import com.mishjar.familytree.ui.theme.InkMuted
import com.mishjar.familytree.update.ReleaseInfo
import com.mishjar.familytree.update.UpdateState

@Composable
fun HomeScreen(
    trees: List<FamilyTree>,
    onCreateTree: (String, String) -> Unit,
    onCreateSample: () -> Unit,
    onOpenTree: (FamilyTree) -> Unit,
    onImportTree: (FamilyTree) -> Unit,
    onDeleteTree: (FamilyTree) -> Unit,
    updateState: UpdateState = UpdateState(),
    autoCheckUpdates: Boolean = true,
    onToggleAutoCheck: (Boolean) -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onDismissUpdate: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<FamilyTree?>(null) }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val text = withContext(Dispatchers.IO) {
                        TreeExporter.readTextFromUri(context, uri)
                    }
                    TreeTransfer.decode(text).getOrThrow()
                }
                result.onSuccess { imported ->
                    onImportTree(imported)
                    Toast.makeText(context, R.string.import_tree_success, Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, R.string.import_tree_error, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val totalPersons = trees.sumOf { it.persons.size }

    HeritageBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 118.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                HomeHeader(
                    onAbout = { showAbout = true },
                    onSettings = { showSettings = true },
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.People,
                        value = totalPersons.toString(),
                        label = stringResource(R.string.stat_persons),
                        tint = DeepGreen,
                    )
                    StatCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.AccountTree,
                        value = trees.size.toString(),
                        label = stringResource(R.string.stat_trees),
                        tint = Gold,
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.trees_section),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Ink,
                    )
                    Spacer(Modifier.width(10.dp))
                    Surface(
                        shape = CircleShape,
                        color = GoldSoft,
                        border = BorderStroke(1.dp, Gold.copy(alpha = 0.25f)),
                    ) {
                        Text(
                            text = trees.size.toString(),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = Gold,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(
                        onClick = {
                            importJsonLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = GoldSoft.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, Gold.copy(alpha = 0.30f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.import_tree_action),
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepGreen,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            if (trees.isEmpty()) {
                item {
                    EmptyHomeState(
                        onCreate = { showCreate = true },
                        onCreateSample = onCreateSample,
                        onImport = {
                            importJsonLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
                        },
                    )
                }
            } else {
                items(trees, key = { it.id }) { tree ->
                    TreeCard(
                        tree = tree,
                        onOpen = { onOpenTree(tree) },
                        onShareEditable = {
                            scope.launch {
                                val uri = runCatching {
                                    withContext(Dispatchers.IO) {
                                        TreeExporter.shareTreeJsonFile(context, tree)
                                    }
                                }.getOrNull()
                                if (uri != null) {
                                    val intent = TreeExporter.shareIntent(
                                        context,
                                        uri,
                                        "application/json",
                                        tree.title,
                                    )
                                    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_chooser)))
                                } else {
                                    Toast.makeText(context, R.string.export_error, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onDelete = { deleteTarget = tree },
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = InkFaint,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.local_data),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkFaint,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showCreate = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
            containerColor = DeepGreen,
            contentColor = Color.White,
            shape = RoundedCornerShape(18.dp),
            icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.new_tree), fontWeight = FontWeight.Bold) },
        )
    }

    if (showCreate) {
        CreateTreeDialog(
            onDismiss = { showCreate = false },
            onCreate = { title, description ->
                showCreate = false
                onCreateTree(title, description)
            },
        )
    }

    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }

    if (showSettings) {
        SettingsDialog(
            autoCheck = autoCheckUpdates,
            updateState = updateState,
            onToggleAutoCheck = { enabled ->
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onToggleAutoCheck(enabled)
            },
            onCheckNow = onCheckUpdates,
            onDownload = onDownloadUpdate,
            onInstall = onInstallUpdate,
            onDismiss = { showSettings = false },
        )
    }

    updateState.release?.let { release ->
        if (!showSettings) {
            AlertDialog(
                onDismissRequest = onDismissUpdate,
                icon = { Icon(Icons.Outlined.Refresh, contentDescription = null, tint = Gold) },
                title = { Text(stringResource(R.string.update_available_title), style = MaterialTheme.typography.titleLarge) },
                text = {
                    Column {
                        Text(
                            stringResource(R.string.update_available_message, release.version),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink,
                        )
                        if (release.notes.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                release.notes.lines().take(5).joinToString("\n"),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                            )
                        }
                        if (updateState.downloading) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                stringResource(R.string.update_downloading, updateState.downloadProgress),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                            )
                        } else if (updateState.downloadedApkPath != null) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                stringResource(R.string.update_downloaded),
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepGreen,
                            )
                        }
                        if (updateState.downloadError) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (release.apkUrl.isNullOrBlank()) stringResource(R.string.update_no_apk)
                                else stringResource(R.string.update_download_failed),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            when {
                                updateState.downloading -> Unit
                                updateState.downloadedApkPath != null -> onInstallUpdate()
                                else -> onDownloadUpdate()
                            }
                        },
                        enabled = !updateState.downloading,
                    ) {
                        Text(
                            when {
                                updateState.downloading -> stringResource(R.string.update_downloading, updateState.downloadProgress)
                                updateState.downloadedApkPath != null -> stringResource(R.string.update_install)
                                else -> stringResource(R.string.update_download)
                            },
                            color = DeepGreen,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismissUpdate) {
                        Text(stringResource(R.string.update_later), color = InkMuted)
                    }
                },
                containerColor = CardCream,
                shape = RoundedCornerShape(26.dp),
            )
        }
    }

    deleteTarget?.let { tree ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            icon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.delete_tree_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    stringResource(R.string.delete_tree_message, tree.title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        onDeleteTree(tree)
                    },
                ) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel), color = InkMuted)
                }
            },
            containerColor = CardCream,
            shape = RoundedCornerShape(26.dp),
        )
    }
}

@Composable
private fun HomeHeader(onAbout: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoBadge(size = 58.dp)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge,
                    color = DeepGreen,
                )
                Text(
                    text = stringResource(R.string.tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                )
            }
            IconButton(onClick = onSettings) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.settings_title),
                    tint = Gold,
                )
            }
            IconButton(onClick = onAbout) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.about),
                    tint = Gold,
                )
            }
            IconButton(onClick = {
                val link = "https://github.com/${BuildConfig.UPDATE_REPO}/releases/latest/download/app-release.apk"
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                        Intent.EXTRA_TEXT,
                        context.getString(R.string.share_app_message, context.getString(R.string.app_name), link),
                    )
                }
                context.startActivity(Intent.createChooser(send, context.getString(R.string.share_app)))
            }) {
                Icon(
                    Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.share_app),
                    tint = Gold,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        GoldOrnamentDivider(Modifier.fillMaxWidth(0.46f))
    }
}

@Composable
private fun StatCard(
    modifier: Modifier,
    icon: ImageVector,
    value: String,
    label: String,
    tint: Color,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = CardCream.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, Gold.copy(alpha = 0.22f)),
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(tint.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Ink,
                    fontSize = 24.sp,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TreeCard(
    tree: FamilyTree,
    onOpen: () -> Unit,
    onShareEditable: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    // Cheap O(n) depth count: building the full poster layout here (once per tree
    // card) made the home list slow and janky with many large trees.
    val generationCount = remember(tree) { TreeOps.generationCount(tree) }

    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = CardCream,
        border = BorderStroke(1.dp, Gold.copy(alpha = 0.22f)),
        shadowElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .background(
                            Brush.linearGradient(listOf(DeepGreen, DeepGreenDark)),
                            RoundedCornerShape(18.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    MishjarMark(
                        modifier = Modifier.fillMaxSize().padding(11.dp),
                        tint = Color(0xFFF6EEDC),
                        accent = GoldLight,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tree.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tree.description.ifBlank { stringResource(R.string.no_description) },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tree.description.isBlank()) InkFaint else InkMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), tint = InkMuted)
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = CardCream,
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.open)) },
                            leadingIcon = { Icon(Icons.Outlined.AccountTree, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onOpen()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_share_editable)) },
                            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onShareEditable()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatPill(icon = Icons.Outlined.People, text = personsLabel(tree.persons.size))
                Spacer(Modifier.width(7.dp))
                StatPill(icon = Icons.Outlined.Layers, text = generationsLabel(generationCount))
                Spacer(Modifier.weight(1f))
                Text(
                    text = DateUtils.shortDate(tree.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkFaint,
                )
            }
        }
    }
}

@Composable
private fun StatPill(icon: ImageVector, text: String) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = CreamDeep.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, Divider.copy(alpha = 0.8f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = Gold, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(text = text, style = MaterialTheme.typography.labelSmall, color = InkMuted)
        }
    }
}

@Composable
private fun EmptyHomeState(
    onCreate: () -> Unit,
    onCreateSample: () -> Unit,
    onImport: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = CardCream.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, Gold.copy(alpha = 0.25f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.size(142.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Gold.copy(alpha = 0.16f),
                        radius = size.minDimension * 0.49f,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                    )
                    drawCircle(
                        color = DeepGreen.copy(alpha = 0.1f),
                        radius = size.minDimension * 0.38f,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                    )
                    drawCircle(
                        color = Gold.copy(alpha = 0.11f),
                        radius = size.minDimension * 0.49f,
                    )
                }
                MishjarMark(Modifier.size(92.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.empty_home_title),
                style = MaterialTheme.typography.headlineSmall,
                color = DeepGreen,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.empty_home_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = InkMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onCreate,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.create_first_tree), fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onCreateSample) {
                Text(stringResource(R.string.try_sample), color = Gold, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onImport) {
                Icon(Icons.Outlined.FileUpload, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.import_tree_action), color = DeepGreen, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GoldSoft.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Print, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.printing_tip),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CreateTreeDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = CardCream,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(22.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LogoBadge(size = 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.create_tree_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepGreen,
                        )
                        Text(
                            text = "أضف اسمًا واضحًا لشجرتك",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (it.isNotBlank()) error = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.tree_name)) },
                    placeholder = { Text(stringResource(R.string.tree_name_hint)) },
                    singleLine = true,
                    isError = error,
                    supportingText = if (error) {
                        { Text(stringResource(R.string.name_required)) }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 180) description = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.tree_desc)) },
                    placeholder = { Text(stringResource(R.string.tree_desc_hint)) },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                )
                Spacer(Modifier.height(24.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.cancel), color = InkMuted)
                    }
                    Button(
                        onClick = {
                            if (name.isBlank()) {
                                error = true
                            } else {
                                onCreate(name.trim(), description.trim())
                            }
                        },
                        modifier = Modifier.weight(1.4f).height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepGreen),
                    ) {
                        Text(stringResource(R.string.create), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = CardCream,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LogoBadge(size = 56.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.about_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepGreen,
                        )
                        Text(
                            text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.labelSmall,
                            color = Gold,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.about_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkMuted,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.about_features),
                    style = MaterialTheme.typography.bodySmall,
                    color = Ink,
                )
                Spacer(Modifier.height(18.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GoldSoft.copy(alpha = 0.55f),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Print, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.printing_tip_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = Gold,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.printing_tip),
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = InkFaint, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.local_data),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkFaint,
                    )
                }
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepGreen),
                ) {
                    Text(stringResource(R.string.close_about), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = DeepGreen,
    unfocusedBorderColor = Gold.copy(alpha = 0.35f),
    focusedLabelColor = DeepGreen,
    unfocusedLabelColor = InkMuted,
    cursorColor = DeepGreen,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
)
