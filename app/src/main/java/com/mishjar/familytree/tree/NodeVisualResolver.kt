package com.mishjar.familytree.tree

import android.graphics.Color
import android.graphics.Typeface
import com.mishjar.familytree.data.BackgroundStyle
import com.mishjar.familytree.data.ColorDistinctionMode
import com.mishjar.familytree.data.DesignConfig
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.FontChoice
import com.mishjar.familytree.data.FrameStyle
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.NodeShape
import com.mishjar.familytree.data.TreeStyle
import kotlin.math.min

/** Resolved artistic styling for one rendered person card. */
data class ResolvedNodeVisual(
    val shape: NodeShape,
    val fillColor: Int,
    val borderColor: Int,
    val borderWidth: Float,
    val textColor: Int,
    val textScale: Float,
    val showShadow: Boolean,
    val isDeceased: Boolean,
)

/**
 * Single source of truth resolving effective visual style for nodes, backgrounds,
 * frames, and typography — shared by both Android Canvas [TreePainter] and vector [SvgExporter].
 */
object NodeVisualResolver {

    fun effectiveBackground(style: TreeStyle, design: DesignConfig): BackgroundStyle {
        if (design.backgroundStyle != BackgroundStyle.TEMPLATE_DEFAULT) return design.backgroundStyle
        return when (style) {
            TreeStyle.MEADOW_SKY -> BackgroundStyle.MEADOW_NATURAL
            TreeStyle.HERITAGE_GOLD,
            TreeStyle.CLASSIC_PARCHMENT,
            TreeStyle.INVERTED_PYRAMID -> BackgroundStyle.PARCHMENT_CLASSIC
            TreeStyle.GEOMETRIC_TREE,
            TreeStyle.RADIAL_RINGS,
            TreeStyle.ISLAMIC_CALLIGRAPHIC -> BackgroundStyle.IVORY_GOLD
            TreeStyle.HORIZONTAL_FAMILY -> BackgroundStyle.CLEAN_WHITE
        }
    }

    fun effectiveFrame(style: TreeStyle, design: DesignConfig): FrameStyle {
        if (design.frameStyle != FrameStyle.TEMPLATE_DEFAULT) return design.frameStyle
        return when (style) {
            TreeStyle.MEADOW_SKY,
            TreeStyle.HERITAGE_GOLD,
            TreeStyle.ISLAMIC_CALLIGRAPHIC -> FrameStyle.ISLAMIC_GOLD
            TreeStyle.CLASSIC_PARCHMENT,
            TreeStyle.HORIZONTAL_FAMILY -> FrameStyle.CLASSIC_BORDER
            TreeStyle.INVERTED_PYRAMID,
            TreeStyle.GEOMETRIC_TREE -> FrameStyle.NONE
            TreeStyle.RADIAL_RINGS -> FrameStyle.CLASSIC_BORDER
        }
    }

    fun defaultShapeForStyle(style: TreeStyle): NodeShape = when (style) {
        TreeStyle.MEADOW_SKY, TreeStyle.HERITAGE_GOLD -> NodeShape.LEAF
        TreeStyle.CLASSIC_PARCHMENT -> NodeShape.ORNATE_CARD
        TreeStyle.HORIZONTAL_FAMILY -> NodeShape.OVAL
        TreeStyle.ISLAMIC_CALLIGRAPHIC -> NodeShape.GOLD_FRAME
        TreeStyle.INVERTED_PYRAMID, TreeStyle.GEOMETRIC_TREE -> NodeShape.ORNATE_CARD
        TreeStyle.RADIAL_RINGS -> NodeShape.LEAF
    }

    fun nameTypeface(fonts: TreeFonts, design: DesignConfig): Typeface =
        when (design.fontChoice) {
            FontChoice.AMIRI_CALLIGRAPHIC -> fonts.name
            FontChoice.TAJAWAL_MODERN -> fonts.bodyBold
        }

    fun nameRegularTypeface(fonts: TreeFonts, design: DesignConfig): Typeface =
        when (design.fontChoice) {
            FontChoice.AMIRI_CALLIGRAPHIC -> fonts.nameRegular
            FontChoice.TAJAWAL_MODERN -> fonts.bodyMedium
        }

    fun fontFamilyCss(design: DesignConfig): String =
        when (design.fontChoice) {
            FontChoice.AMIRI_CALLIGRAPHIC -> "'Amiri', 'Traditional Arabic', serif"
            FontChoice.TAJAWAL_MODERN -> "'Tajawal', 'Cairo', sans-serif"
        }

