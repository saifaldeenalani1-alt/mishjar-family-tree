package com.mishjar.familytree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.SampleData
import com.mishjar.familytree.data.SignatureStroke
import com.mishjar.familytree.data.TreeHistory
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.export.PageComposer
import com.mishjar.familytree.export.PaperSize
import com.mishjar.familytree.export.TreeExporter
import com.mishjar.familytree.tree.CanopyFoliage
import com.mishjar.familytree.tree.LeafRole
import com.mishjar.familytree.tree.TreeLayoutEngine
import com.mishjar.familytree.tree.shortArabicLeafName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class TreeLayoutTest {

    private val sample = SampleData.heritageTree()

    @Test
    fun sampleTreeRendersEveryPersonOnce() {
        val layout = TreeLayoutEngine.build(sample)

        assertEquals(38, sample.persons.size)
        assertEquals(38, layout.cards.size)
        assertEquals(38, layout.cards.map { it.person.id }.distinct().size)
        assertEquals("t1", layout.rootId)
        assertEquals(8, layout.generationCount)
        assertNotNull(layout.cardFor("t1"))
        assertNotNull(layout.cardFor("t4"))
        assertNotNull(layout.cardFor("b1"))
        assertNotNull(layout.cardFor("b5"))
        assertNotNull(layout.cardFor("p1"))
        assertNotNull(layout.cardFor("p27"))
    }

    @Test
    fun cardsDoNotOverlapInBothApprovedThemes() {
        for (style in listOf(TreeStyle.MEADOW_SKY, TreeStyle.HERITAGE_GOLD)) {
            val cards = TreeLayoutEngine.build(sample.copy(style = style)).cards
            for (i in cards.indices) {
                for (j in i + 1 until cards.size) {
                    val a = cards[i]
                    val b = cards[j]
                    val horizontal = a.x < b.x + b.width && b.x < a.x + a.width
                    val vertical = a.y < b.y + b.height && b.y < a.y + a.height
                    assertFalse(
                        "Cards ${a.person.name} and ${b.person.name} overlap in $style",
                        horizontal && vertical,
                    )
                }
            }
        }
    }

    @Test
    fun generationsSitOnUniformConcentricLevels() {
        // Single-origin crown tree places every generation on uniform concentric arcs
        val crownPersons = listOf(
            Person(id = "r", name = "عبد الله", gender = Gender.MALE, spouseId = "rs"),
            Person(id = "rs", name = "فاطمة", gender = Gender.FEMALE, spouseId = "r"),
            Person(id = "c1", name = "محمد", gender = Gender.MALE, fatherId = "r", motherId = "rs"),
            Person(id = "c2", name = "خالد", gender = Gender.MALE, fatherId = "r", motherId = "rs"),
            Person(id = "c3", name = "سارة", gender = Gender.FEMALE, fatherId = "r", motherId = "rs"),
            Person(id = "g1", name = "يوسف", gender = Gender.MALE, fatherId = "c1"),
            Person(id = "g2", name = "عمر", gender = Gender.MALE, fatherId = "c1"),
            Person(id = "g3", name = "فيصل", gender = Gender.MALE, fatherId = "c2"),
            Person(id = "gg1", name = "زيد", gender = Gender.MALE, fatherId = "g1"),
            Person(id = "gg2", name = "لينا", gender = Gender.FEMALE, fatherId = "g3"),
        )
        val crownTree = FamilyTree(title = "مخروطية", rootPersonId = "r", persons = crownPersons)
        val layout = TreeLayoutEngine.build(crownTree)
        val spec = layout.spec
        fun normDist(stemX: Float, stemY: Float): Float = hypot(
            (stemX - spec.canopyCx) / spec.ringRx,
            (spec.ringOriginY - stemY) / spec.ringRy,
        )

        val gen1Dists = layout.cards.filter { it.level == 1 && !it.isSpouse }.map { normDist(it.stemX, it.stemY) }
        val gen2Dists = layout.cards.filter { it.level == 2 && !it.isSpouse }.map { normDist(it.stemX, it.stemY) }
        val gen3Dists = layout.cards.filter { it.level == 3 && !it.isSpouse }.map { normDist(it.stemX, it.stemY) }

        assertTrue((gen1Dists.max() - gen1Dists.min()) < 0.03f)
        assertTrue((gen2Dists.max() - gen2Dists.min()) < 0.03f)
        assertTrue((gen3Dists.max() - gen3Dists.min()) < 0.03f)
        assertTrue("Gen 2 must be farther from trunk than Gen 1", gen2Dists.min() > gen1Dists.max() + 0.15f)
        assertTrue("Gen 3 must be farther from trunk than Gen 2", gen3Dists.min() > gen2Dists.max() + 0.15f)
    }

    @Test
    fun inlineOriginHierarchyLinksBranchesFromOriginCrown() {
        val layout = TreeLayoutEngine.build(sample)
        val root = layout.cardFor("p1")!!
        val rootSpouse = layout.cardFor("p2")!!

        assertEquals(LeafRole.TRUNK_FOUNDER, root.role)
        assertEquals(LeafRole.COMPANION_SPOUSE, rootSpouse.role)
        assertTrue(rootSpouse.x > root.x)

        val p3 = layout.cardFor("p3")!!
        val p11 = layout.cardFor("p11")!!
        val p23 = layout.cardFor("p23")!!
        assertEquals(LeafRole.ORIGIN_MAJOR, p3.role)
        assertEquals(LeafRole.ORIGIN_BRANCH, p11.role)
        assertEquals(LeafRole.TERMINAL_LEAF, p23.role)

        val p3Bough = layout.limbs.firstOrNull { it.parentId == "p3" && it.childId == null }
        assertTrue("Parent with several children must share one bough that forks", p3Bough != null)
        val p3Branches = layout.limbs.filter { it.parentId == "p3" && it.childId != null && it.childId != "p4" }
        assertEquals(3, p3Branches.size)
        val (expectedX, expectedY) = TreeLayoutEngine.crownExit(p3.stemX, p3.stemY, p3.tiltDegrees, p3.height)
        val boughStart = p3Bough!!.waypoints.first()
        val startDist = hypot(boughStart.x - expectedX, boughStart.y - expectedY)
        assertTrue("Shared bough from ${p3.person.name} should sprout from top crown ($startDist)", startDist < 24f)
        val forkPoint = p3Bough.waypoints.last()
        p3Branches.forEach { branch ->
            val start = branch.waypoints.first()
            val dist = hypot(start.x - forkPoint.x, start.y - forkPoint.y)
            assertTrue("Child branch from ${p3.person.name} should split off the shared bough fork ($dist)", dist < 2f)
        }

        layout.cards.filter { it.role == LeafRole.TERMINAL_LEAF || it.role == LeafRole.COMPANION_SPOUSE }.forEach { leafCard ->
            val outgoing = layout.limbs.filter { it.parentId == leafCard.person.id }
            assertTrue("${leafCard.person.name} should never emit child limbs", outgoing.isEmpty())
        }
    }

    @Test
    fun multipleWivesAreSupportedAndUnlinkedIndividually() {
        var tree = FamilyTree(title = "عائلة متعددة الزوجات", rootPersonId = "r")
        val husband = Person(id = "r", name = "طالب عبد الحميد", gender = Gender.MALE)
        val w1 = Person(id = "w1", name = "فاطمة الأولى", gender = Gender.FEMALE)
        val w2 = Person(id = "w2", name = "سارة الثانية", gender = Gender.FEMALE)
        val w3 = Person(id = "w3", name = "مريم الثالثة", gender = Gender.FEMALE)
        tree = TreeOps.addPerson(tree, husband)
        tree = TreeOps.addSpouse(tree, tree.person("r")!!, w1)
        tree = TreeOps.addSpouse(tree, tree.person("r")!!, w2)
        tree = TreeOps.addSpouse(tree, tree.person("r")!!, w3)

        assertEquals(3, TreeOps.spousesOf(tree, "r").size)

        // Add a child specifically to Wife #2
        val childOfW2 = Person(id = "c2", name = "أحمد بن طالب", gender = Gender.MALE)
        tree = TreeOps.addChild(tree, tree.person("r")!!, childOfW2, otherParentId = "w2")
        assertEquals("r", tree.person("c2")?.fatherId)
        assertEquals("w2", tree.person("c2")?.motherId)

        // Layout renders all 5 people cleanly with zero overlap and zero outgoing wife limbs
        val layout = TreeLayoutEngine.build(tree)
        assertEquals(5, layout.cards.size)
        for (i in layout.cards.indices) {
            for (j in i + 1 until layout.cards.size) {
                val a = layout.cards[i]
                val b = layout.cards[j]
                assertFalse(
                    "Cards ${a.person.name} and ${b.person.name} overlap",
                    a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height,
                )
            }
        }
        listOf("w1", "w2", "w3").forEach { wid ->
            assertTrue(layout.limbs.none { it.parentId == wid })
        }

        // Unlinking Wife #2 leaves Wives #1 and #3 intact
        val afterUnlink = TreeOps.unlinkSpouse(tree, "r", "w2")
        val remainingSpouseIds = TreeOps.spousesOf(afterUnlink, "r").map { it.id }.toSet()
        assertEquals(setOf("w1", "w3"), remainingSpouseIds)
        assertTrue(TreeOps.spousesOf(afterUnlink, "w2").isEmpty())
    }

    @Test
    fun manyRootChildrenAttachToTrunkWithoutCrossing() {
        val root = Person(id = "r", name = "طالب عبد الحميد", gender = Gender.MALE)
        val w1 = Person(id = "w1", name = "أم أحمد", gender = Gender.FEMALE)
        val people = mutableListOf(root, w1)
        for (i in 1..6) {
            val cid = "c$i"
            val sid = "s$i"
            val isDaughter = (i == 4 || i == 6)
            people += Person(
                id = cid,
                name = if (isDaughter) "الابنة $i" else "الابن $i",
                gender = if (isDaughter) Gender.FEMALE else Gender.MALE,
                fatherId = "r",
                motherId = "w1",
                spouseId = sid,
            )
            people += Person(
                id = sid,
                name = if (isDaughter) "زوج $i" else "زوجة $i",
                gender = if (isDaughter) Gender.MALE else Gender.FEMALE,
                spouseId = cid,
            )
            val fatherId = if (isDaughter) sid else cid
            val motherId = if (isDaughter) cid else sid
            people += Person(id = "g${i}a", name = "حفيد ${i}أ", gender = Gender.MALE, fatherId = fatherId, motherId = motherId)
            people += Person(id = "g${i}b", name = "حفيد ${i}ب", gender = Gender.FEMALE, fatherId = fatherId, motherId = motherId)
        }
        val tree = TreeOps.linkSpouse(FamilyTree(title = "طالب", rootPersonId = "r", persons = people), "r", "w1")
        val layout = TreeLayoutEngine.build(tree)

        // Zero card overlaps
        for (i in layout.cards.indices) {
            for (j in i + 1 until layout.cards.size) {
                val a = layout.cards[i]
                val b = layout.cards[j]
                assertFalse(
                    "${a.person.name} overlaps ${b.person.name}",
                    a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height,
                )
            }
        }

        // Siblings must share one bough from the trunk shoulder that forks into child branches.
        val trunk = layout.trunkGeometry!!
        val rootBoughs = layout.limbs.filter { it.parentId == "r" && it.childId == null }
        assertEquals("Root siblings should share exactly one bough", 1, rootBoughs.size)
        val rootBough = rootBoughs.first()
        val boughStart = rootBough.waypoints.first()
        assertTrue(
            "Root bough X (${boughStart.x}) must start inside trunk upper collar (${trunk.centerX} ± ${trunk.topWidth * 0.55f})",
            abs(boughStart.x - trunk.centerX) <= trunk.topWidth * 0.55f,
        )
        assertTrue(
            "Root bough Y (${boughStart.y}) must start at dynamic trunk top shoulder (${trunk.topY})",
            boughStart.y in (trunk.topY - 6f)..(trunk.topY + 56f),
        )
        val rootFork = rootBough.waypoints.last()
        val rootChildLimbs = layout.limbs.filter { it.parentId == "r" && it.childId?.startsWith("c") == true }
        assertEquals(6, rootChildLimbs.size)
        for (i in 1..6) {
            assertEquals(1, rootChildLimbs.count { it.childId == "c$i" })
        }
        rootChildLimbs.forEach { rootLimb ->
            val p0 = rootLimb.waypoints.first()
            assertTrue(
                "Root child limb must split off the shared bough fork",
                hypot(p0.x - rootFork.x, p0.y - rootFork.y) < 2f,
            )
        }

        // Married daughters' children share a bough that sprouts from the daughter's crown.
        listOf("c4", "c6").forEach { daughterId ->
            val dCard = layout.cardFor(daughterId)!!
            val (expectedX, expectedY) = TreeLayoutEngine.crownExit(dCard.stemX, dCard.stemY, dCard.tiltDegrees, dCard.height)
            val dBough = layout.limbs.firstOrNull { it.parentId == daughterId && it.childId == null }
            assertTrue("Daughter $daughterId must share one bough", dBough != null)
            val dBoughStart = dBough!!.waypoints.first()
            assertTrue(
                "Bough from daughter $daughterId should sprout from her crown",
                hypot(dBoughStart.x - expectedX, dBoughStart.y - expectedY) < 24f,
            )
            val dFork = dBough.waypoints.last()
            val daughterBranches = layout.limbs.filter { it.parentId == daughterId && it.childId?.startsWith("g") == true }
            assertEquals(2, daughterBranches.size)
            daughterBranches.forEach { branch ->
                val start = branch.waypoints.first()
                assertTrue(
                    "Branch from daughter $daughterId should split off her shared bough fork",
                    hypot(start.x - dFork.x, start.y - dFork.y) < 2f,
                )
            }
        }
    }

    @Test
    fun childrenGrowOutwardFromTheTrunk() {
        val layout = TreeLayoutEngine.build(sample)
        val parent = layout.cardFor("p3")!!
        listOf("p11", "p13", "p14").forEach { childId ->
            val child = layout.cardFor(childId)!!
            assertTrue(
                "$childId (${child.centerY}) should grow upward from p3 (${parent.centerY})",
                child.centerY < parent.centerY - 40f,
            )
            assertEquals(parent.level + 1, child.level)
        }
    }

    @Test
    fun trunkAncestorSitsAtTheBase() {
        val layout = TreeLayoutEngine.build(sample)
        val oldest = layout.cardFor("t1")!!
        val topCrownLeaf = layout.cardFor("p25")!!
        assertTrue(topCrownLeaf.centerY < oldest.centerY)
    }

    @Test
    fun lastGenerationIsPaintedAsTerminalEmeraldLeaves() {
        val layout = TreeLayoutEngine.build(sample)
        assertEquals(
            setOf("b3", "b4", "b6", "b7", "p13", "p18", "p21", "p22", "p23", "p24", "p25", "p26", "p27"),
            layout.leafIds,
        )
        layout.leafIds.forEach { id ->
            val card = layout.cardFor(id)!!
            assertEquals(LeafRole.TERMINAL_LEAF, card.role)
            assertTrue("Terminal leaf $id should clear Quranic verse header (${card.y})", card.y >= 240f)
        }
    }

    @Test
    fun singlePersonTreeBuildsZeroUnusedBranchesAndZeroEmptyLeaves() {
        val solo = FamilyTree(
            id = "solo-tree",
            title = "شجرة فرد واحد",
            rootPersonId = "s1",
            persons = listOf(Person(id = "s1", name = "سليمان بن محمد", gender = Gender.MALE)),
        )
        val layout = TreeLayoutEngine.build(solo)
        assertFalse(layout.isEmpty)
        assertEquals(1, layout.cards.size)
        assertTrue(layout.limbs.isEmpty())

        val canopy = CanopyFoliage.generateCanopy(layout)
        assertTrue("Solo tree must have zero unused decorative limbs", canopy.limbs.isEmpty())
        assertTrue("Solo tree must have zero blank/empty leaves", canopy.accentLeaves.isEmpty())
    }

    @Test
    fun denseTreeAvoidsCardOverlapViaDynamicRadius() {
        val root = Person(id = "r", name = "الجد المؤسس", gender = Gender.MALE, spouseId = "rs")
        val rootSpouse = Person(id = "rs", name = "الجدة", gender = Gender.FEMALE, spouseId = "r")
        val people = mutableListOf(root, rootSpouse)
        for (i in 1..7) {
            val childId = "c$i"
            val spouseId = "cs$i"
            people += Person(id = childId, name = "الابن $i", gender = Gender.MALE, fatherId = "r", motherId = "rs", spouseId = spouseId)
            people += Person(id = spouseId, name = "الزوجة $i", gender = Gender.FEMALE, spouseId = childId)
            people += Person(id = "g$i", name = "الحفيد $i", gender = Gender.MALE, fatherId = childId, motherId = spouseId)
        }
        val dense = FamilyTree(id = "dense", title = "كثيفة", rootPersonId = "r", persons = people)
        val layout = TreeLayoutEngine.build(dense)

        for (i in layout.cards.indices) {
            for (j in i + 1 until layout.cards.size) {
                val a = layout.cards[i]
                val b = layout.cards[j]
                val horizontal = a.x < b.x + b.width && b.x < a.x + a.width
                val vertical = a.y < b.y + b.height && b.y < a.y + a.height
                assertFalse("Dense tree cards ${a.person.name} and ${b.person.name} overlap", horizontal && vertical)
            }
        }
    }

    @Test
    fun canopyFoliageHasNoEmptyAccentsAndZeroUnusedTwigs() {
        val layout = TreeLayoutEngine.build(sample)
        val first = CanopyFoliage.generateCanopy(layout)
        val second = CanopyFoliage.generateCanopy(layout)

        assertEquals(0, first.limbs.size)
        assertEquals(0, first.accentLeaves.size)
        assertEquals(first, second)
    }

    @Test
    fun boundsContainAllCards() {
        val layout = TreeLayoutEngine.build(sample)
        layout.cards.forEach { card ->
            assertTrue(card.x >= layout.posterBounds.left)
            assertTrue(card.y >= layout.posterBounds.top)
            assertTrue(card.x + card.width <= layout.posterBounds.right)
            assertTrue(card.y + card.height <= layout.posterBounds.bottom)
        }
    }

    @Test
    fun emptyTreeHasEmptyLayout() {
        val layout = TreeLayoutEngine.build(FamilyTree(title = "فارغ"))
        assertTrue(layout.isEmpty)
        assertEquals(0, layout.generationCount)
    }

    @Test
    fun addingFatherClimbsToNewRoot() {
        val oldest = TreeOps.displayRoot(sample)!!
        val father = Person(name = "أحمد الجد الأعلى", gender = Gender.MALE)
        val updated = TreeOps.addParent(sample, oldest, father, Gender.MALE)

        assertEquals(father.id, updated.person(oldest.id)?.fatherId)
        assertEquals(father.id, TreeOps.displayRoot(updated)?.id)

        val layout = TreeLayoutEngine.build(updated)
        assertEquals(father.id, layout.rootId)
        assertEquals(father.id, layout.trunkPersonIds.firstOrNull())
        assertNotNull(layout.cardFor(father.id))
        assertEquals(9, layout.generationCount)
    }

    @Test
    fun addingChildLinksBothParents() {
        val father = sample.person("p3")!!
        val child = Person(name = "طفل جديد", gender = Gender.FEMALE)
        val updated = TreeOps.addChild(sample, father, child)

        val saved = updated.person(child.id)!!
        assertEquals("p3", saved.fatherId)
        assertEquals("p4", saved.motherId)
        assertEquals(sample.persons.size + 1, updated.persons.size)
    }

    @Test
    fun addingSpouseLinksBothWays() {
        val anchor = sample.person("p22")!!
        val spouse = Person(name = "زوجة", gender = Gender.FEMALE)
        val updated = TreeOps.addSpouse(sample, anchor, spouse)

        val savedAnchor = updated.person("p22")!!
        val savedSpouse = updated.person(spouse.id)!!
        assertTrue(spouse.id in savedAnchor.allSpouseIds)
        assertTrue("p22" in savedSpouse.allSpouseIds)
        assertEquals(sample.persons.size + 1, updated.persons.size)
    }

    @Test
    fun deletingPersonClearsReferences() {
        val updated = TreeOps.deletePerson(sample, "p3")
        assertEquals(null, updated.person("p3"))
        assertFalse(updated.persons.any { it.fatherId == "p3" })
        assertFalse(updated.persons.any { it.motherId == "p3" })
        assertFalse(updated.persons.any { "p3" in it.allSpouseIds })
    }

    @Test
    fun pageSizesMatchIsoDimensions() {
        val a4 = PaperSize.A4.pageSize(landscape = false)
        assertEquals(595f, a4.width, 1f)
        assertEquals(842f, a4.height, 1f)

        val a0Landscape = PaperSize.A0.pageSize(landscape = true)
        assertEquals(3370f, a0Landscape.width, 2f)
        assertEquals(2384f, a0Landscape.height, 2f)
    }

    @Test
    fun pngEstimateStaysInsideSafetyCaps() {
        val layout = TreeLayoutEngine.build(sample)
        listOf(150, 300, 600).forEach { dpi ->
            val estimate = TreeExporter.estimatePng(layout, dpi)
            val pixels = estimate.pixelWidth.toLong() * estimate.pixelHeight.toLong()
            assertTrue("PNG too large at $dpi dpi", pixels <= 18_000_000L)
            assertTrue(estimate.pixelWidth <= 12_000)
            assertTrue(estimate.pixelHeight <= 12_000)
            assertTrue(estimate.effectiveDpi > 0)
        }
    }

    @Test
    fun autoPageSizeLeavesRoomForHeaderAndFooter() {
        val layout = TreeLayoutEngine.build(sample)
        val page = PageComposer.autoPageSize(layout)

        assertTrue(page.width >= 900f)
        assertTrue(page.height >= 650f)
        assertTrue(page.width > layout.bounds.width * 0.34f)
        assertTrue(page.height > layout.bounds.height * 0.34f)
    }

    @Test
    fun compoundArabicNamesArePreservedOnLeaves() {
        assertEquals("سيف الدين", shortArabicLeafName("سيف الدين"))
        assertEquals("صلاح الدين", shortArabicLeafName("صلاح الدين"))
        assertEquals("سيف الدين", shortArabicLeafName("سيف الدين طالب عبد الحميد"))
        assertEquals("صلاح الدين", shortArabicLeafName("صلاح الدين بن أيوب"))
        assertEquals("عبد العزيز", shortArabicLeafName("عبد العزيز بن سعد"))
        assertEquals("نور الهدى", shortArabicLeafName("نور الهدى محمد سالم"))
        assertEquals("محمد علي", shortArabicLeafName("محمد علي"))
        assertEquals("فاطمة", shortArabicLeafName("فاطمة بنت أحمد"))
        assertEquals("أحمد", shortArabicLeafName("أحمد سالم الغامدي"))
    }

    @Test
    fun bulkAddChildrenLinksAllChildrenToParentAndChosenOtherParent() {
        var tree = FamilyTree(title = "عائلة", rootPersonId = "r")
        val father = Person(id = "r", name = "سالم", gender = Gender.MALE)
        val w1 = Person(id = "w1", name = "فاطمة", gender = Gender.FEMALE)
        val w2 = Person(id = "w2", name = "مريم", gender = Gender.FEMALE)
        tree = TreeOps.addPerson(tree, father)
        tree = TreeOps.addSpouse(tree, tree.person("r")!!, w1)
        tree = TreeOps.addSpouse(tree, tree.person("r")!!, w2)

        val childrenToAdd = listOf(
            Person(id = "ch1", name = "سيف الدين", gender = Gender.MALE),
            Person(id = "ch2", name = "صلاح الدين", gender = Gender.MALE),
            Person(id = "ch3", name = "نور الهدى", gender = Gender.FEMALE),
            Person(id = "ch4", name = "عائشة", gender = Gender.FEMALE),
            Person(id = "ch5", name = "عبد الرحمن", gender = Gender.MALE),
        )
        val updated = TreeOps.addChildren(tree, tree.person("r")!!, childrenToAdd, otherParentId = "w2")

        assertEquals(8, updated.persons.size)
        childrenToAdd.forEach { ch ->
            val saved = updated.person(ch.id)!!
            assertEquals("r", saved.fatherId)
            assertEquals("w2", saved.motherId)
            assertEquals(ch.gender, saved.gender)
        }
        assertEquals(5, TreeOps.childrenOf(updated, "r").size)
        assertEquals(5, TreeOps.childrenOf(updated, "w2").size)
        assertEquals(0, TreeOps.childrenOf(updated, "w1").size)
    }

    @Test
    fun trunkAncestorsUpdateAndPropagateToLayout() {
        var tree = FamilyTree(title = "عائلة", rootPersonId = "r")
        tree = TreeOps.addPerson(tree, Person(id = "r", name = "سالم", gender = Gender.MALE))
        tree = TreeOps.updateTrunkAncestors(tree, listOf("  سعيد  ", "", "   ", "محمد", "راشد "))

        val chain = TreeOps.trunkChain(tree)
        assertEquals(listOf("راشد", "محمد", "سعيد", "سالم"), chain.map { it.name })

        val layout = TreeLayoutEngine.build(tree)
        assertEquals(listOf("سعيد", "محمد", "راشد"), layout.trunkAncestors)
        assertEquals(4, layout.trunkGeometry?.plaques?.size)
        val founder = layout.cardFor("r")!!
        assertEquals(LeafRole.TRUNK_FOUNDER, founder.role)
    }

    @Test
    fun crowdedBranchStaggersLeavesRadiallyWithoutOverlap() {
        var tree = FamilyTree(title = "عائلة كثيفة", rootPersonId = "r", trunkAncestors = listOf("جد ١", "جد ٢"))
        tree = TreeOps.addPerson(tree, Person(id = "r", name = "سالم", gender = Gender.MALE))
        tree = TreeOps.addSpouse(tree, tree.person("r")!!, Person(id = "rw1", name = "عائشة", gender = Gender.FEMALE))

        for (i in 1..12) {
            val cid = "c$i"
            val sid = "s$i"
            val isFem = (i % 2 == 0)
            tree = TreeOps.addChild(
                tree,
                tree.person("r")!!,
                Person(id = cid, name = if (isFem) "بنت $i" else "ابن $i", gender = if (isFem) Gender.FEMALE else Gender.MALE),
                otherParentId = "rw1",
            )
            tree = TreeOps.addSpouse(
                tree,
                tree.person(cid)!!,
                Person(id = sid, name = if (isFem) "زوج $i" else "زوجة $i", gender = if (isFem) Gender.MALE else Gender.FEMALE),
            )
            tree = TreeOps.addChild(tree, tree.person(cid)!!, Person(id = "g${i}a", name = "أحمد", gender = Gender.MALE), otherParentId = sid)
            tree = TreeOps.addChild(tree, tree.person(cid)!!, Person(id = "g${i}b", name = "سارة", gender = Gender.FEMALE), otherParentId = sid)
        }

        val layout = TreeLayoutEngine.build(tree)
        // 50 descendants/spouses + 2 migrated branchable trunk ancestors ("جد ١", "جد ٢")
        assertEquals(52, layout.cards.size)

        // Zero card overlaps across all 52 cards
        for (i in layout.cards.indices) {
            for (j in i + 1 until layout.cards.size) {
                val a = layout.cards[i]
                val b = layout.cards[j]
                assertFalse(
                    "${a.person.name} (${a.person.id}) overlaps ${b.person.name} (${b.person.id})",
                    a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height,
                )
            }
        }

        val spec = layout.spec
        fun normDist(stemX: Float, stemY: Float): Float = hypot(
            (stemX - spec.canopyCx) / spec.ringRx,
            (spec.ringOriginY - stemY) / spec.ringRy,
        )
        val gen1Dists = layout.cards.filter { it.level == 1 && !it.isSpouse }.map { normDist(it.stemX, it.stemY) }
        val gen2Dists = layout.cards.filter { it.level == 2 && !it.isSpouse }.map { normDist(it.stemX, it.stemY) }
        val gen1Spread = gen1Dists.max() - gen1Dists.min()
        val gen2Spread = gen2Dists.max() - gen2Dists.min()
        assertTrue(
            "Expected radial stagger on crowded tree (gen1=$gen1Spread, gen2=$gen2Spread)",
            maxOf(gen1Spread, gen2Spread) > 0.05f,
        )
        assertTrue(
            "Leaves should remain readable (leafScale=${layout.cards.first().leafScale})",
            layout.cards.first().leafScale >= 0.50f,
        )
    }

    @Test
    fun rootSpouseSitsBesideTrunkNotAsCanopyBranch() {
        for (style in listOf(TreeStyle.MEADOW_SKY, TreeStyle.HERITAGE_GOLD)) {
            val layout = TreeLayoutEngine.build(sample.copy(style = style))
            val topPlaque = layout.trunkGeometry!!.plaques.last()
            val root = layout.cardFor("p1")!!
            val rootSpouse = layout.cardFor("p2")!!

            assertEquals(LeafRole.COMPANION_SPOUSE, rootSpouse.role)
            assertTrue(
                "Root spouse in $style must sit below trunk top (${rootSpouse.stemY} > ${layout.spec.crownY})",
                rootSpouse.stemY > layout.spec.crownY,
            )
            assertTrue(
                "Root spouse in $style must sit directly beside trunk (${rootSpouse.x} > ${root.x + root.width})",
                rootSpouse.x > root.x + root.width,
            )
            val spouseLimb = layout.limbs.first { it.parentId == "p1" && it.childId == "p2" }
            assertTrue(
                "Root spouse stem in $style must attach to top founder plaque (${topPlaque.cy}), was ${spouseLimb.waypoints.first().y}",
                abs(spouseLimb.waypoints.first().y - topPlaque.cy) < 2f,
            )
            layout.cards.filter { it.person.id != rootSpouse.person.id }.forEach { other ->
                assertFalse(
                    "Root spouse overlaps ${other.person.name} in $style",
                    rootSpouse.x < other.x + other.width && other.x < rootSpouse.x + rootSpouse.width &&
                        rootSpouse.y < other.y + other.height && other.y < rootSpouse.y + rootSpouse.height,
                )
            }
        }
    }

    @Test
    fun treeHistoryUndoRedoRestoresDeletedAndEditedPersons() {
        val original = sample
        var history = TreeHistory()

        // 1. Delete p3
        val afterDelete = TreeOps.deletePerson(original, "p3")
        history = history.record(original)
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
        assertEquals(null, afterDelete.person("p3"))

        // 2. Edit p5 name
        val p5Edited = afterDelete.person("p5")!!.copy(name = "خالد المعدل")
        val afterEdit = TreeOps.updatePerson(afterDelete, p5Edited)
        history = history.record(afterDelete)
        assertEquals("خالد المعدل", afterEdit.person("p5")?.name)

        // 3. Undo edit -> restores p5 original name while p3 still deleted
        val (undo1Tree, history1) = history.undo(afterEdit)!!
        history = history1
        assertEquals("خالد بن عبد الله الغامدي", undo1Tree.person("p5")?.name)
        assertEquals(null, undo1Tree.person("p3"))
        assertTrue(history.canRedo)

        // 4. Undo delete -> restores p3 completely
        val (undo2Tree, history2) = history.undo(undo1Tree)!!
        history = history2
        assertNotNull(undo2Tree.person("p3"))
        assertEquals(original.persons.size, undo2Tree.persons.size)
        assertFalse(history.canUndo)

        // 5. Redo -> deletes p3 again
        val (redo1Tree, history3) = history.redo(undo2Tree)!!
        history = history3
        assertEquals(null, redo1Tree.person("p3"))

        // 6. New mutation clears redo stack
        val newHistory = history.record(redo1Tree)
        assertFalse(newHistory.canRedo)
    }

    @Test
    fun trunkHeightGrowsDynamicallyWithTrunkAncestorCount() {
        fun buildTrunkTree(count: Int): FamilyTree {
            val people = mutableListOf<Person>()
            val ids = mutableListOf<String>()
            for (i in 0 until count) {
                val id = "t$i"
                ids += id
                people += Person(
                    id = id,
                    name = "جد $i",
                    gender = Gender.MALE,
                    fatherId = if (i == 0) null else "t${i - 1}",
                )
            }
            return FamilyTree(
                title = "اختبار طول الجذع",
                rootPersonId = "t0",
                trunkPersonIds = ids,
                persons = people,
            )
        }

        val h1 = TreeLayoutEngine.build(buildTrunkTree(1)).trunkGeometry!!.trunkHeight
        val h5 = TreeLayoutEngine.build(buildTrunkTree(5)).trunkGeometry!!.trunkHeight
        val h12 = TreeLayoutEngine.build(buildTrunkTree(12)).trunkGeometry!!.trunkHeight

        assertTrue("5-ancestor trunk ($h5) must be taller than 1-ancestor ($h1)", h5 > h1 * 1.8f)
        assertTrue("12-ancestor trunk ($h12) must be taller than 5-ancestor ($h5)", h12 > h5 * 1.8f)
    }

    @Test
    fun multipleTrunkAncestorsBranchToBothSidesWithoutOverlap() {
        val people = mutableListOf<Person>()
        val trunkIds = mutableListOf<String>()
        for (i in 0 until 7) {
            val id = "anc$i"
            trunkIds += id
            people += Person(
                id = id,
                name = listOf("ثروان", "عكرمة", "كرم", "فارس", "غالب", "عيادة", "علي")[i],
                gender = Gender.MALE,
                fatherId = if (i == 0) null else "anc${i - 1}",
            )
        }
        // Branches off anc1, anc3, anc5, and anc6 (top) across both left & right sides
        val branchSpecs = listOf(
            "b1a" to "anc1", "b1b" to "anc1",
            "b3a" to "anc3", "b3b" to "anc3",
            "b5a" to "anc5", "b5b" to "anc5",
            "b6a" to "anc6", "b6b" to "anc6", "b6c" to "anc6",
        )
        branchSpecs.forEach { (bid, fid) ->
            people += Person(id = bid, name = "فرع $bid", gender = Gender.MALE, fatherId = fid)
            people += Person(id = "${bid}_c1", name = "ابن $bid", gender = Gender.MALE, fatherId = bid)
            people += Person(id = "${bid}_c2", name = "بنت $bid", gender = Gender.FEMALE, fatherId = bid)
        }

        val tree = FamilyTree(
            title = "شجرة متعددة الأصول",
            rootPersonId = "anc0",
            trunkPersonIds = trunkIds,
            designerName = "سيف الدين",
            persons = people,
        )
        val layout = TreeLayoutEngine.build(tree)

        assertEquals(people.size, layout.cards.size)
        // Zero card overlaps across all cards
        for (i in layout.cards.indices) {
            for (j in i + 1 until layout.cards.size) {
                val a = layout.cards[i]
                val b = layout.cards[j]
                assertFalse(
                    "${a.person.name} (${a.person.id}) overlaps ${b.person.name} (${b.person.id})",
                    a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height,
                )
            }
        }

        // Branches off lower trunk ancestors start at those ancestors' plaques (left and right sides)
        val trunk = layout.trunkGeometry!!
        val anc1Plaque = trunk.plaques.first { it.person.id == "anc1" }
        val anc5Plaque = trunk.plaques.first { it.person.id == "anc5" }
        val anc1Limbs = layout.limbs.filter { it.parentId == "anc1" }
        val anc5Limbs = layout.limbs.filter { it.parentId == "anc5" }
        assertEquals(2, anc1Limbs.size)
        assertEquals(2, anc5Limbs.size)
        assertTrue(anc1Limbs.all { abs(it.waypoints.first().y - anc1Plaque.cy) < 2f })
        assertTrue(anc5Limbs.all { abs(it.waypoints.first().y - anc5Plaque.cy) < 2f })
        assertTrue(anc1Limbs.any { it.waypoints.last().x < trunk.centerX } && anc1Limbs.any { it.waypoints.last().x > trunk.centerX })
    }

    @Test
    fun zeroUnusedBranchesAndZeroEmptyLeaves() {
        val layout = TreeLayoutEngine.build(sample)
        val canopy = CanopyFoliage.generateCanopy(layout)
        assertTrue(canopy.limbs.isEmpty())
        assertTrue(canopy.accentLeaves.isEmpty())
        val personIds = sample.persons.map { it.id }.toSet()
        layout.limbs.forEach { limb ->
            assertNotNull("Every limb must belong to a real parent", limb.parentId)
            assertTrue(limb.parentId in personIds)
            val childId = limb.childId
            if (childId == null) {
                // Shared bough: one parent branch that forks into several real child limbs.
                assertTrue(
                    "A limb without a child must be a shared bough for several children",
                    layout.limbs.count { it.parentId == limb.parentId && it.childId != null && layout.cardFor(it.childId)?.isSpouse != true } >= 2,
                )
            } else {
                assertTrue("Every limb must belong to a real child/spouse", childId in personIds)
            }
        }
    }

    @Test
    fun trunkPlaqueWidthAutoFitsNameAndNeverCoversTrunk() {
        val people = listOf(
            Person(id = "t0", name = "علي", gender = Gender.MALE),
            Person(id = "t1", name = "عبد الرحمن", gender = Gender.MALE, fatherId = "t0"),
        )
        val tree = FamilyTree(
            title = "تناسب عرض اللوحة",
            rootPersonId = "t0",
            trunkPersonIds = listOf("t0", "t1"),
            persons = people,
        )
        val layout = TreeLayoutEngine.build(tree)
        val plaques = layout.trunkGeometry!!.plaques
        val shortPlaque = plaques.first { it.person.id == "t0" }
        val longPlaque = plaques.first { it.person.id == "t1" }

        assertTrue(
            "Short name plaque (${shortPlaque.width}) must be noticeably narrower than long name plaque (${longPlaque.width})",
            shortPlaque.width < longPlaque.width,
        )
        plaques.forEach { p ->
            assertTrue(
                "Plaque ${p.person.name} width (${p.width}) must leave trunk wood visible (${p.trunkWidthAtY * 0.76f})",
                p.width <= p.trunkWidthAtY * 0.77f,
            )
        }
    }

    @Test
    fun designerNameAndSignaturePersistAndUndoCleanly() {
        val original = sample.copy(designerName = "", designerTitle = "", designerSignatureStrokes = emptyList())
        val stroke = SignatureStroke(points = listOf(0.1f, 0.5f, 0.4f, 0.3f, 0.8f, 0.6f))
        val updated = TreeOps.updateDesignerInfo(original, "أ. سيف الدين العلي", "تصميم وتخطيط", listOf(stroke))

        assertEquals("أ. سيف الدين العلي", updated.designerName)
        assertEquals("تصميم وتخطيط", updated.designerTitle)
        assertEquals(1, updated.designerSignatureStrokes.size)

        var history = TreeHistory().record(original)
        val (undone, nextHist) = history.undo(updated)!!
        history = nextHist
        assertEquals("", undone.designerName)
        assertTrue(undone.designerSignatureStrokes.isEmpty())

        val (redone, _) = history.redo(undone)!!
        assertEquals("أ. سيف الدين العلي", redone.designerName)
        assertEquals(1, redone.designerSignatureStrokes.size)
    }

    @Test
    fun legacyTrunkAncestorsMigrateToBranchablePersons() {
        val legacyTree = FamilyTree(
            title = "شجرة قديمة",
            rootPersonId = "r1",
            trunkAncestors = listOf("سعيد", "محمد", "غامد"),
            persons = listOf(
                Person(id = "r1", name = "عبد الله", gender = Gender.MALE, spouseId = "s1"),
                Person(id = "s1", name = "فاطمة", gender = Gender.FEMALE, spouseId = "r1"),
                Person(id = "c1", name = "خالد", gender = Gender.MALE, fatherId = "r1", motherId = "s1"),
            ),
        )
        val migrated = TreeOps.migrateLegacyTrunkAncestors(legacyTree)
        assertTrue(migrated.trunkAncestors.isEmpty())
        val chain = TreeOps.trunkChain(migrated)
        assertEquals(listOf("غامد", "محمد", "سعيد", "عبد الله"), chain.map { it.name })
        assertEquals(chain.first().id, migrated.rootPersonId)

        // Newly migrated ancestor on trunk can immediately have side children added
        val saeed = chain.first { it.name == "سعيد" }
        val withSideChild = TreeOps.addChild(migrated, saeed, Person(id = "side1", name = "فهد", gender = Gender.MALE))
        val layout = TreeLayoutEngine.build(withSideChild)
        assertNotNull(layout.cardFor("side1"))
        assertNotNull(layout.cardFor("c1"))
    }

    @Test
    fun tieredMultiOriginBranchesStayAlignedWithTheirTrunkAncestor() {
        val layout = TreeLayoutEngine.build(sample)
        val trunk = layout.trunkGeometry!!
        val t3Plaque = trunk.plaques.first { it.person.id == "t3" }
        val t4Plaque = trunk.plaques.first { it.person.id == "t4" }
        val b5Card = layout.cardFor("b5")!! // branch off t3
        val b1Card = layout.cardFor("b1")!! // branch off t4

        assertTrue(
            "t3 side child (b5=${b5Card.stemY}) must stay aligned horizontally with t3 plaque (${t3Plaque.cy})",
            abs(b5Card.stemY - t3Plaque.cy) < 115f,
        )
        assertTrue(
            "t4 side child (b1=${b1Card.stemY}) must stay aligned horizontally with t4 plaque (${t4Plaque.cy})",
            abs(b1Card.stemY - t4Plaque.cy) < 115f,
        )
        assertTrue(
            "Lower trunk branch b5 (${b5Card.stemY}) must sit strictly below upper trunk branch b1 (${b1Card.stemY})",
            b5Card.stemY > b1Card.stemY,
        )
    }

    private fun tenAncestorMultiBranchTree(style: TreeStyle): FamilyTree {
        // Reproduces exact 10-ancestor trunk chain + lower multi-child lateral branches + 4-child top crown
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
            // أحمد (t3) -> حسين -> حسن، علي، محسن، عمر -> محمد
            Person(id = "h1", name = "حسين", gender = Gender.MALE, fatherId = "t3"),
            Person(id = "h1_1", name = "حسن", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_2", name = "علي", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_3", name = "محسن", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_4", name = "عمر", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_4_1", name = "محمد", gender = Gender.MALE, fatherId = "h1_4"),
            // محمد (t7) -> فهد (منيرة) -> ماجد، شهد
            Person(id = "f1", name = "فهد", gender = Gender.MALE, fatherId = "t7", spouseId = "f1s"),
            Person(id = "f1s", name = "منيرة", gender = Gender.FEMALE, spouseId = "f1"),
            Person(id = "f1_1", name = "ماجد", gender = Gender.MALE, fatherId = "f1", motherId = "f1s"),
            Person(id = "f1_2", name = "شهد", gender = Gender.FEMALE, fatherId = "f1", motherId = "f1s"),
            // سعيد (t8) -> علي
            Person(id = "a1", name = "علي", gender = Gender.MALE, fatherId = "t8"),
            // Top crown off عبد الله (t9)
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
            title = "شجرة عائلة الغامدي",
            rootPersonId = "t0",
            trunkPersonIds = (0..9).map { "t$it" },
            designerName = "سيف الدين العلي",
            persons = people,
            style = style,
        )
    }

    @Test
    fun organicLateralWingAlternatesTopAndBottomWithoutShootingUpward() {
        val tree = tenAncestorMultiBranchTree(TreeStyle.HERITAGE_GOLD)
        val layout = TreeLayoutEngine.build(tree)

        assertEquals(tree.persons.size, layout.cards.size)
        for (i in layout.cards.indices) {
            for (j in i + 1 until layout.cards.size) {
                val a = layout.cards[i]
                val b = layout.cards[j]
                assertFalse(
                    "${a.person.name} (${a.person.id}) overlaps ${b.person.name} (${b.person.id})",
                    a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height,
                )
            }
        }

        val trunk = layout.trunkGeometry!!
        val ahmedPlaque = trunk.plaques.first { it.person.id == "t3" }
        val saeedPlaque = trunk.plaques.first { it.person.id == "t8" }
        val hussein = layout.cardFor("h1")!!
        val hassan = layout.cardFor("h1_1")!!
        val aliKid = layout.cardFor("h1_2")!!
        val omar = layout.cardFor("h1_4")!!
        val muhammadGrand = layout.cardFor("h1_4_1")!!

        // Hussein sits flush opposite Ahmed's plaque (within 80px vertically)
        assertTrue(
            "حسين (cy=${hussein.centerY}) must align closely with أحمد plaque (${ahmedPlaque.cy})",
            abs(hussein.centerY - ahmedPlaque.cy) < 85f,
        )
        // Children alternate above AND below Hussein's horizontal bough
        val aboveCount = listOf(hassan, aliKid, omar, layout.cardFor("h1_3")!!).count { it.centerY < hussein.centerY - 20f }
        val belowCount = listOf(hassan, aliKid, omar, layout.cardFor("h1_3")!!).count { it.centerY > hussein.centerY + 20f }
        assertTrue("Expected children alternating above ($aboveCount) and below ($belowCount)", aboveCount >= 2 && belowCount >= 2)
        // عمر and his son محمد MUST stay down inside حسين's lane below سعيد's plaque (never shooting upward!)
        assertTrue("عمر (${omar.centerY}) must remain below سعيد plaque (${saeedPlaque.cy})", omar.centerY > saeedPlaque.cy + 80f)
        assertTrue("محمد (${muhammadGrand.centerY}) must remain near عمر (${omar.centerY}) below سعيد plaque", muhammadGrand.centerY > saeedPlaque.cy + 80f)
    }

    @Test
    fun invertedPyramidStyleLayoutsAllPersonsWithoutOverlap() {
        for (tree in listOf(sample.copy(style = TreeStyle.INVERTED_PYRAMID), tenAncestorMultiBranchTree(TreeStyle.INVERTED_PYRAMID))) {
            val layout = TreeLayoutEngine.build(tree)
            assertEquals(tree.persons.size, layout.cards.size)
            assertTrue(layout.geoPaths.isNotEmpty())
            assertTrue(layout.geoJoints.isNotEmpty())
            assertEquals(false, layout.geoBackdrop?.isTreeTemplate)

            for (i in layout.cards.indices) {
                for (j in i + 1 until layout.cards.size) {
                    val a = layout.cards[i]
                    val b = layout.cards[j]
                    assertFalse(
                        "${a.person.name} (${a.person.id}) overlaps ${b.person.name} (${b.person.id})",
                        a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height,
                    )
                }
            }
            val oldest = layout.cardFor(tree.rootPersonId ?: "t0")!!
            val sampleHit = layout.cardAt(oldest.centerX, oldest.centerY)
            assertEquals(oldest.person.id, sampleHit?.person?.id)
        }
    }

    @Test
    fun geometricTreeStyleLayoutsTrunkHorizontalAlternatingAndCrownWithoutOverlap() {
        for (tree in listOf(sample.copy(style = TreeStyle.GEOMETRIC_TREE), tenAncestorMultiBranchTree(TreeStyle.GEOMETRIC_TREE))) {
            val layout = TreeLayoutEngine.build(tree)
            assertEquals(tree.persons.size, layout.cards.size)
            assertTrue(layout.geoPaths.isNotEmpty())
            assertEquals(true, layout.geoBackdrop?.isTreeTemplate)

            for (i in layout.cards.indices) {
                for (j in i + 1 until layout.cards.size) {
                    val a = layout.cards[i]
                    val b = layout.cards[j]
                    assertFalse(
                        "${a.person.name} (${a.person.id}) overlaps ${b.person.name} (${b.person.id})",
                        a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height,
                    )
                }
            }
        }
        val layout10 = TreeLayoutEngine.build(tenAncestorMultiBranchTree(TreeStyle.GEOMETRIC_TREE))
        val hussein = layout10.cardFor("h1")!!
        val hKids = listOf("h1_1", "h1_2", "h1_3", "h1_4").map { layout10.cardFor(it)!! }
        val omar = layout10.cardFor("h1_4")!!
        val muhammadGrand = layout10.cardFor("h1_4_1")!!
        assertEquals(2, hKids.count { it.centerY < hussein.centerY })
        assertEquals(2, hKids.count { it.centerY > hussein.centerY })
        assertTrue(abs(muhammadGrand.centerY - omar.centerY) < 4f)
    }

    @Test
    fun branchesExtendContinuouslyBehindOriginAndTerminalLeavesWithoutGaps() {
        val trees = listOf(
            sample,
            TreeOps.addChildren(
                TreeOps.addPerson(FamilyTree(title = "اختبار التمديد", rootPersonId = "r"), Person(id = "r", name = "طالب", gender = Gender.MALE)),
                Person(id = "r", name = "طالب", gender = Gender.MALE),
                listOf(
                    Person(id = "c1", name = "ناصر", gender = Gender.MALE),
                    Person(id = "c2", name = "خالد", gender = Gender.MALE),
                ),
            ).let { t -> TreeOps.addChild(t, t.person("c1")!!, Person(id = "g1", name = "بدر", gender = Gender.MALE)) },
        )

        trees.forEach { tree ->
            val layout = TreeLayoutEngine.build(tree)
            layout.cards.filter { it.role != LeafRole.TRUNK_FOUNDER }.forEach { card ->
                val incoming = layout.limbs.firstOrNull { it.childId == card.person.id } ?: return@forEach
                val tip = incoming.waypoints.last()
                val rad = card.tiltAngle.toDouble()
                val dx = kotlin.math.sin(rad).toFloat()
                val dy = (-kotlin.math.cos(rad)).toFloat()
                val projAlongMidrib = (tip.x - card.stemX) * dx + (tip.y - card.stemY) * dy

                val cradleLimb = layout.limbs.firstOrNull { it.parentId == card.person.id && it.childId == card.person.id }
                val childOutLimbs = layout.limbs.filter { it.parentId == card.person.id && it.childId != null && it.childId != card.person.id && layout.cardFor(it.childId)?.isSpouse != true }
                val spouseOutLimbs = layout.limbs.filter { it.parentId == card.person.id && layout.cardFor(it.childId ?: "")?.isSpouse == true }
                val isHorizontalWingOrigin = cradleLimb != null
                val hasChildren = childOutLimbs.isNotEmpty()
                if (isHorizontalWingOrigin) {
                    val cradleTip = cradleLimb!!.waypoints.last()
                    val cradleProj = (cradleTip.x - card.stemX) * dx + (cradleTip.y - card.stemY) * dy
                    assertTrue(
                        "Horizontal wing origin ${card.person.name} cradle stem must extend behind leaf (proj=$cradleProj, h=${card.height})",
                        cradleProj >= card.height * 0.44f,
                    )
                } else if (hasChildren) {
                    assertTrue(
                        "Origin ${card.person.name} incoming limb tip must extend behind leaf blade (proj=$projAlongMidrib, h=${card.height})",
                        projAlongMidrib >= card.height * 0.44f,
                    )
                    val sharedBough = layout.limbs.firstOrNull { it.parentId == card.person.id && it.childId == null }
                    if (sharedBough != null) {
                        val bStart = sharedBough.waypoints.first()
                        val bProj = (bStart.x - card.stemX) * dx + (bStart.y - card.stemY) * dy
                        assertTrue(
                            "Shared bough from ${card.person.name} must start inside leaf blade (proj=$bProj, h=${card.height})",
                            bProj in (card.height * 0.36f)..(card.height * 0.64f),
                        )
                        val bFork = sharedBough.waypoints.last()
                        childOutLimbs.forEach { outLimb ->
                            val outStart = outLimb.waypoints.first()
                            assertTrue(
                                "Outgoing child limb from ${card.person.name} must split off its shared bough fork",
                                hypot(outStart.x - bFork.x, outStart.y - bFork.y) < 2f,
                            )
                        }
                    } else {
                        childOutLimbs.forEach { outLimb ->
                            val outStart = outLimb.waypoints.first()
                            val outProj = (outStart.x - card.stemX) * dx + (outStart.y - card.stemY) * dy
                            assertTrue(
                                "Outgoing child limb from ${card.person.name} must start inside leaf blade (outProj=$outProj, h=${card.height})",
                                outProj in (card.height * 0.36f..card.height * 0.64f),
                            )
                        }
                    }
                } else {
                    assertTrue(
                        "Leaf ${card.person.name} incoming twig must tuck inside leaf base (proj=$projAlongMidrib, h=${card.height})",
                        projAlongMidrib >= card.height * 0.14f,
                    )
                    assertTrue(
                        "Leaf ${card.person.name} incoming twig end width (${tip.width}) should taper finely",
                        tip.width <= 2.2f,
                    )
                }
                spouseOutLimbs.forEach { spLimb ->
                    val spStart = spLimb.waypoints.first()
                    val spProj = (spStart.x - card.stemX) * dx + (spStart.y - card.stemY) * dy
                    assertTrue(
                        "Spouse limb from ${card.person.name} should anchor inside leaf base (spProj=$spProj, h=${card.height})",
                        spProj >= card.height * 0.08f,
                    )
                }
            }
        }
    }

    @Test
    fun noCrownLimbCutsThroughUnrelatedLeafOrCrossesAnotherLimb() {
        fun caseAbdulMajeed7(): FamilyTree {
            var t = FamilyTree(
                title = "اختبار التفرع الكثيف",
                rootPersonId = "t0",
                trunkPersonIds = listOf("t0", "t1"),
                style = TreeStyle.MEADOW_SKY,
            )
            t = TreeOps.addPerson(t, Person(id = "t0", name = "سالم", gender = Gender.MALE))
            t = TreeOps.addChild(t, t.person("t0")!!, Person(id = "t1", name = "طالب", gender = Gender.MALE))
            t = TreeOps.addChild(t, t.person("t1")!!, Person(id = "abdulmajeed", name = "عبد المجيد", gender = Gender.MALE))
            t = TreeOps.addChild(t, t.person("t1")!!, Person(id = "sibling", name = "فيصل", gender = Gender.MALE))
            t = TreeOps.addChild(t, t.person("sibling")!!, Person(id = "sib_c1", name = "ماجد", gender = Gender.MALE))
            t = TreeOps.addChild(t, t.person("sibling")!!, Person(id = "sib_c2", name = "سارة", gender = Gender.FEMALE))

            val kids = listOf("أبو بكر", "حسن", "حسين", "حمزة", "عباس", "عثمان", "علي")
            kids.forEachIndexed { idx, nm ->
                t = TreeOps.addChild(t, t.person("abdulmajeed")!!, Person(id = "am_$idx", name = nm, gender = Gender.MALE))
            }
            t = TreeOps.addChild(t, t.person("am_6")!!, Person(id = "ali_g1", name = "زيد", gender = Gender.MALE))
            t = TreeOps.addChild(t, t.person("am_6")!!, Person(id = "ali_g2", name = "سعد", gender = Gender.MALE))
            return t
        }

        fun caseHameedCrown(): FamilyTree {
            var t = FamilyTree(title = "اختبار شجرة حميد", rootPersonId = "h0", trunkPersonIds = listOf("h0"))
            t = TreeOps.addPerson(t, Person(id = "h0", name = "حميد", gender = Gender.MALE))
            val trunks = listOf("خزعل", "قاسم", "راغب", "سالم", "أحمد")
            trunks.forEachIndexed { i, nm ->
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

        fun segIntersectsBox(ax: Float, ay: Float, bx: Float, by: Float, q: TreeLayoutEngine.Quad, inset: Float): Boolean {
            val left = q.x + inset; val right = q.x + q.w - inset
            val top = q.y + inset; val bottom = q.y + q.h - inset
            if (left >= right || top >= bottom) return false
            val dx = bx - ax; val dy = by - ay
            var t0 = 0f; var t1 = 1f
            val p = floatArrayOf(-dx, dx, -dy, dy)
            val r = floatArrayOf(ax - left, right - ax, ay - top, bottom - ay)
            for (i in 0 until 4) {
                val pi = p[i]; val ri = r[i]
                if (abs(pi) < 1e-6f) { if (ri < 0f) return false } else {
                    val u = ri / pi
                    if (pi < 0f) { if (u > t1) return false; if (u > t0) t0 = u } else { if (u < t0) return false; if (u < t1) t1 = u }
                }
            }
            return t0 <= t1
        }

        fun segsCross(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float): Boolean {
            fun o(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float) =
                (qx - px) * (ry - py) - (qy - py) * (rx - px)
            val d1 = o(cx, cy, dx, dy, ax, ay); val d2 = o(cx, cy, dx, dy, bx, by)
            val d3 = o(ax, ay, bx, by, cx, cy); val d4 = o(ax, ay, bx, by, dx, dy)
            return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
                ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
        }

        listOf(caseAbdulMajeed7(), caseHameedCrown(), sample.copy(style = TreeStyle.MEADOW_SKY)).forEach { tree ->
            val layout = TreeLayoutEngine.build(tree)
            assertEquals(tree.persons.size, layout.cards.size)

            for (i in layout.cards.indices) {
                for (j in i + 1 until layout.cards.size) {
                    val a = layout.cards[i]; val b = layout.cards[j]
                    assertFalse(
                        "[${tree.title}] ${a.person.name} overlaps ${b.person.name}",
                        a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height,
                    )
                }
            }

            val sampled = layout.limbs.map { it to com.mishjar.familytree.tree.CanopyFoliage.sampleLimb(it, 12) }
            val crownCards = layout.cards.filter { it.role != LeafRole.TRUNK_FOUNDER }
            sampled.forEach { (limb, pts) ->
                crownCards.forEach { card ->
                    if (card.person.id == limb.parentId || card.person.id == limb.childId) return@forEach
                    val box = TreeLayoutEngine.rotatedLeafBounds(card.stemX, card.stemY, card.tiltDegrees, card.height)
                    for (k in 0 until pts.lastIndex) {
                        assertFalse(
                            "[${tree.title}] Limb ${limb.parentId}->${limb.childId} cuts through leaf ${card.person.name}",
                            segIntersectsBox(pts[k].x, pts[k].y, pts[k + 1].x, pts[k + 1].y, box, 7.5f),
                        )
                    }
                }
            }

            val cardMap = layout.cards.associateBy { it.person.id }
            for (i in sampled.indices) {
                val (l1, p1) = sampled[i]
                for (j in i + 1 until sampled.size) {
                    val (l2, p2) = sampled[j]
                    val shared = when {
                        l1.parentId == l2.parentId -> cardMap[l1.parentId]
                        l1.childId == l2.parentId -> cardMap[l1.childId]
                        l2.childId == l1.parentId -> cardMap[l2.childId]
                        else -> null
                    }
                    val skipRootSegs = l1.parentId == tree.rootPersonId || l1.parentId == "t1" || l1.parentId == "h0"
                    for (a in 0 until p1.lastIndex) {
                        if (skipRootSegs && l1.parentId == l2.parentId && a == 0) continue
                        for (b in 0 until p2.lastIndex) {
                            if (skipRootSegs && l1.parentId == l2.parentId && b == 0) continue
                            val mx = (p1[a].x + p1[a + 1].x) * 0.5f
                            val my = (p1[a].y + p1[a + 1].y) * 0.5f
                            if (shared != null &&
                                mx in (shared.x - 4f)..(shared.x + shared.width + 4f) &&
                                my in (shared.y - 4f)..(shared.y + shared.height + 4f)
                            ) {
                                continue
                            }
                            assertFalse(
                                "[${tree.title}] Limb ${l1.parentId}->${l1.childId} crosses ${l2.parentId}->${l2.childId}",
                                segsCross(p1[a].x, p1[a].y, p1[a + 1].x, p1[a + 1].y, p2[b].x, p2[b].y, p2[b + 1].x, p2[b + 1].y),
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun hideFemalesRemovesFemaleLeavesAndSpousesWithoutMutatingSourceData() {
        val femaleCount = sample.persons.count { it.gender == Gender.FEMALE }
        assertTrue(femaleCount > 0)

        val hiddenSource = sample.copy(hideFemales = true)
        val expectedVisibleIds = setOf("t1", "t2", "t3", "t4", "p1", "p3", "p5", "p9", "p11", "p14", "p16", "b1", "b3", "b5", "b6")
        for (style in listOf(TreeStyle.MEADOW_SKY, TreeStyle.HERITAGE_GOLD, TreeStyle.INVERTED_PYRAMID, TreeStyle.GEOMETRIC_TREE)) {
            val layout = TreeLayoutEngine.build(hiddenSource.copy(style = style))
            assertTrue("Expected non-empty layout in $style", layout.cards.isNotEmpty())
            assertTrue("Zero female cards allowed in $style", layout.cards.none { it.person.gender == Gender.FEMALE })
            expectedVisibleIds.forEach { vid ->
                assertNotNull("Agnatic male $vid should remain visible in $style", layout.cardFor(vid))
            }
            for (i in layout.cards.indices) {
                for (j in i + 1 until layout.cards.size) {
                    val a = layout.cards[i]; val b = layout.cards[j]
                    assertFalse(
                        "[$style] ${a.person.name} overlaps ${b.person.name} when females hidden",
                        a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height,
                    )
                }
            }
        }
        // Source data remains completely preserved when toggled back
        val shownLayout = TreeLayoutEngine.build(hiddenSource.copy(hideFemales = false))
        assertEquals(sample.persons.size, shownLayout.cards.size)
    }

    @Test
    fun treeTransferRoundTripsFullTreeWithFreshIdAndSignature() {
        val source = sample.copy(
            style = TreeStyle.GEOMETRIC_TREE,
            hideFemales = true,
            designerName = "م. سيف الدين",
            designerTitle = "خط وتصميم",
            designerSignatureStrokes = listOf(SignatureStroke(listOf(0.1f, 0.2f, 0.8f, 0.7f))),
        )
        val jsonText = com.mishjar.familytree.data.TreeTransfer.encode(source)
        val decoded = com.mishjar.familytree.data.TreeTransfer.decode("\uFEFF  $jsonText  ").getOrThrow()

        assertFalse("Imported tree must receive a fresh ID", decoded.id == source.id)
        assertEquals(source.title, decoded.title)
        assertEquals(source.style, decoded.style)
        assertEquals(source.hideFemales, decoded.hideFemales)
        assertEquals(source.persons.size, decoded.persons.size)
        assertEquals(source.trunkPersonIds, decoded.trunkPersonIds)
        assertEquals(source.designerName, decoded.designerName)
        assertEquals(source.designerSignatureStrokes.size, decoded.designerSignatureStrokes.size)

        assertTrue(com.mishjar.familytree.data.TreeTransfer.decode("{invalid json").isFailure)
    }

    @Test
    fun leafMidribOrientationMatchesIncomingBranchDirection() {
        var abdulMajeedTree = FamilyTree(
            title = "اختبار استقامة العرق",
            rootPersonId = "t0",
            trunkPersonIds = listOf("t0", "t1"),
            style = TreeStyle.MEADOW_SKY,
        )
        abdulMajeedTree = TreeOps.addPerson(abdulMajeedTree, Person(id = "t0", name = "سالم", gender = Gender.MALE))
        abdulMajeedTree = TreeOps.addChild(abdulMajeedTree, abdulMajeedTree.person("t0")!!, Person(id = "t1", name = "طالب", gender = Gender.MALE))
        abdulMajeedTree = TreeOps.addChild(abdulMajeedTree, abdulMajeedTree.person("t1")!!, Person(id = "abdulmajeed", name = "عبد المجيد", gender = Gender.MALE))
        listOf("أبو بكر", "حسن", "حسين", "حمزة", "عباس", "عثمان", "علي").forEachIndexed { idx, nm ->
            abdulMajeedTree = TreeOps.addChild(abdulMajeedTree, abdulMajeedTree.person("abdulmajeed")!!, Person(id = "am_$idx", name = nm, gender = Gender.MALE))
        }

        var hameedTree = FamilyTree(title = "شجرة حميد", rootPersonId = "h0", trunkPersonIds = listOf("h0"))
        hameedTree = TreeOps.addPerson(hameedTree, Person(id = "h0", name = "حميد", gender = Gender.MALE))
        listOf("خزعل", "قاسم", "راغب", "سالم", "أحمد").forEachIndexed { i, nm ->
            hameedTree = TreeOps.addChild(hameedTree, hameedTree.person("h0")!!, Person(id = "m$i", name = nm, gender = Gender.MALE))
        }
        hameedTree = TreeOps.addChild(hameedTree, hameedTree.person("m0")!!, Person(id = "kh1", name = "يوسف", gender = Gender.MALE))
        hameedTree = TreeOps.addChild(hameedTree, hameedTree.person("m1")!!, Person(id = "qa1", name = "حازم", gender = Gender.MALE))

        val tenAnc = tenAncestorMultiBranchTree(TreeStyle.HERITAGE_GOLD)
        var sawDownwardHangingLeaf = false

        listOf(
            sample.copy(style = TreeStyle.MEADOW_SKY),
            sample.copy(style = TreeStyle.HERITAGE_GOLD),
            abdulMajeedTree,
            hameedTree,
            tenAnc,
        ).forEach { tree ->
            val layout = TreeLayoutEngine.build(tree)
            layout.cards.filter { it.role != LeafRole.TRUNK_FOUNDER }.forEach { card ->
                assertTrue("Rotated hit-test must contain center of ${card.person.name}", card.contains(card.centerX, card.centerY))
                if (abs(card.tiltDegrees) > 90f) sawDownwardHangingLeaf = true

                val incoming = layout.limbs.firstOrNull {
                    it.parentId == card.person.id && it.childId == card.person.id
                } ?: layout.limbs.firstOrNull { it.childId == card.person.id }
                assertNotNull("Expected incoming limb for leaf ${card.person.name}", incoming)

                val samples = CanopyFoliage.sampleLimb(incoming!!, stepsPerSeg = 20)
                assertTrue("Expected sampled points for ${card.person.name}", samples.size >= 2)
                val pPrev = samples[samples.lastIndex - 1]
                val pLast = samples.last()
                val tvx = pLast.x - pPrev.x
                val tvy = pLast.y - pPrev.y
                val tLen = hypot(tvx, tvy).coerceAtLeast(1e-5f)
                val (mx, my) = TreeLayoutEngine.dirFromAngle(card.tiltDegrees)
                val dot = ((tvx / tLen) * mx + (tvy / tLen) * my).coerceIn(-1f, 1f)
                val angleDiffDeg = Math.toDegrees(kotlin.math.acos(dot.toDouble())).toFloat()
                assertTrue(
                    "[${tree.title}] Leaf ${card.person.name} (${card.person.id}) midrib tilt=${card.tiltDegrees}° differs by $angleDiffDeg° from incoming branch tangent",
                    angleDiffDeg <= 5.0f,
                )

                // Verify incoming branch passes dead center through leaf petiole (stemX, stemY)
                val minStemDist = samples.minOf { hypot(it.x - card.stemX, it.y - card.stemY) }
                assertTrue(
                    "[${tree.title}] Leaf ${card.person.name} (${card.person.id}) petiole missed by ${minStemDist}px",
                    minStemDist <= 2.5f,
                )
            }

            // Verify zero dangling stub behind عمر (h1_4): محمد (h1_4_1) must emerge directly inside عمر's leaf
            if (tree === tenAnc) {
                val omarCard = layout.cardFor("h1_4")!!
                val mohammedLimb = layout.limbs.first { it.parentId == "h1_4" && it.childId == "h1_4_1" }
                val startDist = hypot(mohammedLimb.waypoints.first().x - omarCard.centerX, mohammedLimb.waypoints.first().y - omarCard.centerY)
                assertTrue(
                    "محمد incoming limb must start inside عمر leaf blade (dist=$startDist, h=${omarCard.height})",
                    startDist <= omarCard.height * 0.30f,
                )
            }

            // Verify zero overlaps using actual rotated bounds as well
            val bounds = layout.cards.map { c ->
                if (c.role == LeafRole.TRUNK_FOUNDER) {
                    TreeLayoutEngine.Quad(c.x, c.y, c.width, c.height)
                } else {
                    TreeLayoutEngine.rotatedLeafBounds(c.stemX, c.stemY, c.tiltDegrees, c.height)
                }
            }
            for (i in bounds.indices) {
                for (j in i + 1 until bounds.size) {
                    val a = bounds[i]; val b = bounds[j]
                    assertFalse(
                        "[${tree.title}] Rotated leaf ${layout.cards[i].person.name} overlaps ${layout.cards[j].person.name}",
                        a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h,
                    )
                }
            }
        }
        assertTrue("Expected downward-hanging BELOW leaves on Mode B wings", sawDownwardHangingLeaf)
    }
}
