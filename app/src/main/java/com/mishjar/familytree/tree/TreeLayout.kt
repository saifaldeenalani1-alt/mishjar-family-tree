package com.mishjar.familytree.tree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    companion object {
        val Empty = Bounds(0f, 0f, 1f, 1f)
    }
}

enum class LeafRole {
    TRUNK_FOUNDER,
    ORIGIN_MAJOR,
    ORIGIN_BRANCH,
    TERMINAL_LEAF,
    COMPANION_SPOUSE,
}

/** Exact horizontal normalized X coordinate of the drawn petiole stem inside each leaf PNG asset. */
fun leafPetioleXFrac(role: LeafRole, gender: Gender): Float = when {
    role == LeafRole.COMPANION_SPOUSE -> 0.458f
    gender == Gender.FEMALE -> 0.537f
    role == LeafRole.ORIGIN_BRANCH -> 0.458f
    else -> 0.537f
}

data class PersonCard(
    val person: Person,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val isSpouse: Boolean,
    val level: Int,
    /** Botanical tilt in radians around the card's visual center (stem tracks rotation). */
    val tiltAngle: Float = 0f,
    val role: LeafRole = LeafRole.TERMINAL_LEAF,
    val stemX: Float = x + width / 2f,
    val stemY: Float = y + height,
    val leafScale: Float = 1f,
    val zIndex: Int = 0,
    val locked: Boolean = false,
    val hidden: Boolean = false,
) {
    val centerX: Float get() = x + width / 2f
    val centerY: Float get() = y + height / 2f
    val bottom: Float get() = y + height
    val tiltDegrees: Float get() = Math.toDegrees(tiltAngle.toDouble()).toFloat()

    /** Local-coordinate hit-test centered on `(centerX, centerY)` aligned with `tiltAngle`. */
    fun contains(px: Float, py: Float): Boolean {
        if (hidden) return false
        if (role == LeafRole.TRUNK_FOUNDER || abs(tiltAngle) < 1e-4f) {
            return px in x..(x + width) && py in y..(y + height)
        }
        val dx = px - centerX
        val dy = py - centerY
        val c = cos(-tiltAngle)
        val s = sin(-tiltAngle)
        val lx = dx * c - dy * s
        val ly = dx * s + dy * c
        return lx in (-width * 0.5f)..(width * 0.5f) && ly in (-height * 0.5f)..(height * 0.5f)
    }

    fun distanceSquaredToCenter(px: Float, py: Float): Float {
        val dx = px - centerX
        val dy = py - centerY
        return dx * dx + dy * dy
    }
}

data class BranchWaypoint(
    val x: Float,
    val y: Float,
    val width: Float,
)

/**
 * A continuous sculpted woody branch rendered as one seamless tapered polygon.
 */
data class OakLimb(
    val waypoints: List<BranchWaypoint>,
    val startDirX: Float? = null,
    val startDirY: Float? = null,
    val endDirX: Float? = null,
    val endDirY: Float? = null,
    val flare: Float = 1.16f,
    val softRoot: Boolean = false,
    val tension0: Float = 0.38f,
    val tension1: Float = 0.38f,
    val isFoliageTwig: Boolean = false,
    val parentId: String? = null,
    val childId: String? = null,
    /**
     * Optional straight vertical "lead" segment: the limb rises from (waypoints[0].x, waypoints[0].y)
     * to (waypoints[0].x, leadY) before starting its curved S-jump to the child endpoint.
     * Keeping this exit vertical guarantees the limb leaves the parent leaf cleanly and only
     * then travels through the empty band between two generations.
     */
    val leadY: Float? = null,
    val isSharedStem: Boolean = false,
)

/** Logical parent-child connection metadata for tests and compatibility. */
data class TreeLink(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val startLevel: Int = 0,
    val endSpread: Float = 0f,
    val endAngle: Float = 0f,
    val targetLevel: Int = startLevel + 1,
    val startAngle: Float = 0f,
    val isLeafLink: Boolean = false,
    val forkLeftX: Float = 0f,
    val forkLeftY: Float = 0f,
    val forkRightX: Float = 0f,
    val forkRightY: Float = 0f,
    val parentId: String? = null,
    val childId: String? = null,
)

data class MarriageLink(val x1: Float, val y1: Float, val x2: Float, val y2: Float)
data class UnionDot(val x: Float, val y: Float)

/** One coloured donut segment of the concentric-rings style. */
data class RadialSegment(
    val personId: String,
    val level: Int,
    val startAngle: Float,
    val endAngle: Float,
    val isSpouse: Boolean = false,
    /** Explicit fill colour; 0 falls back to the generation palette. */
    val color: Int = 0,
)

data class TrunkPlaque(
    val person: Person,
    val indexFromBottom: Int,
    val totalCount: Int,
    val cx: Float,
    val cy: Float,
    val width: Float,
    val height: Float,
    val trunkWidthAtY: Float,
    val isTopTrunk: Boolean,
)

data class TrunkGeometry(
    val centerX: Float,
    val topY: Float,
    val bottomY: Float,
    val rootBaseY: Float,
    val topWidth: Float,
    val bottomWidth: Float,
    val hasLowerSideBranches: Boolean = false,
    val plaques: List<TrunkPlaque>,
) {
    val trunkHeight: Float get() = (bottomY - topY).coerceAtLeast(1f)

    fun widthAtY(y: Float): Float {
        val span = (bottomY - topY).coerceAtLeast(1f)
        val t = ((bottomY - y) / span).coerceIn(0f, 1f)
        return bottomWidth + (topWidth - bottomWidth) * t
    }
}

data class PosterSpec(
    val style: TreeStyle,
    val width: Float,
    val height: Float,
    val canopyCx: Float,
    val canopyCy: Float,
    val canopyRx: Float,
    val canopyRy: Float,
    val crownY: Float,
    val ringOriginY: Float,
    val ringRx: Float,
    val ringRy: Float,
    val trunkWaistX: Float,
    val trunkWaistY: Float,
    val trunkTopY: Float,
    val trunkBottomY: Float,
    val trunkTopW: Float,
    val trunkBottomW: Float,
) {
    fun uv(u: Float, v: Float): Pair<Float, Float> =
        (canopyCx + u * canopyRx) to (canopyCy + v * canopyRy)

    companion object {
        val MEADOW = PosterSpec(
            style = TreeStyle.MEADOW_SKY,
            width = 1500f,
            height = 2000f,
            canopyCx = 750f,
            canopyCy = 728f,
            canopyRx = 585f,
            canopyRy = 420f,
            crownY = 1170f,
            ringOriginY = 1185f,
            ringRx = 615f,
            ringRy = 855f,
            trunkWaistX = 750f,
            trunkWaistY = 1480f,
            trunkTopY = 1320f,
            trunkBottomY = 1720f,
            trunkTopW = 140f,
            trunkBottomW = 198f,
        )

        val PARCHMENT = PosterSpec(
            style = TreeStyle.HERITAGE_GOLD,
            width = 1500f,
            height = 2000f,
            canopyCx = 750f,
            canopyCy = 800f,
            canopyRx = 585f,
            canopyRy = 470f,
            crownY = 1280f,
            ringOriginY = 1295f,
            ringRx = 615f,
            ringRy = 965f,
            trunkWaistX = 750f,
            trunkWaistY = 1560f,
            trunkTopY = 1400f,
            trunkBottomY = 1740f,
            trunkTopW = 140f,
            trunkBottomW = 198f,
        )

        fun forStyle(style: TreeStyle): PosterSpec =
            if (style == TreeStyle.MEADOW_SKY) MEADOW else PARCHMENT
    }
}

data class GeoPoint(val x: Float, val y: Float)

data class GeoConnector(
    val points: List<GeoPoint>,
    val strokeWidth: Float = 2.2f,
    val isMainSpine: Boolean = false,
    val isSpouseBar: Boolean = false,
    val cornerRadius: Float = 8f,
    val parentId: String? = null,
    val childId: String? = null,
)

data class GeoJoint(
    val x: Float,
    val y: Float,
    val radius: Float = 3.6f,
)

data class GeoBackdrop(
    val isTreeTemplate: Boolean,
    val pedestalX: Float,
    val pedestalY: Float,
    val crownCx: Float = 750f,
    val crownCy: Float = 685f,
    val crownRx: Float = 605f,
    val crownRy: Float = 415f,
    val trunkTopY: Float = 1090f,
    val trunkBottomY: Float = 1770f,
    val trunkTopW: Float = 186f,
    val trunkBottomW: Float = 248f,
)

data class TreeLayout(
    val treeId: String,
    val rootId: String?,
    val style: TreeStyle = TreeStyle.MEADOW_SKY,
    val trunkAncestors: List<String> = emptyList(),
    val trunkPersonIds: List<String> = emptyList(),
    val trunkGeometry: TrunkGeometry? = null,
    val cards: List<PersonCard> = emptyList(),
    val limbs: List<OakLimb> = emptyList(),
    val links: List<TreeLink> = emptyList(),
    val marriages: List<MarriageLink> = emptyList(),
    val unionDots: List<UnionDot> = emptyList(),
    val bounds: Bounds = Bounds.Empty,
    val generationCount: Int = 0,
    val levels: Map<String, Int> = emptyMap(),
    val leafIds: Set<String> = emptySet(),
    val maxLevel: Int = 0,
    val crownX: Float = 750f,
    val crownY: Float = 1170f,
    val canopyRadius: Float = 490f,
    val canopyRadiusX: Float = 585f,
    val canopyRadiusY: Float = 420f,
    val canopyCenterY: Float = 728f,
    val posterBounds: Bounds = Bounds(0f, 0f, 1500f, 2000f),
    val spec: PosterSpec = PosterSpec.MEADOW,
    val geoPaths: List<GeoConnector> = emptyList(),
    val geoJoints: List<GeoJoint> = emptyList(),
    val geoBackdrop: GeoBackdrop? = null,
    /** Ring radii (inner to outer) when the style is RADIAL_RINGS. */
    val radialRings: List<Float> = emptyList(),
    /** Thickness of each donut band when the style is RADIAL_RINGS. */
    val radialBandWidth: Float = 0f,
    /** Coloured donut segments per person when the style is RADIAL_RINGS. */
    val radialSegments: List<RadialSegment> = emptyList(),
    /** Optional Arabic warning when a fixed canvas becomes too dense for comfortable reading. */
    val readabilityWarning: String? = null,
) {
    val isEmpty: Boolean get() = cards.isEmpty()

    private val cardById: Map<String, PersonCard> by lazy {
        HashMap<String, PersonCard>(cards.size).apply {
            cards.forEach { put(it.person.id, it) }
        }
    }

    /**
     * Exact hit-testing among visible cards: highest [PersonCard.zIndex] wins;
     * ties break by closest visual center so packed neighbors never steal taps.
     */
    fun cardAt(px: Float, py: Float): PersonCard? {
        var best: PersonCard? = null
        var bestDist = Float.POSITIVE_INFINITY
        for (card in cards) {
            if (card.hidden || !card.contains(px, py)) continue
            val d = card.distanceSquaredToCenter(px, py)
            if (best == null ||
                card.zIndex > best.zIndex ||
                (card.zIndex == best.zIndex && d <= bestDist)
            ) {
                best = card
                bestDist = d
            }
        }
        return best
    }

    fun cardFor(personId: String): PersonCard? =
        cardById[personId]
}

/**
 * Dynamic-trunk botanical family tree layout:
 * - Trunk height and silhouette scale dynamically with the number of trunk ancestors.
 * - Any ancestor along the trunk can have side children (left/right wings) and spouses.
 * - Single-origin trees fan upward into a semicircular concentric canopy from the trunk top.
 * - Trunk ancestor name plaques auto-fit around each ancestor name so wood grain remains visible on both edges.
 * - Zero unused decorative branches and zero empty/placeholder leaves.
 */
object TreeLayoutEngine {

    const val POSTER_WIDTH = 1500f
    const val POSTER_HEIGHT = 2000f
    const val LEAF_WIDTH = 74f
    const val LEAF_HEIGHT = 98f
    const val ROOT_WIDTH = 148f
    const val ROOT_HEIGHT = 118f
    const val MIN_CROWN_Y_CLEARANCE = 290f

    // Wide crown: leaves fill the whole crown ellipse (about ±75°) instead of a
    // narrow fan above the trunk, so every part of the crown area carries leaves.
    const val CANOPY_HALF_ANGLE = 1.52f

    private class Measured(
        val person: Person,
        val spouses: List<Person>,
        val level: Int,
    ) {
        var children: List<Measured> = emptyList()
        var weight: Float = 1f
        var angleStart: Float = 0f
        var angleEnd: Float = 0f
        var angleCenter: Float = 0f

        var stemX: Float = 0f
        var stemY: Float = 0f
        var tiltDeg: Float = 0f
        var leafHeight: Float = 108f
        var role: LeafRole = LeafRole.TERMINAL_LEAF
        var incomingWidth: Float = 8f
        var radialOffset: Float = 0f
        var straighten: Float = 0f

        // Wing positioning (used when multiple trunk ancestors branch out laterally)
        var wingSide: Int = 0 // -1 left, +1 right, 0 crown
        var slotY: Float = 0f
        var wingYShift: Float = 0f
        var trunkAnchorIdx: Int = 0
        var anchorPlaque: TrunkPlaque? = null
        var wingSpineY: Float = 0f
        var wingBranchSlot: Int = 0 // -1 above bough, 0 on bough / inline, +1 below bough
        var wingForkX: Float = 0f
        var wingLaneTop: Float = 0f
        var wingLaneBot: Float = 2000f
    }

    private data class TrunkSlotData(
        val indexFromBottom: Int,
        val person: Person,
        val spouses: List<Person>,
        val sideChildren: List<Measured>,
    )

    private data class WingItem(
        val trunkIdx: Int,
        val plaque: TrunkPlaque,
        val subtree: Measured,
        val side: Int,
    )

    private data class BuiltPass(
        val cards: List<PersonCard>,
        val limbs: List<OakLimb>,
        val links: List<TreeLink>,
        val leafIds: Set<String>,
        val leafScale: Float,
    )

    data class Quad(val x: Float, val y: Float, val w: Float, val h: Float)

    fun dirFromAngle(deg: Float): Pair<Float, Float> {
        val rad = Math.toRadians(deg.toDouble())
        return sin(rad).toFloat() to (-cos(rad)).toFloat()
    }

    /**
     * Heuristic Arabic text pixel width used for collision-safe plaque sizing in pure JVM layout tests,
     * paired with exact `Paint.measureText` fitting in [TreePainter].
     */
    fun estimateArabicTextWidth(label: String, fontSize: Float): Float {
        if (label.isEmpty()) return 0f
        var units = 0f
        label.forEach { ch ->
            units += when (ch) {
                ' ' -> 0.28f
                in '\u064B'..'\u065F', '\u0670' -> 0.03f
                'ا', 'أ', 'إ', 'آ', 'ل', 'ر', 'ز', 'د', 'ذ', 'و', 'ؤ', 'ى', 'ة', 'ى', '1', '١' -> 0.30f
                'ش', 'س', 'ض', 'ص', 'ط', 'ظ', 'ع', 'غ' -> 0.50f
                else -> 0.40f
            }
        }
        return units * fontSize
    }

    fun computeAutoFitPlaqueWidth(label: String, fontSize: Float, trunkWidthAtY: Float): Float {
        val maxW = (trunkWidthAtY * 0.76f).coerceAtLeast(64f)
        val minW = 52f
        val est = estimateArabicTextWidth(label, fontSize) + 26f
        return est.coerceIn(minW, maxW)
    }

    fun ringRadiusNorm(level: Int, maxLevel: Int): Float = when {
        level <= 0 -> 0f
        // The first ring starts close to the trunk collar so the founder-to-first
        // generation gap stays small, and deeper rings are evenly spaced outward.
        maxLevel <= 1 -> 0.48f
        maxLevel == 2 -> if (level == 1) 0.34f else 0.82f
        else -> 0.22f + 0.78f * ((level - 1f) / (maxLevel - 1f))
    }

    fun ringPoint(
        spec: PosterSpec,
        angleRad: Float,
        level: Int,
        maxLevel: Int,
        radialOffset: Float = 0f,
    ): Pair<Float, Float> {
        val r = (ringRadiusNorm(level, maxLevel) + radialOffset).coerceIn(0.20f, 1.06f)
        val x = spec.canopyCx + sin(angleRad) * spec.ringRx * r
        val y = spec.ringOriginY - cos(angleRad) * spec.ringRy * r
        return x to y
    }

    fun leafInteriorAnchor(
        stemX: Float,
        stemY: Float,
        tiltDeg: Float,
        leafHeight: Float,
        frac: Float,
    ): Pair<Float, Float> {
        val (dx, dy) = dirFromAngle(tiltDeg)
        val dist = leafHeight * frac
        return (stemX + dx * dist) to (stemY + dy * dist)
    }

    fun leafBoxFromStem(
        stemX: Float,
        stemY: Float,
        tiltDeg: Float,
        leafHeight: Float,
    ): Quad {
        val w = leafHeight * 0.66f
        val (dx, dy) = dirFromAngle(tiltDeg)
        val cx = stemX + dx * (leafHeight * 0.46f)
        val cy = stemY + dy * (leafHeight * 0.46f)
        return Quad(cx - w / 2f, cy - leafHeight / 2f, w, leafHeight)
    }

    /** Exact rotated bounding box of an elliptical leaf blade around its stem-offset visual center. */
    fun rotatedLeafBounds(
        stemX: Float,
        stemY: Float,
        tiltDeg: Float,
        leafHeight: Float,
    ): Quad {
        val w = leafHeight * 0.66f
        val rad = Math.toRadians(tiltDeg.toDouble())
        val cosT = cos(rad).toFloat()
        val sinT = sin(rad).toFloat()
        val cx = stemX + sinT * (leafHeight * 0.46f)
        val cy = stemY - cosT * (leafHeight * 0.46f)
        val rotW = hypot(w * cosT, leafHeight * sinT)
        val rotH = hypot(w * sinT, leafHeight * cosT)
        return Quad(cx - rotW * 0.5f, cy - rotH * 0.5f, rotW, rotH)
    }

