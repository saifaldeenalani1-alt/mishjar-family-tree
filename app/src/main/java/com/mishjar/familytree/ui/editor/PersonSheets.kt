package com.mishjar.familytree.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Female
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Male
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mishjar.familytree.R
import com.mishjar.familytree.data.DateUtils
import com.mishjar.familytree.data.SignatureStroke
import com.mishjar.familytree.data.TrunkAncestorEntry
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.tree.TreeLayout
import com.mishjar.familytree.ui.components.childrenLabel
import com.mishjar.familytree.ui.components.personsLabel
import com.mishjar.familytree.ui.components.uiYearsLabel
import com.mishjar.familytree.ui.home.fieldColors
import com.mishjar.familytree.ui.theme.CardCream
import com.mishjar.familytree.ui.theme.Cream
import com.mishjar.familytree.ui.theme.CreamDeep
import com.mishjar.familytree.ui.theme.DeepGreen
import com.mishjar.familytree.ui.theme.Divider
import com.mishjar.familytree.ui.theme.FemaleRose
import com.mishjar.familytree.ui.theme.Gold
import com.mishjar.familytree.ui.theme.GoldSoft
import com.mishjar.familytree.ui.theme.Ink
import com.mishjar.familytree.ui.theme.InkFaint
import com.mishjar.familytree.ui.theme.InkMuted
import com.mishjar.familytree.ui.theme.MaleTeal

enum class PersonFormMode { CREATE_ROOT, CREATE_CHILD, CREATE_SPOUSE, CREATE_FATHER, CREATE_MOTHER, EDIT }

