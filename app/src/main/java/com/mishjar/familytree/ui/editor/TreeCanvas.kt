package com.mishjar.familytree.ui.editor

import android.graphics.Picture
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.tree.Bounds
import com.mishjar.familytree.tree.TreeArtwork
import com.mishjar.familytree.tree.TreeFonts
import com.mishjar.familytree.tree.TreeLayout
import com.mishjar.familytree.tree.TreePainter
import com.mishjar.familytree.ui.theme.Gold
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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
        zoomAround(Offset(viewportSize.width / 2f, viewportSize.height / 2f), factor)
    }

    fun zoomAround(centroid: Offset, factor: Float) {
        if (viewportSize.width <= 0) return
        val minScale = max(0.01f, fitScale * 0.55f)
        val maxScale = max(2.8f, fitScale * 9f)
        val newScale = (scale * factor).coerceIn(minScale, maxScale)
        if (newScale == scale) return
        offset = centroid - (centroid - offset) * (newScale / scale)
        scale = newScale
        clamp()
    }

    fun panBy(delta: Offset) {
        offset += delta
        clamp()
    }

    fun centerOn(personId: String, layout: TreeLayout) {
        if (viewportSize.width <= 0) return
        val card = layout.cardFor(personId) ?: return
        val target = max(fitScale * 2.4f, 0.92f).coerceAtMost(max(1.25f, fitScale * 6f))
        scale = target
        offset = Offset(
            viewportSize.width / 2f - card.centerX * scale,
            viewportSize.height / 2f - card.centerY * scale,
        )
        clamp()
    }

    fun toDocument(position: Offset): Offset = (position - offset) / scale

    private fun clamp() {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return
        val margin = 90f
        val contentLeft = offset.x + bounds.left * scale
        val contentRight = offset.x + bounds.right * scale
        val contentTop = offset.y + bounds.top * scale
        val contentBottom = offset.y + bounds.bottom * scale

        if (contentRight < margin) offset = offset.copy(x = offset.x + (margin - contentRight))
        if (contentLeft > viewportSize.width - margin) {
            offset = offset.copy(x = offset.x - (contentLeft - (viewportSize.width - margin)))
        }
        if (contentBottom < margin) offset = offset.copy(y = offset.y + (margin - contentBottom))
        if (contentTop > viewportSize.height - margin) {
            offset = offset.copy(y = offset.y - (contentTop - (viewportSize.height - margin)))
        }
    }
}