    private data class LeafFootprint(val unrot: Quad, val rot: Quad)

    private fun leafFootprint(
        stemX: Float,
        stemY: Float,
        tiltDeg: Float,
        leafHeight: Float,
    ): LeafFootprint = LeafFootprint(
        leafBoxFromStem(stemX, stemY, tiltDeg, leafHeight),
        rotatedLeafBounds(stemX, stemY, tiltDeg, leafHeight),
    )

    private fun cardFootprint(card: PersonCard): LeafFootprint =
        if (card.role == LeafRole.TRUNK_FOUNDER) {
            val q = Quad(card.x, card.y, card.width, card.height)
            LeafFootprint(q, q)
        } else {
            leafFootprint(card.stemX, card.stemY, card.tiltDegrees, card.height)
        }

    private fun footprintsOverlap(a: LeafFootprint, b: LeafFootprint, padding: Float): Boolean =
        boxesOverlap(a.unrot, b.unrot, padding) || boxesOverlap(a.rot, b.rot, padding)

    fun crownExit(
        stemX: Float,
        stemY: Float,
        tiltDeg: Float,
        leafHeight: Float,
        lateral: Float = 0f,
    ): Pair<Float, Float> {
        val (dx, dy) = dirFromAngle(tiltDeg)
        val nx = -dy
        val ny = dx
        // Exit inside the opaque leaf midrib so outgoing branches connect seamlessly behind the leaf
        val dist = leafHeight * 0.52f
        return (stemX + dx * dist + nx * (lateral * 0.53f)) to (stemY + dy * dist + ny * (lateral * 0.53f))
    }

    fun build(tree: FamilyTree): TreeLayout {
        val normalized = TreeOps.visibleTreeForLayout(TreeOps.migrateLegacyTrunkAncestors(tree))
        val trunkChain = TreeOps.trunkChain(normalized)
        if (trunkChain.isEmpty() || normalized.persons.isEmpty()) {
            return TreeLayout(treeId = normalized.id, rootId = null, style = normalized.style)
        }
        // The radial style has its own concentric engine that scales to any size.
        if (normalized.style == TreeStyle.RADIAL_RINGS) {
            return RadialTreeLayout.build(normalized, trunkChain)
        }
        // Horizontal RTL family layout designed for large trees & clean print posters.
        if (normalized.style == TreeStyle.HORIZONTAL_FAMILY) {
            return HorizontalTreeLayout.build(normalized, trunkChain)
        }
        // Geometric templates keep their dedicated architectural / tidy engines.
        if (normalized.style.isGeometric) {
            return if (TidyTreeLayout.shouldHandle(normalized, trunkChain)) {
                TidyTreeLayout.build(normalized, trunkChain)
            } else {
                GeometricTreeLayout.build(normalized, trunkChain)
            }
        }
        // ALL organic templates (1 to 1000+ persons) use ONE unified, aspect-locked organic
        // engine — zero 64 -> 65 algorithm cliff and zero runaway horizontal canvas stretching!
        return UnifiedOrganicTreeLayout.build(normalized, trunkChain)

        val trunkIds = trunkChain.map { it.id }.toSet()
        val visited = trunkIds.toMutableSet()

        // Measure spouses and side branches off every ancestor on the trunk
        val trunkSlots = trunkChain.mapIndexed { idx, trunkPerson ->
            val spouses = TreeOps.spousesOf(normalized, trunkPerson.id)
                .filter { it.id !in visited && visited.add(it.id) }
            val rawSideChildren = TreeOps.childrenOf(normalized, trunkPerson.id)
                .filter { it.id !in trunkIds && it.id !in visited }
                .mapNotNull { ch ->
                    if (ch.id in visited) null else measure(normalized, ch, level = 1, visited = visited)
                }
            val orderedChildren = if (idx == trunkChain.lastIndex) {
                balanceRootChildren(rawSideChildren)
            } else {
                rawSideChildren
            }
            orderedChildren.forEach { it.trunkAnchorIdx = idx }
            TrunkSlotData(idx, trunkPerson, spouses, orderedChildren)
        }

        val hasLowerSideBranches = trunkSlots.dropLast(1).any { it.sideChildren.isNotEmpty() }
        val maxSideSubLevel = trunkSlots.maxOfOrNull { slot ->
            slot.sideChildren.maxOfOrNull { maxLevelOf(it) } ?: 0
        } ?: 0
        val maxDepthFromOldest = max(
            trunkChain.lastIndex,
            trunkSlots.maxOfOrNull { slot ->
                val subD = slot.sideChildren.maxOfOrNull { maxLevelOf(it) } ?: 0
                if (subD > 0) slot.indexFromBottom + subD else slot.indexFromBottom
            } ?: trunkChain.lastIndex,
        )
        val hasDesignerSignature = normalized.designerName.isNotBlank() || normalized.designerSignatureStrokes.isNotEmpty()

        val baseSpec = PosterSpec.forStyle(normalized.style)
        val trunkGeometry = computeTrunkGeometry(trunkChain, baseSpec, hasLowerSideBranches)
        val posterHeight = max(baseSpec.height, trunkGeometry.rootBaseY + 195f)
        val ringOriginY = trunkGeometry.topY + 26f
        val ringRy = if (hasLowerSideBranches) {
            (ringOriginY - MIN_CROWN_Y_CLEARANCE - 28f).coerceAtLeast(320f)
        } else {
            (ringOriginY - MIN_CROWN_Y_CLEARANCE - 28f).coerceAtLeast(620f)
        }
        // Tighten the crown around its leaves: with fewer, larger leaves a compact
        // dome reads as a full crown instead of a wide fan of thin arms.
        val tightRingRx = baseSpec.ringRx * 0.80f
        val tightRingRy = ringRy * 0.82f
        val spec = baseSpec.copy(
            height = posterHeight,
            ringRx = tightRingRx,
            canopyRx = tightRingRx * 0.95f,
            canopyCx = trunkGeometry.centerX,
            canopyCy = (MIN_CROWN_Y_CLEARANCE + ringOriginY) * 0.5f,
            canopyRy = tightRingRy * 0.49f,
            crownY = trunkGeometry.topY,
            ringOriginY = ringOriginY,
            ringRy = tightRingRy,
            trunkWaistX = trunkGeometry.centerX,
            trunkWaistY = (trunkGeometry.topY + trunkGeometry.bottomY) * 0.5f,
            trunkTopY = trunkGeometry.topY,
            trunkBottomY = trunkGeometry.bottomY,
            trunkTopW = trunkGeometry.topWidth,
            trunkBottomW = trunkGeometry.bottomWidth,
        )

        val totalPeople = normalized.persons.size
        var leafScale = 1.0f
        var pass: BuiltPass? = null
        if (totalPeople <= 32) {
            for (candidateScale in floatArrayOf(1.0f, 0.90f, 0.81f, 0.73f)) {
                leafScale = candidateScale
                val candidate = runPass(
                    trunkSlots = trunkSlots,
                    trunkGeometry = trunkGeometry,
                    hasLowerSideBranches = hasLowerSideBranches,
                    hasDesignerSignature = hasDesignerSignature,
                    maxSideLevel = maxSideSubLevel,
                    spec = spec,
                    leafScale = leafScale,
                    allowStagger = false,
                )
                pass = candidate
                if (candidate.cards.size <= 1 || !hasOverlap(candidate.cards, padding = 2f)) {
                    break
                }
            }
        }
        if (pass == null || (pass.cards.size > 1 && hasOverlap(pass.cards, padding = 2f))) {
            leafScale = if (totalPeople <= 36) 0.92f else (36f / totalPeople).coerceIn(0.66f, 0.92f)
            pass = runPass(
                trunkSlots = trunkSlots,
                trunkGeometry = trunkGeometry,
                hasLowerSideBranches = hasLowerSideBranches,
                hasDesignerSignature = hasDesignerSignature,
                maxSideLevel = maxSideSubLevel,
                spec = spec,
                leafScale = leafScale,
                allowStagger = true,
            )
            if (pass.cards.size > 1) {
                repeat(4) {
                    if (!hasOverlap(pass!!.cards, padding = 2f)) return@repeat
                    val nextScale = (leafScale * 0.84f).coerceAtLeast(0.44f)
                    if (nextScale == leafScale) return@repeat
                    leafScale = nextScale
                    pass = runPass(
                        trunkSlots = trunkSlots,
                        trunkGeometry = trunkGeometry,
                        hasLowerSideBranches = hasLowerSideBranches,
                        hasDesignerSignature = hasDesignerSignature,
                        maxSideLevel = maxSideSubLevel,
                        spec = spec,
                        leafScale = leafScale,
                        allowStagger = true,
                    )
                }
            }
        }
        val finalPass = pass!!

        val cardLeft = finalPass.cards.minOf { it.x }
        val cardTop = finalPass.cards.minOf { it.y }
        val cardRight = finalPass.cards.maxOf { it.x + it.width }
        val cardBottom = finalPass.cards.maxOf { it.y + it.height }

        val boundsLeft = min(cardLeft - 36f, spec.canopyCx - spec.canopyRx * 1.04f)
        val boundsRight = max(cardRight + 36f, spec.canopyCx + spec.canopyRx * 1.04f)
        val boundsTop = min(cardTop - 36f, spec.canopyCy - spec.canopyRy * 1.04f)
        val boundsBottom = max(cardBottom + 96f, trunkGeometry.rootBaseY + 120f)

        val displayAncestors = trunkChain.dropLast(1).reversed().map { shortArabicLeafName(it.name) }

        return TreeLayout(
            treeId = normalized.id,
            rootId = trunkChain.first().id,
            style = normalized.style,
            trunkAncestors = displayAncestors,
            trunkPersonIds = trunkChain.map { it.id },
            trunkGeometry = trunkGeometry,
            cards = finalPass.cards,
            limbs = finalPass.limbs,
            links = finalPass.links,
            marriages = emptyList(),
            unionDots = emptyList(),
            bounds = Bounds(boundsLeft, boundsTop, boundsRight, boundsBottom),
            generationCount = maxDepthFromOldest + 1,
            levels = finalPass.cards.associate { it.person.id to it.level },
            leafIds = finalPass.leafIds,
            maxLevel = maxSideSubLevel,
            crownX = spec.canopyCx,
            crownY = spec.crownY,
            canopyRadius = (spec.canopyRx + spec.canopyRy) / 2f,
            canopyRadiusX = spec.canopyRx,
            canopyRadiusY = spec.canopyRy,
            canopyCenterY = spec.canopyCy,
            posterBounds = Bounds(0f, 0f, spec.width, spec.height),
            spec = spec,
        )
    }

    private fun computeTrunkGeometry(
        trunkChain: List<Person>,
        baseSpec: PosterSpec,
        hasLowerSideBranches: Boolean,
    ): TrunkGeometry {
        val count = trunkChain.size.coerceAtLeast(1)
        val centerX = POSTER_WIDTH * 0.5f

        val slotH = when {
            count <= 1 -> 124f
            hasLowerSideBranches && count <= 10 -> (78f - (count - 2) * 1.0f).coerceIn(66f, 78f)
            count <= 10 -> (68f - (count - 2) * 0.8f).coerceIn(58f, 68f)
            count <= 18 -> (62f - (count - 10) * 1.1f).coerceIn(50f, 62f)
            else -> 50f
        }
        val trunkBodyH = if (count == 1) {
            176f
        } else {
            val basePad = if (hasLowerSideBranches) 52f else 38f
            count * slotH + basePad
        }

        val minRootBaseY = baseSpec.height - 195f
        val idealTopClearance = if (hasLowerSideBranches) 680f else 1120f
        val neededHeight = max(baseSpec.height, trunkBodyH + idealTopClearance + 265f)
        val rootBaseY = max(minRootBaseY, neededHeight - 195f)
        val bottomY = rootBaseY - 102f
        val topY = (bottomY - trunkBodyH).coerceAtLeast(410f)

        val bottomW = 186f
        val topW = (132f - (count - 1) * 2.2f).coerceIn(98f, 132f)

        val actualSpan = (bottomY - topY).coerceAtLeast(80f)
        val paddingY = if (count == 1) 24f else 22f
        val stackH = (actualSpan - paddingY * 2f).coerceAtLeast(48f)
        val plaqueSlotH = stackH / count
        val plaqueH = if (count == 1) {
            54f
        } else {
            min(48f, plaqueSlotH * 0.78f).coerceAtLeast(24f)
        }

        val dummyGeom = TrunkGeometry(centerX, topY, bottomY, rootBaseY, topW, bottomW, hasLowerSideBranches, emptyList())
        val plaques = trunkChain.mapIndexed { idx, person ->
            val cy = if (count == 1) {
                (topY + bottomY) * 0.5f
            } else {
                (bottomY - paddingY) - plaqueSlotH * (idx + 0.5f)
            }
            val tFromBottom = idx.toFloat() / max(1, count - 1).toFloat()
            val slightCurve = sin(tFromBottom * Math.PI).toFloat() * -2.2f
            val cx = centerX + slightCurve
            val trunkWAtY = dummyGeom.widthAtY(cy)
            val label = shortArabicLeafName(person.name)
            val fontSize = min(plaqueH * 0.56f, 24f)
            val maxW = (trunkWAtY * 0.74f).coerceAtLeast(60f)
            val plaqueW = (estimateArabicTextWidth(label, fontSize) + 26f).coerceIn(50f, maxW)
            TrunkPlaque(
                person = person,
                indexFromBottom = idx,
                totalCount = count,
                cx = cx,
                cy = cy,
                width = plaqueW,
                height = plaqueH,
                trunkWidthAtY = trunkWAtY,
                isTopTrunk = idx == trunkChain.lastIndex,
            )
        }

        return dummyGeom.copy(plaques = plaques)
    }

