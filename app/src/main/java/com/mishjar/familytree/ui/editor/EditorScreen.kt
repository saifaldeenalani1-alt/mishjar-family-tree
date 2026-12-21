package com.mishjar.familytree.ui.editor

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mishjar.familytree.R
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeHistory
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.data.TreeTransfer
import com.mishjar.familytree.export.PngOptions
import com.mishjar.familytree.export.PrintOptions
import com.mishjar.familytree.export.TreeExporter
import com.mishjar.familytree.data.PosterMove
import com.mishjar.familytree.tree.TreeLayout
import com.mishjar.familytree.tree.TreeLayoutEngine
import com.mishjar.familytree.ui.components.GoldOrnamentDivider
import com.mishjar.familytree.ui.components.HeritageBackground
import com.mishjar.familytree.ui.components.LoadingDialog
import com.mishjar.familytree.ui.components.LogoBadge
import com.mishjar.familytree.ui.components.MishjarMark
import com.mishjar.familytree.ui.components.generationsLabel
import com.mishjar.familytree.ui.components.personsLabel
import com.mishjar.familytree.ui.components.uiYearsLabel
import com.mishjar.familytree.ui.home.fieldColors
import com.mishjar.familytree.ui.theme.CardCream
import com.mishjar.familytree.ui.theme.Cream
import com.mishjar.familytree.ui.theme.CreamDeep
import com.mishjar.familytree.ui.theme.DeepGreen
import com.mishjar.familytree.ui.theme.Divider
import com.mishjar.familytree.ui.theme.FemaleRose
import com.mishjar.familytree.ui.theme.Gold
import com.mishjar.familytree.ui.theme.GoldSoft
import com.mishjar.familytree.ui.theme.Ink
import com.mishjar.familytree.ui.theme.InkFaint
import com.mishjar.familytree.ui.theme.InkMuted
import com.mishjar.familytree.ui.theme.MaleTeal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.outlined.AlignHorizontalCenter
import androidx.compose.material.icons.outlined.AlignVerticalCenter
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.GroupWork
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import com.mishjar.familytree.data.CanvasOps
import com.mishjar.familytree.export.PaperSize
import com.mishjar.familytree.tree.CanvasObjectGeometry
import com.mishjar.familytree.tree.LayoutTransformApplier
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    tree: FamilyTree,
    onBack: () -> Unit,
    onUpdateTree: (FamilyTree) -> Unit,
    onDeleteTree: (FamilyTree) -> Unit,
    onImportTree: (FamilyTree) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // The layout build is expensive (hundreds of ms for large trees), while
    // every keystroke produces a new FamilyTree instance. Debounce the tree
    // before building the layout so editing text does not freeze the UI.
    val debouncedTreeRef = remember { mutableStateOf(tree) }
    LaunchedEffect(tree) {
        delay(600)
        debouncedTreeRef.value = tree
    }
    val debouncedTree by debouncedTreeRef
    // Structural layout cache: ONLY rebuilds off the main thread when structure/style changes.
    // Pure visual moves/scales/rotations/colors NEVER trigger a full layout rebuild!
    val structuralKey = remember(
        debouncedTree.id,
        debouncedTree.persons,
        debouncedTree.rootPersonId,
        debouncedTree.trunkPersonIds,
        debouncedTree.trunkAncestors,
        debouncedTree.style,
        debouncedTree.hideFemales,
        debouncedTree.design.nodeSizeScale,
        debouncedTree.canvasAspect,
    ) {
        Triple(debouncedTree.id, debouncedTree.persons.hashCode(), debouncedTree.style) to
            listOf(
                debouncedTree.rootPersonId,
                debouncedTree.trunkPersonIds,
                debouncedTree.trunkAncestors,
                debouncedTree.hideFemales,
                debouncedTree.design.nodeSizeScale,
                debouncedTree.canvasAspect,
                debouncedTree.persons.size,
            )
    }
    val baseLayoutState = remember(tree.id) { mutableStateOf<TreeLayout?>(null) }
    LaunchedEffect(structuralKey) {
        baseLayoutState.value = withContext(Dispatchers.Default) { TreeLayoutEngine.build(debouncedTree) }
    }
    val baseLayout = baseLayoutState.value
    val layout = remember(baseLayout, tree.nodeTransforms, tree.branchControls) {
        baseLayout?.let { LayoutTransformApplier.apply(it, tree.nodeTransforms, tree.branchControls) }
    }
    val viewport = remember { TreeViewportState() }
    if (layout == null) {
        EditorLoadingScreen(title = tree.title, onBack = onBack)
        return
    }

    var selectedPersonId by rememberSaveable { mutableStateOf<String?>(null) }
    var formRequest by remember { mutableStateOf<PersonFormRequest?>(null) }
    var bulkChildrenAnchor by remember { mutableStateOf<Person?>(null) }
    var showTrunkAncestors by remember { mutableStateOf(false) }
    var showDesignerSignature by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Person?>(null) }
    var unlinkTarget by remember { mutableStateOf<Pair<Person, Person>?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var showPrint by remember { mutableStateOf(false) }
    var showPng by remember { mutableStateOf(false) }
    var showShareEditable by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDeleteTree by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var showDesignStudio by remember { mutableStateOf(false) }
    var showNodeStyleSheet by remember { mutableStateOf(false) }
    var moveMode by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(CanvasSelectionMode.SINGLE_NODE) }
    var selectedNodeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedPosterObjectId by remember { mutableStateOf<String?>(null) }
    var dismissReadabilityWarning by remember { mutableStateOf(false) }
    var pendingSvgSpec by remember { mutableStateOf<Pair<PaperSize?, Boolean>?>(null) }
    var hintVisible by rememberSaveable { mutableStateOf(true) }
    var focusPersonId by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingPdfOptions by remember { mutableStateOf<PrintOptions?>(null) }
    var pendingPngDpi by remember { mutableStateOf<Int?>(null) }
    var history by remember(tree.id) { mutableStateOf(TreeHistory()) }
    val currentTreeState = rememberUpdatedState(tree)

    val selectedPerson = tree.person(selectedPersonId)

    fun snack(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun performUndo() {
        val current = currentTreeState.value
        val result = history.undo(current) ?: return
        val (previous, nextHistory) = result
        history = nextHistory
        if (selectedPersonId != null && previous.person(selectedPersonId) == null) {
            selectedPersonId = null
        }
        onUpdateTree(previous)
        snack(context.getString(R.string.undone_message))
    }

    fun performRedo() {
        val current = currentTreeState.value
        val result = history.redo(current) ?: return
        val (restored, nextHistory) = result
        history = nextHistory
        onUpdateTree(restored)
        snack(context.getString(R.string.redone_message))
    }

    fun commitTreeChange(
        updated: FamilyTree,
        message: String? = null,
        allowUndoSnackbar: Boolean = true,
    ) {
        if (updated == tree) return
        history = history.record(tree)
        onUpdateTree(updated)
        if (message != null) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val res = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = if (allowUndoSnackbar) context.getString(R.string.undo) else null,
                    duration = if (allowUndoSnackbar) SnackbarDuration.Long else SnackbarDuration.Short,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    performUndo()
                }
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        val options = pendingPdfOptions
        pendingPdfOptions = null
        if (uri != null && options != null) {
            scope.launch {
                isExporting = true
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        TreeExporter.writePdfToUri(context, uri, tree, layout, options)
                    }
                }
                isExporting = false
                result.onSuccess { snack(context.getString(R.string.export_success_pdf)) }
                    .onFailure { snack(context.getString(R.string.export_error)) }
            }
        }
    }

    val pngLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png"),
    ) { uri ->
        val dpi = pendingPngDpi
        pendingPngDpi = null
        if (uri != null && dpi != null) {
            scope.launch {
                isExporting = true
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        TreeExporter.writePngToUri(context, uri, tree, layout, dpi)
                    }
                }
                isExporting = false
                result.onSuccess { snack(context.getString(R.string.export_success_png)) }
                    .onFailure { snack(context.getString(R.string.export_error)) }
            }
        }
    }

    val svgLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/svg+xml"),
    ) { uri ->
        val spec = pendingSvgSpec
        pendingSvgSpec = null
        if (uri != null) {
            scope.launch {
                isExporting = true
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        TreeExporter.writeSvgToUri(context, uri, tree, layout, spec?.first, spec?.second ?: false)
                    }
                }
                isExporting = false
                result.onSuccess { snack("تم حفظ ملف SVG المتجه بنجاح") }
                    .onFailure { snack(context.getString(R.string.export_error)) }
            }
        }
    }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExporting = true
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        TreeExporter.writeTreeJsonToUri(context, uri, tree)
                    }
                }
                isExporting = false
                result.onSuccess { snack(context.getString(R.string.export_success_json)) }
                    .onFailure { snack(context.getString(R.string.export_error)) }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExporting = true
                val result = runCatching {
                    val text = withContext(Dispatchers.IO) {
                        TreeExporter.readTextFromUri(context, uri)
                    }
                    TreeTransfer.decode(text).getOrThrow()
                }
                isExporting = false
                result.onSuccess { imported ->
                    onImportTree(imported)
                    snack(context.getString(R.string.import_tree_success))
                }.onFailure {
                    snack(context.getString(R.string.import_tree_error))
                }
            }
        }
    }

    fun toggleHideFemales() {
        val nextHide = !tree.hideFemales
        if (nextHide && selectedPerson?.gender == Gender.FEMALE) {
            selectedPersonId = null
        }
        commitTreeChange(
            tree.copy(hideFemales = nextHide),
            context.getString(if (nextHide) R.string.females_hidden_message else R.string.females_shown_message),
        )
    }

    LaunchedEffect(tree) {
        val target = focusPersonId ?: return@LaunchedEffect
        if (layout.cardFor(target) != null) {
            viewport.centerOn(target, layout)
        }
        focusPersonId = null
    }

    BackHandler(enabled = selectedPersonId == null && formRequest == null && bulkChildrenAnchor == null && !showTrunkAncestors && !showDesignerSignature) { onBack() }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
        containerColor = Cream,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CardCream,
                    titleContentColor = Ink,
                    navigationIconContentColor = DeepGreen,
                    actionIconContentColor = DeepGreen,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = {
                    Column {
                        Text(
                            text = tree.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (tree.hideFemales) {
                                "${personsLabel(layout.cards.size)} • ${stringResource(R.string.females_hidden_badge)}"
                            } else {
                                "${personsLabel(tree.persons.size)} • ${generationsLabel(layout.generationCount.coerceAtLeast(0))}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = ::performUndo, enabled = history.canUndo) {
                        Icon(
                            Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = stringResource(R.string.undo),
                            tint = if (history.canUndo) DeepGreen else InkFaint.copy(alpha = 0.4f),
                        )
                    }
                    if (history.canRedo) {
                        IconButton(onClick = ::performRedo) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Redo,
                                contentDescription = stringResource(R.string.redo),
                            )
                        }
                    }
                    IconButton(onClick = { showSearch = true }) {
                        Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                    }
                    IconButton(onClick = { showPrint = true }, enabled = !layout.isEmpty) {
                        Icon(Icons.Outlined.Print, contentDescription = stringResource(R.string.menu_print))
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = CardCream,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.undo)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null) },
                                enabled = history.canUndo,
                                onClick = {
                                    menuOpen = false
                                    performUndo()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.redo)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = null) },
                                enabled = history.canRedo,
                                onClick = {
                                    menuOpen = false
                                    performRedo()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_print)) },
                                leadingIcon = { Icon(Icons.Outlined.PictureAsPdf, contentDescription = null) },
                                enabled = !layout.isEmpty,
                                onClick = {
                                    menuOpen = false
                                    showPrint = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_png)) },
                                leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                                enabled = !layout.isEmpty,
                                onClick = {
                                    menuOpen = false
                                    showPng = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("تصدير SVG متجه") },
                                leadingIcon = { Icon(Icons.Outlined.Code, contentDescription = null) },
                                enabled = !layout.isEmpty,
                                onClick = {
                                    menuOpen = false
                                    pendingSvgSpec = null
                                    svgLauncher.launch(TreeExporter.svgFileName(tree))
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (tree.hideFemales) R.string.show_females_action else R.string.hide_females_action,
                                        ),
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (tree.hideFemales) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                        contentDescription = null,
                                    )
                                },
                                enabled = tree.persons.isNotEmpty(),
                                onClick = {
                                    menuOpen = false
                                    toggleHideFemales()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_share_editable)) },
                                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                enabled = tree.persons.isNotEmpty(),
                                onClick = {
                                    menuOpen = false
                                    showShareEditable = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.import_tree_action)) },
                                leadingIcon = { Icon(Icons.Outlined.FileUpload, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    importJsonLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_rename)) },
                                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    showRename = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.trunk_ancestors_action)) },
                                leadingIcon = { Icon(Icons.Outlined.AccountTree, contentDescription = null) },
                                enabled = !layout.isEmpty,
                                onClick = {
                                    menuOpen = false
                                    showTrunkAncestors = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_designer_signature)) },
                                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    showDesignerSignature = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_delete), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuOpen = false
                                    showDeleteTree = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        HeritageBackground(modifier = Modifier.padding(innerPadding)) {
            if (layout.isEmpty) {
                EmptyEditor(
                    onAddFirst = {
                        formRequest = PersonFormRequest(PersonFormMode.CREATE_ROOT)
                    },
                )
            } else {
                TreeCanvas(
                    layout = layout,
                    tree = tree,
                    viewport = viewport,
                    selectedPersonId = selectedPersonId,
                    onSelectPerson = { person ->
                        hintVisible = false
                        selectedPersonId = person?.id
                    },
                    onFirstInteraction = { hintVisible = false },
                    moveMode = moveMode,
                    selectionMode = selectionMode,
                    selectedNodeIds = selectedNodeIds,
                    selectedPosterObjectId = selectedPosterObjectId,
                    onSelectedNodeIdsChange = { selectedNodeIds = it },
                    onSelectedPosterObjectChange = { selectedPosterObjectId = it },
                    onCommitNodeTransform = { ids, dx, dy, scaleFactor, deltaDeg ->
                        val cur = currentTreeState.value
                        commitTreeChange(
                            CanvasOps.applyCombinedTransform(cur, ids, dx, dy, scaleFactor, deltaDeg),
                        )
                    },
                    onCommitPosterObject = { key, dx, dy, scaleFactor, deltaDeg ->
                        val cur = currentTreeState.value
                        commitTreeChange(
                            CanvasOps.applyPosterObjectTransform(cur, key, dx, dy, scaleFactor, deltaDeg),
                        )
                    },
                    onCommitBranchControl = { parentId, childId, dx, dy ->
                        val cur = currentTreeState.value
                        val prev = cur.branchControls[CanvasOps.branchKey(parentId, childId)] ?: PosterMove()
                        commitTreeChange(
                            CanvasOps.setBranchControl(cur, parentId, childId, prev.dx + dx, prev.dy + dy),
                        )
                    },
                )

                val warningMsg = layout.readabilityWarning
                if (warningMsg != null && !dismissReadabilityWarning) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 64.dp, start = 16.dp, end = 16.dp)
                            .clickable {
                                dismissReadabilityWarning = true
                                showDesignStudio = true
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFFF3CD),
                        border = BorderStroke(1.dp, Color(0xFFD6A428)),
                        shadowElevation = 3.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = Color(0xFF9C6B00), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = warningMsg,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF6B4700),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = { showDesignStudio = true },
                        shape = RoundedCornerShape(20.dp),
                        color = CardCream.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, Gold.copy(alpha = 0.34f)),
                        shadowElevation = 2.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Palette, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "القوالب والتصميم",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepGreen,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            moveMode = !moveMode
                            if (!moveMode) selectedNodeIds = emptySet()
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = if (moveMode) DeepGreen else CardCream.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, Gold.copy(alpha = 0.26f)),
                        shadowElevation = 2.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = null,
                                tint = if (moveMode) androidx.compose.ui.graphics.Color.White else DeepGreen,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.move_elements),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (moveMode) androidx.compose.ui.graphics.Color.White else DeepGreen,
                            )
                        }
                    }

                    Surface(
                        onClick = ::toggleHideFemales,
                        shape = RoundedCornerShape(20.dp),
                        color = if (tree.hideFemales) FemaleRose.copy(alpha = 0.16f) else CardCream.copy(alpha = 0.94f),
                        border = BorderStroke(
                            1.dp,
                            if (tree.hideFemales) FemaleRose.copy(alpha = 0.45f) else Gold.copy(alpha = 0.26f),
                        ),
                        shadowElevation = 2.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (tree.hideFemales) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = null,
                                tint = if (tree.hideFemales) FemaleRose else DeepGreen,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(if (tree.hideFemales) R.string.show_females_action else R.string.hide_females_action),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tree.hideFemales) FemaleRose else DeepGreen,
                                fontWeight = if (tree.hideFemales) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = CardCream.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, Gold.copy(alpha = 0.22f)),
                    shadowElevation = 2.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.People, contentDescription = null, tint = Gold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = personsLabel(layout.cards.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.Outlined.Layers, contentDescription = null, tint = Gold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = generationsLabel(layout.generationCount.coerceAtLeast(0)),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                }

                if (hintVisible) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .navigationBarsPadding()
                            .padding(start = 14.dp, bottom = 86.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = CardCream.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, Gold.copy(alpha = 0.18f)),
                    ) {
                        Text(
                            text = stringResource(R.string.tap_hint),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkFaint,
                        )
                    }
                }

                if (moveMode) {
                    val activeGroup = if (selectedNodeIds.size == 1) {
                        CanvasOps.groupContaining(tree, selectedNodeIds.first())
                    } else if (selectedNodeIds.size >= 2) {
                        tree.groups.firstOrNull { g -> g.memberIds.toSet() == selectedNodeIds }
                    } else null
                    val hiddenCount = CanvasOps.hiddenCount(tree)
                    val isPosterSelected = selectedPosterObjectId != null
                    val isLockedSel = when {
                        isPosterSelected -> tree.effectivePosterObject(selectedPosterObjectId!!).locked
                        selectedNodeIds.isNotEmpty() -> selectedNodeIds.all { tree.nodeTransforms[it]?.locked == true }
                        else -> false
                    }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 74.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = CardCream.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, DeepGreen.copy(alpha = 0.30f)),
                        shadowElevation = 4.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isPosterSelected) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = GoldSoft.copy(alpha = 0.7f),
                                ) {
                                    Text(
                                        CanvasObjectGeometry.labelFor(selectedPosterObjectId!!),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepGreen,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            } else {
                                listOf(
                                    CanvasSelectionMode.SINGLE_NODE to "فرد",
                                    CanvasSelectionMode.BRANCH_SUBTREE to "فرع",
                                    CanvasSelectionMode.MULTI_SELECT to "متعدد",
                                ).forEach { (mode, label) ->
                                    StudioChip(label, selectionMode == mode) { selectionMode = mode }
                                }
                            }
                            if (isPosterSelected || selectedNodeIds.isNotEmpty()) {
                                // Lock / Unlock
                                Surface(
                                    onClick = {
                                        val cur = currentTreeState.value
                                        val next = if (isPosterSelected) {
                                            CanvasOps.setPosterObjectLocked(cur, selectedPosterObjectId!!, !isLockedSel)
                                        } else {
                                            CanvasOps.setNodesLocked(cur, selectedNodeIds, !isLockedSel)
                                        }
                                        commitTreeChange(next, if (isLockedSel) "تم فك القفل" else "تم قفل العنصر")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isLockedSel) Color(0xFFFFE6A8) else CreamDeep,
                                ) {
                                    Icon(
                                        if (isLockedSel) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                        contentDescription = if (isLockedSel) "فك القفل" else "قفل",
                                        tint = DeepGreen,
                                        modifier = Modifier.padding(6.dp).size(16.dp),
                                    )
                                }
                                // Hide element
                                Surface(
                                    onClick = {
                                        val cur = currentTreeState.value
                                        val next = if (isPosterSelected) {
                                            CanvasOps.setPosterObjectHidden(cur, selectedPosterObjectId!!, true)
                                        } else {
                                            CanvasOps.setNodesHidden(cur, selectedNodeIds, true)
                                        }
                                        selectedPosterObjectId = null
                                        selectedNodeIds = emptySet()
                                        commitTreeChange(next, "تم إخفاء العنصر")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CreamDeep,
                                ) {
                                    Icon(Icons.Outlined.VisibilityOff, contentDescription = "إخفاء", tint = DeepGreen, modifier = Modifier.padding(6.dp).size(16.dp))
                                }
                                // Bring Forward / Send Backward (z-order)
                                Surface(
                                    onClick = {
                                        val cur = currentTreeState.value
                                        val next = if (isPosterSelected) CanvasOps.shiftPosterObjectZ(cur, selectedPosterObjectId!!, 1)
                                        else CanvasOps.shiftNodesZ(cur, selectedNodeIds, 1)
                                        commitTreeChange(next, "تم التقديم للأمام")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CreamDeep,
                                ) {
                                    Icon(Icons.Outlined.FlipToFront, contentDescription = "للأمام", tint = DeepGreen, modifier = Modifier.padding(6.dp).size(16.dp))
                                }
                                Surface(
                                    onClick = {
                                        val cur = currentTreeState.value
                                        val next = if (isPosterSelected) CanvasOps.shiftPosterObjectZ(cur, selectedPosterObjectId!!, -1)
                                        else CanvasOps.shiftNodesZ(cur, selectedNodeIds, -1)
                                        commitTreeChange(next, "تم الإرجاع للخلف")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CreamDeep,
                                ) {
                                    Icon(Icons.Outlined.FlipToBack, contentDescription = "للخلف", tint = DeepGreen, modifier = Modifier.padding(6.dp).size(16.dp))
                                }
                            }
                            if (selectedNodeIds.isNotEmpty()) {
                                Surface(
                                    onClick = { showNodeStyleSheet = true },
                                    shape = RoundedCornerShape(12.dp),
                                    color = GoldSoft.copy(alpha = 0.6f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Outlined.Tune, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("تنسيق", style = MaterialTheme.typography.labelSmall, color = DeepGreen, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (activeGroup != null) {
                                Surface(
                                    onClick = { commitTreeChange(CanvasOps.ungroup(currentTreeState.value, activeGroup.id), "تم فك التجميع") },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CreamDeep,
                                ) {
                                    Text("فك التجميع", modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = DeepGreen)
                                }
                            } else if (selectedNodeIds.size >= 2) {
                                Surface(
                                    onClick = { commitTreeChange(CanvasOps.createGroup(currentTreeState.value, selectedNodeIds), "تم تجميع العناصر") },
                                    shape = RoundedCornerShape(12.dp),
                                    color = DeepGreen.copy(alpha = 0.12f),
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.GroupWork, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("تجميع", style = MaterialTheme.typography.labelSmall, color = DeepGreen)
                                    }
                                }
                            }
                            if (selectedNodeIds.size >= 2) {
                                Surface(
                                    onClick = { commitTreeChange(CanvasOps.alignNodesHorizontal(currentTreeState.value, layout, selectedNodeIds), "تمت المحاذاة أفقياً") },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CreamDeep,
                                ) {
                                    Icon(Icons.Outlined.AlignVerticalCenter, contentDescription = "محاذاة أفقية", tint = DeepGreen, modifier = Modifier.padding(6.dp).size(16.dp))
                                }
                                Surface(
                                    onClick = { commitTreeChange(CanvasOps.alignNodesVertical(currentTreeState.value, layout, selectedNodeIds), "تمت المحاذاة عمودياً") },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CreamDeep,
                                ) {
                                    Icon(Icons.Outlined.AlignHorizontalCenter, contentDescription = "محاذاة عمودية", tint = DeepGreen, modifier = Modifier.padding(6.dp).size(16.dp))
                                }
                            }
                            if (selectedNodeIds.size >= 3) {
                                Surface(
                                    onClick = { commitTreeChange(CanvasOps.distributeNodesHorizontal(currentTreeState.value, layout, selectedNodeIds), "تم التوزيع بالتساوي") },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CreamDeep,
                                ) {
                                    Text("توزيع", modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = DeepGreen)
                                }
                            }
                            if (hiddenCount > 0) {
                                Surface(
                                    onClick = { commitTreeChange(CanvasOps.showAllHidden(currentTreeState.value), "تم إظهار جميع العناصر المخفية") },
                                    shape = RoundedCornerShape(12.dp),
                                    color = GoldSoft.copy(alpha = 0.65f),
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.Visibility, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("إظهار ($hiddenCount)", style = MaterialTheme.typography.labelSmall, color = DeepGreen)
                                    }
                                }
                            }
                            if (isPosterSelected) {
                                Surface(
                                    onClick = { commitTreeChange(CanvasOps.resetPosterObject(currentTreeState.value, selectedPosterObjectId!!), "تمت إعادة الموضع") },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CreamDeep,
                                ) {
                                    Icon(Icons.Outlined.RestartAlt, contentDescription = "إعادة العنصر", tint = DeepGreen, modifier = Modifier.padding(6.dp).size(16.dp))
                                }
                            } else if (selectedNodeIds.isNotEmpty()) {
                                Surface(
                                    onClick = { commitTreeChange(CanvasOps.resetNodeTransforms(currentTreeState.value, selectedNodeIds), "تمت إعادة الموضع") },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CreamDeep,
                                ) {
                                    Icon(Icons.Outlined.RestartAlt, contentDescription = "إعادة المحدد", tint = DeepGreen, modifier = Modifier.padding(6.dp).size(16.dp))
                                }
                            } else if (tree.nodeTransforms.isNotEmpty() || tree.posterMoves.isNotEmpty() || tree.posterObjects.isNotEmpty() || tree.branchControls.isNotEmpty()) {
                                Surface(
                                    onClick = { commitTreeChange(CanvasOps.resetAllTransforms(currentTreeState.value), "تمت إعادة التوزيع التلقائي") },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CreamDeep,
                                ) {
                                    Text("إعادة الكل", modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = DeepGreen)
                                }
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = CardCream.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, Gold.copy(alpha = 0.25f)),
                    shadowElevation = 4.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { viewport.zoomBy(0.8f) }) {
                            Icon(Icons.Outlined.ZoomOut, contentDescription = stringResource(R.string.zoom_out), tint = DeepGreen)
                        }
                        Text(
                            text = "${viewport.zoomPercent}%",
                            modifier = Modifier
                                .width(52.dp)
                                .clickable { viewport.fit(layout) },
                            style = MaterialTheme.typography.labelMedium,
                            color = InkMuted,
                            textAlign = TextAlign.Center,
                        )
                        IconButton(onClick = { viewport.fit(layout) }) {
                            Icon(
                                Icons.Outlined.CenterFocusWeak,
                                contentDescription = stringResource(R.string.fit_screen),
                                tint = DeepGreen,
                            )
                        }
                        IconButton(onClick = { viewport.zoomBy(1.25f) }) {
                            Icon(Icons.Outlined.ZoomIn, contentDescription = stringResource(R.string.zoom_in), tint = DeepGreen)
                        }
                    }
                }
            }
        }
    }

    if (isExporting) {
        LoadingDialog()
    }

    selectedPerson?.let { person ->
        PersonDetailsSheet(
            tree = tree,
            layout = layout,
            person = person,
            onDismiss = { selectedPersonId = null },
            onOpenPerson = { selectedPersonId = it.id },
            onEdit = {
                selectedPersonId = null
                formRequest = PersonFormRequest(PersonFormMode.EDIT, person = person)
            },
            onAddChild = {
                selectedPersonId = null
                formRequest = PersonFormRequest(PersonFormMode.CREATE_CHILD, anchor = person)
            },
            onAddMultipleChildren = {
                selectedPersonId = null
                bulkChildrenAnchor = person
            },
            onAddSpouse = {
                selectedPersonId = null
                formRequest = PersonFormRequest(PersonFormMode.CREATE_SPOUSE, anchor = person)
            },
            onAddFather = {
                selectedPersonId = null
                formRequest = PersonFormRequest(PersonFormMode.CREATE_FATHER, anchor = person)
            },
            onAddMother = {
                selectedPersonId = null
                formRequest = PersonFormRequest(PersonFormMode.CREATE_MOTHER, anchor = person)
            },
            onEditTrunkAncestors = {
                selectedPersonId = null
                showTrunkAncestors = true
            },
            onPromoteToTrunk = {
                selectedPersonId = null
                commitTreeChange(
                    TreeOps.promoteToTrunk(tree, person.id),
                    context.getString(R.string.promoted_to_trunk_msg),
                )
            },
            onDemoteFromTrunk = {
                selectedPersonId = null
                commitTreeChange(
                    TreeOps.demoteFromTrunk(tree, person.id),
                    context.getString(R.string.demoted_from_trunk_msg),
                )
            },
            onDelete = {
                selectedPersonId = null
                deleteTarget = person
            },
            onUnlinkSpouse = { sp ->
                selectedPersonId = null
                unlinkTarget = person to sp
            },
        )
    }

    formRequest?.let { request ->
        PersonFormDialog(
            request = request,
            tree = tree,
            onDismiss = { formRequest = null },
            onSave = { person, otherParentId ->
                val updated = when (request.mode) {
                    PersonFormMode.CREATE_ROOT -> TreeOps.addPerson(tree, person)
                    PersonFormMode.CREATE_CHILD -> request.anchor?.let { TreeOps.addChild(tree, it, person, otherParentId) } ?: tree
                    PersonFormMode.CREATE_SPOUSE -> request.anchor?.let { TreeOps.addSpouse(tree, it, person) } ?: tree
                    PersonFormMode.CREATE_FATHER -> request.anchor?.let {
                        TreeOps.addParent(tree, it, person, Gender.MALE)
                    } ?: tree
                    PersonFormMode.CREATE_MOTHER -> request.anchor?.let {
                        TreeOps.addParent(tree, it, person, Gender.FEMALE)
                    } ?: tree
                    PersonFormMode.EDIT -> TreeOps.updatePerson(tree, person)
                }
                val isNew = request.mode != PersonFormMode.EDIT
                formRequest = null
                if (isNew) {
                    focusPersonId = person.id
                    commitTreeChange(updated, "تمت إضافة الفرد")
                } else {
                    commitTreeChange(updated, "تم حفظ التعديلات")
                }
            },
        )
    }

    bulkChildrenAnchor?.let { anchor ->
        BulkAddChildrenDialog(
            anchor = anchor,
            tree = tree,
            onDismiss = { bulkChildrenAnchor = null },
            onSave = { newChildren, otherParentId ->
                val updated = TreeOps.addChildren(tree, anchor, newChildren, otherParentId)
                bulkChildrenAnchor = null
                focusPersonId = newChildren.firstOrNull()?.id
                commitTreeChange(updated, context.getString(R.string.bulk_children_added, newChildren.size))
            },
        )
    }

    if (showTrunkAncestors) {
        TrunkAncestorsDialog(
            tree = tree,
            onDismiss = { showTrunkAncestors = false },
            onSave = { entriesTopToBottom ->
                showTrunkAncestors = false
                commitTreeChange(
                    TreeOps.updateTrunkChain(tree, entriesTopToBottom),
                    context.getString(R.string.trunk_ancestors_saved),
                )
            },
        )
    }

    if (showDesignerSignature) {
        DesignerSignatureDialog(
            initialName = tree.designerName,
            initialTitle = tree.designerTitle,
            initialStrokes = tree.designerSignatureStrokes,
            onDismiss = { showDesignerSignature = false },
            onSave = { designerName, designerTitle, strokes ->
                showDesignerSignature = false
                commitTreeChange(
                    TreeOps.updateDesignerInfo(tree, designerName, designerTitle, strokes),
                    context.getString(R.string.designer_saved_msg),
                )
            },
        )
    }

    deleteTarget?.let { person ->
        DeletePersonDialog(
            person = person,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                selectedPersonId = null
                commitTreeChange(TreeOps.deletePerson(tree, person.id), "تم حذف الفرد")
            },
        )
    }

    unlinkTarget?.let { (person, spouse) ->
        UnlinkSpouseDialog(
            person = person,
            spouse = spouse,
            onDismiss = { unlinkTarget = null },
            onConfirm = {
                unlinkTarget = null
                commitTreeChange(TreeOps.unlinkSpouse(tree, person.id, spouse.id), "تم إلغاء ربط الزوجية")
            },
        )
    }

    if (showSearch) {
        SearchDialog(
            tree = tree,
            onDismiss = { showSearch = false },
            onSelect = { person ->
                showSearch = false
                hintVisible = false
                selectedPersonId = person.id
                viewport.centerOn(person.id, layout)
            },
        )
    }

    if (showPrint) {
        PrintDialog(
            layout = layout,
            tree = tree,
            onDismiss = { showPrint = false },
            onPrint = { options ->
                showPrint = false
                val result = runCatching { TreeExporter.print(context, tree, layout, options) }
                result.onSuccess { snack(context.getString(R.string.print_ready)) }
                    .onFailure { snack(context.getString(R.string.export_error)) }
            },
            onSavePdf = { options ->
                showPrint = false
                pendingPdfOptions = options
                pdfLauncher.launch(TreeExporter.pdfFileName(tree, options))
            },
            onSharePdf = { options ->
                showPrint = false
                scope.launch {
                    isExporting = true
                    val uri = runCatching {
                        withContext(Dispatchers.IO) {
                            TreeExporter.sharePdf(context, tree, layout, options)
                        }
                    }.getOrNull()
                    isExporting = false
                    if (uri != null) {
                        val intent = TreeExporter.shareIntent(
                            context,
                            uri,
                            "application/pdf",
                            tree.title,
                        )
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_chooser)))
                    } else {
                        snack(context.getString(R.string.export_error))
                    }
                }
            },
            onSaveSvg = { paper, landscape ->
                showPrint = false
                pendingSvgSpec = paper to landscape
                svgLauncher.launch(TreeExporter.svgFileName(tree))
            },
        )
    }

    if (showDesignStudio) {
        DesignStudioSheet(
            currentStyle = tree.style,
            currentDesign = tree.design,
            currentAspect = tree.canvasAspect,
            onDismiss = { showDesignStudio = false },
            onApplyTemplate = { newStyle ->
                commitTreeChange(CanvasOps.applyTemplate(currentTreeState.value, newStyle), "تم تطبيق القالب")
            },
            onUpdateDesign = { newDesign ->
                commitTreeChange(CanvasOps.updateDesign(currentTreeState.value, newDesign))
            },
            onUpdateAspect = { newAspect ->
                dismissReadabilityWarning = false
                commitTreeChange(CanvasOps.setCanvasAspect(currentTreeState.value, newAspect), "تم تحديث مقاس اللوحة")
            },
        )
    }

    if (showNodeStyleSheet && selectedNodeIds.isNotEmpty()) {
        val sampleOverride = selectedNodeIds.firstOrNull()?.let { tree.nodeStyles[it] }
        NodeStyleSheet(
            count = selectedNodeIds.size,
            initial = sampleOverride,
            onDismiss = { showNodeStyleSheet = false },
            onApply = { override ->
                showNodeStyleSheet = false
                commitTreeChange(
                    CanvasOps.updateNodesStyle(tree, selectedNodeIds, override),
                    "تم تحديث التنسيق",
                )
            },
        )
    }

    if (showPng) {
        PngDialog(
            tree = tree,
            layout = layout,
            onDismiss = { showPng = false },
            onSavePng = { options ->
                showPng = false
                pendingPngDpi = options.dpi
                pngLauncher.launch(TreeExporter.pngFileName(tree, options.dpi))
            },
            onSharePng = { options ->
                showPng = false
                scope.launch {
                    isExporting = true
                    val uri = runCatching {
                        withContext(Dispatchers.IO) {
                            TreeExporter.sharePng(context, tree, layout, options.dpi)
                        }
                    }.getOrNull()
                    isExporting = false
                    if (uri != null) {
                        val intent = TreeExporter.shareIntent(
                            context,
                            uri,
                            "image/png",
                            tree.title,
                        )
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_chooser)))
                    } else {
                        snack(context.getString(R.string.export_error))
                    }
                }
            },
        )
    }

    if (showShareEditable) {
        AlertDialog(
            onDismissRequest = { showShareEditable = false },
            icon = { Icon(Icons.Outlined.Share, contentDescription = null, tint = DeepGreen) },
            title = { Text(stringResource(R.string.share_editable_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.share_editable_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkMuted,
                    )
                    Button(
                        onClick = {
                            showShareEditable = false
                            scope.launch {
                                isExporting = true
                                val uri = runCatching {
                                    withContext(Dispatchers.IO) {
                                        TreeExporter.shareTreeJsonFile(context, tree)
                                    }
                                }.getOrNull()
                                isExporting = false
                                if (uri != null) {
                                    val intent = TreeExporter.shareIntent(
                                        context,
                                        uri,
                                        "application/json",
                                        tree.title,
                                    )
                                    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_chooser)))
                                } else {
                                    snack(context.getString(R.string.export_error))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.share_editable_send), fontWeight = FontWeight.Bold)
                    }
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            showShareEditable = false
                            saveJsonLauncher.launch(TreeExporter.jsonFileName(tree))
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Gold.copy(alpha = 0.45f)),
                    ) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.share_editable_save), color = DeepGreen, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showShareEditable = false }) {
                    Text(stringResource(R.string.cancel), color = InkMuted)
                }
            },
            containerColor = CardCream,
            shape = RoundedCornerShape(26.dp),
        )
    }

    if (showRename) {
        RenameTreeDialog(
            tree = tree,
            onDismiss = { showRename = false },
            onSave = { title, description ->
                showRename = false
                commitTreeChange(TreeOps.renameTree(tree, title, description), "تم تحديث بيانات المشجر")
            },
        )
    }

    if (showDeleteTree) {
        AlertDialog(
            onDismissRequest = { showDeleteTree = false },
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
                        showDeleteTree = false
                        onDeleteTree(tree)
                    },
                ) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteTree = false }) {
                    Text(stringResource(R.string.cancel), color = InkMuted)
                }
            },
            containerColor = CardCream,
            shape = RoundedCornerShape(26.dp),
        )
    }
    }
}

