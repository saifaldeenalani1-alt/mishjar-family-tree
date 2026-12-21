package com.mishjar.familytree.tree

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.mishjar.familytree.R
import com.mishjar.familytree.data.BackgroundStyle
import com.mishjar.familytree.data.BranchStyle
import com.mishjar.familytree.data.DesignConfig
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.FrameStyle
import com.mishjar.familytree.data.NodeShape
import com.mishjar.familytree.data.PosterMove
import com.mishjar.familytree.data.TreeStyle
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class TreeFonts private constructor(
    val name: Typeface,
    val nameRegular: Typeface,
    val body: Typeface,
    val bodyMedium: Typeface,
    val bodyBold: Typeface,
) {
    companion object {
        @Volatile
        private var instance: TreeFonts? = null

        fun get(context: Context): TreeFonts = instance ?: synchronized(this) {
            instance ?: TreeFonts(
                name = ResourcesCompat.getFont(context, R.font.amiri_bold) ?: Typeface.SERIF,
                nameRegular = ResourcesCompat.getFont(context, R.font.amiri_regular) ?: Typeface.SERIF,
                body = ResourcesCompat.getFont(context, R.font.tajawal_regular) ?: Typeface.DEFAULT,
                bodyMedium = ResourcesCompat.getFont(context, R.font.tajawal_medium) ?: Typeface.DEFAULT,
                bodyBold = ResourcesCompat.getFont(context, R.font.tajawal_bold) ?: Typeface.DEFAULT_BOLD,
            ).also { instance = it }
        }
    }
}

object TreePalette {
    const val INK = 0xFF2C1A0C.toInt()
    const val SUBTITLE = 0xFF4E3722.toInt()
    const val VERSE = 0xFF3A2513.toInt()
    const val MUTED = 0xFF6B5338.toInt()
    const val FAINT = 0xFF8A7254.toInt()
    const val GOLD = 0xFFB0822E.toInt()
    const val GOLD_DARK = 0xFF835B18.toInt()
    const val GREEN = 0xFF194E2A.toInt()

    const val BARK_OUTLINE = 0xFF2B1C0E.toInt()
    const val BARK_DARK = 0xFF3A2717.toInt()
    const val BARK_MID = 0xFF594028.toInt()
    const val BARK_LIT = 0xFF7E5E3D.toInt()
    const val BARK_HIGHLIGHT = 0xFFB0895A.toInt()
    const val BARK_FURROW = 0xFF24160B.toInt()

    const val ROOT_TEXT = 0xFFFFF5DB.toInt()
    const val ROOT_STROKE = 0xFF1C1007.toInt()
    const val SELECT_GLOW = 0xFFFFD86B.toInt()
}

private val LINEAGE_CONNECTORS = setOf("بن", "بنت", "ابن", "ابنة")
private val COMPOUND_PREFIXES = setOf(
    "عبد", "أبو", "أبي", "أم", "ذو", "آل", "بني", "ابن", "بنت", "أمة", "أمه", "هبة", "منة", "منه"
)
private val COMPOUND_SUFFIXES = setOf(
    "الدين", "الله", "الرحمن", "الإسلام", "الاسلام", "الهدى", "الحق", "الملك", "العزيز",
    "النبي", "الرسول", "العرب", "الناس", "الزمان", "الدولة", "الفتح", "النصر", "الكريم", "الرحيم"
)

fun shortArabicLeafName(fullName: String): String {
    val words = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return fullName
    val connectorIdx = words.indexOfFirst { it in LINEAGE_CONNECTORS }
    if (connectorIdx >= 1) {
        return words.subList(0, min(2, connectorIdx)).joinToString(" ")
    }
    if (words.size == 2) {
        return "${words[0]} ${words[1]}"
    }
    if (words.size >= 2 && (words[0] in COMPOUND_PREFIXES || words[1] in COMPOUND_SUFFIXES)) {
        return "${words[0]} ${words[1]}"
    }
    return words.first()
}

/**
 * Museum-grade painterly poster renderer combining:
 * - high-res painterly meadow/parchment base artwork + sculpted 3D oak trunk,
 * - seamless continuous S/J-curved wood limbs emerging from trunk stubs & inline parent crowns,
 * - transparent watercolor botanical leaf sprites (zero geometric circles/rectangles),
 * - crisp Arabic calligraphy title, Quranic verse, and founder bark inscription.
 */