    private fun runPass(
        trunkSlots: List<TrunkSlotData>,
        trunkGeometry: TrunkGeometry,
        hasLowerSideBranches: Boolean,
        hasDesignerSignature: Boolean,
        maxSideLevel: Int,
        spec: PosterSpec,
        leafScale: Float,
        allowStagger: Boolean,
    ): BuiltPass {
        val cards = mutableListOf<PersonCard>()
        val limbs = mutableListOf<OakLimb>()
        val links = mutableListOf<TreeLink>()
        val leafIds = mutableSetOf<String>()

        // 1. Add tappable PersonCards for every ancestor plaque on the trunk (bottom -> top)
        trunkGeometry.plaques.forEach { plaque ->
            cards += PersonCard(
                person = plaque.person,
                x = plaque.cx - plaque.width * 0.5f,
                y = plaque.cy - plaque.height * 0.5f,
                width = plaque.width,
                height = plaque.height,
                isSpouse = false,
                level = plaque.indexFromBottom,
                role = LeafRole.TRUNK_FOUNDER,
                stemX = plaque.cx,
                stemY = plaque.cy,
                leafScale = leafScale,
            )
        }

        if (!hasLowerSideBranches) {
            // Mode A: Single-origin upper canopy fanning cleanly from top of dynamic trunk
            val topSlot = trunkSlots.last()
            val topPlaque = trunkGeometry.plaques.last()
            placeTrunkSpouses(
                slot = topSlot,
                plaque = topPlaque,
                trunkGeometry = trunkGeometry,
                preferredFirstSide = +1,
                leafScale = leafScale,
                cards = cards,
                limbs = limbs,
                links = links,
            )

            val rootChildren = topSlot.sideChildren
            if (rootChildren.isNotEmpty()) {
                val rootNode = Measured(topSlot.person, topSlot.spouses, level = 0).apply {
                    children = rootChildren
                    angleStart = -CANOPY_HALF_ANGLE
                    angleEnd = CANOPY_HALF_ANGLE
                    angleCenter = 0f
                    stemX = trunkGeometry.centerX
                    stemY = trunkGeometry.topY
                    role = LeafRole.TRUNK_FOUNDER
                }
                fun placeAllModeA(n: Measured) {
                    if (n.level >= 1) placeNodeGeometry(n, maxSideLevel, spec, leafScale)
                    n.children.forEach { placeAllModeA(it) }
                }
                assignAngles(rootNode)
                placeAllModeA(rootNode)
                alignCrownLeafTilts(listOf(rootNode), trunkGeometry, leafScale)
                if (allowStagger) {
                    assignRadialStaggers(rootNode, maxSideLevel, spec, leafScale)
                    placeAllModeA(rootNode)
                    alignCrownLeafTilts(listOf(rootNode), trunkGeometry, leafScale)
                    resolveModeAOverlaps(rootNode, cards.toList(), maxSideLevel, spec, leafScale, trunkGeometry)
                    val modified = resolveCrownBranchIntersections(
                        roots = listOf(rootNode),
                        trunkGeometry = trunkGeometry,
                        trunkAndSpouseCards = cards.toList(),
                        crownCx = spec.canopyCx,
                        crownFloorY = spec.ringOriginY,
                        crownRx = spec.ringRx,
                        crownRy = spec.ringRy,
                        maxLevel = maxSideLevel,
                        spec = spec,
                        leafScale = leafScale,
                        placeNodeFn = { n -> placeNodeGeometry(n, maxSideLevel, spec, leafScale) },
                        afterPlaceFn = { alignCrownLeafTilts(listOf(rootNode), trunkGeometry, leafScale) },
                    )
                    if (modified) {
                        resolveModeAOverlaps(rootNode, cards.toList(), maxSideLevel, spec, leafScale, trunkGeometry)
                    }
                    alignCrownLeafTilts(listOf(rootNode), trunkGeometry, leafScale)
                }
                placeCrownChildrenFromDynamicTrunk(
                    trunkNode = rootNode,
                    trunkGeometry = trunkGeometry,
                    maxLevel = maxSideLevel,
                    spec = spec,
                    leafScale = leafScale,
                    cards = cards,
                    limbs = limbs,
                    links = links,
                    leafIds = leafIds,
                )
                // Finally bend any limb that still cuts another leaf or branch. The
                // leaf positions stay as distributed; the branch takes the long,
                // winding way round instead of crossing.
                rerouteCrownLimbs(limbs = limbs, cards = cards, spec = spec)
            }
            return BuiltPass(cards, limbs, links, leafIds, leafScale)
        }

        // Mode B: Tiered lateral branches per lower trunk ancestor + clean rounded upper crown for top ancestor
        val leftItems = mutableListOf<WingItem>()
        val rightItems = mutableListOf<WingItem>()
        val topCrownItems = mutableListOf<WingItem>()
        val preferredSpouseSideByIdx = mutableMapOf<Int, Int>()
        var globalLeftW = 0f
        var globalRightW = 0f

        trunkSlots.forEachIndexed { idx, slot ->
            val plaque = trunkGeometry.plaques[idx]
            val children = slot.sideChildren
            if (children.isEmpty()) {
                preferredSpouseSideByIdx[idx] = if (globalLeftW <= globalRightW) +1 else -1
                return@forEachIndexed
            }

            if (idx < trunkSlots.lastIndex) {
                var hadLeft = false
                var hadRight = false
                children.sortedByDescending { it.weight }.forEach { ch ->
                    if (globalLeftW <= globalRightW) {
                        propagateWingSide(ch, -1, plaque)
                        leftItems += WingItem(idx, plaque, ch, -1)
                        globalLeftW += ch.weight
                        hadLeft = true
                    } else {
                        propagateWingSide(ch, +1, plaque)
                        rightItems += WingItem(idx, plaque, ch, +1)
                        globalRightW += ch.weight
                        hadRight = true
                    }
                }
                preferredSpouseSideByIdx[idx] = when {
                    !hadRight -> +1
                    !hadLeft -> -1
                    else -> +1
                }
            } else {
                // Top trunk ancestor owns the rounded upper canopy directly above trunkTopY
                val c = children.size
                if (c <= 4) {
                    children.forEach { ch ->
                        propagateWingSide(ch, 0, plaque)
                        topCrownItems += WingItem(idx, plaque, ch, 0)
                    }
                } else {
                    children.forEachIndexed { k, ch ->
                        when {
                            k == 0 -> {
                                propagateWingSide(ch, -1, plaque)
                                leftItems += WingItem(idx, plaque, ch, -1)
                                globalLeftW += ch.weight
                            }
                            k == c - 1 -> {
                                propagateWingSide(ch, +1, plaque)
                                rightItems += WingItem(idx, plaque, ch, +1)
                                globalRightW += ch.weight
                            }
                            else -> {
                                propagateWingSide(ch, 0, plaque)
                                topCrownItems += WingItem(idx, plaque, ch, 0)
                            }
                        }
                    }
                }
                preferredSpouseSideByIdx[idx] = +1
            }
        }

        val spouseExtraRight = mutableMapOf<Int, Float>()
        val spouseExtraLeft = mutableMapOf<Int, Float>()
        val trunkSpouseCardsStart = cards.size
        trunkSlots.forEachIndexed { idx, slot ->
            val plaque = trunkGeometry.plaques[idx]
            val pref = preferredSpouseSideByIdx[idx] ?: +1
            placeTrunkSpouses(
                slot = slot,
                plaque = plaque,
                trunkGeometry = trunkGeometry,
                preferredFirstSide = pref,
                leafScale = leafScale,
                cards = cards,
                limbs = limbs,
                links = links,
            )
            var leftPad = 0f
            var rightPad = 0f
            for (ci in trunkSpouseCardsStart until cards.size) {
                val c = cards[ci]
                if (c.person.id in slot.spouses.map { it.id }) {
                    val trunkHalf = plaque.trunkWidthAtY * 0.5f
                    if (c.centerX < trunkGeometry.centerX) {
                        leftPad = max(leftPad, (trunkGeometry.centerX - trunkHalf) - c.x + 12f)
                    } else {
                        rightPad = max(rightPad, (c.x + c.width) - (trunkGeometry.centerX + trunkHalf) + 12f)
                    }
                }
            }
            if (leftPad > 0f) spouseExtraLeft[idx] = leftPad
            if (rightPad > 0f) spouseExtraRight[idx] = rightPad
        }

        val leftOrdered = leftItems.sortedWith(compareBy({ it.trunkIdx }, { it.subtree.person.name }))
        val rightOrdered = rightItems.sortedWith(compareBy({ it.trunkIdx }, { it.subtree.person.name }))

        // 2. Place Left Wing & Right Wing horizontal tier lanes aligned closely with each ancestor's plaque
        placeTieredWingItems(
            items = leftOrdered,
            side = -1,
            hasDesignerSignature = hasDesignerSignature,
            trunkGeometry = trunkGeometry,
            spouseExtraPadByIdx = spouseExtraLeft,
            leafScale = leafScale,
        )
        placeTieredWingItems(
            items = rightOrdered,
            side = +1,
            hasDesignerSignature = false,
            trunkGeometry = trunkGeometry,
            spouseExtraPadByIdx = spouseExtraRight,
            leafScale = leafScale,
        )

        // 3. Place Top Crown fan directly above the tapered upper trunk collar
        val topFakeRoot = if (topCrownItems.isNotEmpty()) {
            Measured(trunkSlots.last().person, trunkSlots.last().spouses, level = 0).apply {
                children = topCrownItems.map { it.subtree }
            }
        } else {
            null
        }
        if (topFakeRoot != null) {
            val crownMaxD = max(1, topCrownItems.maxOf { maxLevelOf(it.subtree) })
            val lowestSideTopY = (leftOrdered + rightOrdered).minOfOrNull { minTopYOf(it.subtree) } ?: trunkGeometry.topY
            val crownFloorY = min(trunkGeometry.topY - 22f, lowestSideTopY + 70f)
            val crownTopY = MIN_CROWN_Y_CLEARANCE + 24f
            val crownRx = when {
                topCrownItems.size <= 1 && crownMaxD <= 2 -> 240f
                crownMaxD <= 1 -> 280f
                crownMaxD == 2 -> 380f
                else -> 465f
            }
            val crownRy = (crownFloorY - crownTopY).coerceAtLeast(240f)
            val maxAng = when {
                topCrownItems.size == 1 -> 0.34f
                topCrownItems.size == 2 -> 0.72f
                else -> 1.02f
            }
            val totalW = topCrownItems.sumOf { it.subtree.weight.toDouble() }.toFloat().coerceAtLeast(0.01f)
            var cursor = -maxAng
            topCrownItems.forEach { item ->
                val span = (maxAng * 2f) * (item.subtree.weight / totalW)
                item.subtree.angleStart = cursor
                item.subtree.angleEnd = cursor + span
                item.subtree.angleCenter = cursor + span * 0.5f
                cursor += span
                assignAngles(item.subtree)
                placeUpperCrownSubtree(
                    item = item,
                    maxCrownD = crownMaxD,
                    crownCx = trunkGeometry.centerX,
                    crownFloorY = crownFloorY,
                    crownRx = crownRx,
                    crownRy = crownRy,
                    trunkGeometry = trunkGeometry,
                    leafScale = leafScale,
                )
            }
            alignCrownLeafTilts(listOf(topFakeRoot), trunkGeometry, leafScale)
        }

        val allItems = leftOrdered + topCrownItems + rightOrdered
        if (allItems.isNotEmpty()) {
            if (allowStagger) {
                resolveTieredModeBOverlaps(
                    allItems = allItems,
                    trunkSpouseCards = cards.toList(),
                    trunkGeometry = trunkGeometry,
                    hasDesignerSignature = hasDesignerSignature,
                    spec = spec,
                    leafScale = leafScale,
                )
                if (topFakeRoot != null) {
                    alignCrownLeafTilts(listOf(topFakeRoot), trunkGeometry, leafScale)
                }
            }

            if (topFakeRoot != null) {
                val crownMaxD = max(1, topCrownItems.maxOf { maxLevelOf(it.subtree) })
                val lowestSideTopY = (leftOrdered + rightOrdered).minOfOrNull { minTopYOf(it.subtree) } ?: trunkGeometry.topY
                val crownFloorY = min(trunkGeometry.topY - 22f, lowestSideTopY + 70f)
                val crownTopY = MIN_CROWN_Y_CLEARANCE + 24f
                val crownRx = when {
                    topCrownItems.size <= 1 && crownMaxD <= 2 -> 240f
                    crownMaxD <= 1 -> 280f
                    crownMaxD == 2 -> 380f
                    else -> 465f
                }
                val crownRy = (crownFloorY - crownTopY).coerceAtLeast(240f)
                val modified = resolveCrownBranchIntersections(
                    roots = listOf(topFakeRoot),
                    trunkGeometry = trunkGeometry,
                    trunkAndSpouseCards = cards.filter { it.person.id == trunkSlots.last().person.id || it.isSpouse },
                    crownCx = trunkGeometry.centerX,
                    crownFloorY = crownFloorY,
                    crownRx = crownRx,
                    crownRy = crownRy,
                    maxLevel = crownMaxD,
                    spec = spec.copy(crownY = trunkGeometry.rootBaseY),
                    leafScale = leafScale,
                    placeNodeFn = { n ->
                        if (n.level >= 1) {
                            placeSingleUpperCrownNode(n, crownMaxD, trunkGeometry.centerX, crownFloorY, crownRx, crownRy, trunkGeometry, leafScale)
                        }
                    },
                    afterPlaceFn = { alignCrownLeafTilts(listOf(topFakeRoot), trunkGeometry, leafScale) },
                )
                if (modified && allowStagger) {
                    resolveTieredModeBOverlaps(
                        allItems = allItems,
                        trunkSpouseCards = cards.toList(),
                        trunkGeometry = trunkGeometry,
                        hasDesignerSignature = hasDesignerSignature,
                        spec = spec,
                        leafScale = leafScale,
                    )
                }
                alignCrownLeafTilts(listOf(topFakeRoot), trunkGeometry, leafScale)
            }

            val crownFork: SharedFork? = if (topCrownItems.size >= 2) {
                val n = topCrownItems.size
                val baseW = when {
                    n <= 2 -> 42f
                    n <= 4 -> 34f
                    else -> 27f
                }
                emitSharedBough(
                    limbs = limbs,
                    parentId = trunkSlots.last().person.id,
                    anchorX = trunkGeometry.centerX,
                    anchorY = trunkGeometry.topY + 4f,
                    dirX = 0f,
                    dirY = -1f,
                    children = topCrownItems.map { it.subtree },
                    baseW = baseW,
                    maxForkDist = 62f,
                    rootFlare = 1.52f,
                )
            } else null
            allItems.forEach { item ->
                emitTieredModeBTree(
                    item = item,
                    trunkGeometry = trunkGeometry,
                    spec = spec,
                    leafScale = leafScale,
                    cards = cards,
                    limbs = limbs,
                    links = links,
                    leafIds = leafIds,
                    crownFork = if (item.side == 0) crownFork else null,
                )
            }
        }

        return BuiltPass(cards, limbs, links, leafIds, leafScale)
    }

    private fun propagateWingSide(node: Measured, side: Int, plaque: TrunkPlaque) {
        node.wingSide = side
        node.anchorPlaque = plaque
        node.children.forEach { propagateWingSide(it, side, plaque) }
    }

    private fun countTerminalLeaves(node: Measured): Int =
        if (node.children.isEmpty()) 1 else node.children.sumOf { countTerminalLeaves(it) }

    private fun minTopYOf(node: Measured): Float {
        var topY = node.stemY - node.leafHeight
        node.children.forEach { topY = min(topY, minTopYOf(it)) }
        return topY
    }

    private fun placeTieredWingItems(
        items: List<WingItem>,
        side: Int,
        hasDesignerSignature: Boolean,
        trunkGeometry: TrunkGeometry,
        spouseExtraPadByIdx: Map<Int, Float>,
        leafScale: Float,
    ) {
        if (items.isEmpty()) return

        // Align every horizontal wing bough squarely with its owning ancestor's plaque Y
        val centers = FloatArray(items.size) { i -> items[i].plaque.cy }
        val topExts = FloatArray(items.size)
        val botExts = FloatArray(items.size)
        items.forEachIndexed { i, it ->
            val kids = it.subtree.children
            if (kids.isEmpty()) {
                topExts[i] = 56f * leafScale
                botExts[i] = 56f * leafScale
            } else {
                val ordered = kids.sortedBy { if (it.children.isEmpty()) 0 else 1 }
                val hasMultiGrandTop = ordered.withIndex().any { (k, c) -> k % 2 == 0 && c.children.size >= 2 }
                val hasMultiGrandBot = ordered.withIndex().any { (k, c) -> k % 2 == 1 && c.children.size >= 2 }
                topExts[i] = (if (hasMultiGrandTop) 182f else 128f) * leafScale
                botExts[i] = when {
                    ordered.size >= 2 && hasMultiGrandBot -> 182f * leafScale
                    ordered.size >= 2 -> 128f * leafScale
                    else -> 58f * leafScale
                }
            }
        }

        val maxBotY = if (side < 0 && hasDesignerSignature) {
            trunkGeometry.rootBaseY - 220f
        } else {
            trunkGeometry.bottomY - 10f
        }
        val minTopAllowed = MIN_CROWN_Y_CLEARANCE + 205f

        centers[0] = min(centers[0], maxBotY - botExts[0])
        for (i in 1 until items.size) {
            val reqGap = botExts[i - 1] + topExts[i] + 16f * leafScale
            centers[i] = min(centers[i], centers[i - 1] - reqGap)
        }
        if (centers.last() - topExts.last() < minTopAllowed) {
            centers[centers.lastIndex] = minTopAllowed + topExts.last()
            for (i in items.lastIndex - 1 downTo 0) {
                val minGap = (botExts[i] + topExts[i + 1]) * 0.86f + 10f * leafScale
                if (centers[i] - centers[i + 1] < minGap) {
                    centers[i] = min(maxBotY - botExts[i], centers[i + 1] + minGap)
                }
            }
        }

        items.forEachIndexed { idx, item ->
            val spineY = centers[idx]
            val laneTop = (spineY - topExts[idx] - 10f * leafScale).coerceAtLeast(MIN_CROWN_Y_CLEARANCE + 120f)
            val laneBot = (spineY + botExts[idx] + 10f * leafScale).coerceAtMost(maxBotY)
            val plaque = item.plaque
            val trunkHalf = plaque.trunkWidthAtY * 0.5f
            val extraPad = spouseExtraPadByIdx[item.trunkIdx] ?: 0f

            fun clampSigY(sx: Float, sy: Float): Float {
                val limit = if (hasDesignerSignature && sx < 440f) {
                    min(trunkGeometry.rootBaseY - 210f, laneBot + 40f * leafScale)
                } else {
                    trunkGeometry.rootBaseY - 36f
                }
                return sy.coerceIn(MIN_CROWN_Y_CLEARANCE + 110f, limit)
            }

            fun assignLaneBounds(node: Measured) {
                node.wingLaneTop = laneTop
                node.wingLaneBot = laneBot
                node.children.forEach { assignLaneBounds(it) }
            }
            assignLaneBounds(item.subtree)

            fun placeHorizontalChildren(parent: Measured, curSpineY: Float, parentEdgeX: Float) {
                if (parent.children.isEmpty()) return
                val orderedKids = parent.children.sortedBy { if (it.children.isEmpty()) 0 else 1 }
                parent.children = orderedKids

                val spouseReserve = if (parent.spouses.isNotEmpty()) 82f * leafScale * parent.spouses.size.coerceAtMost(2) else 0f
                val firstStationOffset = 88f * leafScale + spouseReserve
                val startX = parentEdgeX + side * firstStationOffset
                val stations = (orderedKids.size + 1) / 2
                val hasOuterGrand = orderedKids.any { it.children.isNotEmpty() }
                val grandReserve = if (hasOuterGrand) 104f * leafScale else 0f
                val availOut = if (side < 0) (startX - 96f - grandReserve) else ((POSTER_WIDTH - 96f - grandReserve) - startX)
                val stationGap = if (stations <= 1) {
                    0f
                } else {
                    min(116f * leafScale, max(82f * leafScale, availOut / (stations - 1)))
                }

                orderedKids.forEachIndexed { chIdx, ch ->
                    val st = chIdx / 2
                    val slot = if (chIdx % 2 == 0) -1 else +1 // Even = ABOVE bough, Odd = BELOW bough
                    val isLeaf = ch.children.isEmpty()
                    val shortName = shortArabicLeafName(ch.person.name)
                    val chRole = if (isLeaf) LeafRole.TERMINAL_LEAF else LeafRole.ORIGIN_BRANCH
                    val chH = when (chRole) {
                        LeafRole.TERMINAL_LEAF -> 102f * leafScale
                        else -> (if (shortName.length >= 8) 118f else 112f) * leafScale
                    }
                    // Exact symmetric ±45° / ±135° geometry for ABOVE (-1) and BELOW (+1) offshoots
                    val chTilt = if (slot < 0) side * 45f else side * 135f
                    val radT = Math.toRadians(chTilt.toDouble())
                    val cosT = cos(radT).toFloat()
                    val sinT = sin(radT).toFloat()
                    val stX = (startX + side * st * stationGap).coerceIn(82f, POSTER_WIDTH - 82f)
                    val chStemY = curSpineY + slot * 24f * leafScale
                    val forkX = stX - side * 24f * leafScale

                    ch.stemX = stX
                    ch.stemY = clampSigY(stX, chStemY)
                    ch.tiltDeg = chTilt
                    ch.leafHeight = chH
                    ch.role = chRole
                    clampLeafStemToPoster(ch, MIN_CROWN_Y_CLEARANCE + 90f, trunkGeometry.rootBaseY - 36f)
                    ch.wingSpineY = curSpineY
                    ch.wingBranchSlot = slot
                    ch.wingForkX = ch.stemX - side * 24f * leafScale

                    if (ch.children.isNotEmpty()) {
                        val chCenterX = ch.stemX + sinT * chH * 0.46f
                        val chCenterY = ch.stemY - cosT * chH * 0.46f
                        if (ch.children.size == 1) {
                            // Single grandchild continues horizontally outward behind `ch` along `chCenterY`
                            fun placeSingleLine(pNode: Measured, pCenterY: Float) {
                                val gc = pNode.children.first()
                                val gcLeaf = gc.children.isEmpty()
                                val gcH = if (gcLeaf) 102f * leafScale else 112f * leafScale
                                val gcTilt = side * 78f
                                val gcRad = Math.toRadians(gcTilt.toDouble())
                                val gcCos = cos(gcRad).toFloat()
                                val pRad = Math.toRadians(pNode.tiltDeg.toDouble())
                                val pCenterX = pNode.stemX + sin(pRad).toFloat() * (pNode.leafHeight * 0.46f)
                                val pRotBounds = rotatedLeafBounds(pNode.stemX, pNode.stemY, pNode.tiltDeg, pNode.leafHeight)
                                val pOutEdge = if (side < 0) pRotBounds.x else (pRotBounds.x + pRotBounds.w)
                                val spPad = if (pNode.spouses.isNotEmpty()) 76f * leafScale else 0f
                                val gx = (pOutEdge + side * (30f * leafScale + spPad)).coerceIn(82f, POSTER_WIDTH - 82f)
                                val gy = clampSigY(gx, pCenterY - 8f * leafScale)
                                gc.stemX = gx
                                gc.stemY = gy
                                gc.tiltDeg = gcTilt
                                gc.leafHeight = gcH
                                gc.role = if (gcLeaf) LeafRole.TERMINAL_LEAF else LeafRole.ORIGIN_BRANCH
                                clampLeafStemToPoster(gc, MIN_CROWN_Y_CLEARANCE + 90f, trunkGeometry.rootBaseY - 36f)
                                gc.wingSpineY = pCenterY
                                gc.wingBranchSlot = 0
                                gc.wingForkX = pCenterX
                                if (gc.children.size == 1) {
                                    placeSingleLine(gc, gc.stemY - gcCos * gcH * 0.46f)
                                } else if (gc.children.size >= 2) {
                                    val gcCenterX = gc.stemX + sin(gcRad).toFloat() * gcH * 0.46f
                                    placeHorizontalChildren(gc, gc.stemY - gcCos * gcH * 0.46f, gcCenterX)
                                }
                            }
                            placeSingleLine(ch, chCenterY)
                        } else {
                            placeHorizontalChildren(ch, chCenterY, chCenterX)
                        }
                    }
                }
            }

            // Place level-1 wing root centered vertically on `spineY` so ABOVE and BELOW offshoots alternate symmetrically
            val first = item.subtree
            val firstIsTerminal = first.children.isEmpty()
            val firstRole = if (firstIsTerminal) LeafRole.TERMINAL_LEAF else LeafRole.ORIGIN_MAJOR
            val firstH = if (firstIsTerminal) 104f * leafScale else 118f * leafScale
            val firstTilt = if (firstIsTerminal) side * 66f else side * 82f
            val firstRad = Math.toRadians(firstTilt.toDouble())
            val firstCos = cos(firstRad).toFloat()
            val firstStemX = (trunkGeometry.centerX + side * (trunkHalf + max(22f, extraPad) + 84f * leafScale))
                .coerceIn(82f, POSTER_WIDTH - 82f)
            val firstStemY = clampSigY(
                firstStemX,
                if (firstIsTerminal) spineY + 6f * leafScale else spineY,
            )

            first.stemX = firstStemX
            first.stemY = firstStemY
            first.tiltDeg = firstTilt
            first.leafHeight = firstH
            first.role = firstRole
            clampLeafStemToPoster(first, MIN_CROWN_Y_CLEARANCE + 90f, trunkGeometry.rootBaseY - 36f)
            first.wingSpineY = spineY
            first.wingBranchSlot = 0
            first.wingForkX = trunkGeometry.centerX + side * (trunkHalf - 16f)

            if (first.children.isNotEmpty()) {
                val firstOutEdge = if (side < 0) {
                    rotatedLeafBounds(first.stemX, first.stemY, first.tiltDeg, first.leafHeight).x
                } else {
                    rotatedLeafBounds(first.stemX, first.stemY, first.tiltDeg, first.leafHeight).let { it.x + it.w }
                }
                val startEdgeX = if (side < 0) min(first.stemX - 18f * leafScale, firstOutEdge) else max(first.stemX + 18f * leafScale, firstOutEdge)
                placeHorizontalChildren(first, spineY, startEdgeX)
            }
        }
    }

