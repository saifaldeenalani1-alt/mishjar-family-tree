package com.mishjar.familytree.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class Gender { MALE, FEMALE }

@Serializable
enum class TreeStyle {
    HERITAGE_GOLD,
    MEADOW_SKY,
    CLASSIC_PARCHMENT,
    INVERTED_PYRAMID,
    GEOMETRIC_TREE,
    RADIAL_RINGS,
    HORIZONTAL_FAMILY,
    ISLAMIC_CALLIGRAPHIC;

    val isGeometric: Boolean
        get() = this == INVERTED_PYRAMID || this == GEOMETRIC_TREE

    val isHorizontal: Boolean
        get() = this == HORIZONTAL_FAMILY

    val isRadial: Boolean
        get() = this == RADIAL_RINGS

    val isOrganic: Boolean
        get() = !isGeometric && !isRadial && !isHorizontal
}

@Serializable
enum class NodeShape {
    AUTO,
    LEAF,
    DECORATIVE_CIRCLE,
    OVAL,
    FLOWER,
    GOLD_FRAME,
    ORNATE_CARD,
    ANCESTOR_CARTOUCHE,
}

@Serializable
enum class BranchStyle {
    NATURAL_CURVED,
    ORNATE_CURVED,
    TAPERED_CLASSIC,
    MINIMAL_CLEAN,
}

@Serializable
enum class BackgroundStyle {
    TEMPLATE_DEFAULT,
    MEADOW_NATURAL,
    PARCHMENT_CLASSIC,
    IVORY_GOLD,
    CLEAN_WHITE,
    TRANSPARENT,
}

@Serializable
enum class FrameStyle {
    TEMPLATE_DEFAULT,
    ISLAMIC_GOLD,
    CLASSIC_BORDER,
    NONE,
}

@Serializable
enum class ColorDistinctionMode {
    BY_GENERATION,
    BY_GENDER,
    BY_ROLE,
    BY_LIFE_STATUS,
    CUSTOM,
}

@Serializable
enum class FontChoice {
    AMIRI_CALLIGRAPHIC,
    TAJAWAL_MODERN,
}

/** Visual transform for an individual node on the canvas (never alters genealogical links). */
@Serializable
data class NodeTransform(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val scale: Float = 1f,
    val widthScale: Float = 1f,
    val heightScale: Float = 1f,
    val rotationDeg: Float = 0f,
    val zIndex: Int = 0,
    val locked: Boolean = false,
    val hidden: Boolean = false,
) {
    val isIdentity: Boolean
        get() = dx == 0f && dy == 0f && scale == 1f && widthScale == 1f &&
            heightScale == 1f && rotationDeg == 0f && zIndex == 0 && !locked && !hidden
}

/** Unified visual transform for any poster object (title, verses, info panel, signature). */
@Serializable
data class CanvasObjectTransform(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val zIndex: Int = 0,
    val locked: Boolean = false,
    val hidden: Boolean = false,
) {
    val isIdentity: Boolean
        get() = dx == 0f && dy == 0f && scale == 1f && rotationDeg == 0f &&
            zIndex == 0 && !locked && !hidden
}

/** Fixed canvas aspect ratio presets (dimensions stay locked regardless of member count). */
@Serializable
enum class CanvasAspectPreset(
    val label: String,
    val widthPx: Float,
    val heightPx: Float,
) {
    PORTRAIT_3_4("3:4 عمودي", 1500f, 2000f),
    POSTER_70x100("70×100 سم", 1500f, 2143f),
    POSTER_100x70("100×70 سم", 2143f, 1500f),
    SQUARE_1_1("1:1 مربع", 1800f, 1800f);

    val ratio: Float get() = widthPx / heightPx
}

/** A user-defined group of nodes that can be selected and transformed together. */
@Serializable
data class ElementGroup(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val memberIds: List<String> = emptyList(),
)