@Composable
private fun EmptyEditor(onAddFirst: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp),
            shape = RoundedCornerShape(28.dp),
            color = CardCream.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, Gold.copy(alpha = 0.25f)),
            shadowElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(modifier = Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                    MishjarMark(Modifier.size(90.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.empty_tree_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = DeepGreen,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.empty_tree_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onAddFirst,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepGreen),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.add_first_person), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchDialog(
    tree: FamilyTree,
    onDismiss: () -> Unit,
    onSelect: (Person) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val results = remember(tree, query) {
        if (query.isBlank()) {
            tree.persons.sortedWith(compareBy({ it.birthYear ?: Int.MAX_VALUE }, { it.name }))
        } else {
            tree.persons.filter { it.name.contains(query.trim(), ignoreCase = true) }
                .sortedWith(compareBy({ it.birthYear ?: Int.MAX_VALUE }, { it.name }))
        }
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = CardCream,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(18.dp),
            ) {
                Text(
                    text = stringResource(R.string.search_person_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = DeepGreen,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = Gold) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {}),
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                if (results.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_results),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkFaint,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(results, key = { it.id }) { person ->
                            SearchResultRow(person = person, onClick = { onSelect(person) })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.close), color = InkMuted)
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(person: Person, onClick: () -> Unit) {
    val accent = if (person.gender == Gender.MALE) MaleTeal else FemaleRose
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = CreamDeep.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, Divider),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(accent.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = person.name.trim().firstOrNull()?.toString() ?: "؟",
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = person.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = uiYearsLabel(person),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkFaint,
                )
            }
        }
    }
}

@Composable
private fun RenameTreeDialog(
    tree: FamilyTree,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(tree.title) }
    var description by rememberSaveable { mutableStateOf(tree.description) }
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
                            text = stringResource(R.string.rename_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepGreen,
                        )
                        Text(
                            text = stringResource(R.string.edit_tree_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (it.isNotBlank()) error = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.tree_name)) },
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
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 180) description = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.tree_desc)) },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.cancel), color = InkMuted)
                    }
                    Button(
                        onClick = {
                            if (title.isBlank()) error = true else onSave(title.trim(), description.trim())
                        },
                        modifier = Modifier.weight(1.4f).height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepGreen),
                    ) {
                        Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Transitional screen shown while the first layout of a tree is being built. */
@Composable
private fun EditorLoadingScreen(title: String, onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(Cream), contentAlignment = Alignment.Center) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), tint = DeepGreen)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            CircularProgressIndicator(color = DeepGreen, strokeWidth = 3.dp, modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(20.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.loading_tree),
                style = MaterialTheme.typography.bodyMedium,
                color = InkMuted,
            )
        }
    }
}