    private fun placeSingleUpperCrownNode(
        node: Measured,
        maxCrownD: Int,
        crownCx: Float,
        crownFloorY: Float,
        crownRx: Float,
        crownRy: Float,
        trunkGeometry: TrunkGeometry,
        leafScale: Float,
    ) {
        val isTerminal = node.children.isEmpty()
        val shortName = shortArabicLeafName(node.person.name)
        val role = when {
            isTerminal -> LeafRole.TERMINAL_LEAF
            node.level == 1 -> LeafRole.ORIGIN_MAJOR
            else -> LeafRole.ORIGIN_BRANCH
        }
        val baseH = when (role) {
            LeafRole.TERMINAL_LEAF -> 104f * leafScale
            LeafRole.ORIGIN_MAJOR -> 120f * leafScale
            LeafRole.ORIGIN_BRANCH -> (if (shortName.length >= 8) 120f else 116f) * leafScale
            else -> 104f * leafScale
        }
        val ang = node.angleCenter.coerceIn(-1.08f, 1.08f)
        val tiltDeg = Math.toDegrees(ang.toDouble()).toFloat().coerceIn(-76f, 76f)

        val rNorm = when {
            maxCrownD <= 1 -> 0.44f
            maxCrownD == 2 -> if (node.level == 1) 0.40f else 0.84f
            else -> 0.30f + 0.64f * ((node.level - 1f) / (maxCrownD - 1f))
        }
        val r = (rNorm + node.radialOffset).coerceIn(0.22f, 1.04f)
        val sx = crownCx + sin(ang) * crownRx * r
        val archCos = Math.pow(cos(ang).coerceAtLeast(0.05f).toDouble(), 0.72).toFloat()
        val sy = crownFloorY - archCos * crownRy * r

        node.stemX = sx
        node.stemY = sy
        node.tiltDeg = tiltDeg
        node.leafHeight = baseH
        node.role = role
        clampLeafStemToPoster(node, MIN_CROWN_Y_CLEARANCE, trunkGeometry.topY - 30f)
    }

    private fun placeUpperCrownSubtree(
        item: WingItem,
        maxCrownD: Int,
        crownCx: Float,
        crownFloorY: Float,
        crownRx: Float,
        crownRy: Float,
        trunkGeometry: TrunkGeometry,
        leafScale: Float,
    ) {
        fun walk(node: Measured) {
            placeSingleUpperCrownNode(node, maxCrownD, crownCx, crownFloorY, crownRx, crownRy, trunkGeometry, leafScale)
            node.children.forEach { walk(it) }
        }
        walk(item.subtree)
    }

    private fun resolveTieredModeBOverlaps(
        allItems: List<WingItem>,
        trunkSpouseCards: List<PersonCard>,
        trunkGeometry: TrunkGeometry,
        hasDesignerSignature: Boolean,
        spec: PosterSpec,
        leafScale: Float,
    ) {
        val allNodes = mutableListOf<Measured>()
        fun collect(n: Measured) {
            allNodes += n
            n.children.forEach { collect(it) }
        }
        allItems.forEach { collect(it.subtree) }
        if (allNodes.isEmpty()) return

        val fixedQuads = trunkSpouseCards.map { cardFootprint(it) }

        fun nodeFootprints(n: Measured): List<LeafFootprint> {
            val selfBox = leafBoxFromStem(n.stemX, n.stemY, n.tiltDeg, n.leafHeight)
            val selfFp = leafFootprint(n.stemX, n.stemY, n.tiltDeg, n.leafHeight)
            if (n.spouses.isEmpty()) return listOf(selfFp)
            val placements = computeSpousePlacements(
                partner = n,
                partnerBox = selfBox,
                spec = spec,
                leafScale = leafScale,
                spH = 88f * leafScale,
                crownFloorLimit = trunkGeometry.rootBaseY - 24f,
            )
            return listOf(selfFp) + placements.map { leafFootprint(it.stemX, it.stemY, it.tiltDeg, it.leafH) }
        }

        for (iter in 0 until 16) {
            val boxesMap = allNodes.map { nodeFootprints(it) }
            var changed = false

            for (i in allNodes.indices) {
                val n = allNodes[i]
                if (boxesMap[i].any { b -> fixedQuads.any { f -> footprintsOverlap(b, f, 2f) } }) {
                    if (n.wingSide != 0) {
                        n.stemX = (n.stemX + n.wingSide * 40f * leafScale).coerceIn(76f, spec.width - 76f)
                    } else {
                        n.stemY = max(MIN_CROWN_Y_CLEARANCE + n.leafHeight + 8f, n.stemY - 38f * leafScale)
                    }
                    changed = true
                }
            }

            for (i in allNodes.indices) {
                for (j in i + 1 until allNodes.size) {
                    if (!boxesMap[i].any { qa -> boxesMap[j].any { qb -> footprintsOverlap(qa, qb, 2f) } }) continue
                    val a = allNodes[i]
                    val b = allNodes[j]
                    val pushB = b.level >= a.level
                    val mover = if (pushB) b else a
                    if (mover.wingSide != 0) {
                        val pushSign = if (pushB) {
                            if (b.stemY >= a.stemY) +1f else -1f
                        } else {
                            if (a.stemY <= b.stemY) -1f else +1f
                        }
                        mover.stemY = (mover.stemY + pushSign * 5f * leafScale).coerceIn(
                            max(MIN_CROWN_Y_CLEARANCE + mover.leafHeight + 8f, mover.wingLaneTop + mover.leafHeight * 0.4f),
                            min(trunkGeometry.rootBaseY - 40f, mover.wingLaneBot + mover.leafHeight * 0.4f),
                        )
                        mover.stemX = (mover.stemX + mover.wingSide * 28f * leafScale).coerceIn(76f, spec.width - 76f)
                        if (hasDesignerSignature && mover.stemX < 440f) {
                            mover.stemY = min(mover.stemY, trunkGeometry.rootBaseY - 225f)
                        }
                    } else {
                        mover.stemX = (mover.stemX + sin(mover.angleCenter) * 32f * leafScale).coerceIn(82f, spec.width - 82f)
                        mover.stemY = (mover.stemY - cos(mover.angleCenter) * 32f * leafScale).coerceIn(
                            MIN_CROWN_Y_CLEARANCE + mover.leafHeight + 8f,
                            trunkGeometry.topY - 32f,
                        )
                    }
                    changed = true
                }
            }
            if (!changed) return
        }
    }

    private fun emitTieredModeBTree(
        item: WingItem,
        trunkGeometry: TrunkGeometry,
        spec: PosterSpec,
        leafScale: Float,
        cards: MutableList<PersonCard>,
        limbs: MutableList<OakLimb>,
        links: MutableList<TreeLink>,
        leafIds: MutableSet<String>,
        crownFork: SharedFork? = null,
    ) {
        val first = item.subtree
        if (item.side == 0) {
            val anchorX = crownFork?.x ?: (trunkGeometry.centerX + sin(first.angleCenter) * (trunkGeometry.topWidth * 0.24f))
            val anchorY = crownFork?.y ?: (trunkGeometry.topY + 4f)
            val rootW = crownFork?.childStartW() ?: 30f
            val (tx, ty) = leafInteriorAnchor(
                first.stemX, first.stemY, first.tiltDeg, first.leafHeight,
                if (first.children.isEmpty()) 0.22f else 0.56f,
            )
            val (sdx, sdy, edx, edy, t0, t1) = computeBranchDirections(
                anchorX, anchorY, tx, ty, 0f, first.tiltDeg, isTrunkRoot = crownFork == null, straighten = first.straighten,
            )
            val isTermTop = first.children.isEmpty()
            val endW = if (isTermTop) 2.0f else max(15f, rootW * 0.72f)
            first.incomingWidth = if (isTermTop) 4.4f else max(15f, rootW * 0.72f)

            limbs += OakLimb(
                waypoints = listOf(
                    BranchWaypoint(anchorX, anchorY, rootW),
                    BranchWaypoint(first.stemX, first.stemY, if (isTermTop) 3.2f else max(endW, rootW * 0.80f)),
                    BranchWaypoint(tx, ty, endW),
                ),
                startDirX = sdx,
                startDirY = sdy,
                endDirX = edx,
                endDirY = edy,
                flare = if (crownFork != null) 1.22f else 1.52f,
                tension0 = t0,
                tension1 = t1,
                softRoot = false,
                parentId = item.plaque.person.id,
                childId = first.person.id,
            )
            links += TreeLink(
                x1 = anchorX,
                y1 = anchorY,
                x2 = first.stemX,
                y2 = first.stemY,
                startLevel = 0,
                targetLevel = 1,
                isLeafLink = first.children.isEmpty(),
                parentId = item.plaque.person.id,
                childId = first.person.id,
            )
            emitSubtreeCardsAndLimbs(first, spec.copy(crownY = trunkGeometry.rootBaseY), leafScale, cards, limbs, links, leafIds)
            return
        }

        // Lateral Wing (side = -1 or +1): seamless horizontal bark bough anchored deeply inside trunk plaque
        val side = item.side.toFloat()
        val trunkHalf = item.plaque.trunkWidthAtY * 0.5f
        val anchorX = trunkGeometry.centerX + side * (trunkHalf - 22f)
        val anchorY = item.plaque.cy

        if (first.children.isEmpty()) {
            first.incomingWidth = 4.6f
            val (tx, ty) = leafInteriorAnchor(first.stemX, first.stemY, first.tiltDeg, first.leafHeight, 0.22f)
            val (edx, edy) = dirFromAngle(first.tiltDeg)
            limbs += OakLimb(
                waypoints = listOf(
                    BranchWaypoint(anchorX, anchorY, 24f),
                    BranchWaypoint(first.stemX, first.stemY, 3.4f),
                    BranchWaypoint(tx, ty, 1.9f),
                ),
                startDirX = side,
                startDirY = 0f,
                endDirX = edx,
                endDirY = edy,
                flare = 1.62f,
                tension0 = 0.44f,
                tension1 = 0.34f,
                softRoot = false,
                parentId = item.plaque.person.id,
                childId = first.person.id,
            )
            links += TreeLink(
                x1 = anchorX,
                y1 = anchorY,
                x2 = first.stemX,
                y2 = first.stemY,
                startLevel = 0,
                targetLevel = 1,
                isLeafLink = true,
                parentId = item.plaque.person.id,
                childId = first.person.id,
            )
            emitHorizontalWingSubtree(first, spec.copy(crownY = trunkGeometry.rootBaseY), leafScale, cards, limbs, links, leafIds)
            return
        }

        // Recompute live fork positions from post-overlap stemXs so the horizontal bough stops cleanly inside the last fork
        val liveForkXs = first.children.map { ch ->
            if (side < 0f) min(first.stemX - 24f * leafScale, ch.stemX + 24f * leafScale)
            else max(first.stemX + 24f * leafScale, ch.stemX - 24f * leafScale)
        }
        val farthestForkX = if (side < 0f) {
            min(first.stemX - 42f * leafScale, liveForkXs.min())
        } else {
            max(first.stemX + 42f * leafScale, liveForkXs.max())
        }
        first.incomingWidth = 16f
        limbs += OakLimb(
            waypoints = listOf(
                BranchWaypoint(anchorX, anchorY, 28f),
                BranchWaypoint(first.stemX, first.wingSpineY, 17.0f),
                BranchWaypoint(farthestForkX, first.wingSpineY, 8.5f),
            ),
            startDirX = side,
            startDirY = 0f,
            endDirX = side,
            endDirY = 0f,
            flare = 1.62f,
            softRoot = false,
            parentId = item.plaque.person.id,
            childId = first.person.id,
        )
        // Cradle stem uniting `first`'s leaf seamlessly behind its midrib onto the horizontal oak bough
        val (ftx, fty) = leafInteriorAnchor(first.stemX, first.stemY, first.tiltDeg, first.leafHeight, 0.52f)
        val (fedx, fedy) = dirFromAngle(first.tiltDeg)
        limbs += OakLimb(
            waypoints = listOf(
                BranchWaypoint(first.stemX - side * 14f * leafScale, first.wingSpineY - 0.5f, 8.0f),
                BranchWaypoint(first.stemX, first.stemY - 0.5f, 6.0f),
                BranchWaypoint(ftx, fty, 4.4f),
            ),
            startDirX = side * 0.99f,
            startDirY = -0.14f,
            endDirX = fedx,
            endDirY = fedy,
            flare = 1.10f,
            tension0 = 0.36f,
            tension1 = 0.32f,
            softRoot = false,
            parentId = first.person.id,
            childId = first.person.id,
        )
        links += TreeLink(
            x1 = anchorX,
            y1 = anchorY,
            x2 = first.stemX,
            y2 = first.stemY,
            startLevel = 0,
            targetLevel = 1,
            isLeafLink = false,
            parentId = item.plaque.person.id,
            childId = first.person.id,
        )
        emitHorizontalWingSubtree(first, spec.copy(crownY = trunkGeometry.rootBaseY), leafScale, cards, limbs, links, leafIds)
    }