@Composable
fun TreeCanvas(
    tree: FamilyTree,
    layout: TreeLayout,
    selectedPersonId: String?,
    viewport: TreeViewportState,
    onPersonClick: (Person) -> Unit,
    onBackgroundClick: () -> Unit,
    modifier: Modifier = Modifier,
    moveMode: Boolean = false,
    onElementMoved: (String, Float, Float) -> Unit = { _, _, _ -> },
) {
    val context = LocalContext.current
    val fonts = remember { TreeFonts.get(context) }
    val artwork = remember { TreeArtwork.get(context) }
    val painter = remember(fonts, artwork) { TreePainter(fonts, artwork) }
    val density = LocalDensity.current
    val paddingPx = with(density) { 18.dp.toPx() }
    // Live drag offset in document space: the poster follows the finger during the
    // gesture, and the move is committed once on release (one layout rebuild).
    var liveDrag by remember { mutableStateOf(Offset.Zero) }

    // Record the whole poster once into a native display list. Panning/zooming then
    // replays one Picture instead of re-executing hundreds of text/bitmap draws per
    // frame, which keeps interaction smooth no matter how many people the tree has.
    val picture = remember(layout, tree, selectedPersonId, painter) {
        val pb = layout.posterBounds
        val w = ceil(pb.right.toDouble()).toInt().coerceAtLeast(1)
        val h = ceil(pb.bottom.toDouble()).toInt().coerceAtLeast(1)
        val pic = Picture()
        val recorder = pic.beginRecording(w, h)
        painter.draw(
            canvas = recorder,
            layout = layout,
            tree = tree,
            selectedPersonId = selectedPersonId,
            showShadows = true,
            includePosterFrame = true,
        )
        pic.endRecording()
        pic
    }

    LaunchedEffect(layout) {
        viewport.onLayoutChanged(layout, paddingPx)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewport.onViewportChanged(it, layout, paddingPx) }
            .pointerInput(layout, moveMode) {
                if (moveMode) return@pointerInput
                detectTransformGestures { centroid, pan, zoom, _ ->
                    viewport.panBy(pan)
                    if (zoom != 1f) viewport.zoomAround(centroid, zoom)
                }
            }
            .pointerInput(layout, moveMode) {
                if (moveMode) return@pointerInput
                detectTapGestures(
                    onTap = { position ->
                        val documentPoint = viewport.toDocument(position)
                        val card = layout.cardAt(documentPoint.x, documentPoint.y)
                        if (card != null) onPersonClick(card.person) else onBackgroundClick()
                    },
                    onDoubleTap = { position ->
                        viewport.zoomAround(position, if (viewport.zoomPercent > 240) 0.35f else 1.85f)
                    },
                )
            }
            .pointerInput(layout, moveMode) {
                if (!moveMode) return@pointerInput
                var activeKey: String? = null
                var accumulated = Offset.Zero
                detectDragGestures(
                    onDragStart = { position ->
                        activeKey = moveElementAt(viewport.toDocument(position), layout)
                        accumulated = Offset.Zero
                        liveDrag = Offset.Zero
                    },
                    onDragEnd = {
                        val key = activeKey
                        if (key != null && accumulated != Offset.Zero) {
                            onElementMoved(key, accumulated.x, accumulated.y)
                        }
                        activeKey = null
                        accumulated = Offset.Zero
                        liveDrag = Offset.Zero
                    },
                    onDragCancel = {
                        activeKey = null
                        accumulated = Offset.Zero
                        liveDrag = Offset.Zero
                    },
                    onDrag = { change, dragAmount ->
                        if (activeKey == null) return@detectDragGestures
                        change.consume()
                        accumulated += dragAmount / viewport.scale
                        liveDrag = accumulated
                    },
                )
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Subtle warm museum mat surface behind the framed poster.
            drawRect(color = Color(0xFFECE3D2))
            val step = 28.dp.toPx()
            val dotColor = Gold.copy(alpha = 0.08f)
            var x = 0f
            while (x < size.width) {
                var y = 0f
                while (y < size.height) {
                    drawCircle(dotColor, radius = 1.dp.toPx(), center = Offset(x, y))
                    y += step
                }
                x += step
            }

            withTransform({
                translate(viewport.offset.x, viewport.offset.y)
                scale(viewport.scale, viewport.scale, pivot = Offset.Zero)
            }) {
                // Soft poster elevation shadow on the studio mat.
                val pb = layout.posterBounds
                drawRect(
                    color = Color(0x2823150A),
                    topLeft = Offset(pb.left + 12f, pb.top + 16f),
                    size = Size(pb.width, pb.height),
                )

                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    val save = native.save()
                    native.translate(liveDrag.x, liveDrag.y)
                    native.drawPicture(picture)
                    native.restoreToCount(save)
                }

                if (moveMode) {
                    val pb = layout.posterBounds
                    val ui = (pb.width / 1500f).coerceIn(1f, 1.85f)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                    val guide = Color(0xCC8B6422)
                    val thin = Stroke(width = 2.5f / viewport.scale, pathEffect = dash)
                    fun region(left: Float, top: Float, right: Float, bottom: Float) {
                        drawRect(guide, topLeft = Offset(left, top), size = Size(right - left, bottom - top), style = thin)
                    }
                    region(pb.left + 40f * ui, pb.top + 40f * ui, pb.right - 40f * ui, pb.top + 212f * ui)
                    region(pb.left + 40f * ui, pb.top + 170f * ui, pb.left + 300f * ui, pb.top + 490f * ui)
                    region(pb.right - 300f * ui, pb.top + 170f * ui, pb.right - 40f * ui, pb.top + 490f * ui)
                    region(pb.left + 40f * ui, pb.top + 460f * ui, pb.right - 40f * ui, pb.bottom - 300f * ui)
                    region(pb.left + 40f * ui, pb.bottom - 400f * ui, pb.left + 480f * ui, pb.bottom - 200f * ui)
                }
            }
        }
    }
}

/** Maps a poster-space point to the movable element under it. */
private fun moveElementAt(point: Offset, layout: TreeLayout): String? {
    val pb = layout.posterBounds
    val ui = (pb.width / 1500f).coerceIn(1f, 1.85f)
    val signatureBottom = pb.bottom - 245f * ui
    if (point.x < pb.left + 480f * ui && point.y > signatureBottom - 150f * ui) return "signature"
    val verseCy = pb.top + 326f * ui
    if (kotlin.math.abs(point.y - verseCy) < 165f * ui &&
        (kotlin.math.abs(point.x - (pb.left + 158f * ui)) < 125f * ui ||
            kotlin.math.abs(point.x - (pb.right - 158f * ui)) < 125f * ui)
    ) {
        return "verses"
    }
    if (point.y < pb.top + 212f * ui) return "title"
    if (point.y in (pb.top + 212f * ui)..(pb.bottom - 60f * ui)) return "tree"
    return null
}