/** Per-node visual style override (takes precedence over tree-wide DesignConfig). */
@Serializable
data class NodeStyleOverride(
    val shape: NodeShape? = null,
    val fillColor: Int? = null,
    val borderColor: Int? = null,
    val borderWidth: Float? = null,
    val textColor: Int? = null,
    val textScale: Float? = null,
)

/** Customizable artistic theme & rendering preferences for a family tree poster. */
@Serializable
data class DesignConfig(
    val nodeShape: NodeShape = NodeShape.AUTO,
    val branchStyle: BranchStyle = BranchStyle.NATURAL_CURVED,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.TEMPLATE_DEFAULT,
    val frameStyle: FrameStyle = FrameStyle.TEMPLATE_DEFAULT,
    val distinctionMode: ColorDistinctionMode = ColorDistinctionMode.BY_GENERATION,
    val fontChoice: FontChoice = FontChoice.AMIRI_CALLIGRAPHIC,
    val showShadows: Boolean = true,
    val showDecorativeRoots: Boolean = true,
    val showOrnaments: Boolean = true,
    val customMaleColor: Int = 0xFF2E6B46.toInt(),
    val customFemaleColor: Int = 0xFFC56E85.toInt(),
    val customDeceasedColor: Int = 0xFF7B6B58.toInt(),
    val customAliveColor: Int = 0xFF2F7A4D.toInt(),
    val customFillColor: Int = 0xFF2D6A4F.toInt(),
    val customBorderColor: Int = 0xFFB0822E.toInt(),
    val borderWidth: Float = 2.0f,
    val textSizeScale: Float = 1.0f,
    val customTextColor: Int = 0,
    val nodeSizeScale: Float = 1.0f,
    val branchColor: Int = 0,
)

