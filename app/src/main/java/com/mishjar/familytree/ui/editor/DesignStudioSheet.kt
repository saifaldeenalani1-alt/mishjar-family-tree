package com.mishjar.familytree.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mishjar.familytree.data.BackgroundStyle
import com.mishjar.familytree.data.BranchStyle
import com.mishjar.familytree.data.CanvasAspectPreset
import com.mishjar.familytree.data.ColorDistinctionMode
import com.mishjar.familytree.data.DesignConfig
import com.mishjar.familytree.data.FontChoice
import com.mishjar.familytree.data.FrameStyle
import com.mishjar.familytree.data.NodeShape
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.ui.theme.CardCream
import com.mishjar.familytree.ui.theme.CreamDeep
import com.mishjar.familytree.ui.theme.DeepGreen
import com.mishjar.familytree.ui.theme.Divider
import com.mishjar.familytree.ui.theme.Gold
import com.mishjar.familytree.ui.theme.GoldSoft
import com.mishjar.familytree.ui.theme.Ink
import com.mishjar.familytree.ui.theme.InkMuted

private data class TemplateItem(
    val style: TreeStyle,
    val title: String,
    val subtitle: String,
    val accent: Color,
)

private val TEMPLATE_ITEMS = listOf(
    TemplateItem(TreeStyle.MEADOW_SKY, "مشجر كلاسيكي طبيعي", "جذع وأغصان منحنية وأوراق نباتية", Color(0xFF2E6B46)),
    TemplateItem(TreeStyle.HERITAGE_GOLD, "مشجر تراثي بإطارات ذهبية", "رق عتيق وأغصان مذهّبة مزخرفة", Color(0xFFB0822E)),
    TemplateItem(TreeStyle.CLASSIC_PARCHMENT, "مشجر حديث متوازن", "بطاقات منظمة وأغصان نظيفة حديثة", Color(0xFF4A6B5C)),
    TemplateItem(TreeStyle.INVERTED_PYRAMID, "مشجر هرمي متعدد الأجيال", "هندسة متدرجة للأجيال والعائلات", Color(0xFF835B18)),
    TemplateItem(TreeStyle.GEOMETRIC_TREE, "قالب شجرة هندسية", "جذع هندسي مركزي وتفرع جانبي", Color(0xFF3E6248)),
    TemplateItem(TreeStyle.HORIZONTAL_FAMILY, "مشجر أفقي للعائلات الكبيرة", "من اليمين لليسار بأغصان انسيابية", Color(0xFF2C5D63)),
    TemplateItem(TreeStyle.RADIAL_RINGS, "مشجر دائري", "حلقات متحدة المركز متدرجة الألوان", Color(0xFF7B4E24)),
    TemplateItem(TreeStyle.ISLAMIC_CALLIGRAPHIC, "مشجر عربي إسلامي فني", "إطارات ذهبية وخلفية عاجية وزخارف", Color(0xFF9C7222)),
)

