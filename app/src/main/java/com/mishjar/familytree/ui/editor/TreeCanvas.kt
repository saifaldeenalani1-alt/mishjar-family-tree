package com.mishjar.familytree.ui.editor

import android.graphics.Picture
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mishjar.familytree.data.BackgroundStyle
import com.mishjar.familytree.data.CanvasOps
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.NodeTransform
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.PosterMove
import com.mishjar.familytree.tree.Bounds
import com.mishjar.familytree.tree.CanvasObjectGeometry
import com.mishjar.familytree.tree.LayoutTransformApplier
import com.mishjar.familytree.tree.NodeVisualResolver
import com.mishjar.familytree.tree.OrganicBranchRouter
import com.mishjar.familytree.tree.TreeArtwork
import com.mishjar.familytree.tree.TreeFonts
import com.mishjar.familytree.tree.TreeLayout
import com.mishjar.familytree.tree.TreePainter
import com.mishjar.familytree.ui.theme.DeepGreen
import com.mishjar.familytree.ui.theme.Gold
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CanvasSelectionMode {
    SINGLE_NODE,
    BRANCH_SUBTREE,
    MULTI_SELECT,
}

private enum class DragHandleKind {
    NONE,
    MOVE_NODES,
    RESIZE_NODES,
    ROTATE_NODES,
    MOVE_POSTER_OBJECT,
    RESIZE_POSTER_OBJECT,
    ROTATE_POSTER_OBJECT,
    SCULPT_BRANCH,
}

class TreeViewportState {
    var scale by mutableStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var viewportSize by mutableStateOf(IntSize.Zero)
        private set
    var fitScale by mutableStateOf(1f)
        private set
    var initialized by mutableStateOf(false)
        private set

    private var bounds: Bounds = Bounds.Empty
    private var paddingPx: Float = 36f

    val zoomPercent: Int
        get() = if (fitScale <= 0f) 100 else (scale / fitScale * 100f).roundToInt()

    fun onViewportChanged(size: IntSize, layout: TreeLayout, padding: Float) {
        viewportSize = size
        bounds = layout.posterBounds
        paddingPx = padding
        if (!initialized && size.width > 0 && size.height > 0) {
            fit(layout)
        } else {
            clamp()
        }
    }

    fun onLayoutChanged(layout: TreeLayout, padding: Float) {
        bounds = layout.posterBounds
        paddingPx = padding
        if (!initialized && viewportSize.width > 0 && viewportSize.height > 0) {
            fit(layout)
        } else {
            clamp()
        }
    }

    fun fit(layout: TreeLayout) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0 || layout.isEmpty) return
        bounds = layout.posterBounds
        val availableW = (viewportSize.width - paddingPx * 2f).coerceAtLeast(40f)
        val availableH = (viewportSize.height - paddingPx * 2f).coerceAtLeast(40f)
        val fit = min(availableW / bounds.width, availableH / bounds.height)
        scale = fit.coerceIn(0.005f, 8f)
        fitScale = scale
        offset = Offset(
            (viewportSize.width - bounds.width * scale) / 2f - bounds.left * scale,
            (viewportSize.height - bounds.height * scale) / 2f - bounds.top * scale,
        )
        initialized = true
        clamp()
    }

    fun fitIfNeeded(layout: TreeLayout) {
        if (!initialized) fit(layout)
    }

    fun zoomBy(factor: Float) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return
        val pivot = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
        transform(pivot, Offset.Zero, factor)
    }

    fun centerOn(personId: String, layout: TreeLayout) {
        val card = layout.cardFor(personId) ?: return
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return
        val targetScale = max(scale, fitScale * 1.4f).coerceIn(fitScale * 0.45f, 6f)
        scale = targetScale
        offset = Offset(
            viewportSize.width / 2f - card.centerX * scale,
            viewportSize.height / 2f - card.centerY * scale,
        )
        clamp()
    }

    fun transform(centroid: Offset, pan: Offset, zoom: Float) {
        val oldScale = scale
        val minScale = (fitScale * 0.45f).coerceAtLeast(0.005f)
        val maxScale = max(8f, fitScale * 12f)
        val newScale = (oldScale * zoom).coerceIn(minScale, maxScale)
        val ratio = if (oldScale == 0f) 1f else newScale / oldScale
        scale = newScale
        offset = centroid - (centroid - offset) * ratio + pan
        clamp()
    }

    fun screenToCanvas(point: Offset): Offset =
        Offset((point.x - offset.x) / scale, (point.y - offset.y) / scale)

    private fun clamp() {
        if (viewportSize.width <= 0 || viewportSize.height <= 0 || bounds == Bounds.Empty) return
        val contentW = bounds.width * scale
        val contentH = bounds.height * scale
        val margin = 120f
        val minX = min(margin, viewportSize.width - contentW - margin) - bounds.left * scale
        val maxX = max(viewportSize.width - margin - contentW, margin) - bounds.left * scale
        val minY = min(margin, viewportSize.height - contentH - margin) - bounds.top * scale
        val maxY = max(viewportSize.height - margin - contentH, margin) - bounds.top * scale
        offset = Offset(
            offset.x.coerceIn(min(minX, maxX), max(minX, maxX)),
            offset.y.coerceIn(min(minY, maxY), max(minY, maxY)),
        )
    }
}