object DesignPresets {
    fun forStyle(style: TreeStyle): DesignConfig = when (style) {
        TreeStyle.MEADOW_SKY -> DesignConfig(
            nodeShape = NodeShape.LEAF,
            branchStyle = BranchStyle.NATURAL_CURVED,
            backgroundStyle = BackgroundStyle.MEADOW_NATURAL,
            frameStyle = FrameStyle.ISLAMIC_GOLD,
            distinctionMode = ColorDistinctionMode.BY_GENERATION,
            fontChoice = FontChoice.AMIRI_CALLIGRAPHIC,
            showShadows = true,
            showDecorativeRoots = true,
            showOrnaments = true,
        )
        TreeStyle.HERITAGE_GOLD -> DesignConfig(
            nodeShape = NodeShape.LEAF,
            branchStyle = BranchStyle.ORNATE_CURVED,
            backgroundStyle = BackgroundStyle.PARCHMENT_CLASSIC,
            frameStyle = FrameStyle.ISLAMIC_GOLD,
            distinctionMode = ColorDistinctionMode.BY_ROLE,
            fontChoice = FontChoice.AMIRI_CALLIGRAPHIC,
            showShadows = true,
            showDecorativeRoots = true,
            showOrnaments = true,
        )
        TreeStyle.CLASSIC_PARCHMENT -> DesignConfig(
            nodeShape = NodeShape.ORNATE_CARD,
            branchStyle = BranchStyle.MINIMAL_CLEAN,
            backgroundStyle = BackgroundStyle.PARCHMENT_CLASSIC,
            frameStyle = FrameStyle.CLASSIC_BORDER,
            distinctionMode = ColorDistinctionMode.BY_GENERATION,
            fontChoice = FontChoice.TAJAWAL_MODERN,
            showShadows = true,
            showDecorativeRoots = false,
            showOrnaments = true,
        )
        TreeStyle.INVERTED_PYRAMID -> DesignConfig(
            nodeShape = NodeShape.AUTO,
            branchStyle = BranchStyle.MINIMAL_CLEAN,
            backgroundStyle = BackgroundStyle.PARCHMENT_CLASSIC,
            frameStyle = FrameStyle.CLASSIC_BORDER,
            distinctionMode = ColorDistinctionMode.BY_GENERATION,
            fontChoice = FontChoice.AMIRI_CALLIGRAPHIC,
            showShadows = true,
            showDecorativeRoots = false,
            showOrnaments = true,
        )
        TreeStyle.GEOMETRIC_TREE -> DesignConfig(
            nodeShape = NodeShape.AUTO,
            branchStyle = BranchStyle.MINIMAL_CLEAN,
            backgroundStyle = BackgroundStyle.IVORY_GOLD,
            frameStyle = FrameStyle.ISLAMIC_GOLD,
            distinctionMode = ColorDistinctionMode.BY_GENERATION,
            fontChoice = FontChoice.AMIRI_CALLIGRAPHIC,
            showShadows = true,
            showDecorativeRoots = false,
            showOrnaments = true,
        )
        TreeStyle.HORIZONTAL_FAMILY -> DesignConfig(
            nodeShape = NodeShape.OVAL,
            branchStyle = BranchStyle.MINIMAL_CLEAN,
            backgroundStyle = BackgroundStyle.CLEAN_WHITE,
            frameStyle = FrameStyle.CLASSIC_BORDER,
            distinctionMode = ColorDistinctionMode.BY_GENDER,
            fontChoice = FontChoice.TAJAWAL_MODERN,
            showShadows = false,
            showDecorativeRoots = false,
            showOrnaments = true,
        )
        TreeStyle.RADIAL_RINGS -> DesignConfig(
            nodeShape = NodeShape.AUTO,
            branchStyle = BranchStyle.MINIMAL_CLEAN,
            backgroundStyle = BackgroundStyle.IVORY_GOLD,
            frameStyle = FrameStyle.ISLAMIC_GOLD,
            distinctionMode = ColorDistinctionMode.BY_GENERATION,
            fontChoice = FontChoice.AMIRI_CALLIGRAPHIC,
            showShadows = true,
            showDecorativeRoots = false,
            showOrnaments = true,
        )
        TreeStyle.ISLAMIC_CALLIGRAPHIC -> DesignConfig(
            nodeShape = NodeShape.GOLD_FRAME,
            branchStyle = BranchStyle.ORNATE_CURVED,
            backgroundStyle = BackgroundStyle.IVORY_GOLD,
            frameStyle = FrameStyle.ISLAMIC_GOLD,
            distinctionMode = ColorDistinctionMode.BY_ROLE,
            fontChoice = FontChoice.AMIRI_CALLIGRAPHIC,
            showShadows = true,
            showDecorativeRoots = true,
            showOrnaments = true,
            customBorderColor = 0xFFB0822E.toInt(),
            branchColor = 0xFF5A3B1E.toInt(),
        )
    }
}

@Serializable
data class Person(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val gender: Gender,
    val birthYear: Int? = null,
    val deathYear: Int? = null,
    val occupation: String? = null,
    val notes: String? = null,
    val fatherId: String? = null,
    val motherId: String? = null,
    val spouseId: String? = null,
    val spouseIds: List<String> = emptyList(),
) {
    val isAlive: Boolean get() = deathYear == null

    val allSpouseIds: List<String> by lazy {
        buildList {
            spouseId?.let { add(it) }
            spouseIds.forEach { if (it !in this) add(it) }
        }
    }
}

@Serializable
data class SignatureStroke(
    val points: List<Float> = emptyList(),
)

/** User drag offset (in poster pixels) for one movable poster element. */
@Serializable
data class PosterMove(
    val dx: Float = 0f,
    val dy: Float = 0f,
)

