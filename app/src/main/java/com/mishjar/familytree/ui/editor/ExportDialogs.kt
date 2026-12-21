package com.mishjar.familytree.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.mishjar.familytree.R
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.export.PageSize
import com.mishjar.familytree.export.PaperSize
import com.mishjar.familytree.export.PngOptions
import com.mishjar.familytree.export.PrintOptions
import com.mishjar.familytree.export.TreeExporter
import com.mishjar.familytree.tree.TreeLayout
import com.mishjar.familytree.ui.theme.CardCream
import com.mishjar.familytree.ui.theme.CreamDeep
import com.mishjar.familytree.ui.theme.DeepGreen
import com.mishjar.familytree.ui.theme.Divider
import com.mishjar.familytree.ui.theme.Gold
import com.mishjar.familytree.ui.theme.GoldSoft
import com.mishjar.familytree.ui.theme.Ink
import com.mishjar.familytree.ui.theme.InkMuted
import java.util.Locale
import kotlin.math.min

@Composable
fun PrintDialog(
    layout: TreeLayout,
    onDismiss: () -> Unit,
    onPrint: (PrintOptions) -> Unit,
    onSavePdf: (PrintOptions) -> Unit,
    onSharePdf: (PrintOptions) -> Unit,
    tree: FamilyTree? = null,
    onSaveSvg: ((PaperSize?, Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    var paper by remember {
        mutableStateOf(
            if (layout.style.isHorizontal) PaperSize.CM_100x70 else PaperSize.A2,
        )
    }
    var landscape by remember { mutableStateOf(layout.style.isHorizontal) }

    val recommended = remember(layout, landscape) { recommendPaper(layout, landscape) }
    val namePt = remember(layout, paper, landscape) { estimateNamePt(layout, paper, landscape) }
    val options = PrintOptions(paper = paper, landscape = landscape)

    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(tree, layout, paper, landscape) {
        if (tree != null) {
            val rendered = withContext(Dispatchers.Default) {
                runCatching { TreeExporter.renderPreviewBitmap(context, tree, layout, options, maxSidePx = 480) }.getOrNull()
            }
            previewBmp = rendered
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = CardCream,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(14.dp), color = GoldSoft.copy(alpha = 0.65f)) {
                        Icon(
                            Icons.Outlined.Print,
                            contentDescription = null,
                            tint = Gold,
                            modifier = Modifier.padding(10.dp).size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.print_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepGreen,
                        )
                        Text(
                            text = stringResource(R.string.print_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                }

                if (previewBmp != null) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = CreamDeep.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, Divider),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                bitmap = previewBmp!!.asImageBitmap(),
                                contentDescription = "معاينة الطباعة",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.paper_size),
                    style = MaterialTheme.typography.titleSmall,
                    color = Ink,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    PaperSize.entries.forEach { size ->
                        PaperChip(
                            label = size.label,
                            selected = paper == size,
                            isRecommended = size == recommended,
                            modifier = Modifier.width(72.dp),
                            onClick = {
                                paper = size
                                landscape = size == PaperSize.CM_100x70
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        R.string.paper_dimensions,
                        (if (landscape) paper.heightMm else paper.widthMm).toInt().toString(),
                        (if (landscape) paper.widthMm else paper.heightMm).toInt().toString(),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted,
                )

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrientationChoice(
                        label = stringResource(R.string.portrait),
                        selected = !landscape,
                        modifier = Modifier.weight(1f),
                        onClick = { landscape = false },
                    )
                    OrientationChoice(
                        label = "أفقي",
                        selected = landscape,
                        modifier = Modifier.weight(1f),
                        onClick = { landscape = true },
                    )
                }

                Spacer(Modifier.height(16.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = GoldSoft.copy(alpha = 0.42f),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = stringResource(R.string.recommended, recommended.label),
                                style = MaterialTheme.typography.labelMedium,
                                color = Gold,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.text_size_estimate, namePt.coerceAtLeast(1)),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                        if (namePt < 7.5f) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = Color(0xFF9C6B00),
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.small_text_warning),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF7A5500),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.pdf_quality_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { onPrint(options) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.print_action), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSavePdf(options) },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(13.dp),
                        border = BorderStroke(1.dp, DeepGreen.copy(alpha = 0.45f)),
                    ) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.save_pdf), color = DeepGreen, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { onSharePdf(options) },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(13.dp),
                        border = BorderStroke(1.dp, Gold.copy(alpha = 0.5f)),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, tint = Gold, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.share_pdf), color = Gold, style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (onSaveSvg != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onSaveSvg(paper, landscape) },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(13.dp),
                        border = BorderStroke(1.dp, DeepGreen.copy(alpha = 0.35f)),
                    ) {
                        Icon(Icons.Outlined.Code, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تصدير SVG متجه (للّوحات الكبيرة)", color = DeepGreen, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.cancel), color = InkMuted)
                }
            }
        }
    }
}