    private fun emitHorizontalWingSubtree(
        node: Measured,
        spec: PosterSpec,
        leafScale: Float,
        cards: MutableList<PersonCard>,
        limbs: MutableList<OakLimb>,
        links: MutableList<TreeLink>,
        leafIds: MutableSet<String>,
    ) {
        val box = leafBoxFromStem(node.stemX, node.stemY, node.tiltDeg, node.leafHeight)
        cards += PersonCard(
            person = node.person,
            x = box.x,
            y = box.y,
            width = box.w,
            height = box.h,
            isSpouse = false,
            level = node.level,
            tiltAngle = Math.toRadians(node.tiltDeg.toDouble()).toFloat(),
            role = node.role,
            stemX = node.stemX,
            stemY = node.stemY,
            leafScale = leafScale,
        )
        if (node.role == LeafRole.TERMINAL_LEAF) {
            leafIds += node.person.id
        }
        placeDescendantSpouses(node, box, spec, leafScale, cards, limbs)

        if (node.children.isEmpty()) return
        val side = (if (node.wingSide != 0) node.wingSide else -1).toFloat()

        // If a deeper child has >= 2 sub-children, extend a short horizontal sub-bough from behind its midrib
        if (node.level >= 2 && node.children.size >= 2) {
            val radT = Math.toRadians(node.tiltDeg.toDouble())
            val cosT = cos(radT).toFloat()
            val sinT = sin(radT).toFloat()
            val subSpineY = node.stemY - cosT * node.leafHeight * 0.46f
            val subStartX = node.stemX + sinT * node.leafHeight * 0.46f
            val subForkXs = node.children.map { ch ->
                if (side < 0f) min(subStartX - 18f * leafScale, ch.stemX + 24f * leafScale)
                else max(subStartX + 18f * leafScale, ch.stemX - 24f * leafScale)
            }
            val subEndX = if (side < 0f) subForkXs.min() else subForkXs.max()
            limbs += OakLimb(
                waypoints = listOf(
                    BranchWaypoint(subStartX, subSpineY, 11.0f),
                    BranchWaypoint(subEndX, subSpineY, 6.8f),
                ),
                startDirX = side,
                startDirY = 0f,
                endDirX = side,
                endDirY = 0f,
                flare = 1.12f,
                softRoot = false,
                parentId = node.person.id,
                childId = node.children.first().person.id,
            )
        }

        node.children.forEach { child ->
            val wStart = 9.5f
            val isTerm = child.children.isEmpty()
            val wEnd = if (isTerm) 2.0f else 7.2f
            child.incomingWidth = if (isTerm) 4.4f else 8.2f

            val forkX: Float
            val forkY: Float
            if (child.wingBranchSlot == 0) {
                val (fx, fy) = leafInteriorAnchor(node.stemX, node.stemY, node.tiltDeg, node.leafHeight, 0.50f)
                forkX = fx
                forkY = fy
                val rawDeg = Math.toDegrees(atan2((child.stemX - forkX).toDouble(), (-(child.stemY - forkY)).toDouble())).toFloat()
                child.tiltDeg = if (side < 0f) rawDeg.coerceIn(-86f, -62f) else rawDeg.coerceIn(62f, 86f)
            } else {
                forkY = if (node.level == 1) {
                    node.wingSpineY
                } else {
                    leafInteriorAnchor(node.stemX, node.stemY, node.tiltDeg, node.leafHeight, 0.46f).second
                }
                forkX = if (side < 0f) {
                    min(node.stemX - 24f * leafScale, child.stemX + 24f * leafScale)
                } else {
                    max(node.stemX + 24f * leafScale, child.stemX - 24f * leafScale)
                }
                child.tiltDeg = Math.toDegrees(atan2((child.stemX - forkX).toDouble(), (-(child.stemY - forkY)).toDouble())).toFloat()
                child.wingForkX = forkX
                child.wingSpineY = forkY
            }

            val (tx, ty) = leafInteriorAnchor(child.stemX, child.stemY, child.tiltDeg, child.leafHeight, if (isTerm) 0.22f else 0.54f)
            val (edx, edy) = dirFromAngle(child.tiltDeg)
            val wMid = if (isTerm) 3.2f else 7.6f
            limbs += OakLimb(
                waypoints = listOf(
                    BranchWaypoint(forkX, forkY, wStart),
                    BranchWaypoint(child.stemX, child.stemY, wMid),
                    BranchWaypoint(tx, ty, wEnd),
                ),
                startDirX = edx,
                startDirY = edy,
                endDirX = edx,
                endDirY = edy,
                flare = 1.38f,
                tension0 = 0.42f,
                tension1 = 0.34f,
                softRoot = false,
                parentId = node.person.id,
                childId = child.person.id,
            )
            links += TreeLink(
                x1 = forkX,
                y1 = forkY,
                x2 = child.stemX,
                y2 = child.stemY,
                startLevel = node.level,
                targetLevel = child.level,
                isLeafLink = child.children.isEmpty(),
                parentId = node.person.id,
                childId = child.person.id,
            )
            emitHorizontalWingSubtree(child, spec, leafScale, cards, limbs, links, leafIds)
        }
    }

    private fun emitSubtreeCardsAndLimbs(
        node: Measured,
        spec: PosterSpec,
        leafScale: Float,
        cards: MutableList<PersonCard>,
        limbs: MutableList<OakLimb>,
        links: MutableList<TreeLink>,
        leafIds: MutableSet<String>,
    ) {
        val box = leafBoxFromStem(node.stemX, node.stemY, node.tiltDeg, node.leafHeight)
        cards += PersonCard(
            person = node.person,
            x = box.x,
            y = box.y,
            width = box.w,
            height = box.h,
            isSpouse = false,
            level = node.level,
            tiltAngle = Math.toRadians(node.tiltDeg.toDouble()).toFloat(),
            role = node.role,
            stemX = node.stemX,
            stemY = node.stemY,
            leafScale = leafScale,
        )
        if (node.role == LeafRole.TERMINAL_LEAF) {
            leafIds += node.person.id
        }
        placeDescendantSpouses(node, box, spec, leafScale, cards, limbs)

        val childCount = node.children.size
        val wBase = when (node.level) {
            1 -> max(11f, min(20f, node.incomingWidth * 0.86f))
            else -> max(8f, node.incomingWidth * 0.82f)
        }
        val (midExitX, midExitY) = crownExit(
            stemX = node.stemX,
            stemY = node.stemY,
            tiltDeg = node.tiltDeg,
            leafHeight = node.leafHeight,
        )
        val (pdx, pdy) = dirFromAngle(node.tiltDeg)
        val fork = emitSharedBough(
            limbs = limbs,
            parentId = node.person.id,
            anchorX = midExitX,
            anchorY = midExitY,
            dirX = pdx,
            dirY = pdy,
            children = node.children,
            baseW = wBase * 1.25f,
            maxForkDist = 46f * leafScale,
            rootFlare = 1.30f,
        )
        node.children.forEachIndexed { idx, child ->
            val lateralFrac = if (childCount <= 1) 0f else (idx.toFloat() / (childCount - 1) * 2f - 1f)
            val (rawExitX, rawExitY) = crownExit(
                stemX = node.stemX,
                stemY = node.stemY,
                tiltDeg = node.tiltDeg,
                leafHeight = node.leafHeight,
                lateral = lateralFrac * 15f * leafScale,
            )
            val exitX = fork?.x ?: rawExitX
            val exitY = fork?.y ?: rawExitY
            val isTerm = child.children.isEmpty()
            val wStart = fork?.childStartW() ?: wBase
            val wEnd = if (isTerm) 2.0f else max(9f, wBase * 0.72f)
            child.incomingWidth = if (isTerm) 4.4f else max(9.5f, wBase * 0.74f)

            val (tx, ty) = leafInteriorAnchor(child.stemX, child.stemY, child.tiltDeg, child.leafHeight, if (isTerm) 0.22f else 0.56f)
            val (sdx, sdy, edx, edy, t0, t1) = computeBranchDirections(
                exitX, exitY, tx, ty, node.tiltDeg, child.tiltDeg,
                isTrunkRoot = false,
                straighten = child.straighten,
                parentId = node.person.id,
                childId = child.person.id,
            )

            limbs += OakLimb(
                waypoints = OrganicBranchRouter.organicWaypoints(
                    exitX = exitX,
                    exitY = exitY,
                    stemX = child.stemX,
                    stemY = child.stemY,
                    tipX = tx,
                    tipY = ty,
                    wStart = wStart,
                    wStem = if (isTerm) 2.8f else max(wEnd, wStart * 0.74f),
                    wTip = wEnd,
                    isTrunkRoot = false,
                    parentId = node.person.id,
                    childId = child.person.id,
                ),
                startDirX = sdx,
                startDirY = sdy,
                endDirX = edx,
                endDirY = edy,
                flare = if (fork != null) 1.20f else 1.42f,
                tension0 = t0,
                tension1 = t1,
                parentId = node.person.id,
                childId = child.person.id,
            )
            links += TreeLink(
                x1 = exitX,
                y1 = exitY,
                x2 = child.stemX,
                y2 = child.stemY,
                startLevel = node.level,
                targetLevel = child.level,
                endAngle = child.angleCenter,
                startAngle = child.angleCenter,
                isLeafLink = child.children.isEmpty(),
                parentId = node.person.id,
                childId = child.person.id,
            )
            emitSubtreeCardsAndLimbs(child, spec, leafScale, cards, limbs, links, leafIds)
        }
    }

    private data class BranchCurveParams(
        val sdx: Float,
        val sdy: Float,
        val edx: Float,
        val edy: Float,
        val t0: Float,
        val t1: Float,
    )

    private fun computeBranchDirections(
        exitX: Float,
        exitY: Float,
        targetX: Float,
        targetY: Float,
        parentTiltDeg: Float,
        childTiltDeg: Float,
        isTrunkRoot: Boolean,
        straighten: Float,
        parentId: String? = null,
        childId: String? = null,
    ): BranchCurveParams {
        val c = OrganicBranchRouter.computeOrganicDirections(
            exitX = exitX,
            exitY = exitY,
            targetX = targetX,
            targetY = targetY,
            parentTiltDeg = parentTiltDeg,
            childTiltDeg = childTiltDeg,
            isTrunkRoot = isTrunkRoot,
            parentId = parentId,
            childId = childId,
            straighten = straighten,
        )
        return BranchCurveParams(c.startDirX, c.startDirY, c.endDirX, c.endDirY, c.tension0, c.tension1)
    }

    private data class SharedFork(
        val x: Float,
        val y: Float,
        val ux: Float,
        val uy: Float,
        val baseW: Float,
        val forkW: Float,
        val childCount: Int,
    ) {
        /** Width of each child branch where it splits off the shared bough. */
        fun childStartW(): Float {
            val k = when {
                childCount <= 2 -> 0.86f
                childCount <= 4 -> 0.66f
                else -> 0.54f
            }
            return max(5f, forkW * k)
        }
    }

    /**
     * Siblings share one parent bough (from the trunk shoulder or from behind the parent
     * leaf tip) that splits at a single fork point into smaller child branches, like a
     * real tree fork. Returns null when there is only one child (no fork needed).
     */
    private fun emitSharedBough(
        limbs: MutableList<OakLimb>,
        parentId: String,
        anchorX: Float,
        anchorY: Float,
        dirX: Float,
        dirY: Float,
        children: List<Measured>,
        baseW: Float,
        maxForkDist: Float,
        rootFlare: Float,
    ): SharedFork? {
        if (children.size < 2) return null
        var sx = 0f
        var sy = 0f
        var minD = Float.MAX_VALUE
        children.forEach { c ->
            val dx = c.stemX - anchorX
            val dy = c.stemY - anchorY
            val d = hypot(dx, dy).coerceAtLeast(1f)
            sx += dx / d
            sy += dy / d
            minD = min(minD, d)
        }
        val l = hypot(sx, sy)
        val ux = if (l > 0.15f) sx / l else dirX
        val uy = if (l > 0.15f) sy / l else dirY
        val forkDist = min(maxForkDist, (minD * 0.46f).coerceAtLeast(14f))
        val fx = anchorX + ux * forkDist
        val fy = anchorY + uy * forkDist
        val forkW = (baseW * 0.68f).coerceAtLeast(5f)
        limbs += OakLimb(
            waypoints = listOf(
                BranchWaypoint(anchorX, anchorY, baseW),
                BranchWaypoint(fx, fy, forkW),
            ),
            startDirX = ux,
            startDirY = uy,
            endDirX = ux,
            endDirY = uy,
            flare = rootFlare,
            tension0 = 0.16f,
            tension1 = 0.16f,
            softRoot = false,
            parentId = parentId,
            childId = null,
        )
        return SharedFork(fx, fy, ux, uy, baseW, forkW, children.size)
    }

    private fun clampLeafStemToPoster(
        node: Measured,
        minTopY: Float,
        maxBotY: Float,
        specWidth: Float = POSTER_WIDTH,
    ) {
        val margin = 42f
        val rad = Math.toRadians(node.tiltDeg.toDouble())
        val cosT = cos(rad).toFloat()
        val sinT = sin(rad).toFloat()
        val w = node.leafHeight * 0.66f
        val rotW = hypot(w * cosT, node.leafHeight * sinT)
        val rotH = hypot(w * sinT, node.leafHeight * cosT)
        val centerOffsetX = sinT * (node.leafHeight * 0.46f)
        val centerOffsetY = -cosT * (node.leafHeight * 0.46f)
        val minStemX = margin + rotW * 0.5f - centerOffsetX
        val maxStemX = specWidth - margin - rotW * 0.5f - centerOffsetX
        node.stemX = if (minStemX <= maxStemX) node.stemX.coerceIn(minStemX, maxStemX) else node.stemX.coerceIn(60f, specWidth - 60f)
        val minStemY = minTopY + rotH * 0.5f - centerOffsetY
        val maxStemY = maxBotY - rotH * 0.5f - centerOffsetY
        if (minStemY <= maxStemY) {
            node.stemY = node.stemY.coerceIn(minStemY, maxStemY)
        }
    }

    /**
     * Aligns every crown node's central midrib (`tiltDeg`) top-down with the arrival
     * chord from its parent's branch exit so branch curves enter the petiole with zero kink.
     */
    private fun alignCrownLeafTilts(
        roots: List<Measured>,
        trunkGeometry: TrunkGeometry,
        leafScale: Float,
    ) {
        fun walk(node: Measured) {
            val childCount = node.children.size
            node.children.forEachIndexed { idx, child ->
                val (exitX, exitY) = if (node.level == 0) {
                    if (child.wingSide == 0 && trunkGeometry.hasLowerSideBranches) {
                        val ax = trunkGeometry.centerX + sin(child.angleCenter) * (trunkGeometry.topWidth * 0.24f)
                        val ay = trunkGeometry.topY + 4f
                        ax to ay
                    } else {
                        val frac = if (childCount <= 1) 0f else (idx.toFloat() / (childCount - 1) * 2f - 1f)
                        val ax = trunkGeometry.centerX + frac * (trunkGeometry.topWidth * 0.28f)
                        val ay = trunkGeometry.topY + 4f + abs(frac) * 10f
                        ax to ay
                    }
                } else {
                    val latFrac = if (childCount <= 1) 0f else (idx.toFloat() / (childCount - 1) * 2f - 1f)
                    crownExit(node.stemX, node.stemY, node.tiltDeg, node.leafHeight, latFrac * 15f * leafScale)
                }
                val chordDeg = Math.toDegrees(
                    atan2((child.stemX - exitX).toDouble(), (-(child.stemY - exitY)).toDouble()),
                ).toFloat()
                child.tiltDeg = chordDeg.coerceIn(-82f, 82f)
                walk(child)
            }
        }
        roots.forEach { walk(it) }
    }

    private data class SpousePlacement(
        val spouse: Person,
        val anchorX: Float,
        val anchorY: Float,
        val stemX: Float,
        val stemY: Float,
        val tiltDeg: Float,
        val tiltRad: Float,
        val leafH: Float,
        val box: Quad,
        val rotBounds: Quad,
        val putRight: Boolean,
        val tier: Int,
    )

    private fun computeSpousePlacements(
        partner: Measured,
        partnerBox: Quad,
        spec: PosterSpec,
        leafScale: Float,
        spH: Float = 84f * leafScale,
        crownFloorLimit: Float = spec.crownY - 24f,
    ): List<SpousePlacement> {
        if (partner.spouses.isEmpty()) return emptyList()
        val partnerFp = leafFootprint(partner.stemX, partner.stemY, partner.tiltDeg, partner.leafHeight)
        val placedFps = mutableListOf(partnerFp)
        val partnerHanging = abs(partner.tiltDeg) > 95f
        val isHorizontalWing = partner.wingSide != 0 && abs(partner.tiltDeg) in 65f..95f
        val results = mutableListOf<SpousePlacement>()

        val firstRightPref = if (partner.wingSide != 0) (partner.wingSide > 0) else (partner.angleCenter >= -0.05f)
        partner.spouses.forEachIndexed { idx, sp ->
            var putRight = if (idx % 2 == 0) firstRightPref else !firstRightPref
            if (!putRight && partner.stemX < 155f) putRight = true
            if (putRight && partner.stemX > spec.width - 155f) putRight = false
            val tier = idx / 2

            val (anchorX, anchorY) = if (isHorizontalWing) {
                leafInteriorAnchor(partner.stemX, partner.stemY, partner.tiltDeg, partner.leafHeight, 0.50f)
            } else {
                leafInteriorAnchor(partner.stemX, partner.stemY, partner.tiltDeg, partner.leafHeight, 0.14f)
            }

            val spTiltDeg = when {
                isHorizontalWing -> {
                    (partner.wingSide * (76f + tier * 8f).coerceAtMost(84f))
                }
                partnerHanging -> {
                    val sign = if (partner.tiltDeg >= 0f) 1f else -1f
                    val delta = if (putRight) -(34f + tier * 14f) else (34f + tier * 14f)
                    (partner.tiltDeg + delta).let { raw ->
                        if (sign > 0f) raw.coerceIn(104f, 166f) else raw.coerceIn(-166f, -104f)
                    }
                }
                else -> {
                    val forkOffset = 48f + tier * 12f
                    if (putRight) (partner.tiltDeg + forkOffset).coerceIn(56f, 80f)
                    else (partner.tiltDeg - forkOffset).coerceIn(-80f, -56f)
                }
            }
            val spTiltRad = Math.toRadians(spTiltDeg.toDouble()).toFloat()
            val (rdx, rdy) = dirFromAngle(spTiltDeg)

            var dist = 20f * leafScale
            var spStemX = anchorX + rdx * dist
            var spStemY = anchorY + rdy * dist
            while (dist <= 180f * leafScale) {
                val candX = anchorX + rdx * dist
                val candY = (anchorY + rdy * dist).coerceAtMost(crownFloorLimit)
                val candFp = leafFootprint(candX, candY, spTiltDeg, spH)
                if (placedFps.none { footprintsOverlap(candFp, it, max(2.8f, 3.0f * leafScale)) }) {
                    spStemX = candX
                    spStemY = candY
                    break
                }
                spStemX = candX
                spStemY = candY
                dist += 3f * leafScale
            }
            spStemX = spStemX.coerceIn(48f, spec.width - 48f)

            val spBox = leafBoxFromStem(spStemX, spStemY, spTiltDeg, spH)
            val spRot = rotatedLeafBounds(spStemX, spStemY, spTiltDeg, spH)
            placedFps += LeafFootprint(spBox, spRot)
            results += SpousePlacement(sp, anchorX, anchorY, spStemX, spStemY, spTiltDeg, spTiltRad, spH, spBox, spRot, putRight, tier)
        }
        return results
    }

