package com.mishjar.familytree

import com.mishjar.familytree.data.BackgroundStyle
import com.mishjar.familytree.data.CanvasOps
import com.mishjar.familytree.data.DesignConfig
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.NodeShape
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.export.PaperSize
import com.mishjar.familytree.export.SvgExporter
import com.mishjar.familytree.tree.TreeLayoutEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

class SvgExportTest {

    private fun testTree(design: DesignConfig = DesignConfig()): FamilyTree = FamilyTree(
        id = "svg-1",
        title = "شجرة عائلة دلة علي",
        description = "نموذج تصدير SVG",
        rootPersonId = "r",
        trunkPersonIds = listOf("r"),
        designerName = "سيف الدين العلي",
        designerTitle = "تصميم وإعداد",
        persons = listOf(
            Person(id = "r", name = "حميد", gender = Gender.MALE),
            Person(id = "p1", name = "طالب", gender = Gender.MALE, fatherId = "r"),
            Person(id = "p2", name = "سارة", gender = Gender.FEMALE, fatherId = "r"),
            Person(id = "p3", name = "صلاح الدين", gender = Gender.MALE, fatherId = "p1", deathYear = 1998),
        ),
        style = TreeStyle.ISLAMIC_CALLIGRAPHIC,
        design = design,
    )

    @Test
    fun svgIsValidXmlWithRtlNamesCurvesAndLargePosterSize() {
        val tree = testTree(DesignConfig(nodeShape = NodeShape.GOLD_FRAME))
        val layout = TreeLayoutEngine.build(tree)
        val svg = SvgExporter.buildSvg(tree, layout, paper = PaperSize.CM_70x100, landscape = false)

        // Strict XML parse check
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(ByteArrayInputStream(svg.toByteArray(Charsets.UTF_8)))
        assertTrue(doc.documentElement.tagName.endsWith("svg"))

        assertTrue(svg.contains("""width="700mm""""))
        assertTrue(svg.contains("""height="1000mm""""))
        assertTrue(svg.contains("""direction="rtl""""))
        assertTrue(svg.contains("حميد"))
        assertTrue(svg.contains("طالب"))
        assertTrue(svg.contains("سارة"))
        assertTrue(svg.contains("صلاح الدين"))
        assertTrue(svg.contains("سيف الدين العلي"))
        assertTrue(svg.contains("<path"))
    }

    @Test
    fun transparentBackgroundOmitsFullBackdropRect() {
        val tree = testTree(DesignConfig(backgroundStyle = BackgroundStyle.TRANSPARENT))
        val layout = TreeLayoutEngine.build(tree)
        val svg = SvgExporter.buildSvg(tree, layout, paper = PaperSize.CM_100x70, landscape = true)

        assertTrue(svg.contains("""width="700mm""""))
        assertTrue(svg.contains("""height="1000mm""""))
        assertFalse(svg.contains("""fill="url(#bgParchment)""""))
        assertFalse(svg.contains("""fill="url(#bgIvory)""""))
        assertFalse(svg.contains("""fill="#FFFFFF""""))
    }

    @Test
    fun horizontalFamilyExportsSvgWithCurves() {
        val tree = CanvasOps.applyTemplate(testTree(), TreeStyle.HORIZONTAL_FAMILY)
        val layout = TreeLayoutEngine.build(tree)
        val svg = SvgExporter.buildSvg(tree, layout, paper = PaperSize.CM_100x70, landscape = false)
        assertTrue(svg.contains("""width="1000mm""""))
        assertTrue(svg.contains("""height="700mm""""))
        assertTrue(svg.contains("<ellipse"))
    }
}