class TreePainter(
    private val fonts: TreeFonts,
    private val artwork: TreeArtwork? = null,
) {

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isSubpixelText = true
    }
    private val textHaloPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        isSubpixelText = true
    }

    private val polyPath = Path()
    private val leftEdgePath = Path()
    private val rightEdgePath = Path()
    private val litPath = Path()
    private val furrowPath = Path()
    private val dstRect = RectF()
    private val layerBounds = RectF()
    private val fallbackLeafPath = Path()
    private val cartouchePath = Path()
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    // One cached colour filter per (generation level, companion) pair.
    private val levelFilters = HashMap<Int, ColorMatrixColorFilter>()

    // One cached colour filter per arbitrary tint ARGB color.
    private val tintFilters = HashMap<Int, ColorMatrixColorFilter>()

    private fun tintFilterForColor(tint: Int): ColorMatrixColorFilter =
        tintFilters.getOrPut(tint) {
            val r = ((tint shr 16) and 0xFF) / 255f
            val g = ((tint shr 8) and 0xFF) / 255f
            val b = (tint and 0xFF) / 255f
            val lr = 0.2126f
            val lg = 0.7152f
            val lb = 0.0722f
            ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        lr * r, lg * r, lb * r, 0f, 0f,
                        lr * g, lg * g, lb * g, 0f, 0f,
                        lr * b, lg * b, lb * b, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }

    private fun levelFilter(level: Int, companion: Boolean): ColorMatrixColorFilter =
        levelFilters.getOrPut(level * 2 + if (companion) 1 else 0) {
            val tint = if (companion) LevelPalette.companionTintFor(level) else LevelPalette.leafTintFor(level)
            tintFilterForColor(tint)
        }

    private val shaderMatrix = Matrix()
    private var barkShader: BitmapShader? = null
    private var canopyKey: Long = Long.MIN_VALUE
    private var canopy: CanopyGeometry = CanopyGeometry(emptyList(), emptyList())

    /**
     * Full single-pass render (used for exports, previews, and backward compatibility).
     */
    fun draw(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree? = null,
        selectedPersonId: String? = null,
        showShadows: Boolean = true,
        includePosterFrame: Boolean = true,
    ) {
        if (layout.isEmpty) return
        val effectiveShadows = showShadows && (tree?.design?.showShadows ?: true)
        drawBackdropLayer(canvas, layout, tree, includePosterFrame = includePosterFrame)
        val selectedIds = selectedPersonId?.let { setOf(it) } ?: emptySet()
        drawTreeContentLayer(
            canvas = canvas,
            layout = layout,
            tree = tree,
            excludedPersonIds = emptySet(),
            selectedPersonIds = selectedIds,
            showShadows = effectiveShadows,
        )
        if (includePosterFrame && tree != null) {
            drawPosterForegroundLayer(canvas, layout, tree)
        }
    }

    /**
     * Cached Layer 1: Background + Decorative Frame + Header/Verses (respects BackgroundStyle,
     * FrameStyle, FontChoice, and showOrnaments).
     */
    fun drawBackdropLayer(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree? = null,
        includePosterFrame: Boolean = true,
        skipHeader: Boolean = false,
        skipVerses: Boolean = false,
        excludedPosterObjectIds: Set<String> = emptySet(),
    ) {
        if (layout.isEmpty) return
        val style = tree?.style ?: layout.style
        val design = tree?.design ?: DesignConfig()
        val bg = NodeVisualResolver.effectiveBackground(style, design)
        val frame = NodeVisualResolver.effectiveFrame(style, design)

        drawPosterBaseStyled(canvas, layout, style, bg)
        when (frame) {
            FrameStyle.ISLAMIC_GOLD -> drawOrnateFrame(canvas, layout, style)
            FrameStyle.CLASSIC_BORDER -> drawClassicGoldFrame(canvas, layout)
            FrameStyle.NONE, FrameStyle.TEMPLATE_DEFAULT -> Unit
        }
        if (includePosterFrame && tree != null) {
            val allExcluded = buildSet {
                addAll(excludedPosterObjectIds)
                if (skipHeader) add(CanvasObjectGeometry.OBJECT_TITLE)
                if (skipVerses) {
                    add(CanvasObjectGeometry.OBJECT_VERSE_RIGHT)
                    add(CanvasObjectGeometry.OBJECT_VERSE_LEFT)
                    add(CanvasObjectGeometry.OBJECT_VERSE_BANNER)
                }
            }
            listOf(
                CanvasObjectGeometry.OBJECT_TITLE,
                CanvasObjectGeometry.OBJECT_VERSE_RIGHT,
                CanvasObjectGeometry.OBJECT_VERSE_LEFT,
                CanvasObjectGeometry.OBJECT_VERSE_BANNER,
            ).filter { it !in allExcluded }
                .sortedBy { tree.effectivePosterObject(it).zIndex }
                .forEach { key -> drawSinglePosterElement(canvas, layout, tree, key) }
        } else if (includePosterFrame && !skipHeader) {
            drawPosterHeaderStyled(canvas, layout, tree, style, design, skipVerses = skipVerses)
        }
    }

    /** Draws info panel & designer signature inside the poster's lower frame. */
    fun drawPosterForegroundLayer(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree,
        skipSignature: Boolean = false,
        excludedPosterObjectIds: Set<String> = emptySet(),
    ) {
        val allExcluded = buildSet {
            addAll(excludedPosterObjectIds)
            if (skipSignature) add(CanvasObjectGeometry.OBJECT_SIGNATURE)
        }
        listOf(
            CanvasObjectGeometry.OBJECT_INFO,
            CanvasObjectGeometry.OBJECT_SIGNATURE,
        ).filter { it !in allExcluded }
            .sortedBy { tree.effectivePosterObject(it).zIndex }
            .forEach { key -> drawSinglePosterElement(canvas, layout, tree, key) }
    }

    /**
     * Unified single-object renderer for EVERY poster object (`title`, `verse_right`,
     * `verse_left`, `verse_banner`, `info`, `signature`) respecting `dx, dy, scale,
     * rotationDeg, hidden, zIndex` around [CanvasObjectGeometry.baseBounds].
     */
    fun drawSinglePosterElement(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree,
        key: String,
    ) {
        val t = tree.effectivePosterObject(key)
        if (t.hidden) return
        val base = CanvasObjectGeometry.baseBounds(key, layout, tree) ?: return
        val style = tree.style
        val design = tree.design
        val ui = CanvasObjectGeometry.posterUi(layout)
        val cx = base.centerX
        val cy = base.centerY

        canvas.save()
        canvas.translate(cx + t.dx, cy + t.dy)
        if (t.rotationDeg != 0f) canvas.rotate(t.rotationDeg)
        if (t.scale != 1f) canvas.scale(t.scale, t.scale)
        canvas.translate(-cx, -cy)

        when (key) {
            CanvasObjectGeometry.OBJECT_TITLE -> drawPosterTitleRaw(canvas, layout, tree, style, design, ui)
            CanvasObjectGeometry.OBJECT_VERSE_RIGHT -> {
                drawSingleVerseCartouche(
                    canvas = canvas,
                    layout = layout,
                    style = style,
                    ui = ui,
                    isRight = true,
                    ignoreCardCollision = !t.isIdentity,
                )
            }
            CanvasObjectGeometry.OBJECT_VERSE_LEFT -> {
                drawSingleVerseCartouche(
                    canvas = canvas,
                    layout = layout,
                    style = style,
                    ui = ui,
                    isRight = false,
                    ignoreCardCollision = !t.isIdentity,
                )
            }
            CanvasObjectGeometry.OBJECT_VERSE_BANNER -> {
                val verse = "﴿ يَا أَيُّهَا النَّاسُ إِنَّا خَلَقْنَاكُمْ مِنْ ذَكَرٍ وَأُنْثَىٰ وَجَعَلْنَاكُمْ شُعُوبًا وَقَبَائِلَ لِتَعَارَفُوا ۚ إِنَّ أَكْرَمَكُمْ عِنْدَ اللَّهِ أَتْقَاكُمْ ﴾"
                textPaint.typeface = NodeVisualResolver.nameRegularTypeface(fonts, design)
                textPaint.color = TreePalette.VERSE
                textPaint.alpha = 235
                val verseSize = fitTextSize(verse, textPaint, maxWidth = 1080f * ui, start = 27f * ui, minSize = 18f * ui)
                textPaint.textSize = verseSize
                canvas.drawText(verse, cx, cy + verseSize * 0.32f, textPaint)
                textPaint.alpha = 255
            }
            CanvasObjectGeometry.OBJECT_INFO -> drawInfoPanel(canvas, layout, tree, style, ignoreCardCollision = !t.isIdentity)
            CanvasObjectGeometry.OBJECT_SIGNATURE -> drawDesignerSignature(canvas, layout, tree, style)
        }

        canvas.restore()
    }

    /**
     * Cached Layer 2: Trunk + all static limbs & cards (excluding any actively dragged nodes
     * and their incident limbs so partial re-rendering stays instant at 60fps).
     */
    fun drawTreeContentLayer(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree? = null,
        excludedPersonIds: Set<String> = emptySet(),
        selectedPersonIds: Set<String> = emptySet(),
        showShadows: Boolean = true,
    ) {
        if (layout.isEmpty) return
        val style = tree?.style ?: layout.style
        val design = tree?.design ?: DesignConfig()
        val effectiveShadows = showShadows && design.showShadows
        val moves = tree?.posterMoves.orEmpty()
        val treeMove = moves["tree"] ?: PosterMove()

        canvas.save()
        canvas.translate(treeMove.dx, treeMove.dy)

        if (style == TreeStyle.RADIAL_RINGS) {
            drawRadialPoster(canvas, layout, selectedPersonIds.firstOrNull(), effectiveShadows)
            canvas.restore()
            return
        }

        if (style.isGeometric) {
            drawGeometricBackdrop(canvas, layout.geoBackdrop)
            drawGeometricConnectors(canvas, layout.geoPaths, layout.geoJoints)
            layout.cards.forEach { card ->
                if (card.person.id in excludedPersonIds) return@forEach
                val visual = NodeVisualResolver.resolveNode(card, style, tree)
                val overrideShape = tree?.nodeStyles?.get(card.person.id)?.shape ?: design.nodeShape
                if (overrideShape == NodeShape.AUTO) {
                    drawGeometricCard(
                        canvas = canvas,
                        card = card,
                        selected = card.person.id in selectedPersonIds,
                        showShadow = effectiveShadows,
                    )
                } else {
                    drawStyledPersonNode(
                        canvas = canvas,
                        card = card,
                        visual = visual,
                        design = design,
                        selected = card.person.id in selectedPersonIds,
                    )
                }
            }
            canvas.restore()
            return
        }

        if (style.isHorizontal) {
            layout.limbs.forEach { limb ->
                if (isLimbExcluded(limb, excludedPersonIds)) return@forEach
                drawStyledLimb(canvas, limb, style, design, effectiveShadows)
            }
            layout.cards.forEach { card ->
                if (card.person.id in excludedPersonIds) return@forEach
                val visual = NodeVisualResolver.resolveNode(card, style, tree)
                drawStyledPersonNode(
                    canvas = canvas,
                    card = card,
                    visual = visual,
                    design = design,
                    selected = card.person.id in selectedPersonIds,
                )
            }
            canvas.restore()
            return
        }

        // Organic templates (MEADOW_SKY, HERITAGE_GOLD, CLASSIC_PARCHMENT, ISLAMIC_CALLIGRAPHIC)
        layout.trunkGeometry?.let { trunk ->
            drawDynamicTrunk(canvas, trunk, style, showShadows = effectiveShadows)
        }

        layout.limbs.filter { it.softRoot }.forEach { limb ->
            if (isLimbExcluded(limb, excludedPersonIds)) return@forEach
            drawStyledLimb(canvas, limb, style, design, effectiveShadows)
        }
        layout.limbs.filter { !it.softRoot }.forEach { limb ->
            if (isLimbExcluded(limb, excludedPersonIds)) return@forEach
            drawStyledLimb(canvas, limb, style, design, effectiveShadows)
        }

        layout.cards.forEach { card ->
            if (card.hidden || card.role == LeafRole.TRUNK_FOUNDER || card.person.id in excludedPersonIds) return@forEach
            val visual = NodeVisualResolver.resolveNode(card, style, tree)
            if (visual.shape == NodeShape.LEAF) {
                drawPersonLeaf(
                    canvas = canvas,
                    card = card,
                    selected = card.person.id in selectedPersonIds,
                    showShadow = effectiveShadows,
                    overrideVisual = visual,
                    design = design,
                )
            } else {
                drawStyledPersonNode(
                    canvas = canvas,
                    card = card,
                    visual = visual,
                    design = design,
                    selected = card.person.id in selectedPersonIds,
                )
            }
        }

        val trunk = layout.trunkGeometry
        if (trunk != null) {
            drawTrunkPlaques(canvas, trunk, selectedPersonIds.firstOrNull())
        } else {
            layout.cards.firstOrNull { it.role == LeafRole.TRUNK_FOUNDER }?.let { founder ->
                if (founder.person.id !in excludedPersonIds) {
                    drawFounderOnTrunk(
                        canvas = canvas,
                        founder = founder,
                        spec = layout.spec,
                        trunkAncestors = layout.trunkAncestors,
                        selected = founder.person.id in selectedPersonIds,
                    )
                }
            }
        }

        canvas.restore()
    }

    /**
     * Live Layer 3 (60fps partial overlay): Draws ONLY active/dragged cards and their
     * incident curved limbs, plus crisp selection highlight rings for `selectedPersonIds`.
     */
    fun drawActiveNodesLayer(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree? = null,
        activePersonIds: Set<String>,
        selectedPersonIds: Set<String> = activePersonIds,
        showShadows: Boolean = true,
    ) {
        if (layout.isEmpty || (activePersonIds.isEmpty() && selectedPersonIds.isEmpty())) return
        val style = tree?.style ?: layout.style
        val design = tree?.design ?: DesignConfig()
        val effectiveShadows = showShadows && design.showShadows
        val treeMove = tree?.posterMoves?.get("tree") ?: PosterMove()

        canvas.save()
        canvas.translate(treeMove.dx, treeMove.dy)

        if (activePersonIds.isNotEmpty() && !style.isRadial) {
            layout.limbs.forEach { limb ->
                if ((limb.parentId != null && limb.parentId in activePersonIds) ||
                    (limb.childId != null && limb.childId in activePersonIds)
                ) {
                    drawStyledLimb(canvas, limb, style, design, effectiveShadows)
                }
            }
            activePersonIds.forEach { id ->
                val card = layout.cardFor(id) ?: return@forEach
                val visual = NodeVisualResolver.resolveNode(card, style, tree)
                if (visual.shape == NodeShape.LEAF && style.isOrganic && card.role != LeafRole.TRUNK_FOUNDER) {
                    drawPersonLeaf(
                        canvas = canvas,
                        card = card,
                        selected = id in selectedPersonIds,
                        showShadow = effectiveShadows,
                        overrideVisual = visual,
                        design = design,
                    )
                } else {
                    drawStyledPersonNode(
                        canvas = canvas,
                        card = card,
                        visual = visual,
                        design = design,
                        selected = id in selectedPersonIds,
                    )
                }
            }
        } else if (selectedPersonIds.isNotEmpty()) {
            // Selection-only ring overlay (zero full-tree redraw!)
            selectedPersonIds.forEach { id ->
                val card = layout.cardFor(id) ?: return@forEach
                drawSelectionGlow(canvas, card)
            }
        }

        canvas.restore()
    }

    private fun isLimbExcluded(limb: OakLimb, excluded: Set<String>): Boolean {
        if (excluded.isEmpty()) return false
        return (limb.parentId != null && limb.parentId in excluded) ||
            (limb.childId != null && limb.childId in excluded)
    }

    private fun drawSelectionGlow(canvas: Canvas, card: PersonCard) {
        strokePaint.color = TreePalette.SELECT_GLOW
        strokePaint.strokeWidth = 3.6f
        strokePaint.alpha = 240
        fillPaint.shader = null
        fillPaint.color = 0x38FFD86B
        val pad = 5f
        dstRect.set(card.x - pad, card.y - pad, card.x + card.width + pad, card.y + card.height + pad)
        val r = min(card.width, card.height) * 0.42f
        canvas.drawRoundRect(dstRect, r, r, fillPaint)
        canvas.drawRoundRect(dstRect, r, r, strokePaint)
        strokePaint.alpha = 255
    }

    private fun drawPosterBaseStyled(canvas: Canvas, layout: TreeLayout, style: TreeStyle, bg: BackgroundStyle) {
        val pb = layout.posterBounds
        dstRect.set(pb.left, pb.top, pb.right, pb.bottom)
        when (bg) {
            BackgroundStyle.TRANSPARENT -> return // Leave canvas alpha transparent!
            BackgroundStyle.CLEAN_WHITE -> {
                fillPaint.shader = null
                fillPaint.color = 0xFFFFFFFF.toInt()
                canvas.drawRect(dstRect, fillPaint)
            }
            BackgroundStyle.IVORY_GOLD -> {
                fillPaint.shader = LinearGradient(
                    0f, pb.top, 0f, pb.bottom,
                    intArrayOf(0xFFFFFDF7.toInt(), 0xFFFBF3DF.toInt(), 0xFFF1E3C1.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(dstRect, fillPaint)
                fillPaint.shader = null
                // Subtle Islamic watermark rosette behind center
                val cx = pb.centerX
                val cy = pb.centerY
                val rOuter = min(pb.width, pb.height) * 0.34f
                strokePaint.color = 0x18B0822E
                strokePaint.strokeWidth = 1.6f
                canvas.drawCircle(cx, cy, rOuter, strokePaint)
                canvas.drawCircle(cx, cy, rOuter * 0.86f, strokePaint)
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0)
                    val x1 = cx + kotlin.math.cos(a).toFloat() * rOuter * 0.86f
                    val y1 = cy + kotlin.math.sin(a).toFloat() * rOuter * 0.86f
                    val x2 = cx + kotlin.math.cos(a + Math.PI / 6.0).toFloat() * rOuter
                    val y2 = cy + kotlin.math.sin(a + Math.PI / 6.0).toFloat() * rOuter
                    canvas.drawLine(x1, y1, x2, y2, strokePaint)
                }
            }
            BackgroundStyle.MEADOW_NATURAL -> {
                val bmp = artwork?.meadowPoster
                if (bmp != null) {
                    bitmapPaint.alpha = 255
                    canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)
                } else {
                    fillPaint.shader = LinearGradient(
                        0f, pb.top, 0f, pb.bottom,
                        0xFFCDE5F3.toInt(), 0xFF7CA454.toInt(), Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(dstRect, fillPaint)
                    fillPaint.shader = null
                }
            }
            BackgroundStyle.PARCHMENT_CLASSIC, BackgroundStyle.TEMPLATE_DEFAULT -> {
                val bmp = artwork?.parchmentPoster
                if (bmp != null) {
                    bitmapPaint.alpha = 255
                    canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)
                } else {
                    fillPaint.shader = LinearGradient(
                        0f, pb.top, 0f, pb.bottom,
                        0xFFFBF7EE.toInt(), 0xFFF2E8D2.toInt(), Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(dstRect, fillPaint)
                    fillPaint.shader = null
                }
            }
        }
    }

    private fun drawClassicGoldFrame(canvas: Canvas, layout: TreeLayout) {
        val pb = layout.posterBounds
        val fs = posterUi(layout)
        val pad = 16f * fs
        val left = pb.left + pad
        val top = pb.top + pad
        val right = pb.right - pad
        val bottom = pb.bottom - pad
        strokePaint.alpha = 255
        strokePaint.color = 0xFF835B18.toInt()
        strokePaint.strokeWidth = 3.0f * fs
        dstRect.set(left, top, right, bottom)
        canvas.drawRect(dstRect, strokePaint)
        strokePaint.color = 0xFFC59B38.toInt()
        strokePaint.strokeWidth = 1.2f * fs
        dstRect.set(left + 9f * fs, top + 9f * fs, right - 9f * fs, bottom - 9f * fs)
        canvas.drawRect(dstRect, strokePaint)
        // Corner gold diamond accents
        val d = 5.5f * fs
        drawDiamondJoint(canvas, left + 9f * fs, top + 9f * fs, d)
        drawDiamondJoint(canvas, right - 9f * fs, top + 9f * fs, d)
        drawDiamondJoint(canvas, left + 9f * fs, bottom - 9f * fs, d)
        drawDiamondJoint(canvas, right - 9f * fs, bottom - 9f * fs, d)
    }

    private fun drawPosterHeaderStyled(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree?,
        style: TreeStyle,
        design: DesignConfig,
        skipVerses: Boolean = false,
    ) {
        val cx = layout.posterBounds.centerX
        val ui = posterUi(layout)
        drawPosterTitleOnly(canvas, layout, tree, style, design, ui)
        if (skipVerses || !design.showOrnaments) return
        val descText = tree?.description?.trim().orEmpty()
        if (style.isGeometric || style.isHorizontal) {
            val verse = "﴿ يَا أَيُّهَا النَّاسُ إِنَّا خَلَقْنَاكُمْ مِنْ ذَكَرٍ وَأُنْثَىٰ وَجَعَلْنَاكُمْ شُعُوبًا وَقَبَائِلَ لِتَعَارَفُوا ۚ إِنَّ أَكْرَمَكُمْ عِنْدَ اللَّهِ أَتْقَاكُمْ ﴾"
            textPaint.typeface = NodeVisualResolver.nameRegularTypeface(fonts, design)
            textPaint.color = TreePalette.VERSE
            textPaint.alpha = 235
            val verseSize = fitTextSize(verse, textPaint, maxWidth = 1080f * ui, start = 27f * ui, minSize = 18f * ui)
            textPaint.textSize = verseSize
            canvas.drawText(verse, cx, (if (descText.isNotEmpty()) 214f else 192f) * ui, textPaint)
            textPaint.alpha = 255
        } else {
            drawVerseCartouches(canvas, layout, style, ui, tree?.posterMoves?.get("verses") ?: PosterMove())
        }
    }

    private fun drawPosterTitleOnly(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree?,
        style: TreeStyle,
        design: DesignConfig,
        ui: Float,
    ) = drawPosterTitleRaw(canvas, layout, tree, style, design, ui)

    private fun drawPosterTitleRaw(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree?,
        style: TreeStyle,
        design: DesignConfig,
        ui: Float,
    ) {
        val pb = layout.posterBounds
        val cx = pb.centerX
        val titleText = tree?.title?.takeIf { it.isNotBlank() } ?: "شجرة العائلة"
        val descText = tree?.description?.trim().orEmpty()
        val subtitleColor = if (style == TreeStyle.MEADOW_SKY) TreePalette.SUBTITLE else 0xFF553C26.toInt()
        val nameTf = NodeVisualResolver.nameTypeface(fonts, design)

        textPaint.typeface = nameTf
        textPaint.color = TreePalette.INK
        val titleSize = fitTextSize(titleText, textPaint, maxWidth = 800f * ui, start = 72f * ui, minSize = 40f * ui)
        textPaint.textSize = titleSize
        textHaloPaint.typeface = nameTf
        textHaloPaint.textSize = titleSize
        textHaloPaint.color = 0xCCFFFFFF.toInt()
        textHaloPaint.strokeWidth = 6f * ui
        canvas.drawText(titleText, cx, pb.top + 124f * ui, textHaloPaint)
        canvas.drawText(titleText, cx, pb.top + 124f * ui, textPaint)

        if (descText.isNotEmpty()) {
            textPaint.typeface = fonts.bodyBold
            textPaint.color = subtitleColor
            val descSize = fitTextSize(descText, textPaint, maxWidth = 800f * ui, start = 24f * ui, minSize = 16f * ui)
            textPaint.textSize = descSize
            textHaloPaint.typeface = fonts.bodyBold
            textHaloPaint.textSize = descSize
            textHaloPaint.color = 0xB8FFFFFF.toInt()
            textHaloPaint.strokeWidth = 3.5f * ui
            canvas.drawText(descText, cx, pb.top + 174f * ui, textHaloPaint)
            canvas.drawText(descText, cx, pb.top + 174f * ui, textPaint)
        }
    }

    private fun drawStyledLimb(
        canvas: Canvas,
        limb: OakLimb,
        style: TreeStyle,
        design: DesignConfig,
        showShadows: Boolean,
    ) {
        when (design.branchStyle) {
            BranchStyle.NATURAL_CURVED -> drawOakLimb(canvas, limb, showShadows)
            BranchStyle.ORNATE_CURVED -> {
                drawOakLimb(canvas, limb, showShadows)
                // Delicate gilded centerline inlay on sturdy boughs
                val samples = CanopyFoliage.sampleLimb(limb, stepsPerSeg = 14)
                if (samples.size >= 2) {
                    val avgW = samples.map { it.halfWidth * 2f }.average().toFloat()
                    if (avgW >= 5.5f) {
                        litPath.reset()
                        samples.forEachIndexed { idx, s ->
                            if (idx == 0) litPath.moveTo(s.x, s.y) else litPath.lineTo(s.x, s.y)
                        }
                        strokePaint.color = 0xFFD4AF5A.toInt()
                        strokePaint.alpha = 130
                        strokePaint.strokeWidth = (avgW * 0.14f).coerceIn(0.9f, 2.6f)
                        canvas.drawPath(litPath, strokePaint)
                        strokePaint.alpha = 255
                    }
                }
            }
            BranchStyle.TAPERED_CLASSIC -> drawMinimalOrTaperedLimb(
                canvas, limb, style, design, showShadows, tapered = true,
            )
            BranchStyle.MINIMAL_CLEAN -> drawMinimalOrTaperedLimb(
                canvas, limb, style, design, showShadows = false, tapered = false,
            )
        }
    }

    private fun drawMinimalOrTaperedLimb(
        canvas: Canvas,
        limb: OakLimb,
        style: TreeStyle,
        design: DesignConfig,
        showShadows: Boolean,
        tapered: Boolean,
    ) {
        val samples = CanopyFoliage.sampleLimb(limb, stepsPerSeg = 14)
        if (samples.size < 2) return
        val baseColor = NodeVisualResolver.resolveBranchColor(style, design)
        val dark = NodeVisualResolver.darken(baseColor, 0.25f)
        val light = NodeVisualResolver.lighten(baseColor, 0.18f)

        if (!tapered) {
            polyPath.reset()
            samples.forEachIndexed { idx, s ->
                if (idx == 0) polyPath.moveTo(s.x, s.y) else polyPath.lineTo(s.x, s.y)
            }
            strokePaint.color = baseColor
            strokePaint.alpha = 240
            strokePaint.strokeWidth = (samples.first().halfWidth * 1.15f).coerceIn(2.0f, 8.5f)
            canvas.drawPath(polyPath, strokePaint)
            strokePaint.alpha = 255
            fillPaint.shader = null
            fillPaint.color = NodeVisualResolver.darken(baseColor, 0.12f)
            canvas.drawCircle(samples.first().x, samples.first().y, strokePaint.strokeWidth * 0.55f, fillPaint)
            return
        }

        polyPath.reset()
        samples.forEachIndexed { idx, s ->
            val px = s.x + s.nx * s.halfWidth
            val py = s.y + s.ny * s.halfWidth
            if (idx == 0) polyPath.moveTo(px, py) else polyPath.lineTo(px, py)
        }
        for (i in samples.indices.reversed()) {
            val s = samples[i]
            polyPath.lineTo(s.x - s.nx * s.halfWidth, s.y - s.ny * s.halfWidth)
        }
        polyPath.close()

        if (showShadows) {
            canvas.save()
            canvas.translate(2f, 3f)
            fillPaint.shader = null
            fillPaint.color = 0x20181008
            canvas.drawPath(polyPath, fillPaint)
            canvas.restore()
        }
        val x0 = samples.first().x
        val y0 = samples.first().y
        val x1 = samples.last().x
        val y1 = samples.last().y
        fillPaint.alpha = 255
        fillPaint.shader = LinearGradient(x0, y0, x1, y1, dark, light, Shader.TileMode.CLAMP)
        canvas.drawPath(polyPath, fillPaint)
        fillPaint.shader = null
    }

    /**
     * Renders any non-LEAF artistic node shape (Decorative Circle, Oval, Flower, Gold Frame,
     * Ornate Card, Ancestor Cartouche) with custom border, shadow, font, and deceased mark.
     */
    private fun drawStyledPersonNode(
        canvas: Canvas,
        card: PersonCard,
        visual: ResolvedNodeVisual,
        design: DesignConfig,
        selected: Boolean,
    ) {
        val cx = card.centerX
        val cy = card.centerY
        val w = if (visual.shape == NodeShape.DECORATIVE_CIRCLE || visual.shape == NodeShape.FLOWER) {
            max(card.width, card.height * 0.86f)
        } else {
            max(card.width, 76f * card.leafScale)
        }
        val h = if (visual.shape == NodeShape.DECORATIVE_CIRCLE || visual.shape == NodeShape.FLOWER) {
            w
        } else {
            max(card.height * 0.62f, 40f * card.leafScale)
        }
        val r = min(w, h) * 0.5f
        val hw = w * 0.5f
        val hh = h * 0.5f

        canvas.save()
        canvas.translate(cx, cy)
        val normShapeDeg = ((card.tiltDegrees % 360f) + 540f) % 360f - 180f
        if (kotlin.math.abs(normShapeDeg) > 0.1f) {
            canvas.rotate(normShapeDeg)
        }

        if (selected) {
            fillPaint.shader = null
            fillPaint.color = 0x50FFD86B
            strokePaint.color = TreePalette.SELECT_GLOW
            strokePaint.strokeWidth = 3.4f
            dstRect.set(-hw - 6f, -hh - 6f, hw + 6f, hh + 6f)
            canvas.drawRoundRect(dstRect, r + 6f, r + 6f, fillPaint)
            canvas.drawRoundRect(dstRect, r + 6f, r + 6f, strokePaint)
        }

        val gradTop = NodeVisualResolver.lighten(visual.fillColor, 0.20f)
        val gradBot = NodeVisualResolver.darken(visual.fillColor, 0.14f)

        fun applyFill() {
            fillPaint.alpha = 255
            fillPaint.shader = LinearGradient(0f, -hh, 0f, hh, gradTop, gradBot, Shader.TileMode.CLAMP)
        }

        when (visual.shape) {
            NodeShape.DECORATIVE_CIRCLE -> {
                if (visual.showShadow) {
                    fillPaint.shader = null
                    fillPaint.color = 0x2C181008
                    canvas.drawCircle(2f, 3.5f, r, fillPaint)
                }
                applyFill()
                canvas.drawCircle(0f, 0f, r, fillPaint)
                fillPaint.shader = null
                strokePaint.color = visual.borderColor
                strokePaint.strokeWidth = visual.borderWidth
                canvas.drawCircle(0f, 0f, r, strokePaint)
                strokePaint.color = NodeVisualResolver.lighten(visual.borderColor, 0.35f)
                strokePaint.strokeWidth = max(0.8f, visual.borderWidth * 0.45f)
                canvas.drawCircle(0f, 0f, r - 4.5f, strokePaint)
                // Cardinal accent dots
                fillPaint.color = 0xFFD4AF5A.toInt()
                val rd = r - 1.5f
                canvas.drawCircle(0f, -rd, 2.2f, fillPaint)
                canvas.drawCircle(0f, rd, 2.2f, fillPaint)
                canvas.drawCircle(-rd, 0f, 2.2f, fillPaint)
                canvas.drawCircle(rd, 0f, 2.2f, fillPaint)
            }
            NodeShape.OVAL -> {
                dstRect.set(-hw, -hh, hw, hh)
                if (visual.showShadow) {
                    fillPaint.shader = null
                    fillPaint.color = 0x28181008
                    canvas.save()
                    canvas.translate(2f, 3.5f)
                    canvas.drawOval(dstRect, fillPaint)
                    canvas.restore()
                }
                applyFill()
                canvas.drawOval(dstRect, fillPaint)
                fillPaint.shader = null
                strokePaint.color = visual.borderColor
                strokePaint.strokeWidth = visual.borderWidth
                canvas.drawOval(dstRect, strokePaint)
                strokePaint.color = NodeVisualResolver.lighten(visual.borderColor, 0.38f)
                strokePaint.strokeWidth = max(0.8f, visual.borderWidth * 0.42f)
                dstRect.set(-hw + 4f, -hh + 3.5f, hw - 4f, hh - 3.5f)
                canvas.drawOval(dstRect, strokePaint)
            }
            NodeShape.FLOWER -> {
                val petals = 8
                val petalR = r * 0.44f
                val ringDist = r * 0.62f
                if (visual.showShadow) {
                    fillPaint.shader = null
                    fillPaint.color = 0x24181008
                    for (i in 0 until petals) {
                        val a = Math.toRadians(i * (360.0 / petals))
                        canvas.drawCircle(
                            kotlin.math.cos(a).toFloat() * ringDist + 2f,
                            kotlin.math.sin(a).toFloat() * ringDist + 3f,
                            petalR, fillPaint,
                        )
                    }
                }
                applyFill()
                for (i in 0 until petals) {
                    val a = Math.toRadians(i * (360.0 / petals))
                    canvas.drawCircle(
                        kotlin.math.cos(a).toFloat() * ringDist,
                        kotlin.math.sin(a).toFloat() * ringDist,
                        petalR, fillPaint,
                    )
                }
                fillPaint.shader = null
                strokePaint.color = visual.borderColor
                strokePaint.strokeWidth = max(0.9f, visual.borderWidth * 0.55f)
                for (i in 0 until petals) {
                    val a = Math.toRadians(i * (360.0 / petals))
                    canvas.drawCircle(
                        kotlin.math.cos(a).toFloat() * ringDist,
                        kotlin.math.sin(a).toFloat() * ringDist,
                        petalR, strokePaint,
                    )
                }
                // Crisp luminous center disc for name legibility
                fillPaint.color = NodeVisualResolver.lighten(visual.fillColor, 0.25f)
                canvas.drawCircle(0f, 0f, r * 0.68f, fillPaint)
                strokePaint.color = 0xFFD4AF5A.toInt()
                strokePaint.strokeWidth = max(1.0f, visual.borderWidth * 0.6f)
                canvas.drawCircle(0f, 0f, r * 0.68f, strokePaint)
            }
            NodeShape.GOLD_FRAME -> {
                dstRect.set(-hw, -hh, hw, hh)
                val corner = min(w, h) * 0.22f
                if (visual.showShadow) {
                    fillPaint.shader = null
                    fillPaint.color = 0x341A0F05
                    canvas.save()
                    canvas.translate(2.5f, 4f)
                    canvas.drawRoundRect(dstRect, corner, corner, fillPaint)
                    canvas.restore()
                }
                applyFill()
                canvas.drawRoundRect(dstRect, corner, corner, fillPaint)
                fillPaint.shader = null
                // Outer antique gold frame
                strokePaint.color = 0xFF8C6218.toInt()
                strokePaint.strokeWidth = visual.borderWidth + 1.4f
                canvas.drawRoundRect(dstRect, corner, corner, strokePaint)
                // Inner luminous gold hairline
                strokePaint.color = 0xFFE5C468.toInt()
                strokePaint.strokeWidth = max(1.0f, visual.borderWidth * 0.55f)
                dstRect.set(-hw + 4.5f, -hh + 4.5f, hw - 4.5f, hh - 4.5f)
                canvas.drawRoundRect(dstRect, max(2f, corner - 3f), max(2f, corner - 3f), strokePaint)
                drawDiamondJoint(canvas, -hw, 0f, 3.2f)
                drawDiamondJoint(canvas, hw, 0f, 3.2f)
            }
            NodeShape.ORNATE_CARD -> {
                dstRect.set(-hw, -hh, hw, hh)
                val corner = min(w, h) * 0.28f
                if (visual.showShadow) {
                    fillPaint.shader = null
                    fillPaint.color = 0x26181008
                    canvas.save()
                    canvas.translate(2f, 3.5f)
                    canvas.drawRoundRect(dstRect, corner, corner, fillPaint)
                    canvas.restore()
                }
                applyFill()
                canvas.drawRoundRect(dstRect, corner, corner, fillPaint)
                fillPaint.shader = null
                strokePaint.color = visual.borderColor
                strokePaint.strokeWidth = visual.borderWidth
                canvas.drawRoundRect(dstRect, corner, corner, strokePaint)
            }
            NodeShape.ANCESTOR_CARTOUCHE, NodeShape.AUTO, NodeShape.LEAF -> {
                buildCartouchePath(cartouchePath, 0f, 0f, w, h)
                if (visual.showShadow) {
                    fillPaint.shader = null
                    fillPaint.color = 0x301A0F05
                    canvas.save()
                    canvas.translate(2f, 3.5f)
                    canvas.drawPath(cartouchePath, fillPaint)
                    canvas.restore()
                }
                applyFill()
                canvas.drawPath(cartouchePath, fillPaint)
                fillPaint.shader = null
                strokePaint.color = visual.borderColor
                strokePaint.strokeWidth = visual.borderWidth
                canvas.drawPath(cartouchePath, strokePaint)
                buildCartouchePath(cartouchePath, 0f, 0f, w - 7f, h - 6f)
                strokePaint.color = 0xFFD9B86A.toInt()
                strokePaint.strokeWidth = 0.9f
                canvas.drawPath(cartouchePath, strokePaint)
            }
        }

        // Arabic name centered crisply inside shape (flips 180° when upside-down for legibility)
        if (normShapeDeg > 90f || normShapeDeg < -90f) {
            canvas.rotate(180f)
        }
        val shortName = shortArabicLeafName(card.person.name)
        val tf = NodeVisualResolver.nameTypeface(fonts, design)
        textPaint.typeface = tf
        textPaint.color = visual.textColor
        textHaloPaint.typeface = tf
        textHaloPaint.color = NodeVisualResolver.contrastHalo(visual.textColor)
        val maxTextW = w * 0.78f
        val startSize = NodeVisualResolver.defaultCardTextSize(w, h, shortName) * visual.textScale
        val fitted = fitTextSize(shortName, textPaint, maxTextW, startSize, 10.5f)
        textPaint.textSize = fitted
        textHaloPaint.textSize = fitted
        textHaloPaint.strokeWidth = 2.0f
        val baseline = -(textPaint.ascent() + textPaint.descent()) * 0.5f
        canvas.drawText(shortName, 0f, baseline, textHaloPaint)
        canvas.drawText(shortName, 0f, baseline, textPaint)

        // Subtle deceased indicator ribbon dot when deathYear is recorded
        if (visual.isDeceased) {
            fillPaint.shader = null
            fillPaint.color = 0xFF5A4636.toInt()
            canvas.drawCircle(0f, hh - 4.5f, 3.0f, fillPaint)
        }

        canvas.restore()
    }

    private fun getCanopy(layout: TreeLayout): CanopyGeometry {
        val key = (layout.treeId.hashCode().toLong() shl 32) xor
            (layout.style.ordinal.toLong() shl 24) xor
            (layout.cards.size.toLong() shl 12) xor
            layout.limbs.size.toLong()
        if (key != canopyKey) {
            canopy = CanopyFoliage.generateCanopy(layout)
            canopyKey = key
        }
        return canopy
    }

    private fun drawPosterBase(canvas: Canvas, layout: TreeLayout, style: TreeStyle) {
        val pb = layout.posterBounds
        dstRect.set(pb.left, pb.top, pb.right, pb.bottom)
        val bmp = artwork?.posterFor(style)
        if (bmp != null) {
            bitmapPaint.alpha = 255
            canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)
        } else {
            fillPaint.shader = LinearGradient(
                0f, pb.top, 0f, pb.bottom,
                if (style == TreeStyle.MEADOW_SKY) 0xFFCDE5F3.toInt() else 0xFFFBF7EE.toInt(),
                if (style == TreeStyle.MEADOW_SKY) 0xFF7CA454.toInt() else 0xFFF2E8D2.toInt(),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(dstRect, fillPaint)
            fillPaint.shader = null
        }
    }

    /** Shared decorative scale so large stress posters keep their printed proportions. */
    private fun posterUi(layout: TreeLayout): Float =
        (layout.posterBounds.width / 1500f).coerceIn(1f, 1.85f)

    private fun drawPosterHeader(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree?,
        style: TreeStyle,
    ) {
        val cx = layout.posterBounds.centerX
        val ui = posterUi(layout)
        val titleMove = tree?.posterMoves?.get("title") ?: PosterMove()
        val titleText = tree?.title?.takeIf { it.isNotBlank() } ?: "شجرة العائلة"
        val descText = tree?.description?.trim().orEmpty()
        val subtitleColor = if (style == TreeStyle.MEADOW_SKY) TreePalette.SUBTITLE else 0xFF553C26.toInt()

        // Title calligraphy with crisp soft light halo
        textPaint.typeface = fonts.name
        textPaint.color = TreePalette.INK
        val titleSize = fitTextSize(titleText, textPaint, maxWidth = 800f * ui, start = 72f * ui, minSize = 40f * ui)
        textPaint.textSize = titleSize
        textHaloPaint.typeface = fonts.name
        textHaloPaint.textSize = titleSize
        textHaloPaint.color = 0xCCFFFFFF.toInt()
        textHaloPaint.strokeWidth = 6f * ui
        canvas.drawText(titleText, cx + titleMove.dx, 124f * ui + titleMove.dy, textHaloPaint)
        canvas.drawText(titleText, cx + titleMove.dx, 124f * ui + titleMove.dy, textPaint)

        // Subtitle description
        if (descText.isNotEmpty()) {
            textPaint.typeface = fonts.bodyBold
            textPaint.color = subtitleColor
            val descSize = fitTextSize(descText, textPaint, maxWidth = 800f * ui, start = 24f * ui, minSize = 16f * ui)
            textPaint.textSize = descSize
            textHaloPaint.typeface = fonts.bodyBold
            textHaloPaint.textSize = descSize
            textHaloPaint.color = 0xB8FFFFFF.toInt()
            textHaloPaint.strokeWidth = 3.5f * ui
            canvas.drawText(descText, cx + titleMove.dx, 174f * ui + titleMove.dy, textHaloPaint)
            canvas.drawText(descText, cx + titleMove.dx, 174f * ui + titleMove.dy, textPaint)
        }

        if (style.isGeometric) {
            // Keep the centre verse line for the geometric templates.
            val verse = "﴿ يَا أَيُّهَا النَّاسُ إِنَّا خَلَقْنَاكُمْ مِنْ ذَكَرٍ وَأُنْثَىٰ وَجَعَلْنَاكُمْ شُعُوبًا وَقَبَائِلَ لِتَعَارَفُوا ۚ إِنَّ أَكْرَمَكُمْ عِنْدَ اللَّهِ أَتْقَاكُمْ ﴾"
            textPaint.typeface = fonts.nameRegular
            textPaint.color = TreePalette.VERSE
            textPaint.alpha = 235
            val verseSize = fitTextSize(verse, textPaint, maxWidth = 1080f * ui, start = 27f * ui, minSize = 18f * ui)
            textPaint.textSize = verseSize
            canvas.drawText(verse, cx, (if (descText.isNotEmpty()) 214f else 192f) * ui, textPaint)
            textPaint.alpha = 255
        } else {
            drawVerseCartouches(canvas, layout, style, ui, tree?.posterMoves?.get("verses") ?: PosterMove())
        }
    }

    /**
     * Two ornate pointed-arch cartouches flanking the title, as in classical printed
     * family-tree posters: a Quranic verse on the right and a hadith on the left.
     */
    private fun drawSingleVerseCartouche(
        canvas: Canvas,
        layout: TreeLayout,
        style: TreeStyle,
        ui: Float,
        isRight: Boolean,
        ignoreCardCollision: Boolean = false,
    ) {
        val pb = layout.posterBounds
        val w = 184f * ui
        val h = 252f * ui
        val cy = pb.top + 326f * ui
        val cx = if (isRight) pb.right - 158f * ui else pb.left + 158f * ui

        if (!ignoreCardCollision) {
            val r = RectF(cx - w * 0.5f - 10f * ui, cy - h * 0.5f - 12f * ui, cx + w * 0.5f + 10f * ui, cy + h * 0.5f + 12f * ui)
            val blocked = layout.cards.any { c ->
                !c.hidden && c.x < r.right && c.x + c.width > r.left && c.y < r.bottom && c.y + c.height > r.top
            }
            if (blocked) return
        }

        val isMeadow = style == TreeStyle.MEADOW_SKY
        val ink = if (isMeadow) 0xFF33210E.toInt() else TreePalette.VERSE
        val headingColor = 0xFF7D5618.toInt()
        val heading = if (isRight) "قال الله تعالى" else "قال رسول الله ﷺ"
        val lines = if (isRight) {
            listOf(
                "إِنَّا خَلَقْنَاكُمْ",
                "مِنْ ذَكَرٍ وَأُنْثَىٰ",
                "وَجَعَلْنَاكُمْ شُعُوبًا",
                "وَقَبَائِلَ لِتَعَارَفُوا",
                "إِنَّ أَكْرَمَكُمْ عِنْدَ اللَّهِ",
                "أَتْقَاكُمْ",
            )
        } else {
            listOf(
                "تَعَلَّمُوا مِنْ أَنْسَابِكُمْ",
                "مَا تَصِلُونَ بِهِ",
                "أَرْحَامَكُمْ",
                "فَإِنَّ صِلَةَ الرَّحِمِ",
                "مَحَبَّةٌ فِي الْأَهْلِ",
                "مَثْرَاةٌ فِي الْمَالِ",
            )
        }

        buildArchCartouche(cartouchePath, cx, cy, w, h)
        canvas.save()
        canvas.translate(2.5f * ui, 3.5f * ui)
        fillPaint.shader = null
        fillPaint.color = 0x301A0F05
        canvas.drawPath(cartouchePath, fillPaint)
        canvas.restore()

        fillPaint.alpha = 255
        fillPaint.shader = LinearGradient(
            cx, cy - h * 0.5f, cx, cy + h * 0.5f,
            intArrayOf(0xFFFFFCF0.toInt(), 0xFFF6E8C8.toInt(), 0xFFE9D5A5.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(cartouchePath, fillPaint)
        fillPaint.shader = null

        strokePaint.color = 0xFF835A1C.toInt()
        strokePaint.alpha = 255
        strokePaint.strokeWidth = 2.4f * ui
        canvas.drawPath(cartouchePath, strokePaint)
        buildArchCartouche(cartouchePath, cx, cy, w - 11f * ui, h - 14f * ui)
        strokePaint.color = 0xFFC79A3E.toInt()
        strokePaint.alpha = 215
        strokePaint.strokeWidth = 0.9f * ui
        canvas.drawPath(cartouchePath, strokePaint)
        strokePaint.alpha = 255

        drawDiamondJoint(canvas, cx, cy - h * 0.5f - 1f * ui, 4.6f * ui)
        drawDiamondJoint(canvas, cx, cy + h * 0.5f + 1f * ui, 4.6f * ui)

        textPaint.typeface = fonts.bodyBold
        textPaint.color = headingColor
        textPaint.textSize = fitTextSize(heading, textPaint, w * 0.74f, 18f * ui, 12f * ui)
        val headY = cy - h * 0.285f
        canvas.drawText(heading, cx, headY, textPaint)

        val ruleY = headY + 13f * ui
        strokePaint.color = 0xFFB0822E.toInt()
        strokePaint.alpha = 190
        strokePaint.strokeWidth = 1.0f * ui
        canvas.drawLine(cx - 46f * ui, ruleY, cx - 8f * ui, ruleY, strokePaint)
        canvas.drawLine(cx + 8f * ui, ruleY, cx + 46f * ui, ruleY, strokePaint)
        strokePaint.alpha = 255
        drawDiamondJoint(canvas, cx, ruleY, 2.6f * ui)

        textPaint.typeface = fonts.nameRegular
        textPaint.color = ink
        val bodySize = 20f * ui
        val maxW = w * 0.76f
        val lineGap = 25f * ui
        var y = ruleY + 24f * ui
        lines.forEach { line ->
            textPaint.textSize = fitTextSize(line, textPaint, maxW, bodySize, 12f * ui)
            textPaint.color = ink
            canvas.drawText(line, cx, y, textPaint)
            y += lineGap
        }
    }

    private fun drawVerseCartouches(
        canvas: Canvas,
        layout: TreeLayout,
        style: TreeStyle,
        ui: Float,
        move: PosterMove = PosterMove(),
    ) {
        val pb = layout.posterBounds
        val w = 184f * ui
        val h = 252f * ui
        val cy = pb.top + 326f * ui + move.dy
        val leftCx = pb.left + 158f * ui + move.dx
        val rightCx = pb.right - 158f * ui + move.dx

        fun cartoucheRect(cx: Float) =
            RectF(cx - w * 0.5f - 10f * ui, cy - h * 0.5f - 12f * ui, cx + w * 0.5f + 10f * ui, cy + h * 0.5f + 12f * ui)

        fun isClear(cx: Float): Boolean {
            val r = cartoucheRect(cx)
            return layout.cards.none { c ->
                c.x < r.right && c.x + c.width > r.left && c.y < r.bottom && c.y + c.height > r.top
            }
        }

        val isMeadow = style == TreeStyle.MEADOW_SKY
        val ink = if (isMeadow) 0xFF33210E.toInt() else TreePalette.VERSE
        val headingColor = if (isMeadow) 0xFF7A5518.toInt() else 0xFF7D5618.toInt()

        fun drawCartouche(cx: Float, heading: String, lines: List<String>) {
            buildArchCartouche(cartouchePath, cx, cy, w, h)

            // Soft drop shadow
            canvas.save()
            canvas.translate(2.5f * ui, 3.5f * ui)
            fillPaint.shader = null
            fillPaint.color = 0x301A0F05
            canvas.drawPath(cartouchePath, fillPaint)
            canvas.restore()

            // Warm parchment interior
            fillPaint.alpha = 255
            fillPaint.shader = LinearGradient(
                cx, cy - h * 0.5f, cx, cy + h * 0.5f,
                intArrayOf(0xFFFFFCF0.toInt(), 0xFFF6E8C8.toInt(), 0xFFE9D5A5.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(cartouchePath, fillPaint)
            fillPaint.shader = null

            // Gold double border
            strokePaint.color = 0xFF835A1C.toInt()
            strokePaint.alpha = 255
            strokePaint.strokeWidth = 2.4f * ui
            canvas.drawPath(cartouchePath, strokePaint)
            buildArchCartouche(cartouchePath, cx, cy, w - 11f * ui, h - 14f * ui)
            strokePaint.color = 0xFFC79A3E.toInt()
            strokePaint.alpha = 215
            strokePaint.strokeWidth = 0.9f * ui
            canvas.drawPath(cartouchePath, strokePaint)
            strokePaint.alpha = 255

            // Finial diamonds above and below the cartouche
            drawDiamondJoint(canvas, cx, cy - h * 0.5f - 1f * ui, 4.6f * ui)
            drawDiamondJoint(canvas, cx, cy + h * 0.5f + 1f * ui, 4.6f * ui)

            // Heading
            textPaint.typeface = fonts.bodyBold
            textPaint.color = headingColor
            val headSize = fitTextSize(heading, textPaint, w * 0.74f, 18f * ui, 12f * ui)
            textPaint.textSize = headSize
            val headY = cy - h * 0.285f
            canvas.drawText(heading, cx, headY, textPaint)

            // Tiny gold rule with centre diamond under the heading
            val ruleY = headY + 13f * ui
            strokePaint.color = 0xFFB0822E.toInt()
            strokePaint.alpha = 190
            strokePaint.strokeWidth = 1.0f * ui
            canvas.drawLine(cx - 46f * ui, ruleY, cx - 8f * ui, ruleY, strokePaint)
            canvas.drawLine(cx + 8f * ui, ruleY, cx + 46f * ui, ruleY, strokePaint)
            strokePaint.alpha = 255
            drawDiamondJoint(canvas, cx, ruleY, 2.6f * ui)

            // Body lines
            textPaint.typeface = fonts.nameRegular
            textPaint.color = ink
            val bodySize = 20f * ui
            val maxW = w * 0.76f
            val lineGap = 25f * ui
            var y = ruleY + 24f * ui
            lines.forEach { line ->
                val fitted = fitTextSize(line, textPaint, maxW, bodySize, 12f * ui)
                textPaint.textSize = fitted
                textPaint.color = ink
                canvas.drawText(line, cx, y, textPaint)
                y += lineGap
            }
        }

        if (isClear(rightCx)) {
            drawCartouche(
                cx = rightCx,
                heading = "قال الله تعالى",
                lines = listOf(
                    "إِنَّا خَلَقْنَاكُمْ",
                    "مِنْ ذَكَرٍ وَأُنْثَىٰ",
                    "وَجَعَلْنَاكُمْ شُعُوبًا",
                    "وَقَبَائِلَ لِتَعَارَفُوا",
                    "إِنَّ أَكْرَمَكُمْ عِنْدَ اللَّهِ",
                    "أَتْقَاكُمْ",
                ),
            )
        }
        if (isClear(leftCx)) {
            drawCartouche(
                cx = leftCx,
                heading = "قال رسول الله ﷺ",
                lines = listOf(
                    "تَعَلَّمُوا مِنْ أَنْسَابِكُمْ",
                    "مَا تَصِلُونَ بِهِ",
                    "أَرْحَامَكُمْ",
                    "فَإِنَّ صِلَةَ الرَّحِمِ",
                    "مَحَبَّةٌ فِي الْأَهْلِ",
                    "مَثْرَاةٌ فِي الْمَالِ",
                ),
            )
        }
    }

    private fun buildArchCartouche(out: Path, cx: Float, cy: Float, w: Float, h: Float) {
        val hw = w * 0.5f
        val hh = h * 0.5f
        out.reset()
        out.moveTo(cx, cy - hh)
        out.cubicTo(cx + hw * 0.42f, cy - hh * 0.88f, cx + hw * 0.86f, cy - hh * 0.72f, cx + hw, cy - hh * 0.46f)
        out.lineTo(cx + hw, cy + hh * 0.60f)
        out.cubicTo(cx + hw * 0.86f, cy + hh * 0.78f, cx + hw * 0.40f, cy + hh * 0.88f, cx, cy + hh)
        out.cubicTo(cx - hw * 0.40f, cy + hh * 0.88f, cx - hw * 0.86f, cy + hh * 0.78f, cx - hw, cy + hh * 0.60f)
        out.lineTo(cx - hw, cy - hh * 0.46f)
        out.cubicTo(cx - hw * 0.86f, cy - hh * 0.72f, cx - hw * 0.42f, cy - hh * 0.88f, cx, cy - hh)
        out.close()
    }

    /**
     * Ornate tiled arabesque border (teal / gold / crimson on cream) that wraps the
     * whole poster like a printed heritage family-tree sheet.
     */
    private fun drawOrnateFrame(canvas: Canvas, layout: TreeLayout, style: TreeStyle) {
        val pb = layout.posterBounds
        val fs = (pb.width / 1500f).coerceIn(1f, 2.2f)
        val inset = 20f * fs
        val band = 44f * fs
        val left = pb.left + inset
        val top = pb.top + inset
        val right = pb.right - inset
        val bottom = pb.bottom - inset
        val cream = if (style == TreeStyle.MEADOW_SKY) 0xFFF8F1DE.toInt() else 0xFFF6EDD8.toInt()
        val teal = 0xFF2E7C7A.toInt()
        val crimson = 0xFF9E2B2B.toInt()
        val gold = 0xFFC79A3E.toInt()
        val goldDark = 0xFF7A5518.toInt()
        val leafFill = 0xFFE7F0EC.toInt()

        // Cream band underlay
        fillPaint.shader = null
        fillPaint.color = cream
        fillPaint.alpha = 250
        dstRect.set(left, top, right, top + band)
        canvas.drawRect(dstRect, fillPaint)
        dstRect.set(left, bottom - band, right, bottom)
        canvas.drawRect(dstRect, fillPaint)
        dstRect.set(left, top, left + band, bottom)
        canvas.drawRect(dstRect, fillPaint)
        dstRect.set(right - band, top, right, bottom)
        canvas.drawRect(dstRect, fillPaint)
        fillPaint.alpha = 255

        val tile = 44f * fs

        fun drawDiamondTile(cx: Float, cy: Float) {
            polyPath.reset()
            polyPath.moveTo(cx, cy - 13f * fs)
            polyPath.lineTo(cx + 13f * fs, cy)
            polyPath.lineTo(cx, cy + 13f * fs)
            polyPath.lineTo(cx - 13f * fs, cy)
            polyPath.close()
            fillPaint.color = leafFill
            canvas.drawPath(polyPath, fillPaint)
            strokePaint.color = teal
            strokePaint.strokeWidth = 1.7f * fs
            canvas.drawPath(polyPath, strokePaint)

            polyPath.reset()
            polyPath.moveTo(cx, cy - 6.2f * fs)
            polyPath.lineTo(cx + 6.2f * fs, cy)
            polyPath.lineTo(cx, cy + 6.2f * fs)
            polyPath.lineTo(cx - 6.2f * fs, cy)
            polyPath.close()
            fillPaint.color = gold
            canvas.drawPath(polyPath, fillPaint)

            fillPaint.color = crimson
            canvas.drawCircle(cx, cy, 2.3f * fs, fillPaint)
            fillPaint.color = gold
            canvas.drawCircle(cx, cy - 18f * fs, 1.5f * fs, fillPaint)
            canvas.drawCircle(cx, cy + 18f * fs, 1.5f * fs, fillPaint)
        }

        fun drawFlowerTile(cx: Float, cy: Float) {
            fillPaint.color = teal
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                canvas.drawCircle(
                    cx + kotlin.math.cos(a).toFloat() * 8.5f * fs,
                    cy + kotlin.math.sin(a).toFloat() * 8.5f * fs,
                    2.9f * fs,
                    fillPaint,
                )
            }
            fillPaint.color = gold
            canvas.drawCircle(cx, cy, 5.4f * fs, fillPaint)
            strokePaint.color = goldDark
            strokePaint.strokeWidth = 0.9f * fs
            canvas.drawCircle(cx, cy, 5.4f * fs, strokePaint)
            fillPaint.color = crimson
            canvas.drawCircle(cx, cy, 2.2f * fs, fillPaint)
        }

        fun drawRow(y: Float) {
            val n = ((right - left) / tile).toInt()
            val start = left + ((right - left) - n * tile) * 0.5f
            for (i in 0 until n) {
                val cx = start + tile * (i + 0.5f)
                if (i % 2 == 0) drawDiamondTile(cx, y) else drawFlowerTile(cx, y)
            }
        }

        fun drawCol(x: Float) {
            val n = ((bottom - top) / tile).toInt()
            val start = top + ((bottom - top) - n * tile) * 0.5f
            for (i in 0 until n) {
                val cy = start + tile * (i + 0.5f)
                if (i % 2 == 0) drawDiamondTile(x, cy) else drawFlowerTile(x, cy)
            }
        }

        canvas.save()
        canvas.clipRect(left, top, right, bottom)
        val topY = top + band * 0.5f
        val botY = bottom - band * 0.5f
        val leftX = left + band * 0.5f
        val rightX = right - band * 0.5f
        drawRow(topY)
        drawRow(botY)
        drawCol(leftX)
        drawCol(rightX)

        // Corner rosettes that cover the band joints
        fun drawCornerRosette(cx: Float, cy: Float) {
            fillPaint.color = cream
            dstRect.set(cx - band * 0.5f, cy - band * 0.5f, cx + band * 0.5f, cy + band * 0.5f)
            canvas.drawRect(dstRect, fillPaint)
            fillPaint.color = gold
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                canvas.drawCircle(
                    cx + kotlin.math.cos(a).toFloat() * 11.5f * fs,
                    cy + kotlin.math.sin(a).toFloat() * 11.5f * fs,
                    4.2f * fs,
                    fillPaint,
                )
            }
            fillPaint.color = teal
            canvas.drawCircle(cx, cy, 8.2f * fs, fillPaint)
            fillPaint.color = crimson
            canvas.drawCircle(cx, cy, 3.6f * fs, fillPaint)
            strokePaint.color = goldDark
            strokePaint.strokeWidth = 1.0f * fs
            canvas.drawCircle(cx, cy, 8.2f * fs, strokePaint)
        }
        drawCornerRosette(leftX, topY)
        drawCornerRosette(rightX, topY)
        drawCornerRosette(leftX, botY)
        drawCornerRosette(rightX, botY)
        canvas.restore()

        // Gold rules bounding the band (outer and inner)
        strokePaint.alpha = 255
        strokePaint.color = goldDark
        strokePaint.strokeWidth = 2.6f * fs
        dstRect.set(left, top, right, bottom)
        canvas.drawRect(dstRect, strokePaint)
        strokePaint.color = gold
        strokePaint.strokeWidth = 1.0f * fs
        dstRect.set(left + 4f * fs, top + 4f * fs, right - 4f * fs, bottom - 4f * fs)
        canvas.drawRect(dstRect, strokePaint)
        strokePaint.color = goldDark
        strokePaint.strokeWidth = 2.2f * fs
        dstRect.set(left + band, top + band, right - band, bottom - band)
        canvas.drawRect(dstRect, strokePaint)
        strokePaint.color = gold
        strokePaint.strokeWidth = 1.0f * fs
        dstRect.set(left + band + 4f * fs, top + band + 4f * fs, right - band - 4f * fs, bottom - band - 4f * fs)
        canvas.drawRect(dstRect, strokePaint)
    }

    private fun drawOakLimb(canvas: Canvas, limb: OakLimb, showShadows: Boolean) {
        val samples = CanopyFoliage.sampleLimb(limb, stepsPerSeg = 18)
        if (samples.size < 2) return

        polyPath.reset()
        leftEdgePath.reset()
        rightEdgePath.reset()
        litPath.reset()
        furrowPath.reset()

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxHalfW = 0f
        var avgWidthSum = 0f

        for (i in samples.indices) {
            val s = samples[i]
            val dot = s.nx * 0.7f - s.ny * 0.7f
            val lx = if (dot >= 0f) s.nx else -s.nx
            val ly = if (dot >= 0f) s.ny else -s.ny

            val pxL = s.x + s.nx * s.halfWidth
            val pyL = s.y + s.ny * s.halfWidth
            val pxR = s.x - s.nx * s.halfWidth
            val pyR = s.y - s.ny * s.halfWidth
            minX = min(minX, min(pxL, pxR))
            maxX = max(maxX, max(pxL, pxR))
            minY = min(minY, min(pyL, pyR))
            maxY = max(maxY, max(pyL, pyR))
            maxHalfW = max(maxHalfW, s.halfWidth)
            avgWidthSum += s.halfWidth * 2f

            if (i == 0) {
                polyPath.moveTo(pxL, pyL)
                leftEdgePath.moveTo(pxL, pyL)
                rightEdgePath.moveTo(pxR, pyR)
                litPath.moveTo(s.x + lx * s.halfWidth * 0.44f, s.y + ly * s.halfWidth * 0.44f)
                furrowPath.moveTo(s.x - lx * s.halfWidth * 0.36f, s.y - ly * s.halfWidth * 0.36f)
            } else {
                polyPath.lineTo(pxL, pyL)
                leftEdgePath.lineTo(pxL, pyL)
                rightEdgePath.lineTo(pxR, pyR)
                litPath.lineTo(s.x + lx * s.halfWidth * 0.44f, s.y + ly * s.halfWidth * 0.44f)
                furrowPath.lineTo(s.x - lx * s.halfWidth * 0.36f, s.y - ly * s.halfWidth * 0.36f)
            }
        }
        for (i in samples.indices.reversed()) {
            val s = samples[i]
            polyPath.lineTo(s.x - s.nx * s.halfWidth, s.y - s.ny * s.halfWidth)
        }
        polyPath.close()

        val avgW = avgWidthSum / samples.size
        val softFade = limb.softRoot && samples.size >= 4
        val layerSave = if (softFade) {
            val pad = maxHalfW + 14f
            layerBounds.set(minX - pad, minY - pad, maxX + pad, maxY + pad)
            canvas.saveLayer(layerBounds, null)
        } else {
            -1
        }

        if (showShadows) {
            canvas.save()
            canvas.translate(2f, 3.5f)
            fillPaint.shader = null
            fillPaint.color = if (limb.softRoot) 0x141C1007 else 0x241C1007
            canvas.drawPath(polyPath, fillPaint)
            canvas.restore()
        }

        // Always reset alpha to full opaque before applying bark shaders (prevents shadow alpha leakage!)
        fillPaint.alpha = 255

        // Unified 3D sunlit oak bark texture on sturdy boughs (matching trunk grain) + gradient shading
        val spanX = max(minX + 1f, maxX)
        val barkBmp = artwork?.oakBarkTexture
        if (barkBmp != null && avgW >= 11f) {
            val shader = barkShader ?: BitmapShader(barkBmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).also {
                barkShader = it
            }
            val scale = 180f / barkBmp.width.coerceAtLeast(1)
            shaderMatrix.setScale(scale, scale)
            shaderMatrix.postTranslate(minX, minY)
            shader.setLocalMatrix(shaderMatrix)
            fillPaint.shader = shader
            canvas.drawPath(polyPath, fillPaint)
            val last = samples.last()
            if (last.halfWidth > 0.8f) {
                canvas.drawCircle(last.x, last.y, last.halfWidth, fillPaint)
            }

            fillPaint.shader = LinearGradient(
                minX, 0f, spanX, 0f,
                intArrayOf(0x88241408.toInt(), 0x2C4E3520, 0x26C49964, 0x80201106.toInt()),
                floatArrayOf(0f, 0.36f, 0.68f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(polyPath, fillPaint)
            if (last.halfWidth > 0.8f) {
                canvas.drawCircle(last.x, last.y, last.halfWidth, fillPaint)
            }
            fillPaint.shader = null
        } else {
            fillPaint.shader = LinearGradient(
                minX, 0f, spanX, 0f,
                intArrayOf(TreePalette.BARK_DARK, TreePalette.BARK_MID, TreePalette.BARK_LIT),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(polyPath, fillPaint)
            val last = samples.last()
            if (last.halfWidth > 0.8f) {
                canvas.drawCircle(last.x, last.y, last.halfWidth, fillPaint)
            }
            fillPaint.shader = null
        }

        // Stroke only natural side edges (never the flat base/tip caps)
        strokePaint.color = TreePalette.BARK_OUTLINE
        strokePaint.alpha = 165
        strokePaint.strokeWidth = 0.8f
        canvas.drawPath(leftEdgePath, strokePaint)
        canvas.drawPath(rightEdgePath, strokePaint)

        // Shaded bark furrow
        strokePaint.color = TreePalette.BARK_FURROW
        strokePaint.alpha = 82
        strokePaint.strokeWidth = min(4.2f, max(0.9f, avgW * 0.11f))
        canvas.drawPath(furrowPath, strokePaint)

        // Warm sunlit oak bark highlight ridge
        strokePaint.color = TreePalette.BARK_HIGHLIGHT
        strokePaint.alpha = 96
        strokePaint.strokeWidth = min(4.8f, max(1.0f, avgW * 0.13f))
        canvas.drawPath(litPath, strokePaint)

        if (softFade) {
            val p0 = samples[0]
            val pK = samples[min(6, samples.lastIndex)]
            val dx = pK.x - p0.x
            val dy = pK.y - p0.y
            val dirLen = hypot(dx, dy).coerceAtLeast(1f)
            val totalLen = hypot(samples.last().x - p0.x, samples.last().y - p0.y).coerceAtLeast(1f)
            val fadeLen = min(96f, min(totalLen * 0.45f, max(64f, totalLen * 0.36f)))
            val ux = dx / dirLen
            val uy = dy / dirLen
            maskPaint.shader = LinearGradient(
                p0.x, p0.y,
                p0.x + ux * fadeLen, p0.y + uy * fadeLen,
                intArrayOf(0x00FFFFFF, 0x55FFFFFF, 0xCCFFFFFF.toInt(), 0xFFFFFFFF.toInt()),
                floatArrayOf(0f, 0.25f, 0.58f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(layerBounds, maskPaint)
            maskPaint.shader = null
            canvas.restoreToCount(layerSave)
        }

        strokePaint.alpha = 255
        fillPaint.alpha = 255
    }

    private fun drawLeafSprite(
        canvas: Canvas,
        bitmap: Bitmap?,
        stemX: Float,
        stemY: Float,
        tiltDeg: Float,
        heightPx: Float,
        opacity: Float,
        showShadow: Boolean,
        selected: Boolean,
        fallbackColor: Int,
        petioleXFrac: Float = 0.5f,
        colorFilter: ColorFilter? = null,
    ) {
        val wPx = heightPx * 0.68f
        val left = -wPx * petioleXFrac
        val top = -heightPx * 0.96f
        val right = left + wPx
        val bottom = heightPx * 0.04f

        canvas.save()
        canvas.translate(stemX, stemY)
        canvas.rotate(tiltDeg)

        if (selected) {
            fillPaint.shader = null
            fillPaint.color = 0x55FFD86B
            dstRect.set(left - 7f, top - 7f, right + 7f, bottom + 7f)
            canvas.drawOval(dstRect, fillPaint)
            strokePaint.color = TreePalette.SELECT_GLOW
            strokePaint.strokeWidth = 3.2f
            strokePaint.alpha = 235
            canvas.drawOval(dstRect, strokePaint)
            strokePaint.alpha = 255
        }

        if (showShadow) {
            fillPaint.shader = null
            fillPaint.color = 0x2E1A210F
            dstRect.set(left + 3f, top + 5f, right + 1f, bottom + 1f)
            canvas.drawOval(dstRect, fillPaint)
            fillPaint.alpha = 255
        }

        if (bitmap != null) {
            bitmapPaint.alpha = (opacity * 255).toInt().coerceIn(0, 255)
            bitmapPaint.colorFilter = colorFilter
            dstRect.set(left, top, right, bottom)
            canvas.drawBitmap(bitmap, null, dstRect, bitmapPaint)
            bitmapPaint.colorFilter = null
            bitmapPaint.alpha = 255
        } else {
            fallbackLeafPath.reset()
            fallbackLeafPath.moveTo(0f, top)
            fallbackLeafPath.cubicTo(right * 0.9f, top + heightPx * 0.28f, right, top + heightPx * 0.72f, 0f, bottom)
            fallbackLeafPath.cubicTo(left, top + heightPx * 0.72f, left * 0.9f, top + heightPx * 0.28f, 0f, top)
            fallbackLeafPath.close()
            fillPaint.color = fallbackColor
            fillPaint.alpha = (opacity * 255).toInt()
            canvas.drawPath(fallbackLeafPath, fillPaint)
            fillPaint.alpha = 255
        }

        canvas.restore()
    }

    private fun drawPersonLeaf(
        canvas: Canvas,
        card: PersonCard,
        selected: Boolean,
        showShadow: Boolean,
        overrideVisual: ResolvedNodeVisual? = null,
        design: DesignConfig = DesignConfig(),
    ) {
        val hPx = card.height
        val wPx = card.width
        val level = card.level
        val companion = card.role == LeafRole.COMPANION_SPOUSE
        val levelColor = overrideVisual?.fillColor
            ?: if (companion) LevelPalette.softColorFor(level) else LevelPalette.colorFor(level)
        val filter = if (overrideVisual != null) {
            tintFilterForColor(levelColor)
        } else {
            levelFilter(level, companion)
        }
        val bitmap = artwork?.leafFor(card.role, card.person.gender)
        val petioleXFrac = leafPetioleXFrac(card.role, card.person.gender)
        val normDeg = ((card.tiltDegrees % 360f) + 540f) % 360f - 180f

        // COMPOSITE LOCAL COORDINATE SYSTEM:
        // BOTH the botanical leaf blade AND its Arabic name are drawn inside ONE transform
        // centered on `(card.centerX, card.centerY)` rotated by `normDeg`.
        // Rotating, scaling, or moving the leaf moves/rotates/scales the name 1:1 with zero drift!
        canvas.save()
        canvas.translate(card.centerX, card.centerY)
        canvas.rotate(normDeg)

        val left = -wPx * petioleXFrac
        val top = -hPx * 0.50f
        val right = left + wPx
        val bottom = hPx * 0.50f

        if (selected) {
            fillPaint.shader = null
            fillPaint.color = 0x55FFD86B
            dstRect.set(-wPx * 0.5f - 7f, top - 7f, wPx * 0.5f + 7f, bottom + 7f)
            canvas.drawOval(dstRect, fillPaint)
            strokePaint.color = TreePalette.SELECT_GLOW
            strokePaint.strokeWidth = 3.2f
            strokePaint.alpha = 235
            canvas.drawOval(dstRect, strokePaint)
            strokePaint.alpha = 255
        }

        if (showShadow) {
            fillPaint.shader = null
            fillPaint.color = 0x2E1A210F
            dstRect.set(left + 3f, top + 5f, right + 1f, bottom + 1f)
            canvas.drawOval(dstRect, fillPaint)
            fillPaint.alpha = 255
        }

        if (bitmap != null) {
            bitmapPaint.alpha = 255
            bitmapPaint.colorFilter = filter
            dstRect.set(left, top, right, bottom)
            canvas.drawBitmap(bitmap, null, dstRect, bitmapPaint)
            bitmapPaint.colorFilter = null
        } else {
            fallbackLeafPath.reset()
            fallbackLeafPath.moveTo(0f, top)
            fallbackLeafPath.cubicTo(right * 0.9f, top + hPx * 0.28f, right, top + hPx * 0.72f, 0f, bottom)
            fallbackLeafPath.cubicTo(left, top + hPx * 0.72f, left * 0.9f, top + hPx * 0.28f, 0f, top)
            fallbackLeafPath.close()
            fillPaint.shader = null
            fillPaint.color = levelColor
            canvas.drawPath(fallbackLeafPath, fillPaint)
        }

        // Keep Arabic text right-side-up if rotated beyond ±90° while still centered in local leaf space
        if (normDeg > 90f || normDeg < -90f) {
            canvas.rotate(180f)
        }

        val shortName = shortArabicLeafName(card.person.name)
        val lightText = LevelPalette.luminance(levelColor) < 0.58f
        val textScale = overrideVisual?.textScale ?: 1f
        val baseTextSize = when {
            hPx <= 98f * card.leafScale -> 27.0f * card.leafScale * textScale
            shortName.length >= 8 -> 23.0f * card.leafScale * textScale
            shortName.length >= 5 -> 26.0f * card.leafScale * textScale
            else -> 29.0f * card.leafScale * textScale
        }
        val maxTextW = wPx * 0.80f

        val tf = NodeVisualResolver.nameTypeface(fonts, design)
        val resolvedTextColor = overrideVisual?.textColor
            ?: if (lightText) 0xFFFFFDF6.toInt() else 0xFF1E1308.toInt()
        textPaint.typeface = tf
        textPaint.color = resolvedTextColor
        textHaloPaint.typeface = tf
        textHaloPaint.color = NodeVisualResolver.contrastHalo(resolvedTextColor)

        val parts = shortName.split(" ").filter { it.isNotEmpty() }
        val singleFitted = fitTextSize(shortName, textPaint, maxTextW, baseTextSize, 9.5f * card.leafScale)

        if (parts.size == 2 && singleFitted < 18.5f * card.leafScale) {
            val twoLineStart = (if (hPx <= 98f * card.leafScale) 19.0f else 22.0f) * card.leafScale * textScale
            val twoLineW = wPx * 0.76f
            val fit0 = fitTextSize(parts[0], textPaint, twoLineW, twoLineStart, 8.5f * card.leafScale)
            val fit1 = fitTextSize(parts[1], textPaint, twoLineW, twoLineStart, 8.5f * card.leafScale)
            val lineSize = min(fit0, fit1)
            val lineGap = lineSize * 1.05f

            textPaint.textSize = lineSize
            textHaloPaint.textSize = lineSize
            textHaloPaint.strokeWidth = 2.6f * card.leafScale

            val offset = -(textPaint.ascent() + textPaint.descent()) * 0.5f
            val y0 = -lineGap * 0.5f + offset
            val y1 = lineGap * 0.5f + offset
            canvas.drawText(parts[0], 0f, y0, textHaloPaint)
            canvas.drawText(parts[0], 0f, y0, textPaint)
            canvas.drawText(parts[1], 0f, y1, textHaloPaint)
            canvas.drawText(parts[1], 0f, y1, textPaint)
        } else {
            textPaint.textSize = singleFitted
            textHaloPaint.textSize = singleFitted
            textHaloPaint.strokeWidth = 3.0f * card.leafScale
            val baseline = -(textPaint.ascent() + textPaint.descent()) * 0.5f
            canvas.drawText(shortName, 0f, baseline, textHaloPaint)
            canvas.drawText(shortName, 0f, baseline, textPaint)
        }

        // Subtle deceased indicator ribbon dot when deathYear is recorded
        if (overrideVisual?.isDeceased == true) {
            fillPaint.shader = null
            fillPaint.color = 0xFF5A4636.toInt()
            canvas.drawCircle(0f, hPx * 0.34f, (3.0f * card.leafScale).coerceAtLeast(2f), fillPaint)
        }

        canvas.restore()
    }

    private fun buildCartouchePath(out: Path, cx: Float, cy: Float, w: Float, h: Float) {
        val hw = w * 0.5f
        val hh = h * 0.5f
        val tabW = min(hw * 0.14f, hh * 0.52f)
        out.reset()
        out.moveTo(cx - hw + tabW, cy - hh * 0.90f)
        out.cubicTo(
            cx - hw * 0.25f, cy - hh * 1.04f,
            cx + hw * 0.25f, cy - hh * 1.04f,
            cx + hw - tabW, cy - hh * 0.90f,
        )
        out.quadTo(cx + hw - tabW * 0.10f, cy - hh * 0.56f, cx + hw, cy)
        out.quadTo(cx + hw - tabW * 0.10f, cy + hh * 0.56f, cx + hw - tabW, cy + hh * 0.90f)
        out.cubicTo(
            cx + hw * 0.25f, cy + hh * 1.04f,
            cx - hw * 0.25f, cy + hh * 1.04f,
            cx - hw + tabW, cy + hh * 0.90f,
        )
        out.quadTo(cx - hw + tabW * 0.10f, cy + hh * 0.56f, cx - hw, cy)
        out.quadTo(cx - hw + tabW * 0.10f, cy - hh * 0.56f, cx - hw + tabW, cy - hh * 0.90f)
        out.close()
    }

    private fun drawFounderOnTrunk(
        canvas: Canvas,
        founder: PersonCard,
        spec: PosterSpec,
        trunkAncestors: List<String>,
        selected: Boolean,
    ) {
        if (trunkAncestors.isNotEmpty()) {
            val plaqueLabels = listOf(shortArabicLeafName(founder.person.name)) + trunkAncestors
            val count = plaqueLabels.size
            val totalH = spec.trunkBottomY - spec.trunkTopY
            val slotH = totalH / count
            val plaqueH = min(50f, slotH * 0.84f).coerceAtLeast(22f)

            if (selected) {
                fillPaint.shader = null
                fillPaint.color = 0x33FFD86B
                dstRect.set(founder.x - 6f, founder.y - 6f, founder.x + founder.width + 6f, founder.y + founder.height + 6f)
                canvas.drawRoundRect(dstRect, 26f, 26f, fillPaint)
                strokePaint.color = TreePalette.SELECT_GLOW
                strokePaint.alpha = 230
                strokePaint.strokeWidth = 3f
                canvas.drawRoundRect(dstRect, 26f, 26f, strokePaint)
                strokePaint.alpha = 255
            }

            textPaint.typeface = fonts.name
            textPaint.color = 0xFF241408.toInt()
            textHaloPaint.shader = null

            plaqueLabels.forEachIndexed { idx, label ->
                val t = if (count <= 1) 0.5f else idx.toFloat() / (count - 1f)
                val cy = spec.trunkTopY + slotH * (idx + 0.5f)
                val cx = spec.trunkWaistX + (t - 0.5f) * 8f
                val plaqueW = spec.trunkTopW + (spec.trunkBottomW - spec.trunkTopW) * t

                buildCartouchePath(cartouchePath, cx, cy, plaqueW, plaqueH)

                // Drop shadow
                canvas.save()
                canvas.translate(0f, 3f)
                fillPaint.shader = null
                fillPaint.color = 0x481A0F05
                canvas.drawPath(cartouchePath, fillPaint)
                canvas.restore()

                // Ivory-parchment cartouche gradient fill
                fillPaint.alpha = 255
                fillPaint.shader = LinearGradient(
                    cx, cy - plaqueH * 0.5f,
                    cx, cy + plaqueH * 0.5f,
                    if (idx == 0) {
                        intArrayOf(0xFFFFF8DF.toInt(), 0xFFF3DFAF.toInt(), 0xFFE3C88B.toInt())
                    } else {
                        intArrayOf(0xFFFFFDF5.toInt(), 0xFFF5E9CE.toInt(), 0xFFE6D4AE.toInt())
                    },
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawPath(cartouchePath, fillPaint)
                fillPaint.shader = null

                // Antique gold outer border
                strokePaint.color = if (idx == 0) 0xFF7D5618.toInt() else 0xFF8B6422.toInt()
                strokePaint.alpha = 255
                strokePaint.strokeWidth = if (idx == 0) 2.3f else 1.8f
                canvas.drawPath(cartouchePath, strokePaint)

                // Subtle inner golden hairline
                buildCartouchePath(cartouchePath, cx, cy, plaqueW - 7f, plaqueH - 6.5f)
                strokePaint.color = 0xFFD6B568.toInt()
                strokePaint.alpha = 210
                strokePaint.strokeWidth = 0.85f
                canvas.drawPath(cartouchePath, strokePaint)
                strokePaint.alpha = 255

                val startTextSize = min(plaqueH * 0.62f, 26f)
                val fitted = fitTextSize(label, textPaint, plaqueW * 0.78f, startTextSize, 12f)
                textPaint.textSize = fitted
                val baseline = cy - (textPaint.ascent() + textPaint.descent()) * 0.5f
                canvas.drawText(label, cx, baseline, textPaint)

                // Unified generation-level accent under the name.
                strokePaint.color = LevelPalette.colorFor(idx)
                strokePaint.alpha = 220
                strokePaint.strokeWidth = 1.7f
                canvas.drawLine(cx - min(plaqueW * 0.20f, 34f), cy + plaqueH * 0.30f, cx + min(plaqueW * 0.20f, 34f), cy + plaqueH * 0.30f, strokePaint)
                strokePaint.alpha = 255
            }
            return
        }

        val words = founder.person.name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val prefixes = setOf("عبد", "أبو", "أبي", "أم", "ذو", "آل", "بني", "بن", "بنت", "ابن", "ابنة")
        val tokens = ArrayList<String>()
        var i = 0
        while (i < words.size) {
            if (words[i] in prefixes && i + 1 < words.size) {
                tokens += "${words[i]} ${words[i + 1]}"
                i += 2
            } else {
                tokens += words[i]
                i++
            }
        }
        val lines = when {
            tokens.size <= 3 -> tokens
            else -> listOf(
                tokens.first(),
                tokens.subList(1, tokens.lastIndex).joinToString(" "),
                tokens.last(),
            )
        }

        val cx = founder.stemX
        val cy = founder.stemY

        if (selected) {
            fillPaint.shader = null
            fillPaint.color = 0x44FFD86B
            dstRect.set(founder.x, founder.y, founder.x + founder.width, founder.y + founder.height)
            canvas.drawRoundRect(dstRect, 22f, 22f, fillPaint)
            strokePaint.color = TreePalette.SELECT_GLOW
            strokePaint.strokeWidth = 3f
            canvas.drawRoundRect(dstRect, 22f, 22f, strokePaint)
        }

        val fontSize = if (lines.size <= 2) 34f else 31f
        val lineH = fontSize * 1.08f
        textPaint.typeface = fonts.name
        textPaint.color = TreePalette.ROOT_TEXT
        textHaloPaint.typeface = fonts.name
        textHaloPaint.color = TreePalette.ROOT_STROKE

        lines.forEachIndexed { idx, line ->
            val fitted = fitTextSize(line, textPaint, 136f, fontSize, 20f)
            textPaint.textSize = fitted
            textHaloPaint.textSize = fitted
            textHaloPaint.strokeWidth = 5.5f
            val ly = cy + (idx - (lines.size - 1) * 0.5f) * lineH
            val baseline = ly - (textPaint.ascent() + textPaint.descent()) * 0.5f
            canvas.drawText(line, cx, baseline, textHaloPaint)
            canvas.drawText(line, cx, baseline, textPaint)
        }
    }

    private fun drawDynamicTrunk(
        canvas: Canvas,
        trunk: TrunkGeometry,
        style: TreeStyle,
        showShadows: Boolean,
    ) {
        val cx = trunk.centerX
        val topY = trunk.topY
        val bottomY = trunk.bottomY
        val topHW = trunk.topWidth * 0.5f
        val botHW = trunk.bottomWidth * 0.5f
        val collarHW = botHW * 1.12f
        val tk = (trunk.bottomWidth / 186f).coerceIn(1f, 4f)

        // Organically contoured tapering trunk silhouette ending in a rounded crown neck (zero flat stump top)
        val steps = 36
        val leftPts = ArrayList<Pair<Float, Float>>(steps + 1)
        val rightPts = ArrayList<Pair<Float, Float>>(steps + 1)
        val bodyBottom = bottomY + 12f
        val bodyTop = topY - 12f
        val topPlaqueUpperEdge = trunk.plaques.lastOrNull()?.let { it.cy - it.height * 0.56f } ?: (bodyTop + 34f)
        val topCapHalfW = if (trunk.hasLowerSideBranches) topHW * 0.36f else topHW * 0.62f
        val span = (bodyBottom - bodyTop).coerceAtLeast(1f)
        for (i in 0..steps) {
            val f = i / steps.toFloat() // 0 = top, 1 = bottom
            val y = bodyTop + f * span
            var baseHalf = topHW + (botHW - topHW) * f
            if (y < topPlaqueUpperEdge && topPlaqueUpperEdge > bodyTop) {
                val uTop = ((topPlaqueUpperEdge - y) / (topPlaqueUpperEdge - bodyTop)).coerceIn(0f, 1f)
                val smoothU = uTop * uTop * (3f - 2f * uTop)
                baseHalf = baseHalf + (topCapHalfW - baseHalf) * smoothU
            }
            val rootFlare = if (f > 0.78f) ((f - 0.78f) / 0.22f).let { u -> u * u * (botHW * 0.14f) } else 0f
            val gentleS = kotlin.math.sin(f * Math.PI).toFloat() * -2.2f * tk.coerceAtMost(2f)
            val barkRippleL = kotlin.math.sin(y * 0.045f / tk.coerceAtMost(2.4f)) * 2.0f * tk
            val barkRippleR = kotlin.math.cos(y * 0.041f / tk.coerceAtMost(2.4f)) * 2.0f * tk
            val hw = baseHalf + rootFlare
            leftPts += (cx + gentleS - hw + barkRippleL) to y
            rightPts += (cx + gentleS + hw + barkRippleR) to y
        }

        polyPath.reset()
        polyPath.moveTo(leftPts.first().first, leftPts.first().second)
        polyPath.quadTo(cx, bodyTop - 22f, rightPts.first().first, rightPts.first().second)
        for (i in 1..steps) {
            polyPath.lineTo(rightPts[i].first, rightPts[i].second)
        }
        polyPath.lineTo(leftPts.last().first, leftPts.last().second)
        for (i in steps downTo 0) {
            polyPath.lineTo(leftPts[i].first, leftPts[i].second)
        }
        polyPath.close()

        if (showShadows) {
            canvas.save()
            canvas.translate(3f, 4f)
            fillPaint.shader = null
            fillPaint.color = if (style == TreeStyle.MEADOW_SKY) 0x26142008 else 0x1E26180B
            canvas.drawPath(polyPath, fillPaint)
            canvas.restore()
        }

        // Fill trunk body with rich painterly oak bark texture + 3D sunlit cylindrical shading
        fillPaint.alpha = 255
        val barkBmp = artwork?.oakBarkTexture
        if (barkBmp != null) {
            val shader = barkShader ?: BitmapShader(barkBmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).also {
                barkShader = it
            }
            val scale = max(240f, trunk.bottomWidth * 0.55f) / barkBmp.width.coerceAtLeast(1)
            shaderMatrix.setScale(scale, scale)
            shaderMatrix.postTranslate(cx - max(120f, trunk.bottomWidth * 0.28f), bodyTop)
            shader.setLocalMatrix(shaderMatrix)
            fillPaint.shader = shader
            canvas.drawPath(polyPath, fillPaint)

            // 3D cylindrical light-and-shadow wrap over textured bark
            fillPaint.shader = LinearGradient(
                cx - collarHW, 0f, cx + collarHW, 0f,
                intArrayOf(
                    0x881A0E06.toInt(),
                    0x3828170B,
                    0x00FFFFFF,
                    0x2ADAB074,
                    0x4426150A,
                    0x82180D05.toInt(),
                ),
                floatArrayOf(0f, 0.22f, 0.45f, 0.65f, 0.85f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(polyPath, fillPaint)
            fillPaint.shader = null
        } else {
            fillPaint.shader = LinearGradient(
                cx - collarHW, 0f, cx + collarHW, 0f,
                intArrayOf(
                    0xFF28190D.toInt(),
                    0xFF3F2917.toInt(),
                    0xFF63452A.toInt(),
                    0xFF8A6540.toInt(),
                    0xFF5A3D23.toInt(),
                    0xFF332011.toInt(),
                ),
                floatArrayOf(0f, 0.20f, 0.45f, 0.66f, 0.85f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(polyPath, fillPaint)
            fillPaint.shader = null
        }

        // Subtle dark organic bark outline
        leftEdgePath.reset()
        rightEdgePath.reset()
        leftPts.forEachIndexed { idx, (px, py) ->
            if (idx == 0) leftEdgePath.moveTo(px, py) else leftEdgePath.lineTo(px, py)
        }
        rightPts.forEachIndexed { idx, (px, py) ->
            if (idx == 0) rightEdgePath.moveTo(px, py) else rightEdgePath.lineTo(px, py)
        }
        strokePaint.color = TreePalette.BARK_OUTLINE
        strokePaint.alpha = 150
        strokePaint.strokeWidth = 1.4f * tk.coerceAtMost(2.6f)
        canvas.drawPath(leftEdgePath, strokePaint)
        canvas.drawPath(rightEdgePath, strokePaint)
        strokePaint.alpha = 255
        fillPaint.alpha = 255

        // Paint museum-grade gnarled oak root base seamlessly over lower trunk collar
        val rootsBmp = artwork?.oakTrunkRoots
        if (rootsBmp != null) {
            val rootDrawW = trunk.bottomWidth * 3.26f
            val rootDrawH = rootDrawW * (rootsBmp.height.toFloat() / rootsBmp.width.coerceAtLeast(1))
            val rLeft = cx - rootDrawW * 0.5f
            val rTop = bottomY - rootDrawH * 0.50f
            dstRect.set(rLeft, rTop, rLeft + rootDrawW, rTop + rootDrawH)
            bitmapPaint.alpha = 255
            canvas.drawBitmap(rootsBmp, null, dstRect, bitmapPaint)
        }
    }

    private fun drawTrunkPlaques(
        canvas: Canvas,
        trunk: TrunkGeometry,
        selectedPersonId: String?,
    ) {
        textPaint.typeface = fonts.name
        textHaloPaint.shader = null
        val scale = (trunk.bottomWidth / 186f).coerceIn(1f, 3.2f)

        trunk.plaques.forEach { plaque ->
            if (plaque.isTopTrunk) {
                drawTrunkMedallion(canvas, plaque, trunk, selected = plaque.person.id == selectedPersonId)
                return@forEach
            }
            val label = shortArabicLeafName(plaque.person.name)
            val ph = plaque.height
            val startTextSize = min(ph * 0.56f, 24f * scale)
            textPaint.textSize = startTextSize
            val maxAllowedW = (plaque.trunkWidthAtY * 0.76f).coerceAtLeast(62f)
            val minAllowedW = 50f * scale
            val measuredW = (textPaint.measureText(label) + 26f * scale).coerceIn(minAllowedW, maxAllowedW)
            // Keep width inside bark bounds while ensuring flush contact with spouse connectors
            val pw = max(plaque.width - 2f, measuredW).coerceAtMost(maxAllowedW)
            val cx = plaque.cx
            val cy = plaque.cy
            val isSelected = plaque.person.id == selectedPersonId
            val sw = scale.coerceAtMost(2.4f)

            // Cream pill bar (like the stacked name bars on printed family-tree posters)
            val rad = ph * 0.42f
            dstRect.set(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f)

            if (isSelected) {
                fillPaint.shader = null
                fillPaint.color = 0x44FFD86B
                dstRect.set(cx - pw * 0.5f - 6f * sw, cy - ph * 0.5f - 6f * sw, cx + pw * 0.5f + 6f * sw, cy + ph * 0.5f + 6f * sw)
                canvas.drawRoundRect(dstRect, rad + 6f * sw, rad + 6f * sw, fillPaint)
                strokePaint.color = TreePalette.SELECT_GLOW
                strokePaint.alpha = 240
                strokePaint.strokeWidth = 3f * sw
                canvas.drawRoundRect(dstRect, rad + 6f * sw, rad + 6f * sw, strokePaint)
                strokePaint.alpha = 255
                dstRect.set(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f)
            }

            // Soft drop shadow on bark
            canvas.save()
            canvas.translate(0f, 3f * sw)
            fillPaint.shader = null
            fillPaint.color = 0x501A0F05
            canvas.drawRoundRect(dstRect, rad, rad, fillPaint)
            canvas.restore()

            // Ivory-parchment gradient
            fillPaint.alpha = 255
            fillPaint.shader = LinearGradient(
                cx, cy - ph * 0.5f,
                cx, cy + ph * 0.5f,
                intArrayOf(0xFFFFFDF4.toInt(), 0xFFF6E9C9.toInt(), 0xFFE7D2A0.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(dstRect, rad, rad, fillPaint)
            fillPaint.shader = null

            // Antique gold frame + inner hairline
            strokePaint.color = 0xFF8B6422.toInt()
            strokePaint.alpha = 255
            strokePaint.strokeWidth = 1.9f * sw
            canvas.drawRoundRect(dstRect, rad, rad, strokePaint)
            val insetX = 3.4f * sw
            val insetY = 3.2f * sw
            dstRect.inset(insetX, insetY)
            strokePaint.color = 0xFFD6B568.toInt()
            strokePaint.alpha = 215
            strokePaint.strokeWidth = 0.85f * sw
            canvas.drawRoundRect(
                dstRect,
                (rad - insetX).coerceAtLeast(1f),
                (rad - insetY).coerceAtLeast(1f),
                strokePaint,
            )
            strokePaint.alpha = 255

            val fittedFont = fitTextSize(label, textPaint, pw * 0.74f, startTextSize, 11f * sw)
            textPaint.color = 0xFF241408.toInt()
            textPaint.textSize = fittedFont
            val baseline = cy - (textPaint.ascent() + textPaint.descent()) * 0.5f
            canvas.drawText(label, cx, baseline, textPaint)

            // Small gold diamond caps on both ends of the bar
            drawDiamondJoint(canvas, cx - pw * 0.5f - 1f * sw, cy, min(3.6f * sw, ph * 0.11f))
            drawDiamondJoint(canvas, cx + pw * 0.5f + 1f * sw, cy, min(3.6f * sw, ph * 0.11f))
        }
    }

    /**
     * Ornate rosette medallion holding the top ancestor's name at the crown of the trunk,
     * replacing the plain plaque the way classical printed posters do.
     */
    private fun drawTrunkMedallion(
        canvas: Canvas,
        plaque: TrunkPlaque,
        trunk: TrunkGeometry,
        selected: Boolean,
    ) {
        val topLimit = trunk.topY + 4f
        val belowLimit = if (plaque.indexFromBottom > 0) {
            val below = trunk.plaques[plaque.indexFromBottom - 1]
            below.cy - below.height * 0.5f - 5f
        } else {
            (trunk.bottomY + 60f)
        }
        val avail = (belowLimit - topLimit).coerceAtLeast(56f)
        val largeMedallion = plaque.width >= 220f
        val radius = if (largeMedallion) {
            min(min(plaque.width, plaque.height) * 0.5f * 0.92f, avail * 0.5f).coerceAtLeast(38f)
        } else if (plaque.totalCount == 1) {
            50f
        } else {
            min(46f, avail * 0.5f).coerceAtLeast(26f)
        }
        val cy = if (plaque.indexFromBottom == 0) plaque.cy else min(plaque.cy, belowLimit - radius - 2f)
        val cx = plaque.cx
        val rk = (radius / 50f).coerceIn(1f, 4.5f)

        // Rosette petals ring (alternating antique gold and lapis)
        fillPaint.alpha = 255
        strokePaint.alpha = 255
        val petals = 18
        for (i in 0 until petals) {
            val a = Math.toRadians(i * (360.0 / petals))
            val px = cx + kotlin.math.cos(a).toFloat() * radius * 0.95f
            val py = cy + kotlin.math.sin(a).toFloat() * radius * 0.95f
            fillPaint.shader = null
            fillPaint.color = if (i % 2 == 0) 0xFFC79A3E.toInt() else 0xFF2F5D8C.toInt()
            canvas.drawCircle(px, py, radius * 0.135f, fillPaint)
            strokePaint.color = 0xFF6E4E18.toInt()
            strokePaint.alpha = 200
            strokePaint.strokeWidth = 0.7f * rk.coerceAtMost(2.5f)
            canvas.drawCircle(px, py, radius * 0.135f, strokePaint)
            strokePaint.alpha = 255
        }

        // Drop shadow under the disc
        fillPaint.alpha = 255
        fillPaint.color = 0x401A0F05
        canvas.drawCircle(cx + 1.5f * rk, cy + 3f * rk, radius * 0.88f, fillPaint)

        // Cream disc with warm radial shading (paint alpha also scales the shader)
        fillPaint.alpha = 255
        fillPaint.color = 0xFFFFFFFF.toInt()
        fillPaint.shader = RadialGradient(
            cx, cy - radius * 0.15f, radius * 0.92f,
            intArrayOf(0xFFFFFCF0.toInt(), 0xFFF6E6BC.toInt(), 0xFFE4C786.toInt()),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius * 0.86f, fillPaint)
        fillPaint.shader = null

        strokePaint.color = 0xFF7A5518.toInt()
        strokePaint.strokeWidth = 2.4f * rk.coerceAtMost(3f)
        canvas.drawCircle(cx, cy, radius * 0.86f, strokePaint)
        strokePaint.color = 0xFFC79A3E.toInt()
        strokePaint.strokeWidth = 0.9f * rk.coerceAtMost(3f)
        canvas.drawCircle(cx, cy, radius * 0.74f, strokePaint)

        if (selected) {
            strokePaint.color = TreePalette.SELECT_GLOW
            strokePaint.strokeWidth = 3.2f * rk.coerceAtMost(2.5f)
            strokePaint.alpha = 235
            canvas.drawCircle(cx, cy, radius * 0.95f, strokePaint)
            strokePaint.alpha = 255
        }

        // Ancestor name inside the medallion
        val label = shortArabicLeafName(plaque.person.name)
        textPaint.typeface = fonts.name
        textPaint.color = 0xFF2A1808.toInt()
        val startSize = radius * 0.62f
        val fitted = fitTextSize(label, textPaint, radius * 1.24f, startSize, 11f * rk.coerceAtMost(3f))
        textPaint.textSize = fitted
        val baseline = cy - (textPaint.ascent() + textPaint.descent()) * 0.5f
        canvas.drawText(label, cx, baseline, textPaint)
        // Small gold accent under the name
        strokePaint.color = 0xFFB0822E.toInt()
        strokePaint.alpha = 200
        strokePaint.strokeWidth = 1.4f * rk.coerceAtMost(3f)
        canvas.drawLine(cx - radius * 0.28f, cy + radius * 0.40f, cx + radius * 0.28f, cy + radius * 0.40f, strokePaint)
        strokePaint.alpha = 255
    }

    /** Concentric-rings poster: medallion centre, generation rings, radial boughs and leaves. */
    private fun drawRadialPoster(
        canvas: Canvas,
        layout: TreeLayout,
        selectedPersonId: String?,
        showShadows: Boolean,
    ) {
        val cx = layout.crownX
        val cy = layout.crownY
        val rings = layout.radialRings
        val outer = rings.lastOrNull() ?: 620f

        // Warm canopy wash behind the rings.
        fillPaint.shader = RadialGradient(
            cx, cy, outer + 90f,
            intArrayOf(0x33F6EDD8, 0x14F6EDD8, 0x00F6EDD8),
            floatArrayOf(0f, 0.7f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, outer + 90f, fillPaint)
        fillPaint.shader = null

        // Donut bands: one coloured segment per person, generation by generation.
        val band = layout.radialBandWidth.coerceAtLeast(18f)
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val segStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = 0xFF8B6422.toInt()
        }
        val outerRect = RectF()
        val innerRect = RectF()

        rings.forEachIndexed { index, radius ->
            ringPaint.color = if (index % 2 == 0) 0x2AC79A3E else 0x1E8B6422
            ringPaint.strokeWidth = 1.1f
            ringPaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(7f, 7f), 0f)
            canvas.drawCircle(cx, cy, radius, ringPaint)
        }
        ringPaint.pathEffect = null

        layout.radialSegments.forEach { segment ->
            val radius = rings.getOrNull(segment.level - 1) ?: return@forEach
            val startDeg = Math.toDegrees(segment.startAngle.toDouble()).toFloat()
            val sweep = Math.toDegrees((segment.endAngle - segment.startAngle).toDouble()).toFloat()
            if (sweep <= 0.05f) return@forEach
            val outerR: Float
            val innerR: Float
            if (segment.isSpouse) {
                outerR = radius - band * 0.5f + band * 0.26f
                innerR = outerR - band * 0.22f
            } else {
                outerR = radius + band * 0.5f
                innerR = radius - band * 0.5f
            }
            if (innerR <= 4f) return@forEach
            val path = Path()
            outerRect.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
            innerRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
            path.arcTo(outerRect, startDeg, sweep, true)
            path.arcTo(innerRect, startDeg + sweep, -sweep, false)
            path.close()

            val base = if (segment.color != 0) segment.color else LevelPalette.colorFor(segment.level)
            segPaint.color = base
            segPaint.alpha = if (segment.isSpouse) 150 else 232
            canvas.drawPath(path, segPaint)
            if (segment.personId == selectedPersonId) canvas.drawPath(path, segStroke)

            // Name inside the segment when the arc is wide enough.
            if (!segment.isSpouse && sweep * radius > 32f && band > 15f) {
                val midRad = Math.toRadians(startDeg.toDouble() + sweep * 0.5)
                val tx = cx + kotlin.math.cos(midRad).toFloat() * radius
                val ty = cy + kotlin.math.sin(midRad).toFloat() * radius
                val card = layout.cardFor(segment.personId) ?: return@forEach
                val label = shortArabicLeafName(card.person.name)
                textPaint.typeface = fonts.nameRegular
                textPaint.textSize = min(band * 0.42f, 20f).coerceAtLeast(8f)
                textPaint.color = if (LevelPalette.luminance(base) < 0.58f) 0xFFFFFBF2.toInt() else 0xFF1E1308.toInt()
                textPaint.textAlign = Paint.Align.CENTER
                canvas.save()
                canvas.clipPath(path)
                canvas.drawText(label, tx, ty + textPaint.textSize * 0.34f, textPaint)
                canvas.restore()
                textPaint.textAlign = Paint.Align.LEFT
            }
        }

        // Thin leader lines from each parent band to its child band.
        val leaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.15f
            color = 0x998B6422.toInt()
            strokeCap = Paint.Cap.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB08A44.toInt() }
        val arcBounds = RectF()
        layout.links.forEach { link ->
            val startRadius = if (link.startLevel == 0) 92f else (rings.getOrNull(link.startLevel - 1) ?: return@forEach) + band * 0.5f
            val endRadius = (rings.getOrNull(link.targetLevel - 1) ?: return@forEach) - band * 0.5f
            if (endRadius <= startRadius + 2f) return@forEach
            val a1 = Math.toDegrees(link.startAngle.toDouble()).toFloat()
            var sweep = Math.toDegrees((link.endAngle - link.startAngle).toDouble()).toFloat()
            sweep = ((sweep + 540f) % 360f) - 180f
            val arcRadius = (startRadius + endRadius) * 0.5f
            val path = Path()
            val sx = cx + kotlin.math.cos(Math.toRadians(a1.toDouble())).toFloat() * startRadius
            val sy = cy + kotlin.math.sin(Math.toRadians(a1.toDouble())).toFloat() * startRadius
            val ox = cx + kotlin.math.cos(Math.toRadians(a1.toDouble())).toFloat() * arcRadius
            val oy = cy + kotlin.math.sin(Math.toRadians(a1.toDouble())).toFloat() * arcRadius
            val ex = cx + kotlin.math.cos(Math.toRadians(a1.toDouble() + sweep)).toFloat() * endRadius
            val ey = cy + kotlin.math.sin(Math.toRadians(a1.toDouble() + sweep)).toFloat() * endRadius
            path.moveTo(sx, sy)
            path.lineTo(ox, oy)
            arcBounds.set(cx - arcRadius, cy - arcRadius, cx + arcRadius, cy + arcRadius)
            path.arcTo(arcBounds, a1, sweep, false)
            path.lineTo(ex, ey)
            canvas.drawPath(path, leaderPaint)
            canvas.drawCircle(ex, ey, 2.4f, dotPaint)
        }

        // Centre medallion holding the eldest ancestor.
        val founder = layout.cards.firstOrNull { it.role == LeafRole.TRUNK_FOUNDER } ?: return
        val radius = 92f
        val selected = founder.person.id == selectedPersonId
        fillPaint.color = 0xFFFBF4E4.toInt()
        fillPaint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, radius + 7f, fillPaint)
        fillPaint.color = 0xFFC79A3E.toInt()
        canvas.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.color = 0xFFF8EED7.toInt()
        canvas.drawCircle(cx, cy, radius - 6f, fillPaint)
        ringPaint.color = 0xFF8B6422.toInt()
        ringPaint.strokeWidth = if (selected) 3.2f else 1.6f
        canvas.drawCircle(cx, cy, radius - 2f, ringPaint)
        ringPaint.strokeWidth = 0.9f
        ringPaint.color = 0xAA8B6422.toInt()
        ringPaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(1.5f, 4f), 0f)
        canvas.drawCircle(cx, cy, radius - 13f, ringPaint)
        ringPaint.pathEffect = null
        // Floral petals around the medallion.
        for (i in 0 until 16) {
            val angle = Math.toRadians(i * 22.5)
            val px = cx + kotlin.math.cos(angle).toFloat() * (radius + 2f)
            val py = cy + kotlin.math.sin(angle).toFloat() * (radius + 2f)
            fillPaint.color = if (i % 2 == 0) 0xFFC79A3E.toInt() else 0xFF8FA57E.toInt()
            canvas.drawCircle(px, py, 3.2f, fillPaint)
        }
        textPaint.typeface = fonts.name
        textPaint.color = 0xFF2A1808.toInt()
        val nameSize = fitTextSize(founder.person.name, textPaint, maxWidth = radius * 1.5f, start = 30f, minSize = 13f)
        textPaint.textSize = nameSize
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(founder.person.name, cx, cy + nameSize * 0.34f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    /** Family overview text block in the lower-right area inside the frame. */
    private fun drawInfoPanel(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree,
        style: TreeStyle,
        ignoreCardCollision: Boolean = false,
    ) {
        val pb = layout.posterBounds
        val ui = posterUi(layout)
        val cx = pb.right - 252f * ui
        val maxW = 300f * ui
        val isMeadow = style == TreeStyle.MEADOW_SKY
        val headingColor = if (isMeadow) 0xFFF4DC9C.toInt() else 0xFF7D5618.toInt()
        val ink = if (isMeadow) 0xFFFFF8E2.toInt() else 0xFF3A2513.toInt()
        val halo = if (isMeadow) 0xCC121A08.toInt() else 0xC0FAF4E6.toInt()

        val topY = pb.bottom - 322f * ui
        // Skip only when untouched AND a card occupies that corner.
        if (!ignoreCardCollision) {
            val anyCard = layout.cards.any { c ->
                !c.hidden && c.x < cx + maxW * 0.5f + 12f * ui && c.x + c.width > cx - maxW * 0.5f - 12f * ui &&
                    c.y < topY + 210f * ui && c.y + c.height > topY - 40f * ui
            }
            if (anyCard) return
        }

        val heading = "نبذة عن العائلة"
        textPaint.typeface = fonts.name
        textPaint.color = headingColor
        val headSize = fitTextSize(heading, textPaint, maxW, 30f * ui, 18f * ui)
        textPaint.textSize = headSize
        textHaloPaint.typeface = fonts.name
        textHaloPaint.textSize = headSize
        textHaloPaint.color = halo
        textHaloPaint.strokeWidth = 3.2f * ui
        if (isMeadow) canvas.drawText(heading, cx, topY, textHaloPaint)
        canvas.drawText(heading, cx, topY, textPaint)

        val ruleY = topY + 16f * ui
        strokePaint.color = if (isMeadow) 0xFFE5C46E.toInt() else 0xFF9C7228.toInt()
        strokePaint.alpha = 185
        strokePaint.strokeWidth = 1.0f * ui
        canvas.drawLine(cx - 96f * ui, ruleY, cx - 8f * ui, ruleY, strokePaint)
        canvas.drawLine(cx + 8f * ui, ruleY, cx + 96f * ui, ruleY, strokePaint)
        strokePaint.alpha = 255
        drawDiamondJoint(canvas, cx, ruleY, 3.2f * ui)

        textPaint.typeface = fonts.body
        val bodySize = 19f * ui
        textPaint.textSize = bodySize
        val desc = tree.description.trim()
        val lines = ArrayList<String>()
        if (desc.isNotEmpty()) {
            lines += wrapText(desc, textPaint, maxW, maxLines = 5)
        }
        lines += "عدد الأفراد: ${tree.persons.size}"
        lines += "عدد الأجيال: ${layout.generationCount.coerceAtLeast(1)}"

        textPaint.color = ink
        textHaloPaint.typeface = fonts.body
        textHaloPaint.textSize = bodySize
        textHaloPaint.color = halo
        textHaloPaint.strokeWidth = 3.0f * ui
        var y = ruleY + 28f * ui
        val lineGap = 26f * ui
        lines.forEach { line ->
            if (isMeadow) canvas.drawText(line, cx, y, textHaloPaint)
            canvas.drawText(line, cx, y, textPaint)
            y += lineGap
        }
    }

    private fun wrapText(textValue: String, paint: TextPaint, maxWidth: Float, maxLines: Int): List<String> {
        val words = textValue.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = ArrayList<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
                current = candidate
            } else {
                lines += current
                current = word
                if (lines.size >= maxLines) return lines
            }
        }
        if (current.isNotEmpty() && lines.size < maxLines) lines += current
        return lines
    }

    private fun drawDesignerSignature(
        canvas: Canvas,
        layout: TreeLayout,
        tree: FamilyTree,
        style: TreeStyle,
    ) {
        val nameText = tree.designerName.trim()
        val strokes = tree.designerSignatureStrokes.filter { it.points.size >= 4 }
        if (nameText.isEmpty() && strokes.isEmpty()) return

        val titleText = tree.designerTitle.trim().ifEmpty { "تصميم وإعداد" }
        val isMeadow = style == TreeStyle.MEADOW_SKY
        val ui = posterUi(layout)
        val cx = 275f * ui
        val maxTextW = 220f * ui
        val bottom = layout.posterBounds.bottom - 245f * ui
        val hasStrokes = strokes.isNotEmpty()
        val padW = 186f * ui
        val padH = 54f * ui
        val padLeft = cx - padW * 0.5f
        val totalH = (if (hasStrokes) 118f else 68f) * ui
        val top = bottom - totalH

        val titleColor = if (isMeadow) 0xFFF4DC9C.toInt() else 0xFF7D5618.toInt()
        val inkColor = if (isMeadow) 0xFFFFF8E2.toInt() else 0xFF2C1A0C.toInt()
        val haloColor = if (isMeadow) 0xCC121A08.toInt() else 0xC0FAF4E6.toInt()

        // Designer title directly on poster surface (no sticker card)
        textPaint.typeface = fonts.bodyBold
        textPaint.color = titleColor
        val titleSize = fitTextSize(titleText, textPaint, maxTextW, 18f * ui, 12f * ui)
        textPaint.textSize = titleSize
        textHaloPaint.typeface = fonts.bodyBold
        textHaloPaint.textSize = titleSize
        textHaloPaint.color = haloColor
        textHaloPaint.strokeWidth = 3.0f * ui
        if (isMeadow) canvas.drawText(titleText, cx, top + 16f * ui, textHaloPaint)
        canvas.drawText(titleText, cx, top + 16f * ui, textPaint)

        // Subtle ornamental antique-gold hairline divider with tiny center diamond
        val ruleY = top + 28f * ui
        strokePaint.color = if (isMeadow) 0xFFE5C46E.toInt() else 0xFF9C7228.toInt()
        strokePaint.alpha = 185
        strokePaint.strokeWidth = 1.0f * ui
        canvas.drawLine(cx - 64f * ui, ruleY, cx - 8f * ui, ruleY, strokePaint)
        canvas.drawLine(cx + 8f * ui, ruleY, cx + 64f * ui, ruleY, strokePaint)
        fillPaint.shader = null
        fillPaint.color = strokePaint.color
        fillPaint.alpha = 200
        polyPath.reset()
        polyPath.moveTo(cx, ruleY - 3.5f * ui)
        polyPath.lineTo(cx + 3.5f * ui, ruleY)
        polyPath.lineTo(cx, ruleY + 3.5f * ui)
        polyPath.lineTo(cx - 3.5f * ui, ruleY)
        polyPath.close()
        canvas.drawPath(polyPath, fillPaint)
        fillPaint.alpha = 255
        strokePaint.alpha = 255

        // Calligraphic manuscript signature strokes directly in poster ink
        if (hasStrokes) {
            val padTop = ruleY + 6f * ui
            strokes.forEach { stroke ->
                val pts = stroke.points
                polyPath.reset()
                var prevX = padLeft + pts[0].coerceIn(0f, 1f) * padW
                var prevY = padTop + pts[1].coerceIn(0f, 1f) * padH
                polyPath.moveTo(prevX, prevY)
                var i = 2
                while (i + 1 < pts.size) {
                    val xi = padLeft + pts[i].coerceIn(0f, 1f) * padW
                    val yi = padTop + pts[i + 1].coerceIn(0f, 1f) * padH
                    polyPath.quadTo(prevX, prevY, (prevX + xi) * 0.5f, (prevY + yi) * 0.5f)
                    prevX = xi
                    prevY = yi
                    i += 2
                }
                polyPath.lineTo(prevX, prevY)
                if (isMeadow) {
                    strokePaint.color = haloColor
                    strokePaint.alpha = 210
                    strokePaint.strokeWidth = 4.6f * ui
                    canvas.drawPath(polyPath, strokePaint)
                }
                strokePaint.color = inkColor
                strokePaint.alpha = 242
                strokePaint.strokeWidth = 2.6f * ui
                canvas.drawPath(polyPath, strokePaint)
            }
            strokePaint.alpha = 255
        }

        // Designer name rendered directly in poster ink with soft ambient halo on meadow
        if (nameText.isNotEmpty()) {
            textPaint.typeface = fonts.name
            textPaint.color = inkColor
            val nameSize = fitTextSize(nameText, textPaint, maxTextW, 24f * ui, 14f * ui)
            textPaint.textSize = nameSize
            textHaloPaint.typeface = fonts.name
            textHaloPaint.textSize = nameSize
            textHaloPaint.color = haloColor
            textHaloPaint.strokeWidth = 3.4f * ui
            val nameY = bottom - 6f * ui
            if (isMeadow) canvas.drawText(nameText, cx, nameY, textHaloPaint)
            canvas.drawText(nameText, cx, nameY, textPaint)
        }
    }

    private fun fitTextSize(
        textValue: String,
        paint: TextPaint,
        maxWidth: Float,
        start: Float,
        minSize: Float,
    ): Float {
        var size = start
        paint.textSize = size
        while (paint.measureText(textValue) > maxWidth && size > minSize) {
            size -= max(0.5f, size * 0.04f)
            paint.textSize = size
        }
        return size
    }

    private fun drawGeometricBackdrop(canvas: Canvas, backdrop: GeoBackdrop?) {
        if (backdrop == null) return
        if (backdrop.isTreeTemplate) {
            // Minimalist geometric tree crown dome + architectural column + stepped pedestal
            fillPaint.shader = RadialGradient(
                backdrop.crownCx,
                backdrop.crownCy - backdrop.crownRy * 0.08f,
                max(backdrop.crownRx, backdrop.crownRy) * 1.05f,
                intArrayOf(0x7AE7EFE0, 0x48DCE7D2, 0x24C4D3B6),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
            dstRect.set(
                backdrop.crownCx - backdrop.crownRx,
                backdrop.crownCy - backdrop.crownRy,
                backdrop.crownCx + backdrop.crownRx,
                backdrop.crownCy + backdrop.crownRy,
            )
            canvas.drawOval(dstRect, fillPaint)
            fillPaint.shader = null

            strokePaint.color = 0x58B08A44
            strokePaint.strokeWidth = 1.8f
            canvas.drawOval(dstRect, strokePaint)

            dstRect.inset(14f, 14f)
            strokePaint.color = 0x459D7A3B
            strokePaint.strokeWidth = 1.0f
            strokePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 6f), 0f)
            canvas.drawOval(dstRect, strokePaint)
            strokePaint.pathEffect = null

            // Tapered architectural trunk column
            val tTopY = backdrop.trunkTopY - 16f
            val tBotY = backdrop.trunkBottomY + 18f
            val tHalf = backdrop.trunkTopW * 0.5f
            val bHalf = backdrop.trunkBottomW * 0.5f
            polyPath.reset()
            polyPath.moveTo(backdrop.crownCx - tHalf, tTopY)
            polyPath.lineTo(backdrop.crownCx + tHalf, tTopY)
            polyPath.lineTo(backdrop.crownCx + bHalf, tBotY)
            polyPath.lineTo(backdrop.crownCx - bHalf, tBotY)
            polyPath.close()

            fillPaint.shader = LinearGradient(
                backdrop.crownCx - bHalf, 0f,
                backdrop.crownCx + bHalf, 0f,
                intArrayOf(0x28C89E54, 0x76FAF0D7, 0x28C89E54),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(polyPath, fillPaint)
            fillPaint.shader = null

            strokePaint.color = 0x72A78039
            strokePaint.strokeWidth = 1.8f
            canvas.drawPath(polyPath, strokePaint)

            // 2-tier stepped geometric pedestal base
            drawGeoTrapezoidTier(canvas, backdrop.pedestalX, tBotY, 150f, 184f, 24f, 0xD2)
            drawGeoTrapezoidTier(canvas, backdrop.pedestalX, tBotY + 24f, 210f, 236f, 20f, 0xBA)
        } else {
            // Single ornate geometric pedestal emblem beneath inverted pyramid root
            val px = backdrop.pedestalX
            val py = backdrop.pedestalY
            strokePaint.color = 0xDF8B6323.toInt()
            strokePaint.strokeWidth = 2.6f
            canvas.drawLine(px, py, px, py + 22f, strokePaint)
            drawGeoTrapezoidTier(canvas, px, py + 22f, 74f, 92f, 16f, 0xE0)
            drawDiamondJoint(canvas, px, py + 22f, 4.4f)
        }
        strokePaint.alpha = 255
        fillPaint.alpha = 255
    }

    private fun drawGeoTrapezoidTier(
        canvas: Canvas,
        cx: Float,
        topY: Float,
        halfTop: Float,
        halfBot: Float,
        height: Float,
        alpha: Int,
    ) {
        polyPath.reset()
        polyPath.moveTo(cx - halfTop, topY)
        polyPath.lineTo(cx + halfTop, topY)
        polyPath.lineTo(cx + halfBot, topY + height)
        polyPath.lineTo(cx - halfBot, topY + height)
        polyPath.close()

        fillPaint.alpha = alpha
        fillPaint.shader = LinearGradient(
            cx, topY, cx, topY + height,
            intArrayOf(0xFFFFF8DF.toInt(), 0xFFEED392.toInt()),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(polyPath, fillPaint)
        fillPaint.shader = null
        fillPaint.alpha = 255

        strokePaint.color = 0xFF9A7127.toInt()
        strokePaint.alpha = alpha
        strokePaint.strokeWidth = 1.8f
        canvas.drawPath(polyPath, strokePaint)
    }

    private fun drawGeometricConnectors(
        canvas: Canvas,
        paths: List<GeoConnector>,
        joints: List<GeoJoint>,
    ) {
        paths.forEach { conn ->
            val pts = conn.points
            if (pts.size < 2) return@forEach
            if (conn.isSpouseBar) {
                val p0 = pts.first()
                val p1 = pts.last()
                strokePaint.color = 0xFF8B6425.toInt()
                strokePaint.strokeWidth = 1.2f
                canvas.drawLine(p0.x, p0.y - 1.5f, p1.x, p1.y - 1.5f, strokePaint)
                canvas.drawLine(p0.x, p0.y + 1.5f, p1.x, p1.y + 1.5f, strokePaint)
                return@forEach
            }
            polyPath.reset()
            polyPath.moveTo(pts[0].x, pts[0].y)
            if (pts.size == 2 || conn.cornerRadius <= 0.5f) {
                for (i in 1 until pts.size) {
                    polyPath.lineTo(pts[i].x, pts[i].y)
                }
            } else {
                for (i in 1 until pts.lastIndex) {
                    val prev = pts[i - 1]
                    val cur = pts[i]
                    val next = pts[i + 1]
                    val d1 = hypot(cur.x - prev.x, cur.y - prev.y).coerceAtLeast(1f)
                    val d2 = hypot(next.x - cur.x, next.y - cur.y).coerceAtLeast(1f)
                    val r = min(conn.cornerRadius, min(d1, d2) * 0.42f)
                    val ax = cur.x - (cur.x - prev.x) / d1 * r
                    val ay = cur.y - (cur.y - prev.y) / d1 * r
                    val bx = cur.x + (next.x - cur.x) / d2 * r
                    val by = cur.y + (next.y - cur.y) / d2 * r
                    polyPath.lineTo(ax, ay)
                    polyPath.quadTo(cur.x, cur.y, bx, by)
                }
                polyPath.lineTo(pts.last().x, pts.last().y)
            }
            strokePaint.color = if (conn.isMainSpine) 0xFF7C5824.toInt() else 0xFF8A662F.toInt()
            strokePaint.strokeWidth = conn.strokeWidth
            canvas.drawPath(polyPath, strokePaint)
            if (conn.isMainSpine && conn.strokeWidth >= 3.8f) {
                strokePaint.color = 0xFFE1BC6A.toInt()
                strokePaint.strokeWidth = 1.25f
                canvas.drawPath(polyPath, strokePaint)
            }
        }
        joints.forEach { j -> drawDiamondJoint(canvas, j.x, j.y, j.radius) }
    }

    private fun drawDiamondJoint(canvas: Canvas, x: Float, y: Float, r: Float) {
        polyPath.reset()
        polyPath.moveTo(x, y - r)
        polyPath.lineTo(x + r, y)
        polyPath.lineTo(x, y + r)
        polyPath.lineTo(x - r, y)
        polyPath.close()
        fillPaint.shader = null
        fillPaint.color = 0xFFD9AB4E.toInt()
        canvas.drawPath(polyPath, fillPaint)
        strokePaint.color = 0xFF6B4917.toInt()
        strokePaint.strokeWidth = 1.0f
        canvas.drawPath(polyPath, strokePaint)
    }

    private fun buildOctagonPath(out: Path, cx: Float, cy: Float, w: Float, h: Float, cut: Float) {
        val hw = w * 0.5f
        val hh = h * 0.5f
        val c = min(cut, min(hw * 0.34f, hh * 0.44f))
        out.reset()
        out.moveTo(cx - hw + c, cy - hh)
        out.lineTo(cx + hw - c, cy - hh)
        out.lineTo(cx + hw, cy - hh + c)
        out.lineTo(cx + hw, cy + hh - c)
        out.lineTo(cx + hw - c, cy + hh)
        out.lineTo(cx - hw + c, cy + hh)
        out.lineTo(cx - hw, cy + hh - c)
        out.lineTo(cx - hw, cy - hh + c)
        out.close()
    }

    private fun drawGeometricCard(
        canvas: Canvas,
        card: PersonCard,
        selected: Boolean,
        showShadow: Boolean,
    ) {
        val cx = card.centerX
        val cy = card.centerY
        val w = card.width
        val h = card.height
        // Same unified per-generation hue as the organic leaves.
        val level = card.level
        val companion = card.role == LeafRole.COMPANION_SPOUSE
        val botCol = if (companion) LevelPalette.softColorFor(level) else LevelPalette.colorFor(level)
        val topCol = LevelPalette.blend(botCol, 0xFFFFFFFF.toInt(), if (companion) 0.60f else 0.72f)
        val outerStroke = LevelPalette.strokeFor(level)
        val innerStroke = LevelPalette.innerStrokeFor(level)
        val textCol = if (LevelPalette.luminance(botCol) < 0.58f) 0xFFFFFDF6.toInt() else 0xFF231607.toInt()

        if (card.role == LeafRole.TRUNK_FOUNDER) {
            buildCartouchePath(cartouchePath, cx, cy, w, h)
        } else {
            val cut = if (card.role == LeafRole.COMPANION_SPOUSE) 9f else 11f
            buildOctagonPath(cartouchePath, cx, cy, w, h, cut)
        }

        if (selected) {
            fillPaint.shader = null
            fillPaint.color = 0x44FFD86B
            dstRect.set(card.x - 6f, card.y - 6f, card.x + w + 6f, card.y + h + 6f)
            canvas.drawRoundRect(dstRect, h * 0.45f, h * 0.45f, fillPaint)
            strokePaint.color = TreePalette.SELECT_GLOW
            strokePaint.strokeWidth = 3.0f
            canvas.drawRoundRect(dstRect, h * 0.45f, h * 0.45f, strokePaint)
        }

        if (showShadow) {
            canvas.save()
            canvas.translate(0f, 3.2f)
            fillPaint.shader = null
            fillPaint.color = 0x342B1C08
            canvas.drawPath(cartouchePath, fillPaint)
            canvas.restore()
        }

        fillPaint.alpha = 255
        fillPaint.shader = LinearGradient(cx, cy - h * 0.5f, cx, cy + h * 0.5f, topCol, botCol, Shader.TileMode.CLAMP)
        canvas.drawPath(cartouchePath, fillPaint)
        fillPaint.shader = null

        strokePaint.color = outerStroke
        strokePaint.strokeWidth = if (card.role == LeafRole.TRUNK_FOUNDER) 2.2f else 1.85f
        canvas.drawPath(cartouchePath, strokePaint)

        if (card.role == LeafRole.TRUNK_FOUNDER) {
            buildCartouchePath(cartouchePath, cx, cy, w - 8.5f, h - 7.5f)
            strokePaint.color = innerStroke
            strokePaint.strokeWidth = 1.0f
            canvas.drawPath(cartouchePath, strokePaint)
            drawDiamondJoint(canvas, cx - w * 0.5f + 1f, cy, 3.4f)
            drawDiamondJoint(canvas, cx + w * 0.5f - 1f, cy, 3.4f)
        } else {
            val cut = if (card.role == LeafRole.COMPANION_SPOUSE) 6.5f else 8f
            buildOctagonPath(cartouchePath, cx, cy, w - 7.5f, h - 7f, cut)
            strokePaint.color = innerStroke
            strokePaint.strokeWidth = 0.9f
            canvas.drawPath(cartouchePath, strokePaint)
        }

        val label = shortArabicLeafName(card.person.name)
        textPaint.typeface = if (card.role == LeafRole.TRUNK_FOUNDER || card.role == LeafRole.ORIGIN_MAJOR || card.role == LeafRole.ORIGIN_BRANCH) {
            fonts.name
        } else {
            fonts.bodyBold
        }
        textPaint.color = textCol
        val startSize = min(h * 0.54f, 25f * card.leafScale.coerceAtLeast(0.70f))
        val fitted = fitTextSize(label, textPaint, w * 0.80f, startSize, 9.5f)
        textPaint.textSize = fitted
        val baseline = cy - (textPaint.ascent() + textPaint.descent()) * 0.5f
        canvas.drawText(label, cx, baseline, textPaint)
    }
}