    /** Number of people a subtree carries: its own leaf plus every descendant leaf and spouse. */
    private fun angularWeight(node: Measured): Float {
        var w = 1f + node.spouses.size * 0.65f
        node.children.forEach { w += angularWeight(it) }
        return w
    }

    private fun assignAngles(node: Measured) {
        if (node.children.isEmpty()) return
        val span = node.angleEnd - node.angleStart
        // Give every child the share of the crown arc that matches the number of
        // leaves it carries. A big branch then spreads its leaves evenly over a
        // big slice, so leaf density is the same everywhere in the crown.
        val weights = node.children.map { angularWeight(it).coerceAtLeast(0.5f) }
        val totalW = weights.sum().coerceAtLeast(0.001f)
        var cursor = node.angleStart
        node.children.forEachIndexed { i, child ->
            val childSpan = span * (weights[i] / totalW)
            child.angleStart = cursor
            child.angleEnd = cursor + childSpan
            child.angleCenter = cursor + childSpan / 2f
            child.radialOffset = 0f
            child.straighten = 0f
            cursor += childSpan
            assignAngles(child)
        }
    }

    private fun collectNodesByLevel(node: Measured, out: MutableMap<Int, MutableList<Measured>>) {
        if (node.level >= 1) {
            out.getOrPut(node.level) { mutableListOf() }.add(node)
        }
        node.children.forEach { collectNodesByLevel(it, out) }
    }

    /**
     * Redistributes the arc of every generation so its leaves sit at equal angles
     * across the full crown. Subtree order is kept, so leaves of one family stay
     * together, but no ring is left half empty.
     */
    private fun spreadLevelsEvenly(root: Measured) {
        val byLevel = mutableMapOf<Int, MutableList<Measured>>()
        collectNodesByLevel(root, byLevel)
        val span = CANOPY_HALF_ANGLE * 2f
        byLevel.forEach { (_, nodes) ->
            if (nodes.isEmpty()) return@forEach
            val ordered = nodes.sortedBy { it.angleCenter }
            val step = span / ordered.size
            ordered.forEachIndexed { i, node ->
                val center = -CANOPY_HALF_ANGLE + step * (i + 0.5f)
                node.angleCenter = center
                node.angleStart = center - step * 0.5f
                node.angleEnd = center + step * 0.5f
            }
        }
    }

    private fun assignRadialStaggers(
        root: Measured,
        maxLevel: Int,
        spec: PosterSpec,
        leafScale: Float,
    ) {
        if (maxLevel < 1) return
        val byLevel = mutableMapOf<Int, MutableList<Measured>>()
        collectNodesByLevel(root, byLevel)

        for (level in 1..maxLevel) {
            val row = byLevel[level]?.sortedBy { it.angleCenter }.orEmpty()
            if (row.size <= 1) continue

            val rBase = ringRadiusNorm(level, maxLevel)
            val prevR = if (level == 1) 0.16f else ringRadiusNorm(level - 1, maxLevel)
            val nextR = if (level == maxLevel) 1.04f else ringRadiusNorm(level + 1, maxLevel)
            val inBudget = ((rBase - prevR) * 0.34f).coerceAtLeast(0f)
            val outBudget = if (level == maxLevel) {
                (nextR - rBase).coerceAtLeast(0.14f)
            } else {
                ((nextR - rBase) * 0.34f).coerceAtLeast(0f)
            }

            var maxCrowd = 0f
            for (i in 0 until row.lastIndex) {
                val a = row[i]
                val b = row[i + 1]
                val (ax, ay) = ringPoint(spec, a.angleCenter.coerceIn(-CANOPY_HALF_ANGLE, CANOPY_HALF_ANGLE), level, maxLevel)
                val (bx, by) = ringPoint(spec, b.angleCenter.coerceIn(-CANOPY_HALF_ANGLE, CANOPY_HALF_ANGLE), level, maxLevel)
                val aW = (112f * 0.66f + a.spouses.size * 92f * 0.66f) * leafScale
                val bW = (112f * 0.66f + b.spouses.size * 92f * 0.66f) * leafScale
                val req = (aW + bW) * 0.54f + 8f
                val dist = hypot(bx - ax, by - ay).coerceAtLeast(1f)
                maxCrowd = max(maxCrowd, req / dist)
            }

            val rowFps = row.map { trialFootprintsForNode(it, maxLevel, spec, leafScale) }
            var hasRowCollision = false
            outer@ for (i in row.indices) {
                for (j in i + 1 until row.size) {
                    if (rowFps[i].any { qa -> rowFps[j].any { qb -> footprintsOverlap(qa, qb, 2f) } }) {
                        hasRowCollision = true
                        break@outer
                    }
                }
            }

            if (!hasRowCollision) {
                // Even when the row fits, spread every generation across the depth of
                // its crown band instead of parking all leaves on one thin ring. This
                // fills the whole crown area and leaves room for curved branch paths.
                row.forEachIndexed { idx, node ->
                    node.radialOffset = when (idx % 3) {
                        0 -> -min(inBudget, 0.055f)
                        1 -> min(outBudget, 0.065f)
                        else -> min(outBudget * 0.25f, 0.012f)
                    }
                }
            } else {
                val cappedIn = min(inBudget, 0.055f)
                if (maxCrowd <= 1.65f) {
                    row.forEachIndexed { idx, node ->
                        // Keep branching origin nodes strictly on/above the ring so trunk limbs never cross them
                        node.radialOffset = if (node.children.isNotEmpty()) {
                            if (idx % 2 == 0) 0f else min(outBudget, 0.075f)
                        } else {
                            if (idx % 2 == 0) -cappedIn else min(outBudget, 0.115f)
                        }
                    }
                } else {
                    row.forEachIndexed { idx, node ->
                        node.radialOffset = if (node.children.isNotEmpty()) {
                            when (idx % 3) {
                                0 -> -min(inBudget, 0.048f)
                                1 -> min(outBudget, 0.135f)
                                else -> min(outBudget * 0.45f, 0.045f)
                            }
                        } else {
                            when (idx % 3) {
                                0 -> -cappedIn
                                1 -> min(outBudget, 0.145f)
                                else -> min(outBudget * 0.35f, 0.035f)
                            }
                        }
                    }
                }
            }
        }
        enforceMonotonicParentOrder(root, maxLevel)
    }

    private fun enforceMonotonicParentOrder(node: Measured, maxLevel: Int) {
        val parentR = if (node.level == 0) 0.12f else (ringRadiusNorm(node.level, maxLevel) + node.radialOffset)
        node.children.forEach { child ->
            val minChildR = parentR + 0.13f
            val curChildR = ringRadiusNorm(child.level, maxLevel) + child.radialOffset
            if (curChildR < minChildR) {
                child.radialOffset = (minChildR.coerceAtMost(1.06f)) - ringRadiusNorm(child.level, maxLevel)
            }
            enforceMonotonicParentOrder(child, maxLevel)
        }
    }

    private fun trialFootprintsForNode(
        node: Measured,
        maxLevel: Int,
        spec: PosterSpec,
        leafScale: Float,
    ): List<LeafFootprint> {
        placeNodeGeometry(node, maxLevel, spec, leafScale)
        val selfBox = leafBoxFromStem(node.stemX, node.stemY, node.tiltDeg, node.leafHeight)
        val selfFp = leafFootprint(node.stemX, node.stemY, node.tiltDeg, node.leafHeight)
        if (node.spouses.isEmpty()) return listOf(selfFp)
        val placements = computeSpousePlacements(node, selfBox, spec, leafScale)
        return listOf(selfFp) + placements.map { leafFootprint(it.stemX, it.stemY, it.tiltDeg, it.leafH) }
    }

    private fun boxesOverlap(a: Quad, b: Quad, padding: Float): Boolean =
        a.x - padding < b.x + b.w && b.x - padding < a.x + a.w &&
            a.y - padding < b.y + b.h && b.y - padding < a.y + a.h

    private fun resolveModeAOverlaps(
        root: Measured,
        trunkAndSpouseCards: List<PersonCard>,
        maxLevel: Int,
        spec: PosterSpec,
        leafScale: Float,
        trunkGeometry: TrunkGeometry,
    ) {
        val nodes = mutableListOf<Measured>()
        val parentOf = mutableMapOf<String, Measured>()
        fun collect(n: Measured) {
            if (n.level >= 1) nodes += n
            n.children.forEach { ch ->
                parentOf[ch.person.id] = n
                collect(ch)
            }
        }
        collect(root)
        if (nodes.isEmpty()) return

        val rootQuads = trunkAndSpouseCards.map { cardFootprint(it) }

        repeat(12) {
            nodes.forEach { placeNodeGeometry(it, maxLevel, spec, leafScale) }
            alignCrownLeafTilts(listOf(root), trunkGeometry, leafScale)
            val ordered = nodes.sortedWith(compareBy({ it.level }, { it.angleCenter }))
            val nodeBoxes = ordered.map { n ->
                val selfBox = leafBoxFromStem(n.stemX, n.stemY, n.tiltDeg, n.leafHeight)
                val selfFp = leafFootprint(n.stemX, n.stemY, n.tiltDeg, n.leafHeight)
                if (n.spouses.isEmpty()) {
                    listOf(selfFp)
                } else {
                    listOf(selfFp) + computeSpousePlacements(n, selfBox, spec, leafScale)
                        .map { leafFootprint(it.stemX, it.stemY, it.tiltDeg, it.leafH) }
                }
            }
            var changed = false

            for (i in ordered.indices) {
                val n = ordered[i]
                val boxes = nodeBoxes[i]
                if (boxes.any { b -> rootQuads.any { r -> footprintsOverlap(b, r, 2f) } }) {
                    val baseR = ringRadiusNorm(n.level, maxLevel)
                    if (baseR + n.radialOffset + 0.055f <= 1.05f) {
                        n.radialOffset += 0.055f
                        changed = true
                    }
                }
            }

            for (i in ordered.indices) {
                for (j in i + 1 until ordered.size) {
                    val a = ordered[i]
                    val b = ordered[j]
                    val collides = nodeBoxes[i].any { qa -> nodeBoxes[j].any { qb -> footprintsOverlap(qa, qb, 2f) } }
                    if (!collides) continue

                    val pushB = when {
                        a.children.isEmpty() != b.children.isEmpty() -> b.children.isEmpty()
                        a.level != b.level -> b.level > a.level
                        else -> abs(b.angleCenter) >= abs(a.angleCenter)
                    }
                    val primary = if (pushB) b else a
                    val secondary = if (pushB) a else b
                    val pBaseR = ringRadiusNorm(primary.level, maxLevel)
                    val pCurR = pBaseR + primary.radialOffset
                    if (pCurR + 0.048f <= 1.05f && primary.stemY - primary.leafHeight - 2f > MIN_CROWN_Y_CLEARANCE + 24f) {
                        primary.radialOffset += 0.048f
                        changed = true
                    } else {
                        val secParent = parentOf[secondary.person.id]
                        val secParentR = if (secParent == null || secParent.level == 0) {
                            0.14f
                        } else {
                            ringRadiusNorm(secParent.level, maxLevel) + secParent.radialOffset
                        }
                        val sBaseR = ringRadiusNorm(secondary.level, maxLevel)
                        val sCurR = sBaseR + secondary.radialOffset
                        if (sCurR - 0.035f >= secParentR + 0.09f) {
                            secondary.radialOffset -= 0.035f
                            changed = true
                        }
                    }
                }
            }

            enforceMonotonicParentOrder(root, maxLevel)
            if (!changed) return
        }
    }

    private fun segmentIntersectsQuad(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        q: Quad,
        inset: Float,
    ): Boolean {
        val left = q.x + inset
        val right = q.x + q.w - inset
        val top = q.y + inset
        val bottom = q.y + q.h - inset
        if (left >= right || top >= bottom) return false

        val dx = bx - ax
        val dy = by - ay
        var t0 = 0f
        var t1 = 1f
        val p = floatArrayOf(-dx, dx, -dy, dy)
        val r = floatArrayOf(ax - left, right - ax, ay - top, bottom - ay)
        for (i in 0 until 4) {
            val pi = p[i]
            val ri = r[i]
            if (abs(pi) < 1e-6f) {
                if (ri < 0f) return false
            } else {
                val u = ri / pi
                if (pi < 0f) {
                    if (u > t1) return false
                    if (u > t0) t0 = u
                } else {
                    if (u < t0) return false
                    if (u < t1) t1 = u
                }
            }
        }
        return t0 <= t1
    }

    private fun segmentsIntersect(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        cx: Float,
        cy: Float,
        dx: Float,
        dy: Float,
    ): Boolean {
        fun orient(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float): Float =
            (qx - px) * (ry - py) - (qy - py) * (rx - px)

        val d1 = orient(cx, cy, dx, dy, ax, ay)
        val d2 = orient(cx, cy, dx, dy, bx, by)
        val d3 = orient(ax, ay, bx, by, cx, cy)
        val d4 = orient(ax, ay, bx, by, dx, dy)
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
    }

    private fun shiftSubtreeAngle(node: Measured, delta: Float) {
        if (abs(delta) < 1e-4f) return
        node.angleCenter = (node.angleCenter + delta).coerceIn(-CANOPY_HALF_ANGLE, CANOPY_HALF_ANGLE)
        node.children.forEach { shiftSubtreeAngle(it, delta * 0.72f) }
    }

