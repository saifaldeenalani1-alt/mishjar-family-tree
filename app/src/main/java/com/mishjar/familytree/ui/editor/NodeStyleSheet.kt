package com.mishjar.familytree.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mishjar.familytree.data.NodeShape
import com.mishjar.familytree.data.NodeStyleOverride
import com.mishjar.familytree.ui.theme.CardCream
import com.mishjar.familytree.ui.theme.DeepGreen
import com.mishjar.familytree.ui.theme.InkMuted

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NodeStyleSheet(
    count: Int,
    initial: NodeStyleOverride?,
    onDismiss: () -> Unit,
    onApply: (NodeStyleOverride?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var shape by remember { mutableStateOf(initial?.shape) }
    var fillColor by remember { mutableStateOf(initial?.fillColor ?: 0) }
    var borderColor by remember { mutableStateOf(initial?.borderColor ?: 0) }
    var textColor by remember { mutableStateOf(initial?.textColor ?: 0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardCream,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (count <= 1) "تنسيق العنصر المحدد" else "تنسيق $count عناصر محددة",
                style = MaterialTheme.typography.titleMedium,
                color = DeepGreen,
                fontWeight = FontWeight.Bold,
            )
            Text("لا يؤثر تغيير الشكل أو اللون على روابط القرابة.", style = MaterialTheme.typography.labelSmall, color = InkMuted)

            SectionTitle("الشكل")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioChip("افتراضي الشجرة", shape == null) { shape = null }
                listOf(
                    NodeShape.LEAF to "ورقة",
                    NodeShape.DECORATIVE_CIRCLE to "دائرة",
                    NodeShape.OVAL to "بيضاوي",
                    NodeShape.FLOWER to "زهرة",
                    NodeShape.GOLD_FRAME to "إطار ذهبي",
                    NodeShape.ORNATE_CARD to "بطاقة",
                    NodeShape.ANCESTOR_CARTOUCHE to "خرطوش",
                ).forEach { (s, label) ->
                    StudioChip(label, shape == s) { shape = s }
                }
            }

            ColorRow("لون التعبئة", fillColor, includeAuto = true) { fillColor = it }
            ColorRow("لون الحدود", borderColor, includeAuto = true) { borderColor = it }
            ColorRow("لون الاسم", textColor, includeAuto = true) { textColor = it }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { onApply(null) }) {
                    Text("إعادة للافتراضي", color = InkMuted)
                }
                Button(
                    onClick = {
                        onApply(
                            NodeStyleOverride(
                                shape = shape,
                                fillColor = fillColor.takeIf { it != 0 },
                                borderColor = borderColor.takeIf { it != 0 },
                                textColor = textColor.takeIf { it != 0 },
                            ),
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
                ) {
                    Text("تطبيق التنسيق", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