internal val STUDIO_SWATCHES = listOf(
    0xFF2E6B46.toInt(),
    0xFF1F4E5F.toInt(),
    0xFFB0822E.toInt(),
    0xFF8B5A2B.toInt(),
    0xFFC56E85.toInt(),
    0xFF7C3F58.toInt(),
    0xFF4F5D75.toInt(),
    0xFF6B5338.toInt(),
    0xFF3E6248.toInt(),
    0xFFFAF3E0.toInt(),
    0xFF24160B.toInt(),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DesignStudioSheet(
    currentStyle: TreeStyle,
    currentDesign: DesignConfig,
    onDismiss: () -> Unit,
    onApplyTemplate: (TreeStyle) -> Unit,
    onUpdateDesign: (DesignConfig) -> Unit,
    currentAspect: CanvasAspectPreset = CanvasAspectPreset.PORTRAIT_3_4,
    onUpdateAspect: (CanvasAspectPreset) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardCream,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = RoundedCornerShape(12.dp), color = GoldSoft.copy(alpha = 0.6f)) {
                    Icon(
                        Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = Gold,
                        modifier = Modifier.padding(8.dp).size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("استوديو القوالب والتصميم", style = MaterialTheme.typography.titleMedium, color = DeepGreen, fontWeight = FontWeight.Bold)
                    Text("جميع القوالب قابلة للتخصيص دون تغيير روابط النسب", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                }
            }

            Spacer(Modifier.height(10.dp))
            TabRow(
                selectedTabIndex = tab,
                containerColor = CardCream,
                contentColor = DeepGreen,
                indicator = { positions ->
                    if (tab < positions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(positions[tab]),
                            color = DeepGreen,
                        )
                    }
                },
            ) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("القوالب", fontWeight = FontWeight.SemiBold) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("الأفراد والألوان", fontWeight = FontWeight.SemiBold) })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("الأغصان والخلفية", fontWeight = FontWeight.SemiBold) })
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (tab) {
                    0 -> {
                        SectionTitle("نسبة أبعاد اللوحة (ثابتة مهما زاد عدد الأفراد)")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            CanvasAspectPreset.entries.forEach { preset ->
                                StudioChip(preset.label, currentAspect == preset) {
                                    onUpdateAspect(preset)
                                }
                            }
                        }
                        HorizontalDivider(color = Divider)
                        TEMPLATE_ITEMS.forEach { item ->
                            val selected = currentStyle == item.style
                            Surface(
                                onClick = { onApplyTemplate(item.style) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) DeepGreen.copy(alpha = 0.09f) else CreamDeep.copy(alpha = 0.45f),
                                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) DeepGreen else Divider),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(item.accent),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, style = MaterialTheme.typography.titleSmall, color = if (selected) DeepGreen else Ink, fontWeight = FontWeight.Bold)
                                        Text(item.subtitle, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        SectionTitle("شكل تمثيل الأفراد")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                NodeShape.AUTO to "تلقائي",
                                NodeShape.LEAF to "ورقة نباتية",
                                NodeShape.DECORATIVE_CIRCLE to "دائرة زخرفية",
                                NodeShape.OVAL to "بيضاوي",
                                NodeShape.FLOWER to "زهرة",
                                NodeShape.GOLD_FRAME to "إطار ذهبي",
                                NodeShape.ORNATE_CARD to "بطاقة مزخرفة",
                                NodeShape.ANCESTOR_CARTOUCHE to "خرطوش تراثي",
                            ).forEach { (shape, label) ->
                                StudioChip(label, currentDesign.nodeShape == shape) {
                                    onUpdateDesign(currentDesign.copy(nodeShape = shape))
                                }
                            }
                        }

                        HorizontalDivider(color = Divider)
                        SectionTitle("التمييز اللوني للأفراد")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                ColorDistinctionMode.BY_GENERATION to "حسب الجيل",
                                ColorDistinctionMode.BY_GENDER to "حسب الجنس",
                                ColorDistinctionMode.BY_ROLE to "حسب صلة القرابة",
                                ColorDistinctionMode.BY_LIFE_STATUS to "الحي / المتوفى",
                                ColorDistinctionMode.CUSTOM to "لون موحد مخصص",
                            ).forEach { (mode, label) ->
                                StudioChip(label, currentDesign.distinctionMode == mode) {
                                    onUpdateDesign(currentDesign.copy(distinctionMode = mode))
                                }
                            }
                        }

                        when (currentDesign.distinctionMode) {
                            ColorDistinctionMode.BY_GENDER -> {
                                ColorRow("لون الذكور", currentDesign.customMaleColor) { onUpdateDesign(currentDesign.copy(customMaleColor = it)) }
                                ColorRow("لون الإناث", currentDesign.customFemaleColor) { onUpdateDesign(currentDesign.copy(customFemaleColor = it)) }
                            }
                            ColorDistinctionMode.BY_LIFE_STATUS -> {
                                ColorRow("لون الأحياء", currentDesign.customAliveColor) { onUpdateDesign(currentDesign.copy(customAliveColor = it)) }
                                ColorRow("لون المتوفين", currentDesign.customDeceasedColor) { onUpdateDesign(currentDesign.copy(customDeceasedColor = it)) }
                            }
                            ColorDistinctionMode.CUSTOM -> {
                                ColorRow("لون الشكل", currentDesign.customFillColor) { onUpdateDesign(currentDesign.copy(customFillColor = it)) }
                                ColorRow("لون الحدود", currentDesign.customBorderColor) { onUpdateDesign(currentDesign.copy(customBorderColor = it)) }
                            }
                            else -> Unit
                        }

                        HorizontalDivider(color = Divider)
                        SectionTitle("نوع الخط")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioChip("أميري خطّي تراثي", currentDesign.fontChoice == FontChoice.AMIRI_CALLIGRAPHIC) {
                                onUpdateDesign(currentDesign.copy(fontChoice = FontChoice.AMIRI_CALLIGRAPHIC))
                            }
                            StudioChip("تجول عصري واضح", currentDesign.fontChoice == FontChoice.TAJAWAL_MODERN) {
                                onUpdateDesign(currentDesign.copy(fontChoice = FontChoice.TAJAWAL_MODERN))
                            }
                        }

                        SliderRow("حجم العناصر (${(currentDesign.nodeSizeScale * 100).toInt()}%)", currentDesign.nodeSizeScale, 0.75f..1.35f) {
                            onUpdateDesign(currentDesign.copy(nodeSizeScale = it))
                        }
                        SliderRow("حجم الخط (${(currentDesign.textSizeScale * 100).toInt()}%)", currentDesign.textSizeScale, 0.8f..1.35f) {
                            onUpdateDesign(currentDesign.copy(textSizeScale = it))
                        }
                        SliderRow("سُمك الحدود (${String.format("%.1f", currentDesign.borderWidth)})", currentDesign.borderWidth, 0.8f..4.5f) {
                            onUpdateDesign(currentDesign.copy(borderWidth = it))
                        }
                        ToggleRow("إظهار الظلال الفنية", currentDesign.showShadows) {
                            onUpdateDesign(currentDesign.copy(showShadows = it))
                        }
                    }

                    2 -> {
                        SectionTitle("نمط الأغصان والفروع")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                BranchStyle.NATURAL_CURVED to "طبيعي منحني",
                                BranchStyle.ORNATE_CURVED to "زخرفي مذهّب",
                                BranchStyle.TAPERED_CLASSIC to "متدرج كلاسيكي",
                                BranchStyle.MINIMAL_CLEAN to "حديث ناعم",
                            ).forEach { (bs, label) ->
                                StudioChip(label, currentDesign.branchStyle == bs) {
                                    onUpdateDesign(currentDesign.copy(branchStyle = bs))
                                }
                            }
                        }
                        ColorRow("لون الأغصان المخصص", currentDesign.branchColor, includeAuto = true) {
                            onUpdateDesign(currentDesign.copy(branchColor = it))
                        }

                        HorizontalDivider(color = Divider)
                        SectionTitle("خلفية اللوحة")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                BackgroundStyle.TEMPLATE_DEFAULT to "افتراضي القالب",
                                BackgroundStyle.MEADOW_NATURAL to "طبيعي (مروج)",
                                BackgroundStyle.PARCHMENT_CLASSIC to "ورق كلاسيكي",
                                BackgroundStyle.IVORY_GOLD to "عاجي وذهبي",
                                BackgroundStyle.CLEAN_WHITE to "أبيض للطباعة",
                                BackgroundStyle.TRANSPARENT to "شفافة (PNG/SVG)",
                            ).forEach { (bg, label) ->
                                StudioChip(label, currentDesign.backgroundStyle == bg) {
                                    onUpdateDesign(currentDesign.copy(backgroundStyle = bg))
                                }
                            }
                        }

                        HorizontalDivider(color = Divider)
                        SectionTitle("الإطار والزخارف")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                FrameStyle.TEMPLATE_DEFAULT to "افتراضي القالب",
                                FrameStyle.ISLAMIC_GOLD to "إطار عربي إسلامي",
                                FrameStyle.CLASSIC_BORDER to "إطار ذهبي مزدوج",
                                FrameStyle.NONE to "بدون إطار",
                            ).forEach { (fs, label) ->
                                StudioChip(label, currentDesign.frameStyle == fs) {
                                    onUpdateDesign(currentDesign.copy(frameStyle = fs))
                                }
                            }
                        }
                        ToggleRow("إظهار الآية والحديث والزخارف", currentDesign.showOrnaments) {
                            onUpdateDesign(currentDesign.copy(showOrnaments = it))
                        }
                        ToggleRow("إظهار الجذور الزخرفية", currentDesign.showDecorativeRoots) {
                            onUpdateDesign(currentDesign.copy(showDecorativeRoots = it))
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = DeepGreen, fontWeight = FontWeight.Bold)
}

@Composable
internal fun StudioChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = DeepGreen,
            selectedLabelColor = Color.White,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = Divider,
            selectedBorderColor = DeepGreen,
        ),
    )
}

@Composable
internal fun ColorRow(label: String, selectedColor: Int, includeAuto: Boolean = false, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = InkMuted)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (includeAuto) {
                Surface(
                    onClick = { onPick(0) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedColor == 0) DeepGreen else CreamDeep,
                    border = BorderStroke(1.dp, Divider),
                ) {
                    Text(
                        "تلقائي",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedColor == 0) Color.White else Ink,
                    )
                }
            }
            STUDIO_SWATCHES.forEach { argb ->
                val isSel = selectedColor == argb
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(if (isSel) 3.dp else 1.dp, if (isSel) DeepGreen else Gold.copy(alpha = 0.4f), CircleShape)
                        .clickable { onPick(argb) },
                )
            }
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = InkMuted)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = DeepGreen, activeTrackColor = DeepGreen),
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Ink)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = DeepGreen),
        )
    }
}