@Composable
private fun PaperChip(
    label: String,
    selected: Boolean,
    isRecommended: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) DeepGreen else CreamDeep.copy(alpha = 0.55f),
        border = BorderStroke(
            width = if (isRecommended) 1.6.dp else 1.dp,
            color = if (isRecommended) Gold else Divider,
        ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else Ink,
            )
            if (isRecommended) {
                Text(
                    text = "مقترح",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) GoldSoft else Gold,
                )
            }
        }
    }
}

@Composable
private fun OrientationChoice(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(42.dp),
        shape = RoundedCornerShape(11.dp),
        color = if (selected) GoldSoft.copy(alpha = 0.75f) else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) Gold.copy(alpha = 0.65f) else Divider),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Gold else InkMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun PngDialog(
    tree: FamilyTree,
    layout: TreeLayout,
    onDismiss: () -> Unit,
    onSavePng: (PngOptions) -> Unit,
    onSharePng: (PngOptions) -> Unit,
) {
    var dpi by remember { mutableIntStateOf(300) }
    val estimate = remember(layout, dpi) { TreeExporter.estimatePng(layout, dpi) }
    val options = PngOptions(dpi)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = CardCream,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(14.dp), color = GoldSoft.copy(alpha = 0.65f)) {
                        Icon(
                            Icons.Outlined.Image,
                            contentDescription = null,
                            tint = Gold,
                            modifier = Modifier.padding(10.dp).size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.png_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepGreen,
                        )
                        Text(
                            text = stringResource(R.string.png_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.resolution),
                    style = MaterialTheme.typography.titleSmall,
                    color = Ink,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(150, 300, 600).forEach { value ->
                        val selected = dpi == value
                        Surface(
                            onClick = { dpi = value },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) DeepGreen else CreamDeep.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, if (selected) DeepGreen else Divider),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.dpi_label, value),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else Ink,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = GoldSoft.copy(alpha = 0.42f),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(
                                R.string.png_size_estimate,
                                estimate.pixelWidth,
                                estimate.pixelHeight,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = Ink,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (estimate.capped) {
                                "${stringResource(R.string.png_capped)} الدقة الفعلية ≈ ${estimate.effectiveDpi} DPI."
                            } else {
                                stringResource(R.string.png_quality_hint)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { onSavePng(options) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.save_png), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onSharePng(options) },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, Gold.copy(alpha = 0.5f)),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, tint = Gold, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.share_png), color = Gold, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.cancel), color = InkMuted)
                }
            }
        }
    }
}

private fun recommendPaper(layout: TreeLayout, landscape: Boolean): PaperSize {
    for (paper in listOf(PaperSize.A4, PaperSize.A3, PaperSize.A2, PaperSize.A1)) {
        if (estimateNamePt(layout, paper, landscape) >= 8.6f) return paper
    }
    return PaperSize.A0
}

private fun estimateNamePt(layout: TreeLayout, paper: PaperSize, landscape: Boolean): Int {
    if (layout.isEmpty) return 18
    val page = paper.pageSize(landscape)
    val usableW = page.width * 0.88f
    val usableH = page.height * 0.72f
    val scale = min(usableW / layout.bounds.width, usableH / layout.bounds.height).coerceAtMost(2.5f)
    return Math.round(18f * scale)
}
