package com.mishjar.familytree.tree

import com.mishjar.familytree.data.FamilyTree
import kotlin.math.cos
import kotlin.math.sin

/**
 * Single source of truth for every poster object's base bounds, transformed bounds,
 * z-order, and hit-testing. Shared between [TreePainter] (rendering) and [TreeCanvas]
 * (selection / drag / resize / rotate) so visuals and pointer hitboxes never drift apart.
 */
object CanvasObjectGeometry {

    const val OBJECT_TITLE = "title"
    const val OBJECT_VERSE_RIGHT = "verse_right"
    const val OBJECT_VERSE_LEFT = "verse_left"
    const val OBJECT_VERSE_BANNER = "verse_banner"
    const val OBJECT_INFO = "info"
    const val OBJECT_SIGNATURE = "signature"

    fun labelFor(key: String): String = when (key) {
        OBJECT_TITLE -> "العنوان"
        OBJECT_VERSE_RIGHT -> "الآية الكريمة"
        OBJECT_VERSE_LEFT -> "الحديث الشريف"
        OBJECT_VERSE_BANNER -> "شريط الآية"
        OBJECT_INFO -> "نبذة العائلة"
        OBJECT_SIGNATURE -> "التوقيع"
        else -> "عنصر اللوحة"
    }

    fun posterUi(layout: TreeLayout): Float =
        (layout.posterBounds.width / 1500f).coerceIn(0.85f, 1.85f)

    /** Returns all active poster objects sorted by zIndex ascending (draw order). */
    fun visiblePosterObjectIds(layout: TreeLayout, tree: FamilyTree): List<String> {
        val candidates = ArrayList<String>(6)
        candidates += OBJECT_TITLE
        if (tree.design.showOrnaments) {
            if (tree.style.isGeometric || tree.style.isHorizontal) {
                candidates += OBJECT_VERSE_BANNER
            } else {
                candidates += OBJECT_VERSE_RIGHT
                candidates += OBJECT_VERSE_LEFT
            }
        }
        if (!tree.style.isGeometric && !tree.style.isHorizontal) {
            candidates += OBJECT_INFO
        }
        if (tree.designerName.isNotBlank() || tree.designerSignatureStrokes.isNotEmpty()) {
            candidates += OBJECT_SIGNATURE
        }
        return candidates
            .filter { baseBounds(it, layout, tree) != null }
            .sortedBy { tree.effectivePosterObject(it).zIndex }
    }

    /** Exact un-transformed bounding box of [key] in poster coordinates. */
    fun baseBounds(key: String, layout: TreeLayout, tree: FamilyTree): Bounds? {
        val pb = layout.posterBounds
        val ui = posterUi(layout)
        val hasDesc = tree.description.trim().isNotEmpty()
        return when (key) {
            OBJECT_TITLE -> Bounds(
                left = pb.centerX - 320f * ui,
                top = pb.top + 54f * ui,
                right = pb.centerX + 320f * ui,
                bottom = pb.top + (if (hasDesc) 196f else 152f) * ui,
            )
            OBJECT_VERSE_RIGHT -> {
                if (tree.style.isGeometric || tree.style.isHorizontal || !tree.design.showOrnaments) return null
                val cx = pb.right - 158f * ui
                val cy = pb.top + 326f * ui
                val hw = 102f * ui
                val hh = 138f * ui
                Bounds(cx - hw, cy - hh, cx + hw, cy + hh)
            }
            OBJECT_VERSE_LEFT -> {
                if (tree.style.isGeometric || tree.style.isHorizontal || !tree.design.showOrnaments) return null
                val cx = pb.left + 158f * ui
                val cy = pb.top + 326f * ui
                val hw = 102f * ui
                val hh = 138f * ui
                Bounds(cx - hw, cy - hh, cx + hw, cy + hh)
            }
            OBJECT_VERSE_BANNER -> {
                if (!(tree.style.isGeometric || tree.style.isHorizontal) || !tree.design.showOrnaments) return null
                val cy = pb.top + (if (hasDesc) 214f else 192f) * ui
                Bounds(pb.centerX - 540f * ui, cy - 22f * ui, pb.centerX + 540f * ui, cy + 22f * ui)
            }
            OBJECT_INFO -> {
                if (tree.style.isGeometric || tree.style.isHorizontal) return null
                val cx = pb.right - 252f * ui
                val top = pb.bottom - 352f * ui
                val bottom = pb.bottom - 130f * ui
                val hw = 160f * ui
                Bounds(cx - hw, top, cx + hw, bottom)
            }
            OBJECT_SIGNATURE -> {
                val hasName = tree.designerName.isNotBlank()
                val hasStrokes = tree.designerSignatureStrokes.any { it.points.size >= 4 }
                if (!hasName && !hasStrokes) return null
                val cx = pb.left + 275f * ui
                val bottom = pb.bottom - 245f * ui
                val totalH = (if (hasStrokes) 128f else 78f) * ui
                val hw = 122f * ui
                Bounds(cx - hw, bottom - totalH, cx + hw, bottom + 12f * ui)
            }
            else -> null
        }
    }

    /** Exact axis-aligned bounding box after applying the object's transform (`dx, dy, scale, rotationDeg`). */
    fun transformedBounds(key: String, layout: TreeLayout, tree: FamilyTree): Bounds? {
        val base = baseBounds(key, layout, tree) ?: return null
        val t = tree.effectivePosterObject(key)
        val cx = base.centerX + t.dx
        val cy = base.centerY + t.dy
        val hw = base.width * 0.5f * t.scale
        val hh = base.height * 0.5f * t.scale
        if (t.rotationDeg == 0f) {
            return Bounds(cx - hw, cy - hh, cx + hw, cy + hh)
        }
        val rad = Math.toRadians(t.rotationDeg.toDouble())
        val c = kotlin.math.abs(cos(rad)).toFloat()
        val s = kotlin.math.abs(sin(rad)).toFloat()
        val rhw = hw * c + hh * s
        val rhh = hw * s + hh * c
        return Bounds(cx - rhw, cy - rhh, cx + rhw, cy + rhh)
    }

    /** Exact local-coordinate hit-test in reverse zIndex order (ignoring hidden objects). */
    fun hitTestPosterObject(px: Float, py: Float, layout: TreeLayout, tree: FamilyTree): String? {
        val ids = visiblePosterObjectIds(layout, tree)
        for (i in ids.indices.reversed()) {
            val key = ids[i]
            val t = tree.effectivePosterObject(key)
            if (t.hidden) continue
            val base = baseBounds(key, layout, tree) ?: continue
            val cx = base.centerX + t.dx
            val cy = base.centerY + t.dy
            val rad = Math.toRadians(-t.rotationDeg.toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            val dx = px - cx
            val dy = py - cy
            val lx = (dx * c - dy * s) / t.scale.coerceAtLeast(0.1f)
            val ly = (dx * s + dy * c) / t.scale.coerceAtLeast(0.1f)
            val pad = 10f
            if (lx in (-base.width * 0.5f - pad)..(base.width * 0.5f + pad) &&
                ly in (-base.height * 0.5f - pad)..(base.height * 0.5f + pad)
            ) {
                return key
            }
        }
        return null
    }
}