data class PersonFormRequest(
    val mode: PersonFormMode,
    val person: Person? = null,
    val anchor: Person? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDetailsSheet(
    tree: FamilyTree,
    layout: TreeLayout,
    person: Person,
    onDismiss: () -> Unit,
    onOpenPerson: (Person) -> Unit,
    onEdit: () -> Unit,
    onAddChild: () -> Unit,
    onAddMultipleChildren: () -> Unit,
    onAddSpouse: () -> Unit,
    onAddFather: () -> Unit,
    onAddMother: () -> Unit,
    onEditTrunkAncestors: () -> Unit,
    onPromoteToTrunk: () -> Unit = {},
    onDemoteFromTrunk: () -> Unit = {},
    onDelete: () -> Unit,
    onUnlinkSpouse: (Person) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val spouses = TreeOps.spousesOf(tree, person.id)
    val father = tree.person(person.fatherId)
    val mother = tree.person(person.motherId)
    val children = TreeOps.childrenOf(tree, person.id)
    val trunkChain = remember(tree) { TreeOps.trunkChain(tree) }
    val isOnTrunk = trunkChain.any { it.id == person.id }
    val isOldestTrunk = trunkChain.firstOrNull()?.id == person.id
    val isTopTrunk = trunkChain.lastOrNull()?.id == person.id
    val canPromoteToTrunk = !isOnTrunk && person.fatherId != null && person.fatherId == trunkChain.lastOrNull()?.id
    val isRoot = layout.rootId == person.id || isOnTrunk
    val accent = if (person.gender == Gender.MALE) MaleTeal else FemaleRose
    val accentLight = if (person.gender == Gender.MALE) Color(0xFFE3F0EC) else Color(0xFFF7E6EA)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardCream,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Gold.copy(alpha = 0.45f)) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .navigationBarsPadding()
                .padding(bottom = 30.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.75f))), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = person.name.trim().firstOrNull()?.toString() ?: "؟",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontSize = 30.sp,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = person.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = Ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = uiYearsLabel(person),
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                    )
                    person.occupation?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = Gold,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close), tint = InkMuted)
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TagPill(
                    text = stringResource(if (person.gender == Gender.MALE) R.string.male else R.string.female),
                    color = accent,
                    background = accentLight,
                    icon = if (person.gender == Gender.MALE) Icons.Outlined.Male else Icons.Outlined.Female,
                )
                if (isOnTrunk) {
                    TagPill(
                        text = stringResource(if (trunkChain.size > 1) R.string.trunk_ancestor_badge else R.string.root_badge),
                        color = Gold,
                        background = GoldSoft.copy(alpha = 0.6f),
                        icon = Icons.Outlined.AccountTree,
                    )
                }
            }

            if (father != null || mother != null || spouses.isNotEmpty() || children.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.relationships),
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepGreen,
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = CreamDeep.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, Divider),
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        val spouseRoleLabel = when {
                            person.gender == Gender.MALE -> stringResource(R.string.wife_label)
                            else -> stringResource(R.string.husband_label)
                        }
                        spouses.forEachIndexed { idx, sp ->
                            val label = if (spouses.size > 1) "$spouseRoleLabel ${idx + 1}" else spouseRoleLabel
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPerson(sp) }
                                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.FavoriteBorder, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(text = label, style = MaterialTheme.typography.labelMedium, color = InkMuted)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = sp.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1.4f, fill = false),
                                )
                                IconButton(
                                    onClick = { onUnlinkSpouse(sp) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.LinkOff,
                                        contentDescription = stringResource(R.string.unlink_spouse),
                                        tint = InkFaint,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        father?.let {
                            RelationRow(
                                icon = Icons.Outlined.Person,
                                label = stringResource(R.string.father),
                                value = it.name,
                                onClick = { onOpenPerson(it) },
                            )
                        }
                        mother?.let {
                            RelationRow(
                                icon = Icons.Outlined.Person,
                                label = stringResource(R.string.mother),
                                value = it.name,
                                onClick = { onOpenPerson(it) },
                            )
                        }
                        if (children.isNotEmpty()) {
                            RelationRow(
                                icon = Icons.Outlined.PersonAdd,
                                label = stringResource(R.string.children),
                                value = childrenLabel(children.size),
                                onClick = null,
                            )
                        }
                    }
                }
            }

            person.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.notes),
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepGreen,
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = GoldSoft.copy(alpha = 0.4f),
                ) {
                    Row(modifier = Modifier.padding(14.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.Notes, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(text = notes, style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.more_actions),
                style = MaterialTheme.typography.titleMedium,
                color = DeepGreen,
            )
            Spacer(Modifier.height(10.dp))

            val editLabel = stringResource(R.string.edit_person)
            val addChildLabel = stringResource(R.string.add_child)
            val addMultipleChildrenLabel = stringResource(R.string.add_multiple_children)
            val addWifeLabel = stringResource(R.string.add_wife)
            val addAnotherWifeLabel = stringResource(R.string.add_another_spouse)
            val addHusbandLabel = stringResource(R.string.add_husband)
            val addSpouseLabel = stringResource(R.string.add_spouse)
            val viewSpouseLabel = stringResource(R.string.view_spouse)
            val addFatherLabel = stringResource(if (isOldestTrunk) R.string.add_father_trunk else R.string.add_father)
            val addMotherLabel = stringResource(R.string.add_mother)
            val trunkAncestorsLabel = stringResource(R.string.trunk_ancestors_action)
            val promoteTrunkLabel = stringResource(R.string.promote_to_trunk)
            val demoteTrunkLabel = stringResource(R.string.demote_from_trunk)
            val deleteLabel = stringResource(R.string.delete_person)
            val dangerColor = MaterialTheme.colorScheme.error

            val actions = buildList {
                add(SheetAction(editLabel, Icons.Outlined.Edit, DeepGreen) { onEdit() })
                add(SheetAction(addChildLabel, Icons.Outlined.Add, DeepGreen) { onAddChild() })
                add(SheetAction(addMultipleChildrenLabel, Icons.Outlined.GroupAdd, DeepGreen) { onAddMultipleChildren() })
                if (person.gender == Gender.MALE) {
                    val label = if (spouses.isEmpty()) addWifeLabel else addAnotherWifeLabel
                    add(SheetAction(label, Icons.Outlined.FavoriteBorder, Gold) { onAddSpouse() })
                } else {
                    if (spouses.isEmpty()) {
                        add(SheetAction(addHusbandLabel, Icons.Outlined.FavoriteBorder, Gold) { onAddSpouse() })
                    } else {
                        add(SheetAction(viewSpouseLabel, Icons.Outlined.FavoriteBorder, Gold) { onOpenPerson(spouses.first()) })
                        add(SheetAction(addSpouseLabel, Icons.Outlined.FavoriteBorder, Gold) { onAddSpouse() })
                    }
                }
                if (isOldestTrunk && father == null) {
                    add(SheetAction(addFatherLabel, Icons.Outlined.Male, MaleTeal) { onAddFather() })
                }
                if (isOldestTrunk && mother == null) {
                    add(SheetAction(addMotherLabel, Icons.Outlined.Female, FemaleRose) { onAddMother() })
                }
                if (isOnTrunk) {
                    add(SheetAction(trunkAncestorsLabel, Icons.Outlined.AccountTree, Gold) { onEditTrunkAncestors() })
                }
                if (canPromoteToTrunk) {
                    add(SheetAction(promoteTrunkLabel, Icons.Outlined.AccountTree, DeepGreen) { onPromoteToTrunk() })
                }
                if (isTopTrunk && trunkChain.size > 1) {
                    add(SheetAction(demoteTrunkLabel, Icons.Outlined.AccountTree, InkMuted) { onDemoteFromTrunk() })
                }
                add(
                    SheetAction(
                        deleteLabel,
                        Icons.Outlined.Delete,
                        dangerColor,
                    ) { onDelete() },
                )
            }

            actions.chunked(2).forEach { rowActions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowActions.forEach { action ->
                        ActionTile(action, Modifier.weight(1f))
                    }
                    if (rowActions.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

private data class SheetAction(
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit,
)

@Composable
private fun ActionTile(action: SheetAction, modifier: Modifier) {
    Surface(
        onClick = action.onClick,
        modifier = modifier.heightIn(min = 58.dp),
        shape = RoundedCornerShape(16.dp),
        color = action.tint.copy(alpha = 0.07f),
        border = BorderStroke(1.dp, action.tint.copy(alpha = 0.22f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(action.icon, contentDescription = null, tint = action.tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = action.label,
                style = MaterialTheme.typography.labelMedium,
                color = Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TagPill(text: String, color: Color, background: Color, icon: ImageVector) {
    Surface(shape = RoundedCornerShape(20.dp), color = background) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(text = text, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

@Composable
private fun RelationRow(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = InkMuted)
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = if (onClick != null) DeepGreen else Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DeletePersonDialog(
    person: Person,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.delete_person_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                stringResource(R.string.delete_person_message, person.name),
                style = MaterialTheme.typography.bodyMedium,
                color = InkMuted,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = InkMuted)
            }
        },
        containerColor = CardCream,
        shape = RoundedCornerShape(26.dp),
    )
}

@Composable
fun UnlinkSpouseDialog(
    person: Person,
    spouse: Person,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.LinkOff, contentDescription = null, tint = Gold) },
        title = { Text(stringResource(R.string.unlink_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                stringResource(R.string.unlink_message, person.name, spouse.name),
                style = MaterialTheme.typography.bodyMedium,
                color = InkMuted,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.unlink_spouse), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = InkMuted)
            }
        },
        containerColor = CardCream,
        shape = RoundedCornerShape(26.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonFormDialog(
    request: PersonFormRequest,
    tree: FamilyTree,
    onDismiss: () -> Unit,
    onSave: (Person, String?) -> Unit,
) {
    val existing = request.person
    val anchor = request.anchor
    val editing = request.mode == PersonFormMode.EDIT
    val anchorSpouses = remember(tree, anchor?.id) {
        anchor?.let { TreeOps.spousesOf(tree, it.id) }.orEmpty()
    }
    var selectedOtherParentId by rememberSaveable(anchor?.id, request.mode) {
        mutableStateOf(anchorSpouses.firstOrNull()?.id)
    }

    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var genderName by rememberSaveable {
        mutableStateOf(
            (existing?.gender ?: when (request.mode) {
                PersonFormMode.CREATE_SPOUSE ->
                    if (anchor?.gender == Gender.MALE) Gender.FEMALE else Gender.MALE
                PersonFormMode.CREATE_FATHER -> Gender.MALE
                PersonFormMode.CREATE_MOTHER -> Gender.FEMALE
                else -> Gender.MALE
            }).name,
        )
    }
    var birthText by rememberSaveable { mutableStateOf(existing?.birthYear?.toString() ?: "") }
    var deathText by rememberSaveable { mutableStateOf(existing?.deathYear?.toString() ?: "") }
    var occupation by rememberSaveable { mutableStateOf(existing?.occupation ?: "") }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var fatherId by remember { mutableStateOf(existing?.fatherId) }
    var motherId by remember { mutableStateOf(existing?.motherId) }
    var nameError by rememberSaveable { mutableStateOf(false) }
    var birthError by rememberSaveable { mutableStateOf(false) }
    var deathError by rememberSaveable { mutableStateOf(false) }
    var parentError by rememberSaveable { mutableStateOf(false) }

    val gender = Gender.valueOf(genderName)
    val title = when (request.mode) {
        PersonFormMode.CREATE_ROOT -> stringResource(R.string.new_person)
        PersonFormMode.CREATE_CHILD -> stringResource(R.string.new_child)
        PersonFormMode.CREATE_SPOUSE -> stringResource(R.string.new_spouse)
        PersonFormMode.CREATE_FATHER -> stringResource(R.string.new_father)
        PersonFormMode.CREATE_MOTHER -> stringResource(R.string.new_mother)
        PersonFormMode.EDIT -> stringResource(R.string.edit_person)
    }

    val relationshipNote = when (request.mode) {
        PersonFormMode.CREATE_CHILD -> {
            val selectedOther = anchorSpouses.firstOrNull { it.id == selectedOtherParentId }
            val parents = buildString {
                append(anchor?.name.orEmpty())
                selectedOther?.let { append(" و${it.name}") }
            }
            stringResource(R.string.relationship_note_child, parents)
        }
        PersonFormMode.CREATE_SPOUSE -> stringResource(R.string.relationship_note_spouse, anchor?.name.orEmpty())
        PersonFormMode.CREATE_FATHER, PersonFormMode.CREATE_MOTHER ->
            stringResource(R.string.relationship_note_parent, anchor?.name.orEmpty())
        else -> null
    }

    val eligibleParents = remember(tree, existing?.id) {
        existing?.let { TreeOps.eligibleParents(tree, it) }.orEmpty()
    }

    fun submitForm() {
        val birthYear = DateUtils.parseYear(birthText)
        val deathYear = DateUtils.parseYear(deathText)
        var valid = true

        if (name.isBlank()) {
            nameError = true
            valid = false
        }
        if (birthText.isNotBlank() && (birthYear == null || birthYear !in 1000..2100)) {
            birthError = true
            valid = false
        }
        if (deathText.isNotBlank() && (deathYear == null || deathYear !in 1000..2100)) {
            deathError = true
            valid = false
        }
        if (birthYear != null && deathYear != null && deathYear < birthYear) {
            deathError = true
            valid = false
        }
        if (editing && fatherId != null && fatherId == motherId) {
            parentError = true
            valid = false
        }
        if (!valid) return

        val base = existing ?: Person(
            name = name.trim(),
            gender = gender,
        )
        val result = base.copy(
            name = name.trim(),
            gender = gender,
            birthYear = birthYear,
            deathYear = deathYear,
            occupation = occupation.trim().ifBlank { null },
            notes = notes.trim().ifBlank { null },
            fatherId = if (editing) fatherId else existing?.fatherId,
            motherId = if (editing) motherId else existing?.motherId,
        )
        onSave(result, selectedOtherParentId)
    }

    BackHandler(onBack = onDismiss)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Cream,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = CardCream, shadowElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close), tint = InkMuted)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = title, style = MaterialTheme.typography.titleLarge, color = DeepGreen)
                            Text(
                                text = if (editing) "حدّث بيانات الفرد" else "أدخل بيانات الفرد الجديد",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                            )
                        }
                        TextButton(onClick = ::submitForm) {
                            Text(
                                text = stringResource(if (editing) R.string.save else R.string.add),
                                fontWeight = FontWeight.Bold,
                                color = DeepGreen,
                            )
                        }
                    }
                    HorizontalDivider(color = Divider)
                }
            }
        },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CardCream,
                shadowElevation = 10.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Button(
                        onClick = ::submitForm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
                    ) {
                        Text(
                            text = stringResource(if (editing) R.string.save_changes else R.string.add_person_action),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            relationshipNote?.let {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = GoldSoft.copy(alpha = 0.45f),
                ) {
                    Row(modifier = Modifier.padding(12.dp)) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(text = it, style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            if (request.mode == PersonFormMode.CREATE_CHILD && anchorSpouses.size > 1) {
                val otherLabel = stringResource(
                    if (anchor?.gender == Gender.MALE) R.string.select_mother_optional else R.string.select_father_optional,
                )
                ParentDropdown(
                    label = otherLabel,
                    selectedId = selectedOtherParentId,
                    options = anchorSpouses,
                    onSelect = { selectedOtherParentId = it },
                )
                Spacer(Modifier.height(14.dp))
            }

            Text(
                text = "البيانات الأساسية",
                style = MaterialTheme.typography.titleMedium,
                color = DeepGreen,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (it.isNotBlank()) nameError = false
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.name)) },
                placeholder = { Text(stringResource(R.string.name_hint)) },
                singleLine = true,
                isError = nameError,
                supportingText = if (nameError) {
                    { Text(stringResource(R.string.name_required)) }
                } else {
                    null
                },
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors(),
            )
            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GenderChoice(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.male),
                    icon = Icons.Outlined.Male,
                    accent = MaleTeal,
                    selected = gender == Gender.MALE,
                    onClick = { genderName = Gender.MALE.name },
                )
                GenderChoice(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.female),
                    icon = Icons.Outlined.Female,
                    accent = FemaleRose,
                    selected = gender == Gender.FEMALE,
                    onClick = { genderName = Gender.FEMALE.name },
                )
            }
            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = birthText,
                    onValueChange = {
                        if (it.length <= 4 && it.all { ch -> ch.isDigit() || ch in '٠'..'٩' || ch in '۰'..'۹' }) {
                            birthText = it
                            birthError = false
                            deathError = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.birth_year)) },
                    singleLine = true,
                    isError = birthError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                )
                OutlinedTextField(
                    value = deathText,
                    onValueChange = {
                        if (it.length <= 4 && it.all { ch -> ch.isDigit() || ch in '٠'..'٩' || ch in '۰'..'۹' }) {
                            deathText = it
                            deathError = false
                            birthError = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.death_year)) },
                    singleLine = true,
                    isError = deathError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                )
            }
            if (birthError || deathError) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(if (birthError) R.string.invalid_year else R.string.invalid_death_year),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = occupation,
                onValueChange = { occupation = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.occupation)) },
                placeholder = { Text(stringResource(R.string.occupation_hint)) },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Outlined.Work, contentDescription = null, tint = InkFaint, modifier = Modifier.size(18.dp))
                },
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors(),
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 500) notes = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.notes)) },
                placeholder = { Text(stringResource(R.string.notes_hint)) },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors(),
            )

            if (editing && existing != null) {
                Spacer(Modifier.height(22.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.parents_section),
                        style = MaterialTheme.typography.titleMedium,
                        color = DeepGreen,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.parents_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted,
                )
                Spacer(Modifier.height(10.dp))
                ParentDropdown(
                    label = stringResource(R.string.father),
                    selectedId = fatherId,
                    options = eligibleParents,
                    onSelect = {
                        fatherId = it
                        if (it != null && it == motherId) motherId = null
                        parentError = false
                    },
                )
                Spacer(Modifier.height(10.dp))
                ParentDropdown(
                    label = stringResource(R.string.mother),
                    selectedId = motherId,
                    options = eligibleParents.filter { it.id != fatherId },
                    onSelect = {
                        motherId = it
                        if (it != null && it == fatherId) fatherId = null
                        parentError = false
                    },
                )
                if (parentError) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "لا يمكن اختيار الشخص نفسه كأب وأم.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

private data class BulkChildDraft(
    val id: Int,
    val name: String = "",
    val gender: Gender = Gender.MALE,
)

@Composable
fun BulkAddChildrenDialog(
    anchor: Person,
    tree: FamilyTree,
    onDismiss: () -> Unit,
    onSave: (List<Person>, String?) -> Unit,
) {
    val anchorSpouses = remember(tree, anchor.id) {
        TreeOps.spousesOf(tree, anchor.id)
    }
    var selectedOtherParentId by rememberSaveable(anchor.id) {
        mutableStateOf(anchorSpouses.firstOrNull()?.id)
    }
    var nextRowId by remember { mutableIntStateOf(4) }
    val rows = remember(anchor.id) {
        mutableStateListOf(
            BulkChildDraft(id = 1),
            BulkChildDraft(id = 2),
            BulkChildDraft(id = 3),
        )
    }
    var showEmptyError by remember { mutableStateOf(false) }

    val selectedOther = anchorSpouses.firstOrNull { it.id == selectedOtherParentId }
    val parentsText = buildString {
        append(anchor.name)
        selectedOther?.let { append(" و${it.name}") }
    }
    val validCount = rows.count { it.name.isNotBlank() }

    fun submitBulk() {
        val cleaned = rows.filter { it.name.isNotBlank() }
        if (cleaned.isEmpty()) {
            showEmptyError = true
            return
        }
        val people = cleaned.map { draft ->
            Person(
                name = draft.name.trim(),
                gender = draft.gender,
            )
        }
        onSave(people, selectedOtherParentId)
    }

    BackHandler(onBack = onDismiss)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Cream,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = CardCream, shadowElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close), tint = InkMuted)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.bulk_children_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = DeepGreen,
                            )
                            Text(
                                text = stringResource(R.string.bulk_children_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                            )
                        }
                        TextButton(onClick = ::submitBulk) {
                            Text(
                                text = stringResource(R.string.add),
                                fontWeight = FontWeight.Bold,
                                color = DeepGreen,
                            )
                        }
                    }
                    HorizontalDivider(color = Divider)
                }
            }
        },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CardCream,
                shadowElevation = 10.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Button(
                        onClick = ::submitBulk,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
                    ) {
                        Text(
                            text = if (validCount > 0) {
                                stringResource(R.string.add_children_count_action, validCount)
                            } else {
                                stringResource(R.string.add_children_action)
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = GoldSoft.copy(alpha = 0.45f),
            ) {
                Row(modifier = Modifier.padding(12.dp)) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.relationship_note_children, parentsText),
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            if (anchorSpouses.size > 1) {
                val otherLabel = stringResource(
                    if (anchor.gender == Gender.MALE) R.string.select_mother_optional else R.string.select_father_optional,
                )
                ParentDropdown(
                    label = otherLabel,
                    selectedId = selectedOtherParentId,
                    options = anchorSpouses,
                    onSelect = { selectedOtherParentId = it },
                )
                Spacer(Modifier.height(14.dp))
            }

            if (showEmptyError) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = stringResource(R.string.bulk_children_required),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            rows.forEachIndexed { index, draft ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardCream,
                    border = BorderStroke(1.dp, Divider),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(GoldSoft.copy(alpha = 0.7f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepGreen,
                                )
                            }
                            OutlinedTextField(
                                value = draft.name,
                                onValueChange = { updatedName ->
                                    rows[index] = draft.copy(name = updatedName)
                                    if (updatedName.isNotBlank()) showEmptyError = false
                                },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text(stringResource(R.string.bulk_child_name_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors(),
                            )
                            if (rows.size > 1) {
                                IconButton(
                                    onClick = { rows.removeAt(index) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = stringResource(R.string.delete),
                                        tint = InkFaint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GenderChoice(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.male),
                                icon = Icons.Outlined.Male,
                                accent = MaleTeal,
                                selected = draft.gender == Gender.MALE,
                                onClick = { rows[index] = draft.copy(gender = Gender.MALE) },
                            )
                            GenderChoice(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.female),
                                icon = Icons.Outlined.Female,
                                accent = FemaleRose,
                                selected = draft.gender == Gender.FEMALE,
                                onClick = { rows[index] = draft.copy(gender = Gender.FEMALE) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            OutlinedButton(
                onClick = {
                    rows.add(BulkChildDraft(id = nextRowId))
                    nextRowId++
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, DeepGreen.copy(alpha = 0.4f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DeepGreen),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.add_another_row),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

private data class AncestorRowDraft(
    val id: Int,
    val personId: String? = null,
    val name: String = "",
    val sideChildrenCount: Int = 0,
)

@Composable
fun TrunkAncestorsDialog(
    tree: FamilyTree,
    onDismiss: () -> Unit,
    onSave: (List<TrunkAncestorEntry>) -> Unit,
) {
    val chainBottomToTop = remember(tree) { TreeOps.trunkChain(tree) }
    val chainIdSet = remember(chainBottomToTop) { chainBottomToTop.map { it.id }.toSet() }
    val chainTopToBottom = remember(chainBottomToTop) { chainBottomToTop.reversed() }

    var nextRowId by remember { mutableIntStateOf(chainTopToBottom.size + 10) }
    val rows = remember(chainTopToBottom) {
        mutableStateListOf<AncestorRowDraft>().apply {
            if (chainTopToBottom.isEmpty()) {
                add(AncestorRowDraft(id = 1))
            } else {
                chainTopToBottom.forEachIndexed { idx, p ->
                    val sideCount = tree.persons.count {
                        (it.fatherId == p.id || it.motherId == p.id) && it.id !in chainIdSet
                    }
                    add(
                        AncestorRowDraft(
                            id = idx + 1,
                            personId = p.id,
                            name = p.name,
                            sideChildrenCount = sideCount,
                        ),
                    )
                }
            }
        }
    }

    fun submitAncestors() {
        val cleaned = rows.mapNotNull { draft ->
            val trimmed = draft.name.trim()
            if (trimmed.isEmpty()) null else TrunkAncestorEntry(personId = draft.personId, name = trimmed)
        }
        onSave(cleaned)
    }

    BackHandler(onBack = onDismiss)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Cream,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = CardCream, shadowElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close), tint = InkMuted)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.trunk_ancestors_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = DeepGreen,
                            )
                            Text(
                                text = stringResource(R.string.trunk_ancestors_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                            )
                        }
                        TextButton(onClick = ::submitAncestors) {
                            Text(
                                text = stringResource(R.string.save),
                                fontWeight = FontWeight.Bold,
                                color = DeepGreen,
                            )
                        }
                    }
                    HorizontalDivider(color = Divider)
                }
            }
        },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CardCream,
                shadowElevation = 10.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Button(
                        onClick = ::submitAncestors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
                    ) {
                        Text(
                            text = stringResource(R.string.save_changes),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = GoldSoft.copy(alpha = 0.45f),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.trunk_ancestors_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                        )
                    }
                    chainTopToBottom.firstOrNull()?.let { topPerson ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.trunk_ancestors_root_note, topPerson.name),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = DeepGreen,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            rows.forEachIndexed { index, draft ->
                val badgeText = when {
                    index == 0 -> stringResource(R.string.trunk_top_badge)
                    index == rows.lastIndex -> stringResource(R.string.trunk_oldest_badge)
                    else -> null
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardCream,
                    border = BorderStroke(1.dp, Divider),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                        if (badgeText != null || draft.sideChildrenCount > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                badgeText?.let { b ->
                                    TagPill(
                                        text = b,
                                        color = DeepGreen,
                                        background = GoldSoft.copy(alpha = 0.55f),
                                        icon = Icons.Outlined.AccountTree,
                                    )
                                }
                                if (draft.sideChildrenCount > 0) {
                                    TagPill(
                                        text = stringResource(R.string.trunk_side_children_count, draft.sideChildrenCount),
                                        color = Gold,
                                        background = CreamDeep.copy(alpha = 0.7f),
                                        icon = Icons.Outlined.GroupAdd,
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(GoldSoft.copy(alpha = 0.7f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepGreen,
                                )
                            }
                            OutlinedTextField(
                                value = draft.name,
                                onValueChange = { updated -> rows[index] = draft.copy(name = updated) },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text(stringResource(R.string.trunk_ancestor_name_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors(),
                            )
                            if (rows.size > 1) {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val item = rows.removeAt(index)
                                            rows.add(index - 1, item)
                                        }
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.move_up),
                                        tint = if (index > 0) DeepGreen else InkFaint.copy(alpha = 0.35f),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index < rows.lastIndex) {
                                            val item = rows.removeAt(index)
                                            rows.add(index + 1, item)
                                        }
                                    },
                                    enabled = index < rows.lastIndex,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.move_down),
                                        tint = if (index < rows.lastIndex) DeepGreen else InkFaint.copy(alpha = 0.35f),
                                    )
                                }
                                IconButton(
                                    onClick = { rows.removeAt(index) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = stringResource(R.string.delete),
                                        tint = InkFaint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            OutlinedButton(
                onClick = {
                    rows.add(AncestorRowDraft(id = nextRowId))
                    nextRowId++
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, DeepGreen.copy(alpha = 0.4f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DeepGreen),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.add_ancestor_row),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun DesignerSignatureDialog(
    initialName: String,
    initialTitle: String,
    initialStrokes: List<SignatureStroke>,
    onDismiss: () -> Unit,
    onSave: (String, String, List<SignatureStroke>) -> Unit,
) {
    var designerName by rememberSaveable { mutableStateOf(initialName) }
    var designerTitle by rememberSaveable {
        mutableStateOf(initialTitle.ifBlank { "تصميم وإعداد" })
    }
    val strokes = remember(initialStrokes) {
        mutableStateListOf<SignatureStroke>().apply { addAll(initialStrokes) }
    }
    var activeStrokePoints by remember { mutableStateOf<List<Float>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }

    fun normalizeOffset(pos: Offset): Pair<Float, Float> {
        val w = padSize.width.coerceAtLeast(1).toFloat()
        val h = padSize.height.coerceAtLeast(1).toFloat()
        return (pos.x / w).coerceIn(0f, 1f) to (pos.y / h).coerceIn(0f, 1f)
    }

    BackHandler(onBack = onDismiss)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Cream,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = CardCream, shadowElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close), tint = InkMuted)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.designer_signature_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = DeepGreen,
                            )
                            Text(
                                text = stringResource(R.string.designer_signature_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                            )
                        }
                        TextButton(onClick = { onSave(designerName.trim(), designerTitle.trim(), strokes.toList()) }) {
                            Text(
                                text = stringResource(R.string.save),
                                fontWeight = FontWeight.Bold,
                                color = DeepGreen,
                            )
                        }
                    }
                    HorizontalDivider(color = Divider)
                }
            }
        },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CardCream,
                shadowElevation = 10.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Button(
                        onClick = { onSave(designerName.trim(), designerTitle.trim(), strokes.toList()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
                    ) {
                        Text(
                            text = stringResource(R.string.save_changes),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            OutlinedTextField(
                value = designerTitle,
                onValueChange = { if (it.length <= 40) designerTitle = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.designer_title_label)) },
                placeholder = { Text(stringResource(R.string.designer_title_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = designerName,
                onValueChange = { if (it.length <= 60) designerName = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.designer_name_label)) },
                placeholder = { Text(stringResource(R.string.designer_name_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors(),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.signature_pad_label),
                style = MaterialTheme.typography.titleMedium,
                color = DeepGreen,
            )
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFFDFBF5),
                border = BorderStroke(1.5.dp, Gold.copy(alpha = 0.45f)),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (strokes.isEmpty() && activeStrokePoints.isEmpty()) {
                        Text(
                            text = stringResource(R.string.signature_pad_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkFaint,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { padSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val (nx, ny) = normalizeOffset(start)
                                        activeStrokePoints = listOf(nx, ny)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val (nx, ny) = normalizeOffset(change.position)
                                        activeStrokePoints = activeStrokePoints + nx + ny
                                    },
                                    onDragEnd = {
                                        if (activeStrokePoints.size >= 4) {
                                            strokes.add(SignatureStroke(activeStrokePoints))
                                        }
                                        activeStrokePoints = emptyList()
                                    },
                                    onDragCancel = {
                                        activeStrokePoints = emptyList()
                                    },
                                )
                            },
                    ) {
                        val allStrokes = if (activeStrokePoints.size >= 4) {
                            strokes + SignatureStroke(activeStrokePoints)
                        } else {
                            strokes.toList()
                        }
                        allStrokes.forEach { st ->
                            val pts = st.points
                            if (pts.size >= 4) {
                                val path = Path().apply {
                                    var prevX = pts[0] * size.width
                                    var prevY = pts[1] * size.height
                                    moveTo(prevX, prevY)
                                    var i = 2
                                    while (i + 1 < pts.size) {
                                        val xi = pts[i] * size.width
                                        val yi = pts[i + 1] * size.height
                                        quadraticTo(prevX, prevY, (prevX + xi) * 0.5f, (prevY + yi) * 0.5f)
                                        prevX = xi
                                        prevY = yi
                                        i += 2
                                    }
                                    lineTo(prevX, prevY)
                                }
                                drawPath(
                                    path = path,
                                    color = Color(0xFF241408),
                                    style = Stroke(
                                        width = 3.2.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                    enabled = strokes.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.undo_stroke))
                }
                OutlinedButton(
                    onClick = { strokes.clear() },
                    enabled = strokes.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.clear_signature))
                }
            }
        }
    }
}

@Composable
private fun GenderChoice(
    modifier: Modifier,
    label: String,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(50.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.1f) else Color.Transparent,
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) accent else Divider,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) accent else InkMuted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else InkMuted,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ParentDropdown(
    label: String,
    selectedId: String?,
    options: List<Person>,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.id == selectedId }
    val selectedName = when {
        selected != null -> selected.name
        selectedId != null -> "—"
        else -> stringResource(R.string.without)
    }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.without)) },
                onClick = {
                    onSelect(null)
                    expanded = false
                },
            )
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    onClick = {
                        onSelect(option.id)
                        expanded = false
                    },
                )
            }
        }
    }
}