    fun resolveNode(
        card: PersonCard,
        style: TreeStyle,
        tree: FamilyTree?,
    ): ResolvedNodeVisual {
        val design = tree?.design ?: DesignConfig()
        val override = tree?.nodeStyles?.get(card.person.id)

        val baseShape = override?.shape ?: design.nodeShape
        val shape = if (baseShape == NodeShape.AUTO) {
            if (card.role == LeafRole.TRUNK_FOUNDER && style.isOrganic) NodeShape.ANCESTOR_CARTOUCHE
            else defaultShapeForStyle(style)
        } else {
            baseShape
        }

        val defaultFill = when (design.distinctionMode) {
            ColorDistinctionMode.BY_GENERATION -> {
                if (card.role == LeafRole.COMPANION_SPOUSE) LevelPalette.softColorFor(card.level)
                else LevelPalette.colorFor(card.level)
            }
            ColorDistinctionMode.BY_GENDER -> {
                if (card.person.gender == Gender.FEMALE) design.customFemaleColor else design.customMaleColor
            }
            ColorDistinctionMode.BY_ROLE -> when (card.role) {
                LeafRole.TRUNK_FOUNDER -> 0xFFC59B38.toInt()
                LeafRole.ORIGIN_MAJOR -> 0xFFB8892C.toInt()
                LeafRole.ORIGIN_BRANCH -> 0xFF567D46.toInt()
                LeafRole.TERMINAL_LEAF -> if (card.person.gender == Gender.FEMALE) 0xFFC57C90.toInt() else 0xFF2E6F40.toInt()
                LeafRole.COMPANION_SPOUSE -> if (card.person.gender == Gender.FEMALE) 0xFFEAD4DA.toInt() else 0xFFE5DFCE.toInt()
            }
            ColorDistinctionMode.BY_LIFE_STATUS -> {
                if (card.person.isAlive) design.customAliveColor else design.customDeceasedColor
            }
            ColorDistinctionMode.CUSTOM -> {
                if (card.role == LeafRole.COMPANION_SPOUSE) lighten(design.customFillColor, 0.28f)
                else design.customFillColor
            }
        }

        val fill = override?.fillColor ?: defaultFill
        val border = override?.borderColor ?: if (design.distinctionMode == ColorDistinctionMode.CUSTOM) {
            design.customBorderColor
        } else {
            darken(fill, 0.22f)
        }
        val borderW = (override?.borderWidth ?: design.borderWidth).coerceIn(0.6f, 6f)
        val lightText = LevelPalette.luminance(fill) < 0.56f
        val textCol = override?.textColor ?: when {
            design.customTextColor != 0 -> design.customTextColor
            lightText -> 0xFFFFFDF6.toInt()
            else -> 0xFF1E1308.toInt()
        }
        val textScale = (override?.textScale ?: design.textSizeScale).coerceIn(0.75f, 1.45f)

        return ResolvedNodeVisual(
            shape = shape,
            fillColor = fill,
            borderColor = border,
            borderWidth = borderW,
            textColor = textCol,
            textScale = textScale,
            showShadow = design.showShadows,
            isDeceased = !card.person.isAlive,
        )
    }

    fun resolveBranchColor(style: TreeStyle, design: DesignConfig): Int {
        if (design.branchColor != 0) return design.branchColor
        return when (style) {
            TreeStyle.CLASSIC_PARCHMENT -> 0xFF5E4A36.toInt()
            TreeStyle.HORIZONTAL_FAMILY -> 0xFF3E6248.toInt()
            TreeStyle.ISLAMIC_CALLIGRAPHIC -> 0xFF5A3B1E.toInt()
            else -> TreePalette.BARK_MID
        }
    }

    fun lighten(color: Int, factor: Float): Int {
        val f = factor.coerceIn(0f, 1f)
        val r0 = (color shr 16) and 0xFF
        val g0 = (color shr 8) and 0xFF
        val b0 = color and 0xFF
        val r = (r0 + (255 - r0) * f).toInt().coerceIn(0, 255)
        val g = (g0 + (255 - g0) * f).toInt().coerceIn(0, 255)
        val b = (b0 + (255 - b0) * f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun darken(color: Int, factor: Float): Int {
        val f = 1f - factor.coerceIn(0f, 1f)
        val r = (((color shr 16) and 0xFF) * f).toInt().coerceIn(0, 255)
        val g = (((color shr 8) and 0xFF) * f).toInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun toHex(color: Int): String {
        val rgb = color and 0xFFFFFF
        return String.format("#%06X", rgb)
    }

    fun fitColorAlpha(color: Int, alpha: Int): Int =
        ((alpha.coerceIn(0, 255)) shl 24) or (color and 0x00FFFFFF)

    fun contrastHalo(textColor: Int): Int =
        if (LevelPalette.luminance(textColor) > 0.55f) 0xD8142110.toInt() else 0xD8FFFDF4.toInt()

    fun defaultCardTextSize(width: Float, height: Float, text: String): Float {
        val base = min(width * 0.24f, height * 0.44f)
        val lenFactor = when {
            text.length >= 12 -> 0.72f
            text.length >= 8 -> 0.84f
            else -> 1.0f
        }
        return (base * lenFactor).coerceIn(11f, 30f)
    }
}