@Composable
fun rememberTreeViewportState(): TreeViewportState = remember { TreeViewportState() }

@Composable
fun TreeCanvas(
    layout: TreeLayout,
    tree: FamilyTree,
    viewport: TreeViewportState,
    selectedPersonId: String?,
    onSelectPerson: (Person?) -> Unit,
    onFirstInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    moveMode: Boolean = false,
    selectionMode: CanvasSelectionMode = CanvasSelectionMode.SINGLE_NODE,
    selectedNodeIds: Set<String> = emptySet(),
    selectedPosterObjectId: String? = null,
    onSelectedNodeIdsChange: (Set<String>) -> Unit = {},
    onSelectedPosterObjectChange: (String?) -> Unit = {},
    onCommitNodeTransform: (ids: Set<String>, dx: Float, dy: Float, scaleFactor: Float, deltaDeg: Float) -> Unit = { _, _, _, _, _ -> },
    onCommitPosterObject: (key: String, dx: Float, dy: Float, scaleFactor: Float, deltaDeg: Float) -> Unit = { _, _, _, _, _ -> },
    onCommitBranchControl: (parentId: String, childId: String, dx: Float, dy: Float) -> Unit = { _, _, _, _ -> },
    onMovePosterElement: (key: String, dx: Float, dy: Float) -> Unit = { _, _, _ -> },
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val paddingPx = with(density) { 28.dp.toPx() }
    val fonts = remember(context) { TreeFonts.get(context.applicationContext) }
    val artwork = remember(context) { TreeArtwork.get(context.applicationContext) }
    val painter = remember(fonts, artwork) { TreePainter(fonts, artwork) }

    // CRITICAL FIX: Wrap EVERY state & callback in rememberUpdatedState so pointerInput(Unit)
    // NEVER holds a stale closure (fixes scale reset / lost moves / jumping elements!).
    val latestLayout by rememberUpdatedState(layout)
    val latestTree by rememberUpdatedState(tree)
    val latestMoveMode by rememberUpdatedState(moveMode)
    val latestSelectionMode by rememberUpdatedState(selectionMode)
    val latestSelectedIds by rememberUpdatedState(selectedNodeIds)
    val latestSelectedPosterKey by rememberUpdatedState(selectedPosterObjectId)
    val latestOnSelectPerson by rememberUpdatedState(onSelectPerson)
    val latestOnFirstInteraction by rememberUpdatedState(onFirstInteraction)
    val latestOnSelectedNodeIdsChange by rememberUpdatedState(onSelectedNodeIdsChange)
    val latestOnSelectedPosterObjectChange by rememberUpdatedState(onSelectedPosterObjectChange)
    val latestOnCommitNodeTransform by rememberUpdatedState(onCommitNodeTransform)
    val latestOnCommitPosterObject by rememberUpdatedState(onCommitPosterObject)
    val latestOnCommitBranchControl by rememberUpdatedState(onCommitBranchControl)

    // Live interactive overlay transform state (zero layout rebuild during drag!)
    var activeHandle by remember { mutableStateOf(DragHandleKind.NONE) }
    var activePosterKey by remember { mutableStateOf<String?>(null) }
    var activeNodeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activeBranchEdge by remember { mutableStateOf<Pair<String, String>?>(null) }
    var liveDx by remember { mutableFloatStateOf(0f) }
    var liveDy by remember { mutableFloatStateOf(0f) }
    var liveScaleFactor by remember { mutableFloatStateOf(1f) }
    var liveRotationDeg by remember { mutableFloatStateOf(0f) }
    var snapGuideX by remember { mutableStateOf<Float?>(null) }
    var snapGuideY by remember { mutableStateOf<Float?>(null) }

    val activeNodeExcludedIds = remember(activeNodeIds, activeHandle, activeBranchEdge) {
        when (activeHandle) {
            DragHandleKind.MOVE_NODES,
            DragHandleKind.RESIZE_NODES,
            DragHandleKind.ROTATE_NODES -> activeNodeIds
            DragHandleKind.SCULPT_BRANCH -> activeBranchEdge?.let { setOf(it.second) } ?: emptySet()
            else -> emptySet()
        }
    }

    val livePosterExcludedIds = remember(activePosterKey, activeHandle) {
        if (activePosterKey != null && (
                activeHandle == DragHandleKind.MOVE_POSTER_OBJECT ||
                    activeHandle == DragHandleKind.RESIZE_POSTER_OBJECT ||
                    activeHandle == DragHandleKind.ROTATE_POSTER_OBJECT
                )
        ) {
            setOf(activePosterKey!!)
        } else {
            emptySet()
        }
    }

    // Live layout overlay computed incrementally via LayoutTransformApplier (sub-2ms!)
    val liveLayout = remember(layout, tree.branchControls, activeHandle, activeNodeIds, activeBranchEdge, liveDx, liveDy, liveScaleFactor, liveRotationDeg) {
        when (activeHandle) {
            DragHandleKind.MOVE_NODES,
            DragHandleKind.RESIZE_NODES,
            DragHandleKind.ROTATE_NODES -> {
                if (activeNodeIds.isEmpty()) layout
                else {
                    val deltaMap = activeNodeIds.associateWith {
                        NodeTransform(dx = liveDx, dy = liveDy, scale = liveScaleFactor, rotationDeg = liveRotationDeg)
                    }
                    LayoutTransformApplier.apply(layout, deltaMap, avoidCollisions = false)
                }
            }
            DragHandleKind.SCULPT_BRANCH -> {
                val edge = activeBranchEdge
                if (edge == null) layout
                else {
                    val key = CanvasOps.branchKey(edge.first, edge.second)
                    val cur = tree.branchControls[key] ?: PosterMove()
                    LayoutTransformApplier.apply(
                        base = layout,
                        transforms = emptyMap(),
                        branchControls = tree.branchControls + (key to PosterMove(cur.dx + liveDx, cur.dy + liveDy)),
                        avoidCollisions = false,
                    )
                }
            }
            else -> layout
        }
    }

    // Live preview tree when dragging/scaling/rotating a poster object
    val livePosterTree = remember(tree, activePosterKey, activeHandle, liveDx, liveDy, liveScaleFactor, liveRotationDeg) {
        val key = activePosterKey
        if (key == null || livePosterExcludedIds.isEmpty()) tree
        else CanvasOps.applyPosterObjectTransform(tree, key, liveDx, liveDy, liveScaleFactor, liveRotationDeg)
    }

    val isTransparent = NodeVisualResolver.effectiveBackground(tree.style, tree.design) == BackgroundStyle.TRANSPARENT

    // LAYER 1: Cached Backdrop Picture (background + frame + static poster objects)
    val backdropPicture = remember(
        layout.posterBounds,
        layout.style,
        tree.title,
        tree.description,
        tree.designerName,
        tree.designerTitle,
        tree.designerSignatureStrokes,
        tree.posterMoves,
        tree.posterObjects,
        tree.design.backgroundStyle,
        tree.design.frameStyle,
        tree.design.showOrnaments,
        tree.design.fontChoice,
        livePosterExcludedIds,
        painter,
    ) {
        val pb = layout.posterBounds
        Picture().also { pic ->
            val rec = pic.beginRecording(ceil(pb.width).toInt().coerceAtLeast(1), ceil(pb.height).toInt().coerceAtLeast(1))
            rec.translate(-pb.left, -pb.top)
            painter.drawBackdropLayer(
                canvas = rec,
                layout = layout,
                tree = tree,
                includePosterFrame = true,
                excludedPosterObjectIds = livePosterExcludedIds,
            )
            painter.drawPosterForegroundLayer(
                canvas = rec,
                layout = layout,
                tree = tree,
                excludedPosterObjectIds = livePosterExcludedIds,
            )
            pic.endRecording()
        }
    }

    // LAYER 2: Cached Static Tree Layer (NOT invalidated when selecting/deselecting!)
    val staticTreePicture = remember(
        layout,
        tree.style,
        tree.design,
        tree.nodeStyles,
        tree.posterMoves["tree"],
        activeNodeExcludedIds,
        painter,
    ) {
        val cb = LayoutTransformApplier.contentBounds(layout, pad = 28f)
        Picture().also { pic ->
            val rec = pic.beginRecording(ceil(cb.width).toInt().coerceAtLeast(1), ceil(cb.height).toInt().coerceAtLeast(1))
            rec.translate(-cb.left, -cb.top)
            painter.drawTreeContentLayer(
                canvas = rec,
                layout = layout,
                tree = tree,
                excludedPersonIds = activeNodeExcludedIds,
                selectedPersonIds = emptySet(),
                showShadows = true,
            )
            pic.endRecording()
        }
    }

    val staticContentBounds = remember(layout) {
        LayoutTransformApplier.contentBounds(layout, pad = 28f)
    }

    val effectiveSelectedIds = remember(moveMode, selectedNodeIds, selectedPersonId) {
        if (moveMode) selectedNodeIds
        else selectedPersonId?.let { setOf(it) } ?: emptySet()
    }

    // Incoming branch sculpt handle for single selected node
    val selectedIncomingLimb = remember(liveLayout, moveMode, effectiveSelectedIds) {
        if (moveMode && effectiveSelectedIds.size == 1 && !liveLayout.style.isRadial && !liveLayout.style.isGeometric) {
            val id = effectiveSelectedIds.first()
            liveLayout.limbs.firstOrNull { it.childId == id && it.parentId != null }
        } else null
    }

    LaunchedEffect(layout.posterBounds, layout.treeId) {
        viewport.onLayoutChanged(layout, paddingPx)
    }

    val activeSelBounds = remember(liveLayout, livePosterTree, effectiveSelectedIds, selectedPosterObjectId) {
        when {
            selectedPosterObjectId != null -> CanvasObjectGeometry.transformedBounds(selectedPosterObjectId, liveLayout, livePosterTree)
            effectiveSelectedIds.isNotEmpty() -> {
                val cards = effectiveSelectedIds.mapNotNull { liveLayout.cardFor(it) }
                LayoutTransformApplier.selectionBounds(cards, pad = 10f)
            }
            else -> null
        }
    }

    val selectionIsLocked = remember(tree, effectiveSelectedIds, selectedPosterObjectId) {
        when {
            selectedPosterObjectId != null -> tree.effectivePosterObject(selectedPosterObjectId).locked
            effectiveSelectedIds.isNotEmpty() -> effectiveSelectedIds.all { tree.nodeTransforms[it]?.locked == true }
            else -> false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size -> viewport.onViewportChanged(size, layout, paddingPx) }
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    latestOnFirstInteraction()
                    val startScreen = down.position
                    val startCanvas = viewport.screenToCanvas(startScreen)
                    val curLayout = latestLayout
                    val curTree = latestTree
                    val isEdit = latestMoveMode
                    val curScale = viewport.scale.coerceAtLeast(0.01f)
                    val handleHitRadius = max(24f, 30f / curScale)

                    var grabbedHandle = DragHandleKind.NONE
                    var grabbedPosterKey: String? = null
                    var grabbedCardId: String? = null
                    var grabbedBranchEdge: Pair<String, String>? = null
                    var initialCenter = startCanvas

                    if (isEdit) {
                        val curSelIds = latestSelectedIds
                        val curSelPoster = latestSelectedPosterKey

                        // Priority 1: Active manipulation handles (Resize / Rotate)
                        val curSelBox = when {
                            curSelPoster != null -> CanvasObjectGeometry.transformedBounds(curSelPoster, curLayout, curTree)
                            curSelIds.isNotEmpty() -> LayoutTransformApplier.selectionBounds(curSelIds.mapNotNull { curLayout.cardFor(it) }, pad = 10f)
                            else -> null
                        }
                        val curSelLocked = when {
                            curSelPoster != null -> curTree.effectivePosterObject(curSelPoster).locked
                            curSelIds.isNotEmpty() -> curSelIds.all { curTree.nodeTransforms[it]?.locked == true }
                            else -> false
                        }
                        if (curSelBox != null && !curSelLocked) {
                            val resizeCenter = Offset(curSelBox.right, curSelBox.bottom)
                            val rotateCenter = Offset(curSelBox.centerX, curSelBox.top - 42f / curScale)
                            when {
                                hypot(startCanvas.x - resizeCenter.x, startCanvas.y - resizeCenter.y) <= handleHitRadius -> {
                                    grabbedHandle = if (curSelPoster != null) DragHandleKind.RESIZE_POSTER_OBJECT else DragHandleKind.RESIZE_NODES
                                    grabbedPosterKey = curSelPoster
                                    initialCenter = Offset(curSelBox.centerX, curSelBox.centerY)
                                }
                                hypot(startCanvas.x - rotateCenter.x, startCanvas.y - rotateCenter.y) <= handleHitRadius -> {
                                    grabbedHandle = if (curSelPoster != null) DragHandleKind.ROTATE_POSTER_OBJECT else DragHandleKind.ROTATE_NODES
                                    grabbedPosterKey = curSelPoster
                                    initialCenter = Offset(curSelBox.centerX, curSelBox.centerY)
                                }
                            }
                        }

                        // Priority 2: Manual branch curve midpoint handle
                        if (grabbedHandle == DragHandleKind.NONE && curSelIds.size == 1 && !curLayout.style.isRadial && !curLayout.style.isGeometric) {
                            val limb = curLayout.limbs.firstOrNull { it.childId == curSelIds.first() && it.parentId != null }
                            val mid = limb?.let { OrganicBranchRouter.limbMidpoint(it) }
                            if (limb != null && mid != null && hypot(startCanvas.x - mid.first, startCanvas.y - mid.second) <= handleHitRadius * 0.9f) {
                                grabbedHandle = DragHandleKind.SCULPT_BRANCH
                                grabbedBranchEdge = limb.parentId!! to limb.childId!!
                            }
                        }

                        // Priority 3: Exact card hit-test (highest zIndex + closest center — never grabs wrong neighbor!)
                        if (grabbedHandle == DragHandleKind.NONE) {
                            val hitCard = curLayout.cardAt(startCanvas.x, startCanvas.y)
                            if (hitCard != null) {
                                grabbedCardId = hitCard.person.id
                                grabbedHandle = DragHandleKind.MOVE_NODES
                            }
                        }

                        // Priority 4: Exact poster object hit-test (title, verse_right, verse_left, verse_banner, info, signature)
                        if (grabbedHandle == DragHandleKind.NONE) {
                            val hitPoster = CanvasObjectGeometry.hitTestPosterObject(startCanvas.x, startCanvas.y, curLayout, curTree)
                            if (hitPoster != null) {
                                grabbedPosterKey = hitPoster
                                grabbedHandle = DragHandleKind.MOVE_POSTER_OBJECT
                            }
                        }
                    }

                    val initialDist = hypot(startCanvas.x - initialCenter.x, startCanvas.y - initialCenter.y).coerceAtLeast(12f)
                    val initialAngle = atan2((startCanvas.y - initialCenter.y).toDouble(), (startCanvas.x - initialCenter.x).toDouble())

                    var dragging = false
                    var dragStartCanvas = startCanvas
                    var multiTouch = false
                    var lockedGroup = emptySet<String>()
                    var totalPan = 0f

                    if (grabbedHandle == DragHandleKind.MOVE_NODES) {
                        lockedGroup = when {
                            grabbedCardId != null && grabbedCardId !in latestSelectedIds -> {
                                val grp = CanvasOps.groupContaining(curTree, grabbedCardId)
                                when {
                                    latestSelectionMode == CanvasSelectionMode.BRANCH_SUBTREE -> CanvasOps.branchNodeIds(curTree, grabbedCardId)
                                    grp != null && latestSelectionMode == CanvasSelectionMode.SINGLE_NODE -> grp.memberIds.toSet()
                                    latestSelectionMode == CanvasSelectionMode.MULTI_SELECT -> latestSelectedIds + grabbedCardId
                                    else -> setOf(grabbedCardId)
                                }
                            }
                            else -> latestSelectedIds
                        }
                    } else if (grabbedHandle == DragHandleKind.RESIZE_NODES || grabbedHandle == DragHandleKind.ROTATE_NODES) {
                        lockedGroup = latestSelectedIds
                    }

                    val targetIsLocked = when (grabbedHandle) {
                        DragHandleKind.MOVE_NODES -> lockedGroup.isNotEmpty() && lockedGroup.all { curTree.nodeTransforms[it]?.locked == true }
                        DragHandleKind.MOVE_POSTER_OBJECT -> grabbedPosterKey?.let { curTree.effectivePosterObject(it).locked } ?: false
                        else -> false
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        // 2+ fingers -> ALWAYS pan & zoom viewport cleanly (never alters elements!)
                        if (pressed.size >= 2) {
                            multiTouch = true
                            if (activeHandle != DragHandleKind.NONE) {
                                activeHandle = DragHandleKind.NONE
                                activeNodeIds = emptySet()
                                activePosterKey = null
                                activeBranchEdge = null
                                liveDx = 0f; liveDy = 0f; liveScaleFactor = 1f; liveRotationDeg = 0f
                                snapGuideX = null; snapGuideY = null
                            }
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (zoom != 1f || pan != Offset.Zero) {
                                viewport.transform(centroid, pan, zoom)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                            continue
                        }

                        if (multiTouch) continue
                        val change = pressed.first()
                        val deltaScreen = change.position - startScreen
                        totalPan = max(totalPan, hypot(deltaScreen.x, deltaScreen.y))

                        if (!dragging && totalPan > touchSlop) {
                            dragging = true
                            // ZERO-JUMP FIX: Anchor dragStartCanvas at the exact point drag begins!
                            dragStartCanvas = viewport.screenToCanvas(change.position)
                            if (isEdit && grabbedHandle != DragHandleKind.NONE && !targetIsLocked) {
                                activeHandle = grabbedHandle
                                when (grabbedHandle) {
                                    DragHandleKind.MOVE_POSTER_OBJECT,
                                    DragHandleKind.RESIZE_POSTER_OBJECT,
                                    DragHandleKind.ROTATE_POSTER_OBJECT -> {
                                        activePosterKey = grabbedPosterKey
                                        activeNodeIds = emptySet()
                                        latestOnSelectedPosterObjectChange(grabbedPosterKey)
                                        latestOnSelectedNodeIdsChange(emptySet())
                                    }
                                    DragHandleKind.SCULPT_BRANCH -> {
                                        activeBranchEdge = grabbedBranchEdge
                                    }
                                    DragHandleKind.MOVE_NODES,
                                    DragHandleKind.RESIZE_NODES,
                                    DragHandleKind.ROTATE_NODES -> {
                                        activeNodeIds = lockedGroup.filterTo(LinkedHashSet()) {
                                            curTree.nodeTransforms[it]?.locked != true
                                        }
                                        latestOnSelectedPosterObjectChange(null)
                                        latestOnSelectedNodeIdsChange(lockedGroup)
                                    }
                                    DragHandleKind.NONE -> Unit
                                }
                            }
                        }

                        if (dragging) {
                            if (isEdit && activeHandle != DragHandleKind.NONE) {
                                val curCanvas = viewport.screenToCanvas(change.position)
                                when (activeHandle) {
                                    DragHandleKind.MOVE_NODES -> {
                                        var dx = curCanvas.x - dragStartCanvas.x
                                        var dy = curCanvas.y - dragStartCanvas.y
                                        if (activeNodeIds.size == 1) {
                                            val dragged = curLayout.cardFor(activeNodeIds.first())
                                            if (dragged != null) {
                                                val targetX = dragged.centerX + dx
                                                val targetY = dragged.centerY + dy
                                                val snapThreshold = 7f / curScale.coerceAtLeast(0.25f)
                                                var sx: Float? = null
                                                var sy: Float? = null
                                                for (other in curLayout.cards) {
                                                    if (other.hidden || other.person.id in activeNodeIds) continue
                                                    if (sx == null && abs(other.centerX - targetX) <= snapThreshold) {
                                                        dx = other.centerX - dragged.centerX
                                                        sx = other.centerX
                                                    }
                                                    if (sy == null && abs(other.centerY - targetY) <= snapThreshold) {
                                                        dy = other.centerY - dragged.centerY
                                                        sy = other.centerY
                                                    }
                                                    if (sx != null && sy != null) break
                                                }
                                                snapGuideX = sx
                                                snapGuideY = sy
                                            }
                                        }
                                        liveDx = dx
                                        liveDy = dy
                                    }
                                    DragHandleKind.RESIZE_NODES, DragHandleKind.RESIZE_POSTER_OBJECT -> {
                                        val d = hypot(curCanvas.x - initialCenter.x, curCanvas.y - initialCenter.y)
                                        liveScaleFactor = (d / initialDist).coerceIn(CanvasOps.MIN_SCALE, CanvasOps.MAX_SCALE)
                                    }
                                    DragHandleKind.ROTATE_NODES, DragHandleKind.ROTATE_POSTER_OBJECT -> {
                                        val a = atan2((curCanvas.y - initialCenter.y).toDouble(), (curCanvas.x - initialCenter.x).toDouble())
                                        liveRotationDeg = Math.toDegrees(a - initialAngle).toFloat()
                                    }
                                    DragHandleKind.MOVE_POSTER_OBJECT, DragHandleKind.SCULPT_BRANCH -> {
                                        liveDx = curCanvas.x - dragStartCanvas.x
                                        liveDy = curCanvas.y - dragStartCanvas.y
                                    }
                                    DragHandleKind.NONE -> Unit
                                }
                                change.consume()
                            } else if (!targetIsLocked) {
                                // Empty canvas or View mode -> smooth viewport pan
                                val step = change.position - change.previousPosition
                                if (step != Offset.Zero) {
                                    viewport.transform(change.position, step, 1f)
                                    change.consume()
                                }
                            }
                        }
                    }

                    // Pointer UP — commit single undoable change using latest callbacks
                    if (!multiTouch) {
                        if (dragging && isEdit && activeHandle != DragHandleKind.NONE) {
                            when (activeHandle) {
                                DragHandleKind.MOVE_POSTER_OBJECT,
                                DragHandleKind.RESIZE_POSTER_OBJECT,
                                DragHandleKind.ROTATE_POSTER_OBJECT -> {
                                    val key = activePosterKey
                                    if (key != null && (liveDx != 0f || liveDy != 0f || liveScaleFactor != 1f || liveRotationDeg != 0f)) {
                                        latestOnCommitPosterObject(key, liveDx, liveDy, liveScaleFactor, liveRotationDeg)
                                    }
                                }
                                DragHandleKind.SCULPT_BRANCH -> {
                                    val edge = activeBranchEdge
                                    if (edge != null && (liveDx != 0f || liveDy != 0f)) {
                                        latestOnCommitBranchControl(edge.first, edge.second, liveDx, liveDy)
                                    }
                                }
                                DragHandleKind.MOVE_NODES,
                                DragHandleKind.RESIZE_NODES,
                                DragHandleKind.ROTATE_NODES -> {
                                    if (activeNodeIds.isNotEmpty() &&
                                        (liveDx != 0f || liveDy != 0f || liveScaleFactor != 1f || liveRotationDeg != 0f)
                                    ) {
                                        latestOnCommitNodeTransform(activeNodeIds, liveDx, liveDy, liveScaleFactor, liveRotationDeg)
                                    }
                                }
                                DragHandleKind.NONE -> Unit
                            }
                        } else if (!dragging) {
                            if (isEdit) {
                                if (grabbedCardId != null) {
                                    val grp = CanvasOps.groupContaining(curTree, grabbedCardId)
                                    val nextSel = when (latestSelectionMode) {
                                        CanvasSelectionMode.SINGLE_NODE -> grp?.memberIds?.toSet() ?: setOf(grabbedCardId)
                                        CanvasSelectionMode.BRANCH_SUBTREE -> CanvasOps.branchNodeIds(curTree, grabbedCardId)
                                        CanvasSelectionMode.MULTI_SELECT -> {
                                            if (grabbedCardId in latestSelectedIds) latestSelectedIds - grabbedCardId
                                            else latestSelectedIds + grabbedCardId
                                        }
                                    }
                                    latestOnSelectedPosterObjectChange(null)
                                    latestOnSelectedNodeIdsChange(nextSel)
                                } else if (grabbedPosterKey != null) {
                                    latestOnSelectedNodeIdsChange(emptySet())
                                    latestOnSelectedPosterObjectChange(grabbedPosterKey)
                                } else {
                                    latestOnSelectedPosterObjectChange(null)
                                    latestOnSelectedNodeIdsChange(emptySet())
                                }
                            } else {
                                val hit = curLayout.cardAt(startCanvas.x, startCanvas.y)
                                latestOnSelectPerson(hit?.person)
                            }
                        }
                    }

                    activeHandle = DragHandleKind.NONE
                    activeNodeIds = emptySet()
                    activePosterKey = null
                    activeBranchEdge = null
                    liveDx = 0f
                    liveDy = 0f
                    liveScaleFactor = 1f
                    liveRotationDeg = 0f
                    snapGuideX = null
                    snapGuideY = null
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            withTransform({
                translate(viewport.offset.x, viewport.offset.y)
                scale(viewport.scale, viewport.scale, Offset.Zero)
            }) {
                val pb = layout.posterBounds

                if (isTransparent) {
                    val cell = 42f
                    val cols = (pb.width / cell).toInt() + 1
                    val rows = (pb.height / cell).toInt() + 1
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            drawRect(
                                color = if ((r + c) % 2 == 0) Color(0xFFFFFFFF) else Color(0xFFECECEC),
                                topLeft = Offset(pb.left + c * cell, pb.top + r * cell),
                                size = Size(min(cell, pb.right - (pb.left + c * cell)), min(cell, pb.bottom - (pb.top + r * cell))),
                            )
                        }
                    }
                }

                // Soft poster paper drop shadow on editor desk
                drawRect(
                    color = Color(0x2223150A),
                    topLeft = Offset(pb.left + 8f, pb.top + 10f),
                    size = Size(pb.width, pb.height),
                )

                // LAYER 1: Cached Backdrop
                drawIntoCanvas { c ->
                    val native = c.nativeCanvas
                    native.save()
                    native.translate(pb.left, pb.top)
                    native.drawPicture(backdropPicture)
                    native.restore()
                }

                // LAYER 2: Cached Static Tree
                drawIntoCanvas { c ->
                    val native = c.nativeCanvas
                    native.save()
                    native.translate(staticContentBounds.left, staticContentBounds.top)
                    native.drawPicture(staticTreePicture)
                    native.restore()
                }

                // LAYER 3: Live Poster Object Overlay (60fps partial draw!)
                if (livePosterExcludedIds.isNotEmpty()) {
                    drawIntoCanvas { c ->
                        livePosterExcludedIds.forEach { key ->
                            painter.drawSinglePosterElement(c.nativeCanvas, layout, livePosterTree, key)
                        }
                    }
                }

                // LAYER 3: Live Node & Dynamic Connector Overlay (60fps partial draw!)
                if (activeNodeExcludedIds.isNotEmpty() || effectiveSelectedIds.isNotEmpty()) {
                    drawIntoCanvas { c ->
                        painter.drawActiveNodesLayer(
                            canvas = c.nativeCanvas,
                            layout = liveLayout,
                            tree = tree,
                            activePersonIds = activeNodeExcludedIds,
                            selectedPersonIds = effectiveSelectedIds,
                            showShadows = tree.design.showShadows,
                        )
                    }
                }

                // Alignment snap guides
                val inv = 1f / viewport.scale.coerceAtLeast(0.05f)
                val guideDash = PathEffect.dashPathEffect(floatArrayOf(12f * inv, 8f * inv), 0f)
                snapGuideX?.let { sx ->
                    drawLine(
                        color = Gold.copy(alpha = 0.85f),
                        start = Offset(sx, pb.top),
                        end = Offset(sx, pb.bottom),
                        strokeWidth = 1.6f * inv,
                        pathEffect = guideDash,
                    )
                }
                snapGuideY?.let { sy ->
                    drawLine(
                        color = Gold.copy(alpha = 0.85f),
                        start = Offset(pb.left, sy),
                        end = Offset(pb.right, sy),
                        strokeWidth = 1.6f * inv,
                        pathEffect = guideDash,
                    )
                }

                // Unified Selection Bounding Box + Resize / Rotate / Branch-Sculpt Handles
                if (moveMode && activeSelBounds != null) {
                    val b = activeSelBounds
                    val boxColor = if (selectionIsLocked) Color(0xFF9E6B24) else DeepGreen
                    val strokeW = 2.2f * inv
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f * inv, 6f * inv), 0f)
                    drawRect(
                        color = boxColor,
                        topLeft = Offset(b.left, b.top),
                        size = Size(b.width, b.height),
                        style = Stroke(width = strokeW, pathEffect = dash),
                    )
                    if (!selectionIsLocked) {
                        val handleR = 11f * inv
                        val rotatePos = Offset(b.centerX, b.top - 42f * inv)
                        val resizePos = Offset(b.right, b.bottom)
                        drawLine(boxColor, Offset(b.centerX, b.top), rotatePos, strokeWidth = 1.8f * inv)
                        drawCircle(Color.White, radius = handleR, center = rotatePos)
                        drawCircle(Gold, radius = handleR, center = rotatePos, style = Stroke(width = 2.4f * inv))
                        drawCircle(Color.White, radius = handleR, center = resizePos)
                        drawCircle(boxColor, radius = handleR, center = resizePos, style = Stroke(width = 2.4f * inv))
                    }
                    // Branch midpoint sculpt handle
                    selectedIncomingLimb?.let { limb ->
                        OrganicBranchRouter.limbMidpoint(limb)?.let { (mx, my) ->
                            val r = 9f * inv
                            drawCircle(Color.White, radius = r, center = Offset(mx, my))
                            drawCircle(Color(0xFF2B6CB0), radius = r, center = Offset(mx, my), style = Stroke(width = 2.2f * inv))
                        }
                    }
                }
            }
        }
    }
}