    private fun resolveCrownBranchIntersections(
        roots: List<Measured>,
        trunkGeometry: TrunkGeometry,
        trunkAndSpouseCards: List<PersonCard>,
        crownCx: Float,
        crownFloorY: Float,
        crownRx: Float,
        crownRy: Float,
        maxLevel: Int,
        spec: PosterSpec,
        leafScale: Float,
        placeNodeFn: (Measured) -> Unit,
        afterPlaceFn: () -> Unit = {},
    ): Boolean {
        val allNodes = mutableListOf<Measured>()
        val parentOf = mutableMapOf<String, Measured>()
        fun collect(n: Measured) {
            if (n.level >= 1) allNodes += n
            n.children.forEach { ch ->
                parentOf[ch.person.id] = n
                collect(ch)
            }
        }
        roots.forEach { collect(it) }
        if (allNodes.size < 2) return false

        val trunkQuads = trunkAndSpouseCards.map { cardFootprint(it) }

        data class SampledEdge(
            val parent: Measured,
            val child: Measured,
            val samples: List<LimbSample>,
        )

        var didModify = false
        for (iter in 0 until 16) {
            if (iter > 0) {
                allNodes.forEach { placeNodeFn(it) }
                afterPlaceFn()
            }

            val selfBoxById = allNodes.associate { n ->
                n.person.id to rotatedLeafBounds(n.stemX, n.stemY, n.tiltDeg, n.leafHeight)
            }
            val spouseBoxesById = allNodes.associate { n ->
                val selfUnrot = leafBoxFromStem(n.stemX, n.stemY, n.tiltDeg, n.leafHeight)
                n.person.id to computeSpousePlacements(n, selfUnrot, spec, leafScale).map { it.rotBounds }
            }

            // Build sampled candidate limbs matching emit logic
            val edges = mutableListOf<SampledEdge>()
            fun collectEdges(p: Measured) {
                val cCount = p.children.size
                p.children.forEachIndexed { idx, c ->
                    val latFrac = if (cCount <= 1) 0f else (idx.toFloat() / (cCount - 1) * 2f - 1f)
                    val (exitX, exitY) = if (p.level == 0) {
                        val ax = if (c.wingSide == 0 && trunkGeometry.hasLowerSideBranches) {
                            trunkGeometry.centerX + sin(c.angleCenter) * (trunkGeometry.topWidth * 0.24f)
                        } else {
                            trunkGeometry.centerX + latFrac * (trunkGeometry.topWidth * 0.28f)
                        }
                        val ay = if (c.wingSide == 0 && trunkGeometry.hasLowerSideBranches) {
                            trunkGeometry.topY + 4f
                        } else {
                            trunkGeometry.topY + 4f + abs(latFrac) * 10f
                        }
                        ax to ay
                    } else {
                        crownExit(p.stemX, p.stemY, p.tiltDeg, p.leafHeight, latFrac * 15f * leafScale)
                    }
                    val (tx, ty) = leafInteriorAnchor(
                        c.stemX, c.stemY, c.tiltDeg, c.leafHeight,
                        if (c.children.isEmpty()) 0.22f else 0.56f,
                    )
                    val isTermEdge = c.children.isEmpty()
                    val (sdx, sdy, edx, edy, t0, t1) = computeBranchDirections(
                        exitX, exitY, tx, ty,
                        if (p.level == 0) 0f else p.tiltDeg,
                        c.tiltDeg,
                        isTrunkRoot = p.level == 0,
                        straighten = c.straighten,
                    )
                    val wStem = if (isTermEdge) 2.4f else 6.0f
                    val waypoints = if (!trunkGeometry.hasLowerSideBranches && p.level >= 1) {
                        crownLimbWaypoints(spec, exitX, exitY, c.stemX, c.stemY, tx, ty, 12f, wStem, 3f)
                    } else {
                        listOf(
                            BranchWaypoint(exitX, exitY, 12f),
                            BranchWaypoint(c.stemX, c.stemY, wStem),
                            BranchWaypoint(tx, ty, 3f),
                        )
                    }
                    val limb = OakLimb(
                        waypoints = waypoints,
                        startDirX = sdx, startDirY = sdy,
                        endDirX = edx, endDirY = edy,
                        tension0 = t0, tension1 = t1,
                    )
                    edges += SampledEdge(p, c, CanopyFoliage.sampleLimb(limb, stepsPerSeg = 10))
                    collectEdges(c)
                }
            }
            roots.forEach { collectEdges(it) }

            var changed = false
            val leafInset = 6.5f * leafScale

            // 1. Prevent any branch from cutting behind an unrelated leaf card OR spouse card
            for (edge in edges) {
                val p = edge.parent
                val c = edge.child
                val smp = edge.samples
                if (smp.size < 2) continue
                for (o in allNodes) {
                    if (o === c) continue
                    if (o !== p) {
                        val oBox = selfBoxById[o.person.id]!!
                        var hitsSelf = false
                        for (si in 0 until smp.lastIndex) {
                            if (segmentIntersectsQuad(smp[si].x, smp[si].y, smp[si + 1].x, smp[si + 1].y, oBox, leafInset)) {
                                hitsSelf = true
                                break
                            }
                        }
                        if (hitsSelf) {
                            c.straighten = min(1f, c.straighten + 0.45f)
                            val pushDir = if (c.angleCenter >= o.angleCenter) +1f else -1f
                            if (o.level <= c.level) {
                                shiftSubtreeAngle(o, -pushDir * 0.048f)
                                shiftSubtreeAngle(c, pushDir * 0.045f)
                                val oDist = hypot(o.stemX - crownCx, crownFloorY - o.stemY)
                                val cDist = hypot(c.stemX - crownCx, crownFloorY - c.stemY)
                                if (o.level == c.level && oDist < cDist && o.radialOffset < 0.03f) {
                                    o.radialOffset += 0.035f
                                }
                            } else {
                                shiftSubtreeAngle(o, -pushDir * 0.04f)
                                shiftSubtreeAngle(c, pushDir * 0.035f)
                            }
                            changed = true
                        }
                    }

                    if (allNodes.size < 28) {
                        for (spBox in spouseBoxesById[o.person.id].orEmpty()) {
                            var hitsSpouse = false
                            for (si in 0 until smp.lastIndex) {
                                if (segmentIntersectsQuad(smp[si].x, smp[si].y, smp[si + 1].x, smp[si + 1].y, spBox, leafInset)) {
                                    hitsSpouse = true
                                    break
                                }
                            }
                            if (!hitsSpouse) continue
                            c.straighten = min(1f, c.straighten + 0.45f)
                            if (o === p) {
                                val spCenterX = spBox.x + spBox.w * 0.5f
                                val awayDir = if (spCenterX >= p.stemX) -1f else +1f
                                shiftSubtreeAngle(c, awayDir * 0.055f)
                            } else {
                                val pushDir = if (c.angleCenter >= o.angleCenter) +1f else -1f
                                shiftSubtreeAngle(o, -pushDir * 0.045f)
                                shiftSubtreeAngle(c, pushDir * 0.045f)
                            }
                            changed = true
                        }
                    }
                }
            }

            // 2. Prevent any two limbs from crossing each other outside a shared leaf node
            for (i in edges.indices) {
                val e1 = edges[i]
                val s1 = e1.samples
                if (s1.size < 2) continue
                for (j in i + 1 until edges.size) {
                    val e2 = edges[j]
                    val s2 = e2.samples
                    if (s2.size < 2) continue
                    val sharedNode: Measured? = when {
                        e1.parent === e2.parent && e1.parent.level >= 1 -> e1.parent
                        e1.child === e2.parent -> e1.child
                        e2.child === e1.parent -> e2.child
                        else -> null
                    }
                    val sharedBox = sharedNode?.let { selfBoxById[it.person.id] }
                    val isTrunkSiblings = e1.parent.level == 0 && e2.parent.level == 0

                    var crossed = false
                    outer@ for (a in 0 until s1.lastIndex) {
                        if (isTrunkSiblings && a == 0) continue
                        for (b in 0 until s2.lastIndex) {
                            if (isTrunkSiblings && b == 0) continue
                            val mx = (s1[a].x + s1[a + 1].x) * 0.5f
                            val my = (s1[a].y + s1[a + 1].y) * 0.5f
                            if (sharedBox != null &&
                                mx in (sharedBox.x - 4f)..(sharedBox.x + sharedBox.w + 4f) &&
                                my in (sharedBox.y - 4f)..(sharedBox.y + sharedBox.h + 4f)
                            ) {
                                continue
                            }
                            if (segmentsIntersect(
                                    s1[a].x, s1[a].y, s1[a + 1].x, s1[a + 1].y,
                                    s2[b].x, s2[b].y, s2[b + 1].x, s2[b + 1].y,
                                )
                            ) {
                                crossed = true
                                break@outer
                            }
                        }
                    }
                    if (!crossed) continue

                    e1.child.straighten = min(1f, e1.child.straighten + 0.5f)
                    e2.child.straighten = min(1f, e2.child.straighten + 0.5f)
                    if (e1.parent === e2.parent) {
                        val sign = if (e1.child.angleCenter <= e2.child.angleCenter) -1f else +1f
                        shiftSubtreeAngle(e1.child, sign * 0.045f)
                        shiftSubtreeAngle(e2.child, -sign * 0.045f)
                    } else {
                        if (e1.parent.level >= 1) {
                            shiftSubtreeAngle(e1.child, (e1.parent.angleCenter - e1.child.angleCenter) * 0.25f)
                        }
                        if (e2.parent.level >= 1) {
                            shiftSubtreeAngle(e2.child, (e2.parent.angleCenter - e2.child.angleCenter) * 0.25f)
                        }
                    }
                    changed = true
                }
            }

            if (!changed) break
            didModify = true

            // Quick card non-overlap guard after angle nudges
            allNodes.forEach { placeNodeFn(it) }
            afterPlaceFn()
            val ordered = allNodes.sortedWith(compareBy({ it.level }, { it.angleCenter }))
            val curBoxes = ordered.map { n ->
                val selfUnrot = leafBoxFromStem(n.stemX, n.stemY, n.tiltDeg, n.leafHeight)
                val selfFp = leafFootprint(n.stemX, n.stemY, n.tiltDeg, n.leafHeight)
                listOf(selfFp) + computeSpousePlacements(n, selfUnrot, spec, leafScale)
                    .map { leafFootprint(it.stemX, it.stemY, it.tiltDeg, it.leafH) }
            }
            for (i in ordered.indices) {
                if (curBoxes[i].any { b -> trunkQuads.any { r -> footprintsOverlap(b, r, 2f) } }) {
                    val baseR = ringRadiusNorm(ordered[i].level, maxLevel)
                    if (baseR + ordered[i].radialOffset + 0.04f <= 1.05f) {
                        ordered[i].radialOffset += 0.04f
                    }
                }
                for (j in i + 1 until ordered.size) {
                    if (curBoxes[i].any { qa -> curBoxes[j].any { qb -> footprintsOverlap(qa, qb, 2f) } }) {
                        val a = ordered[i]
                        val b = ordered[j]
                        if (a.level == b.level) {
                            val sepSign = if (a.angleCenter <= b.angleCenter) -1f else +1f
                            shiftSubtreeAngle(a, sepSign * 0.025f)
                            shiftSubtreeAngle(b, -sepSign * 0.025f)
                        } else {
                            val higher = if (b.level > a.level) b else a
                            if (ringRadiusNorm(higher.level, maxLevel) + higher.radialOffset + 0.04f <= 1.06f) {
                                higher.radialOffset += 0.04f
                            }
                        }
                    }
                }
            }
            roots.forEach { enforceMonotonicParentOrder(it, maxLevel) }
        }
        if (didModify) {
            allNodes.forEach { placeNodeFn(it) }
            afterPlaceFn()
        }
        return didModify
    }

    private fun measure(
        tree: FamilyTree,
        person: Person,
        level: Int,
        visited: MutableSet<String>,
    ): Measured {
        visited.add(person.id)
        val spouses = TreeOps.spousesOf(tree, person.id)
            .filter { it.id != person.id && visited.add(it.id) }

        val node = Measured(person, spouses, level)
        val rawChildren = TreeOps.childrenOf(tree, person.id)
            .filter { it.id != person.id && it.id !in visited }
            .mapNotNull { child ->
                if (child.id in visited) null else measure(tree, child, level + 1, visited)
            }

        node.children = rawChildren

        val spouseWeight = spouses.size * 1.25f
        val ownWeight = 1.20f + spouseWeight
        val childrenWeight = node.children.sumOf { it.weight.toDouble() }.toFloat()
        node.weight = when {
            node.children.isEmpty() -> ownWeight
            else -> max(ownWeight, childrenWeight + spouseWeight * 0.65f)
        }
        return node
    }

    private fun balanceRootChildren(children: List<Measured>): List<Measured> {
        if (children.size <= 2) return children
        val sorted = children.sortedByDescending { it.weight }
        val leftSide = mutableListOf<Measured>()
        val rightSide = mutableListOf<Measured>()
        var leftW = 0f
        var rightW = 0f
        sorted.forEach { child ->
            if (leftW <= rightW) {
                leftSide.add(0, child)
                leftW += child.weight
            } else {
                rightSide.add(child)
                rightW += child.weight
            }
        }
        return leftSide + rightSide
    }

    private fun maxLevelOf(node: Measured): Int =
        node.children.maxOfOrNull { maxLevelOf(it) } ?: node.level

    private fun placeTrunkSpouses(
        slot: TrunkSlotData,
        plaque: TrunkPlaque,
        trunkGeometry: TrunkGeometry,
        preferredFirstSide: Int,
        leafScale: Float,
        cards: MutableList<PersonCard>,
        limbs: MutableList<OakLimb>,
        links: MutableList<TreeLink>,
    ) {
        if (slot.spouses.isEmpty()) return
        val spH = 88f * leafScale
        val spW = spH * 0.66f
        val trunkHalfW = plaque.trunkWidthAtY * 0.5f
        val trunkLeftEdge = trunkGeometry.centerX - trunkHalfW
        val trunkRightEdge = trunkGeometry.centerX + trunkHalfW

        slot.spouses.forEachIndexed { idx, spouse ->
            val onRight = if (preferredFirstSide >= 0) (idx % 2 == 0) else (idx % 2 == 1)
            val tier = idx / 2
            val tiltDeg = if (onRight) 46f + tier * 8f else -46f - tier * 8f
            val spTiltRad = Math.toRadians(tiltDeg.toDouble()).toFloat()
            val rotW = hypot(spW * cos(spTiltRad), spH * sin(spTiltRad))
            val desiredCenterX = if (onRight) {
                trunkRightEdge + 18f + rotW * 0.5f + tier * (rotW + 10f)
            } else {
                trunkLeftEdge - 18f - rotW * 0.5f - tier * (rotW + 10f)
            }
            val tipX = desiredCenterX - sin(spTiltRad) * (spH * 0.46f)
            val tipY = max(trunkGeometry.topY + 8f, plaque.cy - 2f * leafScale + tier * 8f)
            val anchorX = if (onRight) {
                plaque.cx + plaque.width * 0.5f - 3f
            } else {
                plaque.cx - plaque.width * 0.5f + 3f
            }
            val anchorY = plaque.cy

            val box = leafBoxFromStem(tipX, tipY, tiltDeg, spH)
            cards += PersonCard(
                person = spouse,
                x = box.x,
                y = box.y,
                width = box.w,
                height = box.h,
                isSpouse = true,
                level = plaque.indexFromBottom,
                tiltAngle = spTiltRad,
                role = LeafRole.COMPANION_SPOUSE,
                stemX = tipX,
                stemY = tipY,
                leafScale = leafScale,
            )
            val spTip = leafInteriorAnchor(tipX, tipY, tiltDeg, spH, 0.20f)
            val (sdx, sdy) = dirFromAngle(if (onRight) 82f else -82f)
            val (edx, edy) = dirFromAngle(tiltDeg)
            limbs += OakLimb(
                waypoints = listOf(
                    BranchWaypoint(anchorX, anchorY, 3.6f),
                    BranchWaypoint(tipX, tipY, 2.2f),
                    BranchWaypoint(spTip.first, spTip.second, 1.4f),
                ),
                startDirX = sdx,
                startDirY = sdy,
                endDirX = edx,
                endDirY = edy,
                flare = 1.06f,
                tension0 = 0.42f,
                tension1 = 0.40f,
                softRoot = false,
                parentId = slot.person.id,
                childId = spouse.id,
            )
            links += TreeLink(
                x1 = anchorX,
                y1 = anchorY,
                x2 = tipX,
                y2 = tipY,
                startLevel = plaque.indexFromBottom,
                targetLevel = plaque.indexFromBottom,
                isLeafLink = true,
                parentId = slot.person.id,
                childId = spouse.id,
            )
        }
    }

    private fun placeCrownChildrenFromDynamicTrunk(
        trunkNode: Measured,
        trunkGeometry: TrunkGeometry,
        maxLevel: Int,
        spec: PosterSpec,
        leafScale: Float,
        cards: MutableList<PersonCard>,
        limbs: MutableList<OakLimb>,
        links: MutableList<TreeLink>,
        leafIds: MutableSet<String>,
    ) {
        fun placeChildrenRec(node: Measured) {
            if (node.children.isEmpty()) return
            val childCount = node.children.size
            node.children.forEach { child ->
                val leafBox = leafBoxFromStem(child.stemX, child.stemY, child.tiltDeg, child.leafHeight)
                cards += PersonCard(
                    person = child.person,
                    x = leafBox.x,
                    y = leafBox.y,
                    width = leafBox.w,
                    height = leafBox.h,
                    isSpouse = false,
                    level = child.level,
                    tiltAngle = Math.toRadians(child.tiltDeg.toDouble()).toFloat(),
                    role = child.role,
                    stemX = child.stemX,
                    stemY = child.stemY,
                    leafScale = leafScale,
                )
                if (child.role == LeafRole.TERMINAL_LEAF) {
                    leafIds += child.person.id
                }
                placeDescendantSpouses(child, leafBox, spec, leafScale, cards, limbs)
            }

            if (node.level == 0) {
                // One thick shared bough rises from the rounded trunk shoulder and forks into
                // smaller child branches that reach each child leaf.
                val rootW = when {
                    childCount <= 2 -> 46f
                    childCount <= 4 -> 36f
                    childCount <= 6 -> 29f
                    else -> 24f
                }
                val trunkAnchorX = trunkGeometry.centerX
                val trunkAnchorY = trunkGeometry.topY + 4f
                val fork = emitSharedBough(
                    limbs = limbs,
                    parentId = node.person.id,
                    anchorX = trunkAnchorX,
                    anchorY = trunkAnchorY,
                    dirX = 0f,
                    dirY = -1f,
                    children = node.children,
                    baseW = rootW,
                    maxForkDist = 64f,
                    rootFlare = 1.52f,
                )
                node.children.forEachIndexed { idx, child ->
                    val frac = if (childCount <= 1) 0f else (idx.toFloat() / (childCount - 1) * 2f - 1f)
                    val anchorX = fork?.x ?: (trunkAnchorX + frac * (trunkGeometry.topWidth * 0.28f))
                    val anchorY = fork?.y ?: (trunkAnchorY + abs(frac) * 10f)
                    val wStart = fork?.childStartW() ?: rootW
                    val isTerm = child.children.isEmpty()
                    val endW = if (isTerm) 2.0f else max(13f, rootW * 0.58f)
                    child.incomingWidth = if (isTerm) 4.4f else max(14f, rootW * 0.58f)

                    val (tx, ty) = leafInteriorAnchor(child.stemX, child.stemY, child.tiltDeg, child.leafHeight, if (isTerm) 0.22f else 0.56f)
                    val (sdx, sdy, edx, edy, t0, t1) = computeBranchDirections(
                        anchorX, anchorY, tx, ty, 0f, child.tiltDeg,
                        isTrunkRoot = fork == null,
                        straighten = child.straighten,
                        parentId = node.person.id,
                        childId = child.person.id,
                    )
                    limbs += OakLimb(
                        waypoints = OrganicBranchRouter.organicWaypoints(
                            exitX = anchorX,
                            exitY = anchorY,
                            stemX = child.stemX,
                            stemY = child.stemY,
                            tipX = tx,
                            tipY = ty,
                            wStart = wStart,
                            wStem = if (isTerm) 3.2f else max(endW, wStart * 0.80f),
                            wTip = endW,
                            isTrunkRoot = true,
                            parentId = node.person.id,
                            childId = child.person.id,
                        ),
                        startDirX = sdx,
                        startDirY = sdy,
                        endDirX = edx,
                        endDirY = edy,
                        flare = if (fork != null) 1.22f else 1.52f,
                        tension0 = t0,
                        tension1 = t1,
                        softRoot = false,
                        parentId = node.person.id,
                        childId = child.person.id,
                    )
                    links += TreeLink(
                        x1 = anchorX,
                        y1 = anchorY,
                        x2 = child.stemX,
                        y2 = child.stemY,
                        startLevel = 0,
                        targetLevel = 1,
                        endAngle = child.angleCenter,
                        startAngle = child.angleCenter,
                        isLeafLink = isTerm,
                        parentId = node.person.id,
                        childId = child.person.id,
                    )
                }
            } else {
                val wBase = when (node.level) {
                    1 -> max(11f, min(20f, node.incomingWidth * 0.86f))
                    else -> max(8f, node.incomingWidth * 0.82f)
                }
                val (midExitX, midExitY) = crownExit(
                    stemX = node.stemX,
                    stemY = node.stemY,
                    tiltDeg = node.tiltDeg,
                    leafHeight = node.leafHeight,
                )
                val (pdx, pdy) = dirFromAngle(node.tiltDeg)
                val fork = emitSharedBough(
                    limbs = limbs,
                    parentId = node.person.id,
                    anchorX = midExitX,
                    anchorY = midExitY,
                    dirX = pdx,
                    dirY = pdy,
                    children = node.children,
                    baseW = wBase * 1.25f,
                    maxForkDist = 46f * leafScale,
                    rootFlare = 1.30f,
                )
                node.children.forEachIndexed { idx, child ->
                    val lateralFrac = if (childCount <= 1) 0f else (idx.toFloat() / (childCount - 1) * 2f - 1f)
                    val (rawExitX, rawExitY) = crownExit(
                        stemX = node.stemX,
                        stemY = node.stemY,
                        tiltDeg = node.tiltDeg,
                        leafHeight = node.leafHeight,
                        lateral = lateralFrac * 15f * leafScale,
                    )
                    val exitX = fork?.x ?: rawExitX
                    val exitY = fork?.y ?: rawExitY
                    val isTerm = child.children.isEmpty()
                    val wStart = fork?.childStartW() ?: wBase
                    val wEnd = if (isTerm) 2.0f else max(9f, wBase * 0.72f)
                    child.incomingWidth = if (isTerm) 4.4f else max(9.5f, wBase * 0.74f)

                    val (tx, ty) = leafInteriorAnchor(child.stemX, child.stemY, child.tiltDeg, child.leafHeight, if (isTerm) 0.22f else 0.56f)
                    val wStem = if (isTerm) 3.2f else max(wEnd, wStart * 0.74f)
                    val (sdx, sdy, edx, edy, t0, t1) = computeBranchDirections(
                        exitX, exitY, tx, ty, node.tiltDeg, child.tiltDeg,
                        isTrunkRoot = false,
                        straighten = child.straighten,
                        parentId = node.person.id,
                        childId = child.person.id,
                    )

                    limbs += OakLimb(
                        waypoints = OrganicBranchRouter.organicWaypoints(
                            exitX = exitX,
                            exitY = exitY,
                            stemX = child.stemX,
                            stemY = child.stemY,
                            tipX = tx,
                            tipY = ty,
                            wStart = wStart,
                            wStem = wStem,
                            wTip = wEnd,
                            isTrunkRoot = false,
                            parentId = node.person.id,
                            childId = child.person.id,
                        ),
                        startDirX = sdx,
                        startDirY = sdy,
                        endDirX = edx,
                        endDirY = edy,
                        flare = if (fork != null) 1.20f else 1.42f,
                        tension0 = t0,
                        tension1 = t1,
                        parentId = node.person.id,
                        childId = child.person.id,
                    )
                    links += TreeLink(
                        x1 = exitX,
                        y1 = exitY,
                        x2 = child.stemX,
                        y2 = child.stemY,
                        startLevel = node.level,
                        targetLevel = child.level,
                        endAngle = child.angleCenter,
                        startAngle = child.angleCenter,
                        isLeafLink = child.children.isEmpty(),
                        parentId = node.person.id,
                        childId = child.person.id,
                    )
                }
            }
            node.children.forEach { placeChildrenRec(it) }
        }
        placeChildrenRec(trunkNode)
    }

