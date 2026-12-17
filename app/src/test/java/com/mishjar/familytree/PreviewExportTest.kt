package com.mishjar.familytree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.SampleData
import com.mishjar.familytree.data.SignatureStroke
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.tree.CanopyFoliage
import com.mishjar.familytree.tree.GeoBackdrop
import com.mishjar.familytree.tree.GeoConnector
import com.mishjar.familytree.tree.GeoJoint
import com.mishjar.familytree.tree.LeafRole
import com.mishjar.familytree.tree.OakLimb
import com.mishjar.familytree.tree.PersonCard
import com.mishjar.familytree.tree.TreeLayout
import com.mishjar.familytree.tree.TreeLayoutEngine
import com.mishjar.familytree.tree.leafPetioleXFrac
import com.mishjar.familytree.tree.shortArabicLeafName
import org.junit.Test
import java.io.File
import java.util.Base64
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Exports full HTML/SVG snapshots of the actual Android [TreeLayoutEngine] output composited
 * with `res/drawable-nodpi/` treeless poster backgrounds, dynamic oak trunk, auto-fit plaques,
 * bilateral multi-origin branches, and designer signature seal.
 */
class PreviewExportTest {

    private var maskSeq = 0

    private val sampleCalligraphyStrokes = listOf(
        // Graceful Arabic calligraphy-style swooping signature with crisp underline flourish
        SignatureStroke(
            points = listOf(
                0.78f, 0.42f, 0.72f, 0.24f, 0.63f, 0.34f, 0.58f, 0.56f, 0.52f, 0.48f,
                0.46f, 0.28f, 0.40f, 0.48f, 0.34f, 0.62f, 0.26f, 0.46f, 0.18f, 0.52f,
            ),
        ),
        SignatureStroke(
            points = listOf(0.82f, 0.72f, 0.60f, 0.68f, 0.38f, 0.74f, 0.16f, 0.70f),
        ),
    )

    @Test
    fun writeSampleTreePreviews() {
        val baseTree = SampleData.heritageTree().copy(
            designerName = "سيف الدين العلي",
            designerTitle = "تصميم وإعداد",
            designerSignatureStrokes = sampleCalligraphyStrokes,
        )
        writeHtmlPreview(baseTree.copy(style = TreeStyle.MEADOW_SKY), File("build/preview/android-meadow.html"))
        writeHtmlPreview(baseTree.copy(style = TreeStyle.HERITAGE_GOLD), File("build/preview/android-parchment.html"))
        writeHtmlPreview(sixChildMultiWifeTree(), File("build/preview/android-multiwife-6children.html"))
        writeHtmlPreview(crowdedTwelveChildrenTree(), File("build/preview/android-crowded-12children.html"))
        writeHtmlPreview(multiOriginNineTrunkTree(), File("build/preview/android-multiorigin-trunk.html"))
        writeHtmlPreview(tenAncestorMultiBranchTree(TreeStyle.HERITAGE_GOLD), File("build/preview/android-organic-10anc-horizontal.html"))
        writeHtmlPreview(tenAncestorMultiBranchTree(TreeStyle.INVERTED_PYRAMID), File("build/preview/android-inverted-pyramid.html"))
        writeHtmlPreview(tenAncestorMultiBranchTree(TreeStyle.GEOMETRIC_TREE), File("build/preview/android-geometric-tree.html"))
        writeHtmlPreview(caseAbdulMajeed7Tree(), File("build/preview/android-case1-abdulmajeed7.html"))
        writeHtmlPreview(caseHameedCrownTree(), File("build/preview/android-case3-hameed-branches.html"))
        writeHtmlPreview(baseTree.copy(style = TreeStyle.MEADOW_SKY, hideFemales = true), File("build/preview/android-meadow-nofemales.html"))
    }