@Serializable
data class FamilyTree(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val rootPersonId: String? = null,
    val trunkAncestors: List<String> = emptyList(),
    val trunkPersonIds: List<String> = emptyList(),
    val designerName: String = "",
    val designerTitle: String = "",
    val designerSignatureStrokes: List<SignatureStroke> = emptyList(),
    val persons: List<Person> = emptyList(),
    val style: TreeStyle = TreeStyle.MEADOW_SKY,
    val hideFemales: Boolean = false,
    /** Dragged positions of the main poster elements: legacy fallback for posterObjects. */
    val posterMoves: Map<String, PosterMove> = emptyMap(),
    /** Unified object transforms for all poster elements (title, verse_right, verse_left, verse_banner, info, signature). */
    val posterObjects: Map<String, CanvasObjectTransform> = emptyMap(),
    /** Manual midpoint curve offsets keyed by `"parentId->childId"`. */
    val branchControls: Map<String, PosterMove> = emptyMap(),
    /** Fixed canvas aspect ratio (poster keeps this ratio regardless of member count). */
    val canvasAspect: CanvasAspectPreset = CanvasAspectPreset.PORTRAIT_3_4,
    /** Independent per-person visual transforms (dx, dy, scale, widthScale, heightScale, rotationDeg, zIndex, locked, hidden). */
    val nodeTransforms: Map<String, NodeTransform> = emptyMap(),
    /** User-defined node groups for collective selection and dragging. */
    val groups: List<ElementGroup> = emptyList(),
    /** Artistic customization config (shapes, colors, branch style, background, frame). */
    val design: DesignConfig = DesignConfig(),
    /** Per-node visual style overrides keyed by person id. */
    val nodeStyles: Map<String, NodeStyleOverride> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    // Lazy lookup indexes keep hot paths (layout, eligibility checks, trunk walking)
    // linear instead of repeatedly scanning the whole people list.
    private val index: FamilyIndex by lazy { FamilyIndex(persons) }

    fun person(id: String?): Person? = id?.let { index.byId[it] }

    fun childrenOf(personId: String): List<Person> = index.childrenByParent[personId].orEmpty()

    /** All ids of people this person can reach through the children relation (exclusive). */
    fun descendantIds(personId: String): Set<String> {
        val result = HashSet<String>()
        val stack = ArrayDeque<String>()
        stack.add(personId)
        while (stack.isNotEmpty()) {
            val id = stack.removeLast()
            index.childrenByParent[id].orEmpty().forEach { child ->
                if (result.add(child.id)) stack.add(child.id)
            }
        }
        return result
    }

    /** Every spouse id linked in either direction, de-duplicated. */
    fun linkedSpouseIds(personId: String): List<String> = index.spousesById[personId].orEmpty()

    /**
     * Resolves the effective transform for any poster object, transparently migrating
     * legacy [posterMoves] entries (including `"verses"` for `"verse_left"` / `"verse_right"`).
     */
    fun effectivePosterObject(key: String): CanvasObjectTransform {
        posterObjects[key]?.let { return it }
        val legacy = posterMoves[key] ?: if (key == "verse_left" || key == "verse_right") posterMoves["verses"] else null
        return if (legacy != null && (legacy.dx != 0f || legacy.dy != 0f)) {
            CanvasObjectTransform(dx = legacy.dx, dy = legacy.dy)
        } else {
            CanvasObjectTransform()
        }
    }
}

private class FamilyIndex(persons: List<Person>) {
    val byId: Map<String, Person> = persons.associateBy { it.id }

    val childrenByParent: Map<String, List<Person>> = buildMap<String, MutableList<Person>> {
        persons.forEach { p ->
            p.fatherId?.let { getOrPut(it) { mutableListOf() } += p }
            p.motherId?.takeIf { it != p.fatherId }?.let { getOrPut(it) { mutableListOf() } += p }
        }
    }.mapValues { it.value.toList() }

    val spousesById: Map<String, List<String>> = buildMap<String, MutableSet<String>> {
        persons.forEach { p ->
            p.allSpouseIds.forEach { other ->
                if (other != p.id) {
                    getOrPut(p.id) { LinkedHashSet() }.add(other)
                    getOrPut(other) { LinkedHashSet() }.add(p.id)
                }
            }
        }
    }.mapValues { it.value.toList() }
}