    /**
     * Turns a crown limb into a gentle arc that follows the crown curvature instead
     * of a straight chord. The extra mid waypoint lets the limb bend around other
     * leaves and limbs when a straight path would cut through them.
     */
    private fun crownLimbWaypoints(
        spec: PosterSpec,
        exitX: Float,
        exitY: Float,
        stemX: Float,
        stemY: Float,
        tipX: Float,
        tipY: Float,
        wStart: Float,
        wStem: Float,
        wTip: Float,
    ): List<BranchWaypoint> {
        val straight = listOf(
            BranchWaypoint(exitX, exitY, wStart),
            BranchWaypoint(stemX, stemY, wStem),
            BranchWaypoint(tipX, tipY, wTip),
        )
        if (hypot(stemX - exitX, stemY - exitY) < 26f) return straight
        val (bx, by) = crownArcPoint(spec, exitX, exitY, stemX, stemY, 0.55f)
        return listOf(
            BranchWaypoint(exitX, exitY, wStart),
            BranchWaypoint(bx, by, wStart + (wStem - wStart) * 0.55f),
            BranchWaypoint(stemX, stemY, wStem),
            BranchWaypoint(tipX, tipY, wTip),
        )
    }

    /** Point on the polar arc of the crown between two crown points, at fraction [t]. */
    private fun crownArcPoint(
        spec: PosterSpec,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        t: Float,
    ): Pair<Float, Float> {
        val rx = spec.ringRx.coerceAtLeast(1f)
        val ry = spec.ringRy.coerceAtLeast(1f)
        val nax = (ax - spec.canopyCx) / rx
        val nay = (spec.ringOriginY - ay) / ry
        val nbx = (bx - spec.canopyCx) / rx
        val nby = (spec.ringOriginY - by) / ry
        val ra = hypot(nax, nay).coerceAtLeast(1e-4f)
        val rb = hypot(nbx, nby).coerceAtLeast(1e-4f)
        val aa = atan2(nax, nay)
        val ab = atan2(nbx, nby)
        var delta = ab - aa
        if (delta > Math.PI) delta -= (2 * Math.PI).toFloat()
        if (delta < -Math.PI) delta += (2 * Math.PI).toFloat()
        val angle = aa + delta * t
        val r = ra + (rb - ra) * t
        return (spec.canopyCx + sin(angle) * rx * r) to (spec.ringOriginY - cos(angle) * ry * r)
    }

    private fun limbHitsCard(samples: List<LimbSample>, card: PersonCard, inset: Float): Boolean {
        val quad = Quad(card.x, card.y, card.width, card.height)
        for (i in 0 until samples.lastIndex) {
            val a = samples[i]
            val b = samples[i + 1]
            if (segmentIntersectsQuad(a.x, a.y, b.x, b.y, quad, inset)) return true
        }
        return false
    }

    private fun limbSegmentsCross(a: List<LimbSample>, b: List<LimbSample>): Boolean {
        for (i in 0 until a.lastIndex) {
            for (j in 0 until b.lastIndex) {
                if (segmentsIntersect(
                        a[i].x, a[i].y, a[i + 1].x, a[i + 1].y,
                        b[j].x, b[j].y, b[j + 1].x, b[j + 1].y,
                    )
                ) return true
            }
        }
        return false
    }

    /**
     * Leaves the crown as placed and only re-routes the limbs: any branch that cuts
     * an unrelated leaf or another branch gets one extra bend around the obstacle.
     * The bend is tried on both sides and at growing distances until the path is clear,
     * so a blocked branch takes a twisted route instead of crossing.
     */
    private fun rerouteCrownLimbs(
        limbs: MutableList<OakLimb>,
        cards: List<PersonCard>,
        spec: PosterSpec,
    ) {
        if (limbs.size < 2) return
        val stepCount = if (cards.size > 40) 5 else 6
        val samples = MutableList(limbs.size) { CanopyFoliage.sampleLimb(limbs[it], stepsPerSeg = stepCount) }

        fun conflicts(limb: OakLimb, pts: List<LimbSample>, selfIndex: Int): Int {
            var hits = 0
            for (card in cards) {
                if (card.person.id == limb.parentId || card.person.id == limb.childId) continue
                if (limbHitsCard(pts, card, 3f)) hits++
            }
            for (j in limbs.indices) {
                if (j == selfIndex) continue
                val other = limbs[j]
                if (other.parentId == limb.parentId || other.parentId == limb.childId ||
                    other.childId == limb.parentId || other.childId == limb.childId
                ) continue
                if (limbSegmentsCross(pts, samples[j])) hits++
            }
            return hits
        }

        fun selfCardsBlock(limb: OakLimb, x: Float, y: Float): Boolean {
            for (card in cards) {
                if (card.person.id != limb.parentId && card.person.id != limb.childId) continue
                if (x > card.x + 4f && x < card.x + card.width - 4f &&
                    y > card.y + 4f && y < card.y + card.height - 4f
                ) return true
            }
            return false
        }

        val offsets = floatArrayOf(12f, 26f, 44f, 68f, 96f, 134f)
        val fractions = floatArrayOf(0.5f, 0.34f, 0.66f)
        // A blocked branch may dip a little below the crown shoulder to pass under
        // the leaves in its row; the card test still guards every other leaf.
        val bottomLimit = spec.crownY + 46f

        repeat(2) {
            var changed = false
            for (index in limbs.indices) {
                val limb = limbs[index]
                val wps = limb.waypoints
                if (wps.size < 3) continue
                if (conflicts(limb, samples[index], index) == 0) continue
                val stemIdx = wps.lastIndex - 1
                val exit = wps[0]
                val stem = wps[stemIdx]
                val dx = stem.x - exit.x
                val dy = stem.y - exit.y
                val len = hypot(dx, dy)
                if (len < 36f) continue
                val px = -dy / len
                val py = dx / len
                val tail = wps.subList(stemIdx, wps.size).toList()

                var bestWps: List<BranchWaypoint>? = null
                var bestSamples: List<LimbSample>? = null
                var bestHits = conflicts(limb, samples[index], index)
                for (off in offsets) {
                    for (sign in floatArrayOf(1f, -1f)) {
                        for (t in fractions) {
                            val bx = exit.x + dx * t + px * off * sign
                            val by = exit.y + dy * t + py * off * sign
                            if (bx < 26f || bx > spec.width - 26f) continue
                            if (by < MIN_CROWN_Y_CLEARANCE || by > bottomLimit) continue
                            if (selfCardsBlock(limb, bx, by)) continue
                            val wNew = exit.width + (stem.width - exit.width) * 0.6f
                            val candidate = ArrayList<BranchWaypoint>(wps.size + 1)
                            candidate += exit
                            candidate += BranchWaypoint(bx, by, wNew)
                            candidate += tail
                            val trial = limb.copy(waypoints = candidate)
                            val trialSamples = CanopyFoliage.sampleLimb(trial, stepsPerSeg = stepCount)
                            val hits = conflicts(trial, trialSamples, index)
                            if (hits < bestHits) {
                                bestHits = hits
                                bestWps = candidate
                                bestSamples = trialSamples
                                if (hits == 0) break
                            }
                        }
                        if (bestHits == 0) break
                    }
                    if (bestHits == 0) break
                }
                // A single bend can be blocked on both sides. Try a double bend
                // (S-shape) that winds around the obstacle instead.
                if (bestHits > 0 && cards.size <= 40) {
                    val offs2 = floatArrayOf(22f, 48f, 80f)
                    for (o1 in offs2) {
                        for (s1 in floatArrayOf(1f, -1f)) {
                            for (o2 in offs2) {
                                for (s2 in floatArrayOf(1f, -1f)) {
                                    val b1x = exit.x + dx * 0.34f + px * o1 * s1
                                    val b1y = exit.y + dy * 0.34f + py * o1 * s1
                                    val b2x = exit.x + dx * 0.68f + px * o2 * s2
                                    val b2y = exit.y + dy * 0.68f + py * o2 * s2
                                    if (b1x < 26f || b1x > spec.width - 26f || b1y < MIN_CROWN_Y_CLEARANCE || b1y > bottomLimit) continue
                                    if (b2x < 26f || b2x > spec.width - 26f || b2y < MIN_CROWN_Y_CLEARANCE || b2y > bottomLimit) continue
                                    if (selfCardsBlock(limb, b1x, b1y) || selfCardsBlock(limb, b2x, b2y)) continue
                                    val candidate = ArrayList<BranchWaypoint>(wps.size + 2)
                                    candidate += exit
                                    candidate += BranchWaypoint(b1x, b1y, exit.width + (stem.width - exit.width) * 0.42f)
                                    candidate += BranchWaypoint(b2x, b2y, exit.width + (stem.width - exit.width) * 0.74f)
                                    candidate += tail
                                    val trial = limb.copy(waypoints = candidate)
                                    val trialSamples = CanopyFoliage.sampleLimb(trial, stepsPerSeg = 8)
                                    val hits = conflicts(trial, trialSamples, index)
                                    if (hits < bestHits) {
                                        bestHits = hits
                                        bestWps = candidate
                                        bestSamples = trialSamples
                                        if (hits == 0) break
                                    }
                                }
                                if (bestHits == 0) break
                            }
                            if (bestHits == 0) break
                        }
                        if (bestHits == 0) break
                    }
                }
                // If the very last segment into the leaf tip is the blocked part,
                // stop the branch at the stem (hidden behind the leaf) instead.
                if (bestHits > 0) {
                    for (off in offsets) {
                        for (sign in floatArrayOf(1f, -1f)) {
                            val bx = exit.x + dx * 0.5f + px * off * sign
                            val by = exit.y + dy * 0.5f + py * off * sign
                            if (bx < 26f || bx > spec.width - 26f) continue
                            if (by < MIN_CROWN_Y_CLEARANCE || by > bottomLimit) continue
                            if (selfCardsBlock(limb, bx, by)) continue
                            val candidate = listOf(
                                exit,
                                BranchWaypoint(bx, by, exit.width + (stem.width - exit.width) * 0.6f),
                                stem,
                            )
                            val trial = limb.copy(waypoints = candidate)
                            val trialSamples = CanopyFoliage.sampleLimb(trial, stepsPerSeg = stepCount)
                            val hits = conflicts(trial, trialSamples, index)
                            if (hits < bestHits) {
                                bestHits = hits
                                bestWps = candidate
                                bestSamples = trialSamples
                                if (hits == 0) break
                            }
                        }
                        if (bestHits == 0) break
                    }
                }
                if (bestWps != null && bestSamples != null) {
                    limbs[index] = limb.copy(waypoints = bestWps)
                    samples[index] = bestSamples
                    changed = true
                }
            }
            if (!changed) return
        }
    }

    private fun placeDescendantSpouses(
        partner: Measured,
        partnerBox: Quad,
        spec: PosterSpec,
        leafScale: Float,
        cards: MutableList<PersonCard>,
        limbs: MutableList<OakLimb>,
    ) {
        if (partner.spouses.isEmpty()) return

        val placements = computeSpousePlacements(partner, partnerBox, spec, leafScale)
        placements.forEach { pl ->
            val (spTipX, spTipY) = leafInteriorAnchor(pl.stemX, pl.stemY, pl.tiltDeg, pl.leafH, 0.20f)
            val (sedx, sedy) = dirFromAngle(pl.tiltDeg)
            limbs += OakLimb(
                waypoints = listOf(
                    BranchWaypoint(pl.anchorX, pl.anchorY, max(3.8f, partner.incomingWidth * 0.62f)),
                    BranchWaypoint(pl.stemX, pl.stemY, 2.2f),
                    BranchWaypoint(spTipX, spTipY, 1.4f),
                ),
                startDirX = sedx,
                startDirY = sedy,
                endDirX = sedx,
                endDirY = sedy,
                flare = 1.12f,
                tension0 = 0.36f,
                tension1 = 0.38f,
                parentId = partner.person.id,
                childId = pl.spouse.id,
            )
            cards += PersonCard(
                person = pl.spouse,
                x = pl.box.x,
                y = pl.box.y,
                width = pl.box.w,
                height = pl.box.h,
                isSpouse = true,
                level = partner.level,
                tiltAngle = pl.tiltRad,
                role = LeafRole.COMPANION_SPOUSE,
                stemX = pl.stemX,
                stemY = pl.stemY,
                leafScale = leafScale,
            )
        }
    }

    private fun placeNodeGeometry(
        node: Measured,
        maxLevel: Int,
        spec: PosterSpec,
        leafScale: Float,
    ) {
        val isTerminal = node.children.isEmpty()
        val angle = node.angleCenter.coerceIn(-CANOPY_HALF_ANGLE, CANOPY_HALF_ANGLE)

        val (sx, rawSy) = ringPoint(spec, angle, node.level, maxLevel, node.radialOffset)

        val shortName = shortArabicLeafName(node.person.name)
        val role: LeafRole
        val baseH: Float
        val tiltDeg = Math.toDegrees(angle.toDouble()).toFloat().coerceIn(-76f, 76f)
        when {
            isTerminal -> {
                role = LeafRole.TERMINAL_LEAF
                baseH = 118f * leafScale
            }
            node.level == 1 -> {
                role = LeafRole.ORIGIN_MAJOR
                baseH = 136f * leafScale
            }
            else -> {
                role = LeafRole.ORIGIN_BRANCH
                baseH = (if (shortName.length >= 8) 132f else 128f) * leafScale
            }
        }

        node.stemX = sx
        node.stemY = rawSy
        node.tiltDeg = tiltDeg
        node.leafHeight = baseH
        node.role = role
        clampLeafStemToPoster(node, MIN_CROWN_Y_CLEARANCE - 14f, spec.crownY - 12f, spec.width)
    }

    private fun hasOverlap(cards: List<PersonCard>, padding: Float): Boolean {
        val fps = cards.map { cardFootprint(it) }
        for (i in fps.indices) {
            val a = fps[i]
            for (j in i + 1 until fps.size) {
                val b = fps[j]
                if (footprintsOverlap(a, b, padding)) return true
            }
        }
        return false
    }
}