    private fun caseAbdulMajeed7Tree(): FamilyTree {
        var t = FamilyTree(
            id = "case1-abdulmajeed7",
            title = "شجرة عائلة طالب",
            description = "معالجة تفرع 7 أبناء وتمديد الأغصان خلف الأوراق",
            rootPersonId = "t0",
            trunkPersonIds = listOf("t0", "t1"),
            designerName = "سيف الدين العلي",
            designerTitle = "تصميم وإعداد",
            designerSignatureStrokes = sampleCalligraphyStrokes,
            style = TreeStyle.MEADOW_SKY,
        )
        t = TreeOps.addPerson(t, Person(id = "t0", name = "سالم", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("t0")!!, Person(id = "t1", name = "طالب", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("t1")!!, Person(id = "abdulmajeed", name = "عبد المجيد", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("t1")!!, Person(id = "sibling", name = "فيصل", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("sibling")!!, Person(id = "sib_c1", name = "ماجد", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("sibling")!!, Person(id = "sib_c2", name = "سارة", gender = Gender.FEMALE))
        listOf("أبو بكر", "حسن", "حسين", "حمزة", "عباس", "عثمان", "علي").forEachIndexed { idx, nm ->
            t = TreeOps.addChild(t, t.person("abdulmajeed")!!, Person(id = "am_$idx", name = nm, gender = Gender.MALE))
        }
        t = TreeOps.addChild(t, t.person("am_6")!!, Person(id = "ali_g1", name = "زيد", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("am_6")!!, Person(id = "ali_g2", name = "سعد", gender = Gender.MALE))
        return t
    }

    private fun caseHameedCrownTree(): FamilyTree {
        var t = FamilyTree(
            id = "case3-hameed",
            title = "شجرة عائلة حميد",
            description = "منع تقاطع الأغصان وتداخل الفروع والأصول",
            rootPersonId = "h0",
            trunkPersonIds = listOf("h0"),
            designerName = "سيف الدين العلي",
            designerTitle = "تصميم وإعداد",
            designerSignatureStrokes = sampleCalligraphyStrokes,
            style = TreeStyle.HERITAGE_GOLD,
        )
        t = TreeOps.addPerson(t, Person(id = "h0", name = "حميد", gender = Gender.MALE))
        listOf("خزعل", "قاسم", "راغب", "سالم", "أحمد").forEachIndexed { i, nm ->
            t = TreeOps.addChild(t, t.person("h0")!!, Person(id = "m$i", name = nm, gender = Gender.MALE))
        }
        t = TreeOps.addChild(t, t.person("m0")!!, Person(id = "kh1", name = "يوسف", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("m0")!!, Person(id = "kh2", name = "باسم", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("m1")!!, Person(id = "qa1", name = "حازم", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("qa1")!!, Person(id = "qa1_1", name = "مصطفى", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("m1")!!, Person(id = "qa2", name = "عبد الحميد", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("m1")!!, Person(id = "qa3", name = "غانم", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("qa3")!!, Person(id = "qa3_1", name = "عبد الله", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("m2")!!, Person(id = "ra1", name = "محمود", gender = Gender.MALE))
        t = TreeOps.addChild(t, t.person("m4")!!, Person(id = "ah1", name = "عمر", gender = Gender.MALE))
        return t
    }

    private fun tenAncestorMultiBranchTree(style: TreeStyle): FamilyTree {
        val people = mutableListOf(
            Person(id = "t0", name = "محمد", gender = Gender.MALE),
            Person(id = "t1", name = "أحمد", gender = Gender.MALE, fatherId = "t0"),
            Person(id = "t2", name = "محمد", gender = Gender.MALE, fatherId = "t1"),
            Person(id = "t3", name = "أحمد", gender = Gender.MALE, fatherId = "t2"),
            Person(id = "t4", name = "محمد", gender = Gender.MALE, fatherId = "t3"),
            Person(id = "t5", name = "غامد", gender = Gender.MALE, fatherId = "t4"),
            Person(id = "t6", name = "راشد", gender = Gender.MALE, fatherId = "t5"),
            Person(id = "t7", name = "محمد", gender = Gender.MALE, fatherId = "t6"),
            Person(id = "t8", name = "سعيد", gender = Gender.MALE, fatherId = "t7"),
            Person(id = "t9", name = "عبد الله", gender = Gender.MALE, fatherId = "t8", spouseId = "t9s"),
            Person(id = "t9s", name = "فاطمة", gender = Gender.FEMALE, spouseId = "t9"),
            Person(id = "h1", name = "حسين", gender = Gender.MALE, fatherId = "t3"),
            Person(id = "h1_1", name = "حسن", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_2", name = "علي", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_3", name = "محسن", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_4", name = "عمر", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_4_1", name = "محمد", gender = Gender.MALE, fatherId = "h1_4"),
            Person(id = "f1", name = "فهد", gender = Gender.MALE, fatherId = "t7", spouseId = "f1s"),
            Person(id = "f1s", name = "منيرة", gender = Gender.FEMALE, spouseId = "f1"),
            Person(id = "f1_1", name = "ماجد", gender = Gender.MALE, fatherId = "f1", motherId = "f1s"),
            Person(id = "f1_2", name = "شهد", gender = Gender.FEMALE, fatherId = "f1", motherId = "f1s"),
            Person(id = "a1", name = "علي", gender = Gender.MALE, fatherId = "t8"),
            Person(id = "c1", name = "سلطان", gender = Gender.MALE, fatherId = "t9", motherId = "t9s", spouseId = "c1s"),
            Person(id = "c1s", name = "هند", gender = Gender.FEMALE, spouseId = "c1"),
            Person(id = "c1_1", name = "بدر", gender = Gender.MALE, fatherId = "c1", motherId = "c1s"),
            Person(id = "c2", name = "محمد", gender = Gender.MALE, fatherId = "t9", motherId = "t9s", spouseId = "c2s"),
            Person(id = "c2s", name = "عائشة", gender = Gender.FEMALE, spouseId = "c2"),
            Person(id = "c2_1", name = "يوسف", gender = Gender.MALE, fatherId = "c2", motherId = "c2s", spouseId = "c2_1s"),
            Person(id = "c2_1s", name = "مريم", gender = Gender.FEMALE, spouseId = "c2_1"),
            Person(id = "c2_1_1", name = "آدم", gender = Gender.MALE, fatherId = "c2_1", motherId = "c2_1s"),
            Person(id = "c2_1_2", name = "لينا", gender = Gender.FEMALE, fatherId = "c2_1", motherId = "c2_1s"),
            Person(id = "c2_2", name = "هدى", gender = Gender.FEMALE, fatherId = "c2", motherId = "c2s"),
            Person(id = "c2_3", name = "عمر", gender = Gender.MALE, fatherId = "c2", motherId = "c2s", spouseId = "c2_3s"),
            Person(id = "c2_3s", name = "سلمى", gender = Gender.FEMALE, spouseId = "c2_3"),
            Person(id = "c2_3_1", name = "زيد", gender = Gender.MALE, fatherId = "c2_3", motherId = "c2_3s"),
            Person(id = "c3", name = "خالد", gender = Gender.MALE, fatherId = "t9", motherId = "t9s", spouseId = "c3s"),
            Person(id = "c3s", name = "نورة", gender = Gender.FEMALE, spouseId = "c3"),
            Person(id = "c3_1", name = "فيصل", gender = Gender.MALE, fatherId = "c3", motherId = "c3s", spouseId = "c3_1s"),
            Person(id = "c3_1s", name = "ريم", gender = Gender.FEMALE, spouseId = "c3_1"),
            Person(id = "c3_1_1", name = "تركي", gender = Gender.MALE, fatherId = "c3_1", motherId = "c3_1s"),
            Person(id = "c3_2", name = "دانة", gender = Gender.FEMALE, fatherId = "c3", motherId = "c3s"),
            Person(id = "c4", name = "سارة", gender = Gender.FEMALE, fatherId = "t9", motherId = "t9s", spouseId = "c4s"),
            Person(id = "c4s", name = "سعد", gender = Gender.MALE, spouseId = "c4"),
            Person(id = "c4_1", name = "عبد العزيز", gender = Gender.MALE, fatherId = "c4", motherId = "c4s", spouseId = "c4_1s"),
            Person(id = "c4_1s", name = "لطيفة", gender = Gender.FEMALE, spouseId = "c4_1"),
            Person(id = "c4_1_1", name = "جود", gender = Gender.FEMALE, fatherId = "c4_1", motherId = "c4_1s"),
            Person(id = "c4_2", name = "لمى", gender = Gender.FEMALE, fatherId = "c4", motherId = "c4s"),
        )
        return FamilyTree(
            id = "ten-anc-${style.name.lowercase()}",
            title = "شجرة عائلة الغامدي",
            description = when (style) {
                TreeStyle.INVERTED_PYRAMID -> "الهرم المقلوب بالأشكال الهندسية المزخرفة"
                TreeStyle.GEOMETRIC_TREE -> "قالب الشجرة الهندسي بتفرع أفقي متناوب"
                else -> "تفرع أفقي متناوب للأغصان مع تسلسل الأجداد على الجذع"
            },
            rootPersonId = "t0",
            trunkPersonIds = (0..9).map { "t$it" },
            designerName = "سيف الدين العلي",
            designerTitle = "تصميم وإعداد",
            designerSignatureStrokes = sampleCalligraphyStrokes,
            persons = people,
            style = style,
        )
    }

    private fun multiOriginNineTrunkTree(): FamilyTree {
        val ancNames = listOf("ثروان", "عكرمة", "كرم", "فارس", "غالب", "عيادة", "حزوم", "علي", "أحمد")
        val persons = mutableListOf<Person>()
        val trunkIds = mutableListOf<String>()
        ancNames.forEachIndexed { idx, nm ->
            val id = "tr$idx"
            trunkIds += id
            persons += Person(
                id = id,
                name = nm,
                gender = Gender.MALE,
                fatherId = if (idx == 0) null else "tr${idx - 1}",
            )
        }
        // Wife attached to tr4 (middle trunk) and tr8 (top trunk)
        persons += Person(id = "w_top", name = "عائشة", gender = Gender.FEMALE, spouseId = "tr8")
        persons[8] = persons[8].copy(spouseId = "w_top")

        // Branching off multiple trunk ancestors: tr2, tr4, tr6, tr7, and tr8
        val groups = listOf(
            "tr2" to listOf("المحامدة", "البوفهد"),
            "tr4" to listOf("البوعلوان", "الفتلة"),
            "tr6" to listOf("البوريشة", "الكرابلة"),
            "tr7" to listOf("البوغانم", "البونمر"),
            "tr8" to listOf("سيف الدين", "صلاح الدين", "عبد الرحمن"),
        )
        groups.forEach { (tid, children) ->
            children.forEachIndexed { ci, cn ->
                val cid = "${tid}_c$ci"
                persons += Person(id = cid, name = cn, gender = Gender.MALE, fatherId = tid)
                persons += Person(id = "${cid}_g1", name = "خالد", gender = Gender.MALE, fatherId = cid)
                persons += Person(id = "${cid}_g2", name = "سارة", gender = Gender.FEMALE, fatherId = cid)
            }
        }

        return FamilyTree(
            id = "multiorigin-sample",
            title = "مشجر عشيرة متعددة الفروع والأصول",
            description = "جذع ديناميكي ممتد حسب عدد الأجداد مع تفرع الأصول والفروع وتوقيع المصمم",
            rootPersonId = "tr0",
            trunkPersonIds = trunkIds,
            designerName = "م. سيف الدين",
            designerTitle = "خط وتصميم",
            designerSignatureStrokes = sampleCalligraphyStrokes,
            persons = persons,
            style = TreeStyle.HERITAGE_GOLD,
        )
    }

    private fun crowdedTwelveChildrenTree(): FamilyTree {
        var tree = FamilyTree(
            id = "crowded-sample",
            title = "شجرة عائلة قحطان الكبيرة",
            description = "نموذج 12 فرعًا مزدحمًا مع تباعد الأوراق وتمييز الذكور والإناث وتسلسل الجذع",
            rootPersonId = "r",
            trunkAncestors = listOf("عبد الحميد", "سليمان", "ناصر", "قحطان"),
            designerName = "سيف الدين",
            designerTitle = "تصميم وإعداد",
            designerSignatureStrokes = sampleCalligraphyStrokes,
            style = TreeStyle.MEADOW_SKY,
        )
        tree = TreeOps.addPerson(tree, Person(id = "r", name = "سالم قحطان", gender = Gender.MALE))
        tree = TreeOps.addSpouse(tree, tree.person("r")!!, Person(id = "rw1", name = "عائشة", gender = Gender.FEMALE))
        val names = listOf(
            "أحمد" to Gender.MALE, "سارة" to Gender.FEMALE, "خالد" to Gender.MALE, "نورة" to Gender.FEMALE,
            "سيف الدين" to Gender.MALE, "مريم" to Gender.FEMALE, "صلاح الدين" to Gender.MALE, "هند" to Gender.FEMALE,
            "عمر" to Gender.MALE, "فاطمة" to Gender.FEMALE, "طارق" to Gender.MALE, "ليلى" to Gender.FEMALE,
        )
        names.forEachIndexed { idx, (nm, g) ->
            val cid = "c$idx"
            val sid = "s$idx"
            tree = TreeOps.addChild(tree, tree.person("r")!!, Person(id = cid, name = nm, gender = g), otherParentId = "rw1")
            tree = TreeOps.addSpouse(
                tree,
                tree.person(cid)!!,
                Person(id = sid, name = if (g == Gender.MALE) "سلمى" else "سعد", gender = if (g == Gender.MALE) Gender.FEMALE else Gender.MALE),
            )
            tree = TreeOps.addChild(tree, tree.person(cid)!!, Person(id = "g${idx}a", name = "يوسف", gender = Gender.MALE), otherParentId = sid)
            tree = TreeOps.addChild(tree, tree.person(cid)!!, Person(id = "g${idx}b", name = "دانة", gender = Gender.FEMALE), otherParentId = sid)
        }
        return tree
    }

    private fun sixChildMultiWifeTree(): FamilyTree {
        var tree = FamilyTree(
            id = "talib-sample",
            title = "شجرة عائلة طالب عبد الحميد",
            description = "نموذج 6 أبناء وبنات وتعدد زوجات في 4 أجيال",
            rootPersonId = "r",
            trunkAncestors = listOf("عبد الحميد", "سليمان", "ناصر", "قحطان"),
            designerName = "سيف الدين",
            designerTitle = "تصميم وإعداد",
            designerSignatureStrokes = sampleCalligraphyStrokes,
            style = TreeStyle.MEADOW_SKY,
        )
        tree = TreeOps.addPerson(tree, Person(id = "r", name = "طالب عبد الحميد", gender = Gender.MALE))
        tree = TreeOps.addSpouse(tree, tree.person("r")!!, Person(id = "rw1", name = "فاطمة", gender = Gender.FEMALE))
        val childrenSpecs = listOf(
            Triple("سيف الدين", Gender.MALE, "سارة"),
            Triple("صلاح الدين", Gender.MALE, "نورة"),
            Triple("فاطمة", Gender.FEMALE, "سعد"),
            Triple("نور الدين", Gender.MALE, "مريم"),
            Triple("خديجة", Gender.FEMALE, "عمر"),
            Triple("عبد الرحمن", Gender.MALE, "هند"),
        )
        childrenSpecs.forEachIndexed { idx, (nm, gender, spouseName) ->
            val cid = "c$idx"
            val sid = "cw${idx}_1"
            tree = TreeOps.addChild(tree, tree.person("r")!!, Person(id = cid, name = nm, gender = gender), otherParentId = "rw1")
            tree = TreeOps.addSpouse(
                tree,
                tree.person(cid)!!,
                Person(
                    id = sid,
                    name = spouseName,
                    gender = if (gender == Gender.MALE) Gender.FEMALE else Gender.MALE,
                ),
            )
            if (idx == 1) {
                tree = TreeOps.addSpouse(tree, tree.person(cid)!!, Person(id = "cw${idx}_2", name = "عائشة", gender = Gender.FEMALE))
            }
            tree = TreeOps.addChild(tree, tree.person(cid)!!, Person(id = "g${idx}_1", name = "ابن $nm", gender = Gender.MALE), otherParentId = sid)
            tree = TreeOps.addChild(tree, tree.person(cid)!!, Person(id = "g${idx}_2", name = "بنت $nm", gender = Gender.FEMALE), otherParentId = sid)
        }
        tree = TreeOps.addChild(tree, tree.person("g1_1")!!, Person(id = "gg1", name = "الحفيد زيد", gender = Gender.MALE))
        return tree
    }

    private fun resDir(): File {
        val candidates = listOf(
            File("src/main/res/drawable-nodpi"),
            File("app/src/main/res/drawable-nodpi"),
        )
        return candidates.first { it.exists() }
    }

    private fun b64(file: File, mime: String): String {
        val encoded = Base64.getEncoder().encodeToString(file.readBytes())
        return "data:$mime;base64,$encoded"
    }

    private fun limbSvg(limb: OakLimb, w: Float, h: Float): String {
        val samples = CanopyFoliage.sampleLimb(limb, stepsPerSeg = 18)
        if (samples.size < 2) return ""
        val leftPts = samples.map { s -> "%.1f,%.1f".format(s.x + s.nx * s.halfWidth, s.y + s.ny * s.halfWidth) }
        val rightPtsRaw = samples.map { s -> "%.1f,%.1f".format(s.x - s.nx * s.halfWidth, s.y - s.ny * s.halfWidth) }
        val litPts = mutableListOf<String>()
        val furrowPts = mutableListOf<String>()
        var wSum = 0f
        for (s in samples) {
            val dot = s.nx * 0.7f - s.ny * 0.7f
            val lx = if (dot >= 0f) s.nx else -s.nx
            val ly = if (dot >= 0f) s.ny else -s.ny
            litPts += "%.1f,%.1f".format(s.x + lx * s.halfWidth * 0.44f, s.y + ly * s.halfWidth * 0.44f)
            furrowPts += "%.1f,%.1f".format(s.x - lx * s.halfWidth * 0.36f, s.y - ly * s.halfWidth * 0.36f)
            wSum += s.halfWidth * 2f
        }
        val dPoly = "M " + (leftPts + rightPtsRaw.reversed()).joinToString(" L ") + " Z"
        val dLeft = "M " + leftPts.joinToString(" L ")
        val dRight = "M " + rightPtsRaw.joinToString(" L ")
        val dLit = "M " + litPts.joinToString(" L ")
        val dFurrow = "M " + furrowPts.joinToString(" L ")
        val avgW = wSum / samples.size
        val hiW = min(4.8f, maxOf(1.0f, avgW * 0.13f))
        val grW = min(4.2f, maxOf(0.9f, avgW * 0.11f))

        val defs = StringBuilder()
        var maskAttr = ""
        if (limb.softRoot && samples.size >= 4) {
            maskSeq += 1
            val id = "rf_$maskSeq"
            val p0 = samples[0]
            val pK = samples[min(6, samples.lastIndex)]
            val dx = pK.x - p0.x
            val dy = pK.y - p0.y
            val dirLen = hypot(dx, dy).coerceAtLeast(1f)
            val totalLen = hypot(samples.last().x - p0.x, samples.last().y - p0.y).coerceAtLeast(1f)
            val fadeLen = min(96f, min(totalLen * 0.45f, maxOf(64f, totalLen * 0.36f)))
            val fx1 = p0.x + (dx / dirLen) * fadeLen
            val fy1 = p0.y + (dy / dirLen) * fadeLen
            defs.append(
                """
                <linearGradient id="g_$id" gradientUnits="userSpaceOnUse" x1="${p0.x}" y1="${p0.y}" x2="$fx1" y2="$fy1" spreadMethod="pad">
                  <stop offset="0%" stop-color="#000000"/>
                  <stop offset="25%" stop-color="#555555"/>
                  <stop offset="58%" stop-color="#CCCCCC"/>
                  <stop offset="100%" stop-color="#FFFFFF"/>
                </linearGradient>
                <mask id="$id" maskUnits="userSpaceOnUse" x="0" y="0" width="$w" height="$h">
                  <rect x="0" y="0" width="$w" height="$h" fill="url(#g_$id)"/>
                </mask>
                """.trimIndent(),
            )
            maskAttr = """ mask="url(#$id)""""
        }

        val fillStyle = if (avgW >= 11f) """fill="url(#oakLimbBark)"""" else """fill="url(#oakBark)""""
        val last = samples.last()
        val capSvg = if (last.halfWidth > 0.8f) {
            """<circle cx="%.1f" cy="%.1f" r="%.2f" $fillStyle stroke="none"/>""".format(last.x, last.y, last.halfWidth)
        } else ""
        val capShadeSvg = if (avgW >= 11f && last.halfWidth > 0.8f) {
            """<circle cx="%.1f" cy="%.1f" r="%.2f" fill="url(#oakLimbShade)" stroke="none"/>""".format(last.x, last.y, last.halfWidth)
        } else ""
        return buildString {
            append(defs)
            append("""<g$maskAttr>""")
            append("""<path d="$dPoly" fill="rgba(28,16,7,0.12)" transform="translate(2,3.5)"/>""")
            append("""<path d="$dPoly" $fillStyle stroke="none"/>""")
            append(capSvg)
            if (avgW >= 11f) {
                append("""<path d="$dPoly" fill="url(#oakLimbShade)" stroke="none"/>""")
                append(capShadeSvg)
            }
            append("""<path d="$dLeft" fill="none" stroke="rgba(43,28,14,0.65)" stroke-width="0.8" stroke-linecap="round"/>""")
            append("""<path d="$dRight" fill="none" stroke="rgba(43,28,14,0.65)" stroke-width="0.8" stroke-linecap="round"/>""")
            append("""<path d="$dFurrow" fill="none" stroke="rgba(36,22,11,0.32)" stroke-width="$grW" stroke-linecap="round"/>""")
            append("""<path d="$dLit" fill="none" stroke="rgba(176,137,90,0.38)" stroke-width="$hiW" stroke-linecap="round"/>""")
            append("</g>")
        }
    }

    private fun dynamicTrunkSvg(layout: TreeLayout, barkUri: String, rootsUri: String): String {
        val trunk = layout.trunkGeometry ?: return ""
        val cx = trunk.centerX
        val topY = trunk.topY
        val bottomY = trunk.bottomY
        val topHW = trunk.topWidth * 0.5f
        val botHW = trunk.bottomWidth * 0.5f
        val collarHW = botHW * 1.12f

        val steps = 36
        val leftPts = mutableListOf<Pair<Float, Float>>()
        val rightPts = mutableListOf<Pair<Float, Float>>()
        val bodyBottom = bottomY + 12f
        val bodyTop = topY - 12f
        val topPlaqueUpperEdge = trunk.plaques.lastOrNull()?.let { it.cy - it.height * 0.56f } ?: (bodyTop + 34f)
        val topCapHalfW = if (trunk.hasLowerSideBranches) topHW * 0.36f else topHW * 0.62f
        val span = (bodyBottom - bodyTop).coerceAtLeast(1f)
        for (i in 0..steps) {
            val f = i / steps.toFloat()
            val y = bodyTop + f * span
            var baseHalf = topHW + (botHW - topHW) * f
            if (y < topPlaqueUpperEdge && topPlaqueUpperEdge > bodyTop) {
                val uTop = ((topPlaqueUpperEdge - y) / (topPlaqueUpperEdge - bodyTop)).coerceIn(0f, 1f)
                val smoothU = uTop * uTop * (3f - 2f * uTop)
                baseHalf += (topCapHalfW - baseHalf) * smoothU
            }
            val rootFlare = if (f > 0.78f) ((f - 0.78f) / 0.22f).let { u -> u * u * (botHW * 0.14f) } else 0f
            val wobble = sin(f * Math.PI).toFloat() * -2.2f
            val barkL = sin(y * 0.045f) * 2.0f
            val barkR = kotlin.math.cos(y * 0.041f) * 2.0f
            val hw = baseHalf + rootFlare
            leftPts += (cx + wobble - hw + barkL) to y
            rightPts += (cx + wobble + hw + barkR) to y
        }
        val bodyPathD = buildString {
            append("M %.1f,%.1f ".format(leftPts.first().first, leftPts.first().second))
            append("Q %.1f,%.1f %.1f,%.1f ".format(cx, bodyTop - 22f, rightPts.first().first, rightPts.first().second))
            for (i in 1..steps) append("L %.1f,%.1f ".format(rightPts[i].first, rightPts[i].second))
            append("L %.1f,%.1f ".format(leftPts.last().first, leftPts.last().second))
            for (i in steps downTo 0) append("L %.1f,%.1f ".format(leftPts[i].first, leftPts[i].second))
            append("Z")
        }

        val rootDrawW = trunk.bottomWidth * 3.26f
        val rootDrawH = rootDrawW * (415f / 720f)
        val rLeft = cx - rootDrawW * 0.5f
        val rTop = bottomY - rootDrawH * 0.50f

        return """
            <pattern id="oakBarkPat" patternUnits="userSpaceOnUse" x="${cx - 120f}" y="$bodyTop" width="240" height="240">
              <image href="$barkUri" x="0" y="0" width="240" height="240" preserveAspectRatio="none"/>
            </pattern>
            <pattern id="oakLimbBark" patternUnits="userSpaceOnUse" x="0" y="0" width="180" height="180">
              <image href="$barkUri" x="0" y="0" width="180" height="180" preserveAspectRatio="none"/>
            </pattern>
            <linearGradient id="oakLimbShade" x1="0%" y1="50%" x2="100%" y2="50%">
              <stop offset="0%" stop-color="#241408" stop-opacity="0.54"/>
              <stop offset="36%" stop-color="#4E3520" stop-opacity="0.18"/>
              <stop offset="68%" stop-color="#C49964" stop-opacity="0.16"/>
              <stop offset="100%" stop-color="#201106" stop-opacity="0.50"/>
            </linearGradient>
            <linearGradient id="oakTrunkCylShade" gradientUnits="userSpaceOnUse" x1="${cx - collarHW}" y1="0" x2="${cx + collarHW}" y2="0">
              <stop offset="0%" stop-color="#1A0E06" stop-opacity="0.54"/>
              <stop offset="22%" stop-color="#28170B" stop-opacity="0.22"/>
              <stop offset="45%" stop-color="#FFFFFF" stop-opacity="0.0"/>
              <stop offset="65%" stop-color="#DAB074" stop-opacity="0.16"/>
              <stop offset="85%" stop-color="#26150A" stop-opacity="0.27"/>
              <stop offset="100%" stop-color="#180D05" stop-opacity="0.51"/>
            </linearGradient>
            <path d="$bodyPathD" fill="rgba(20,32,8,0.16)" transform="translate(3,4)"/>
            <path d="$bodyPathD" fill="url(#oakBarkPat)" stroke="#2B1C0E" stroke-width="1.4"/>
            <path d="$bodyPathD" fill="url(#oakTrunkCylShade)" stroke="none"/>
            <image href="$rootsUri" x="$rLeft" y="$rTop" width="$rootDrawW" height="$rootDrawH" preserveAspectRatio="none"/>
        """.trimIndent()
    }

    private fun writeHtmlPreview(tree: FamilyTree, out: File) {
        maskSeq = 0
        val res = resDir()
        val posterUri = b64(File(res, if (tree.style == TreeStyle.MEADOW_SKY) "poster_meadow_base.jpg" else "poster_parchment_base.jpg"), "image/jpeg")
        val barkUri = b64(File(res, "oak_bark_texture.jpg"), "image/jpeg")
        val rootsUri = b64(File(res, "oak_trunk_roots.png"), "image/png")
        val emeraldUri = b64(File(res, "leaf_emerald.png"), "image/png")
        val oliveUri = b64(File(res, "leaf_olive.png"), "image/png")
        val goldUri = b64(File(res, "leaf_gold.png"), "image/png")
        val creamUri = b64(File(res, "leaf_cream.png"), "image/png")
        val roseUri = b64(File(res, "leaf_rose.png"), "image/png")
        val roseDeepUri = b64(File(res, "leaf_rose_deep.png"), "image/png")
        val blushCreamUri = b64(File(res, "leaf_blush_cream.png"), "image/png")

        fun leafUriFor(role: LeafRole, gender: Gender): String = when {
            role == LeafRole.COMPANION_SPOUSE && gender == Gender.FEMALE -> blushCreamUri
            role == LeafRole.COMPANION_SPOUSE -> creamUri
            gender == Gender.FEMALE && (role == LeafRole.ORIGIN_MAJOR || role == LeafRole.ORIGIN_BRANCH) -> roseDeepUri
            gender == Gender.FEMALE -> roseUri
            role == LeafRole.ORIGIN_MAJOR -> goldUri
            role == LeafRole.ORIGIN_BRANCH -> oliveUri
            role == LeafRole.TERMINAL_LEAF -> emeraldUri
            else -> creamUri
        }

        val layout = TreeLayoutEngine.build(tree)
        val w = layout.posterBounds.width
        val h = layout.posterBounds.height

        fun cartoucheSvgD(cx: Float, cy: Float, pw: Float, ph: Float): String {
            val hw = pw * 0.5f
            val hh = ph * 0.5f
            val tabW = minOf(hw * 0.14f, hh * 0.52f)
            return "M ${cx - hw + tabW},${cy - hh * 0.90f} " +
                "C ${cx - hw * 0.25f},${cy - hh * 1.04f} ${cx + hw * 0.25f},${cy - hh * 1.04f} ${cx + hw - tabW},${cy - hh * 0.90f} " +
                "Q ${cx + hw - tabW * 0.10f},${cy - hh * 0.56f} ${cx + hw},$cy " +
                "Q ${cx + hw - tabW * 0.10f},${cy + hh * 0.56f} ${cx + hw - tabW},${cy + hh * 0.90f} " +
                "C ${cx + hw * 0.25f},${cy + hh * 1.04f} ${cx - hw * 0.25f},${cy + hh * 1.04f} ${cx - hw + tabW},${cy + hh * 0.90f} " +
                "Q ${cx - hw + tabW * 0.10f},${cy + hh * 0.56f} ${cx - hw},$cy " +
                "Q ${cx - hw + tabW * 0.10f},${cy - hh * 0.56f} ${cx - hw + tabW},${cy - hh * 0.90f} Z"
        }

        val dynamicTrunk: String
        val mainLimbsSvg: String
        val childLimbsSvg: String
        val peopleSvg: String
        val plaquesSvg: String

        if (tree.style.isGeometric) {
            fun diamondSvg(x: Float, y: Float, r: Float): String =
                """<polygon points="$x,${y - r} ${x + r},$y $x,${y + r} ${x - r},$y" fill="#D9AB4E" stroke="#6B4917" stroke-width="1.0"/>"""

            fun octagonPts(cx: Float, cy: Float, cw: Float, ch: Float, cut: Float): String {
                val hw = cw * 0.5f; val hh = ch * 0.5f; val c = minOf(cut, hw * 0.34f, hh * 0.44f)
                return "${cx - hw + c},${cy - hh} ${cx + hw - c},${cy - hh} ${cx + hw},${cy - hh + c} ${cx + hw},${cy + hh - c} " +
                    "${cx + hw - c},${cy + hh} ${cx - hw + c},${cy + hh} ${cx - hw},${cy + hh - c} ${cx - hw},${cy - hh + c}"
            }

            val bd: GeoBackdrop? = layout.geoBackdrop
            dynamicTrunk = if (bd == null) "" else if (bd.isTreeTemplate) {
                val tTopY = bd.trunkTopY - 16f
                val tBotY = bd.trunkBottomY + 18f
                val tHalf = bd.trunkTopW * 0.5f
                val bHalf = bd.trunkBottomW * 0.5f
                """<ellipse cx="${bd.crownCx}" cy="${bd.crownCy}" rx="${bd.crownRx}" ry="${bd.crownRy}" fill="rgba(220,231,210,0.34)" stroke="#B08A44" stroke-width="1.8" stroke-opacity="0.34"/>
                   |<ellipse cx="${bd.crownCx}" cy="${bd.crownCy}" rx="${bd.crownRx - 14f}" ry="${bd.crownRy - 14f}" fill="none" stroke="#9D7A3B" stroke-width="1.0" stroke-dasharray="8 6" stroke-opacity="0.28"/>
                   |<polygon points="${bd.crownCx - tHalf},$tTopY ${bd.crownCx + tHalf},$tTopY ${bd.crownCx + bHalf},$tBotY ${bd.crownCx - bHalf},$tBotY" fill="rgba(248,236,204,0.44)" stroke="#A78039" stroke-width="1.8" stroke-opacity="0.45"/>
                   |<polygon points="${bd.pedestalX - 150f},$tBotY ${bd.pedestalX + 150f},$tBotY ${bd.pedestalX + 184f},${tBotY + 24f} ${bd.pedestalX - 184f},${tBotY + 24f}" fill="url(#cartoucheTop)" stroke="#9A7127" stroke-width="1.8" opacity="0.82"/>
                   |<polygon points="${bd.pedestalX - 210f},${tBotY + 24f} ${bd.pedestalX + 210f},${tBotY + 24f} ${bd.pedestalX + 236f},${tBotY + 44f} ${bd.pedestalX - 236f},${tBotY + 44f}" fill="url(#cartoucheTop)" stroke="#9A7127" stroke-width="1.8" opacity="0.72"/>""".trimMargin()
            } else {
                val px = bd.pedestalX; val py = bd.pedestalY
                """<line x1="$px" y1="$py" x2="$px" y2="${py + 22f}" stroke="#8B6323" stroke-width="2.6"/>
                   |<polygon points="${px - 74f},${py + 22f} ${px + 74f},${py + 22f} ${px + 92f},${py + 38f} ${px - 92f},${py + 38f}" fill="url(#cartoucheTop)" stroke="#8C631E" stroke-width="1.8" opacity="0.88"/>
                   |${diamondSvg(px, py + 22f, 4.4f)}""".trimMargin()
            }

            mainLimbsSvg = layout.geoPaths.joinToString("\n") { conn ->
                val pts = conn.points
                if (pts.size < 2) "" else if (conn.isSpouseBar) {
                    val p0 = pts.first(); val p1 = pts.last()
                    """<line x1="${p0.x}" y1="${p0.y - 1.5f}" x2="${p1.x}" y2="${p1.y - 1.5f}" stroke="#8B6425" stroke-width="1.2"/>
                       |<line x1="${p0.x}" y1="${p0.y + 1.5f}" x2="${p1.x}" y2="${p1.y + 1.5f}" stroke="#8B6425" stroke-width="1.2"/>""".trimMargin()
                } else {
                    val d = buildString {
                        append("M ${pts[0].x},${pts[0].y} ")
                        if (pts.size == 2 || conn.cornerRadius <= 0.5f) {
                            for (i in 1 until pts.size) append("L ${pts[i].x},${pts[i].y} ")
                        } else {
                            for (i in 1 until pts.lastIndex) {
                                val prev = pts[i - 1]; val cur = pts[i]; val next = pts[i + 1]
                                val d1 = hypot(cur.x - prev.x, cur.y - prev.y).coerceAtLeast(1f)
                                val d2 = hypot(next.x - cur.x, next.y - cur.y).coerceAtLeast(1f)
                                val r = minOf(conn.cornerRadius, minOf(d1, d2) * 0.42f)
                                val ax = cur.x - (cur.x - prev.x) / d1 * r
                                val ay = cur.y - (cur.y - prev.y) / d1 * r
                                val bx = cur.x + (next.x - cur.x) / d2 * r
                                val by = cur.y + (next.y - cur.y) / d2 * r
                                append("L $ax,$ay Q ${cur.x},${cur.y} $bx,$by ")
                            }
                            append("L ${pts.last().x},${pts.last().y}")
                        }
                    }
                    val col = if (conn.isMainSpine) "#7C5824" else "#8A662F"
                    val hl = if (conn.isMainSpine && conn.strokeWidth >= 3.8f) """<path d="$d" fill="none" stroke="#E1BC6A" stroke-width="1.25"/>""" else ""
                    """<path d="$d" fill="none" stroke="$col" stroke-width="${conn.strokeWidth}" stroke-linecap="round"/>$hl"""
                }
            } + "\n" + layout.geoJoints.joinToString("\n") { j -> diamondSvg(j.x, j.y, j.radius) }
            childLimbsSvg = ""

            peopleSvg = layout.cards.joinToString("\n") { card ->
                val cx = card.centerX; val cy = card.centerY; val cw = card.width; val ch = card.height
                val isFem = card.person.gender == Gender.FEMALE
                val (bg, oStr, iStr, txtCol) = when {
                    card.role == LeafRole.TRUNK_FOUNDER -> listOf("url(#cartoucheTop)", "#8C631E", "#C89B42", "#201307")
                    card.role == LeafRole.COMPANION_SPOUSE && isFem -> listOf("#F8E5EC", "#A9607A", "#D3A4B4", "#381422")
                    card.role == LeafRole.COMPANION_SPOUSE -> listOf("#ECE5CE", "#6A5A32", "#BFA466", "#251E0E")
                    isFem && (card.role == LeafRole.ORIGIN_MAJOR || card.role == LeafRole.ORIGIN_BRANCH) -> listOf("#F3CEDB", "#9E4C6A", "#CC89A2", "#35101F")
                    card.role == LeafRole.ORIGIN_MAJOR || card.role == LeafRole.ORIGIN_BRANCH -> listOf("#EED69A", "#8A621C", "#C59A45", "#241708")
                    isFem -> listOf("#F6D9E4", "#A85270", "#C48A9D", "#36111F")
                    else -> listOf("#D2E9DA", "#235E42", "#A98338", "#102F21")
                }
                val shape = if (card.role == LeafRole.TRUNK_FOUNDER) {
                    val oD = cartoucheSvgD(cx, cy, cw, ch)
                    val iD = cartoucheSvgD(cx, cy, cw - 8.5f, ch - 7.5f)
                    """<path d="$oD" fill="$bg" stroke="$oStr" stroke-width="2.2" filter="url(#leafShadow)"/>
                       |<path d="$iD" fill="none" stroke="$iStr" stroke-width="1.0"/>
                       |${diamondSvg(cx - cw * 0.5f + 1f, cy, 3.4f)}${diamondSvg(cx + cw * 0.5f - 1f, cy, 3.4f)}""".trimMargin()
                } else {
                    val cut = if (card.role == LeafRole.COMPANION_SPOUSE) 9f else 11f
                    val oP = octagonPts(cx, cy, cw, ch, cut)
                    val iP = octagonPts(cx, cy, cw - 7.5f, ch - 7f, cut * 0.72f)
                    """<polygon points="$oP" fill="$bg" stroke="$oStr" stroke-width="1.85" filter="url(#leafShadow)"/>
                       |<polygon points="$iP" fill="none" stroke="$iStr" stroke-width="0.9"/>""".trimMargin()
                }
                val label = shortArabicLeafName(card.person.name)
                val fs = minOf(ch * 0.52f, 24f * card.leafScale.coerceAtLeast(0.72f)).let { s -> if (label.length > 8) s * 0.85f else s }
                """<g>$shape<text x="$cx" y="$cy" text-anchor="middle" dominant-baseline="central" font-family="Sakkal Majalla, Amiri, Arial" font-weight="700" font-size="$fs" fill="$txtCol">${esc(label)}</text></g>"""
            }
            plaquesSvg = ""
        } else {
            dynamicTrunk = dynamicTrunkSvg(layout, barkUri, rootsUri)
            mainLimbsSvg = layout.limbs.filter { it.softRoot }.joinToString("\n") { limbSvg(it, w, h) }
            childLimbsSvg = layout.limbs.filter { !it.softRoot }.joinToString("\n") { limbSvg(it, w, h) }

            peopleSvg = layout.cards.filter { it.role != LeafRole.TRUNK_FOUNDER }.joinToString("\n") { card ->
                val hPx = card.height
                val wPx = card.width
                val uri = leafUriFor(card.role, card.person.gender)
                val label = shortArabicLeafName(card.person.name)
                val isFemale = card.person.gender == Gender.FEMALE
                val light = card.role == LeafRole.TERMINAL_LEAF && !isFemale
                val fill = when {
                    light -> "#FFFDF6"
                    isFemale -> "#2B0F19"
                    else -> "#1E1308"
                }
                val halo = when {
                    light -> "rgba(18, 42, 22, 0.88)"
                    isFemale -> "rgba(255, 245, 248, 0.90)"
                    else -> "rgba(255, 252, 238, 0.86)"
                }
                val cxT = card.centerX
                val cyT = card.centerY
                val parts = label.split(" ").filter { it.isNotEmpty() }
                val textSvg = if (parts.size == 2 && label.length >= 7) {
                    val twoSize = (if (hPx <= 98f * card.leafScale) 18.5f else 21.0f) * card.leafScale
                    val lineGap = twoSize * 1.05f
                    """<text x="$cxT" y="${cyT - lineGap * 0.5f}" text-anchor="middle" dominant-baseline="central" font-family="Sakkal Majalla, Amiri, Arial" font-weight="700" font-size="$twoSize" fill="$fill" stroke="$halo" stroke-width="2.8" paint-order="stroke">${esc(parts[0])}</text>
                       |  <text x="$cxT" y="${cyT + lineGap * 0.5f}" text-anchor="middle" dominant-baseline="central" font-family="Sakkal Majalla, Amiri, Arial" font-weight="700" font-size="$twoSize" fill="$fill" stroke="$halo" stroke-width="2.8" paint-order="stroke">${esc(parts[1])}</text>""".trimMargin()
                } else {
                    val baseSize = when {
                        hPx <= 98f * card.leafScale -> 23.0f * card.leafScale
                        label.length >= 8 -> 20.0f * card.leafScale
                        label.length >= 5 -> 25.0f * card.leafScale
                        else -> 27.5f * card.leafScale
                    }
                    """<text x="$cxT" y="$cyT" text-anchor="middle" dominant-baseline="central" font-family="Sakkal Majalla, Amiri, Arial" font-weight="700" font-size="$baseSize" fill="$fill" stroke="$halo" stroke-width="3.2" paint-order="stroke">${esc(label)}</text>"""
                }
                val petX = leafPetioleXFrac(card.role, card.person.gender)
                """<g>
                   |  <g transform="translate(${card.stemX},${card.stemY}) rotate(${card.tiltDegrees})">
                   |    <image href="$uri" x="${-wPx * petX}" y="${-hPx * 0.96f}" width="$wPx" height="$hPx" preserveAspectRatio="none" filter="url(#leafShadow)"/>
                   |  </g>
                   |  $textSvg
                   |</g>""".trimMargin()
            }

            plaquesSvg = layout.trunkGeometry?.plaques?.joinToString("\n") { plaque ->
                val label = shortArabicLeafName(plaque.person.name)
                val cx = plaque.cx
                val cy = plaque.cy
                val pw = plaque.width
                val ph = plaque.height
                val outerD = cartoucheSvgD(cx, cy, pw, ph)
                val innerD = cartoucheSvgD(cx, cy, pw - 7f, ph - 6.5f)
                val fillUrl = if (plaque.isTopTrunk) "url(#cartoucheTop)" else "url(#cartoucheFill)"
                val strokeColor = if (plaque.isTopTrunk) "#7D5618" else "#8B6422"
                val strokeW = if (plaque.isTopTrunk) "2.2" else "1.8"
                val fs = minOf(ph * 0.56f, 24f).let { s -> if (label.length > 8) s * 0.85f else s }
                """<g>
                   |  <path d="$outerD" fill="rgba(26,15,5,0.28)" transform="translate(0,3)"/>
                   |  <path d="$outerD" fill="$fillUrl" stroke="$strokeColor" stroke-width="$strokeW"/>
                   |  <path d="$innerD" fill="none" stroke="rgba(214,181,104,0.82)" stroke-width="0.85"/>
                   |  <text x="$cx" y="$cy" text-anchor="middle" dominant-baseline="central" font-family="Sakkal Majalla, Amiri, Arial" font-weight="700" font-size="$fs" fill="#241408">${esc(label)}</text>
                   |</g>""".trimMargin()
            }.orEmpty()
        }

        val sigStrokes = tree.designerSignatureStrokes.filter { it.points.size >= 4 }
        val sigSvg = if (tree.designerName.isNotBlank() || sigStrokes.isNotEmpty()) {
            val isMeadow = tree.style == TreeStyle.MEADOW_SKY
            val cxSig = 275f
            val bottom = h - 245f
            val padW = 186f
            val padH = 54f
            val padLeft = cxSig - padW * 0.5f
            val totalH = if (sigStrokes.isNotEmpty()) 118f else 68f
            val top = bottom - totalH
            val ruleY = top + 28f
            val titleTxt = tree.designerTitle.ifBlank { "تصميم وإعداد" }
            val titleCol = if (isMeadow) "#F4DC9C" else "#7D5618"
            val inkCol = if (isMeadow) "#FFF8E2" else "#2C1A0C"
            val ruleCol = if (isMeadow) "#E5C46E" else "#9C7228"
            val haloCol = if (isMeadow) "rgba(18,26,8,0.78)" else "none"
            val titleStroke = if (isMeadow) """stroke="$haloCol" stroke-width="3.0" paint-order="stroke"""" else ""
            val nameStroke = if (isMeadow) """stroke="$haloCol" stroke-width="3.4" paint-order="stroke"""" else ""

            val strokePaths = sigStrokes.joinToString("\n") { st ->
                val padTop = ruleY + 6f
                val pts = st.points
                val d = buildString {
                    var px = padLeft + pts[0] * padW
                    var py = padTop + pts[1] * padH
                    append("M %.1f,%.1f ".format(px, py))
                    var i = 2
                    while (i + 1 < pts.size) {
                        val xi = padLeft + pts[i] * padW
                        val yi = padTop + pts[i + 1] * padH
                        append("Q %.1f,%.1f %.1f,%.1f ".format(px, py, (px + xi) * 0.5f, (py + yi) * 0.5f))
                        px = xi
                        py = yi
                        i += 2
                    }
                    append("L %.1f,%.1f ".format(px, py))
                }
                val glow = if (isMeadow) """<path d="$d" fill="none" stroke="rgba(18,26,8,0.78)" stroke-width="4.6" stroke-linecap="round" stroke-linejoin="round"/>""" else ""
                """$glow<path d="$d" fill="none" stroke="$inkCol" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"/>"""
            }
            val diamondD = "M $cxSig,${ruleY - 3.5f} L ${cxSig + 3.5f},$ruleY L $cxSig,${ruleY + 3.5f} L ${cxSig - 3.5f},$ruleY Z"
            val nameEl = if (tree.designerName.isNotBlank()) {
                """<text x="$cxSig" y="${bottom - 6f}" text-anchor="middle" dominant-baseline="central" font-family="Sakkal Majalla, Amiri, Arial" font-weight="700" font-size="24" fill="$inkCol" $nameStroke>${esc(tree.designerName)}</text>"""
            } else ""
            """<g id="designer-signature">
               |  <text x="$cxSig" y="${top + 16f}" text-anchor="middle" dominant-baseline="central" font-family="Tajawal, Sakkal Majalla, Arial" font-weight="700" font-size="18" fill="$titleCol" $titleStroke>${esc(titleTxt)}</text>
               |  <line x1="${cxSig - 64f}" y1="$ruleY" x2="${cxSig - 8f}" y2="$ruleY" stroke="$ruleCol" stroke-width="1.0" opacity="0.75"/>
               |  <line x1="${cxSig + 8f}" y1="$ruleY" x2="${cxSig + 64f}" y2="$ruleY" stroke="$ruleCol" stroke-width="1.0" opacity="0.75"/>
               |  <path d="$diamondD" fill="$ruleCol" opacity="0.80"/>
               |  $strokePaths
               |  $nameEl
               |</g>""".trimMargin()
        } else ""

        val html = """<!DOCTYPE html>
<html lang="ar" dir="rtl"><head><meta charset="utf-8" /><style>html,body{margin:0;padding:0;width:${w.toInt()}px;height:${h.toInt()}px;overflow:hidden;}</style></head>
<body><svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $w $h" width="${w.toInt()}" height="${h.toInt()}">
<defs>
  <linearGradient id="oakBark" x1="0%" y1="50%" x2="100%" y2="50%"><stop offset="0%" stop-color="#3A2717"/><stop offset="48%" stop-color="#594028"/><stop offset="100%" stop-color="#7E5E3D"/></linearGradient>
  <linearGradient id="oakTrunkCyl" x1="0%" y1="50%" x2="100%" y2="50%"><stop offset="0%" stop-color="#28190D"/><stop offset="20%" stop-color="#3F2917"/><stop offset="45%" stop-color="#63452A"/><stop offset="66%" stop-color="#8A6540"/><stop offset="85%" stop-color="#5A3D23"/><stop offset="100%" stop-color="#332011"/></linearGradient>
  <linearGradient id="cartoucheTop" x1="50%" y1="0%" x2="50%" y2="100%"><stop offset="0%" stop-color="#FFF8DF"/><stop offset="52%" stop-color="#F3DFAF"/><stop offset="100%" stop-color="#E3C88B"/></linearGradient>
  <linearGradient id="cartoucheFill" x1="50%" y1="0%" x2="50%" y2="100%"><stop offset="0%" stop-color="#FFFDF5"/><stop offset="52%" stop-color="#F5E9CE"/><stop offset="100%" stop-color="#E6D4AE"/></linearGradient>
  <filter id="leafShadow" x="-15%" y="-15%" width="130%" height="130%"><feDropShadow dx="1.5" dy="3.5" stdDeviation="2.6" flood-color="#1A210F" flood-opacity="0.28"/></filter>
  <filter id="titleShadow" x="-10%" y="-10%" width="120%" height="120%"><feDropShadow dx="0" dy="2" stdDeviation="2.2" flood-color="#FFFFFF" flood-opacity="0.78"/></filter>
</defs>
<image href="$posterUri" x="0" y="0" width="$w" height="$h" preserveAspectRatio="none"/>
<text x="${w / 2}" y="118" text-anchor="middle" dominant-baseline="central" font-family="Aldhabi, Sakkal Majalla, Arial" font-size="94" fill="#2C1A0C" filter="url(#titleShadow)">${esc(tree.title)}</text>
<text x="${w / 2}" y="182" text-anchor="middle" dominant-baseline="central" font-family="Sakkal Majalla, Arial" font-size="29" font-weight="700" fill="#4E3722" filter="url(#titleShadow)">${esc(tree.description)}</text>
<text x="${w / 2}" y="232" text-anchor="middle" dominant-baseline="central" font-family="Arabic Typesetting, Sakkal Majalla, Arial" font-size="34" fill="#3A2513" opacity="0.92">﴿ يَا أَيُّهَا النَّاسُ إِنَّا خَلَقْنَاكُمْ مِنْ ذَكَرٍ وَأُنْثَىٰ وَجَعَلْنَاكُمْ شُعُوبًا وَقَبَائِلَ لِتَعَارَفُوا ۚ إِنَّ أَكْرَمَكُمْ عِنْدَ اللَّهِ أَتْقَاكُمْ ﴾</text>
<g id="dynamic-trunk">$dynamicTrunk</g>
<g id="main-branches">$mainLimbsSvg</g>
<g id="child-branches">$childLimbsSvg</g>
<g id="person-leaves">$peopleSvg</g>
<g id="trunk-founder">$plaquesSvg</g>
$sigSvg
</svg></body></html>"""

        out.parentFile?.mkdirs()
        out.writeText(html, Charsets.UTF_8)
        println("Android layout HTML preview written to ${out.absolutePath} (${layout.cards.size} people, ${layout.limbs.size} lineage limbs)")
    }

    private fun esc(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
