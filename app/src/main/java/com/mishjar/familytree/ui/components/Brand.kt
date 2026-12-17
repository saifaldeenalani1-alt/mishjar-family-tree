package com.mishjar.familytree.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.mishjar.familytree.R
import com.mishjar.familytree.ui.theme.CardCream
import com.mishjar.familytree.ui.theme.Cream
import com.mishjar.familytree.ui.theme.CreamDeep
import com.mishjar.familytree.ui.theme.DeepGreen
import com.mishjar.familytree.ui.theme.Gold
import com.mishjar.familytree.ui.theme.GoldSoft
import com.mishjar.familytree.ui.theme.InkMuted

/** A small hand-drawn family-tree mark used as the app identity. */
@Composable
fun MishjarMark(
    modifier: Modifier = Modifier,
    tint: Color = DeepGreen,
    accent: Color = Gold,
    drawBadge: Boolean = false,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val stroke = w * 0.052f

        if (drawBadge) {
            drawCircle(Cream, radius = w * 0.47f, center = Offset(cx, h / 2f))
            drawCircle(Gold.copy(alpha = 0.7f), radius = w * 0.47f, center = Offset(cx, h / 2f), style = Stroke(width = w * 0.018f))
        }

        // Sculpted trunk and flaring roots
        val trunkPath = Path().apply {
            moveTo(cx - w * 0.055f, h * 0.50f)
            cubicTo(cx - w * 0.055f, h * 0.68f, cx - w * 0.10f, h * 0.80f, cx - w * 0.21f, h * 0.90f)
            quadraticTo(cx, h * 0.84f, cx + w * 0.21f, h * 0.90f)
            cubicTo(cx + w * 0.10f, h * 0.80f, cx + w * 0.055f, h * 0.68f, cx + w * 0.055f, h * 0.50f)
            close()
        }
        drawPath(trunkPath, tint)

        // Curving primary boughs
        drawLine(tint, Offset(cx, h * 0.54f), Offset(cx - w * 0.20f, h * 0.42f), stroke * 0.85f, StrokeCap.Round)
        drawLine(tint, Offset(cx, h * 0.54f), Offset(cx + w * 0.20f, h * 0.42f), stroke * 0.85f, StrokeCap.Round)
        drawLine(tint, Offset(cx, h * 0.50f), Offset(cx, h * 0.28f), stroke * 0.85f, StrokeCap.Round)

        // Teardrop organic crown
        drawCircle(tint, radius = w * 0.20f, center = Offset(cx, h * 0.29f))
        drawCircle(tint.copy(alpha = 0.94f), radius = w * 0.16f, center = Offset(cx - w * 0.18f, h * 0.40f))
        drawCircle(tint.copy(alpha = 0.94f), radius = w * 0.16f, center = Offset(cx + w * 0.18f, h * 0.40f))
        drawCircle(tint, radius = w * 0.13f, center = Offset(cx, h * 0.17f))

        // Gold medallions
        drawCircle(accent, radius = w * 0.038f, center = Offset(cx, h * 0.58f))
        drawCircle(accent.copy(alpha = 0.92f), radius = w * 0.028f, center = Offset(cx - w * 0.17f, h * 0.40f))
        drawCircle(accent.copy(alpha = 0.92f), radius = w * 0.028f, center = Offset(cx + w * 0.17f, h * 0.40f))
        drawCircle(accent.copy(alpha = 0.92f), radius = w * 0.028f, center = Offset(cx, h * 0.26f))
    }
}

@Composable
fun HeritageBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Cream, CreamDeep.copy(alpha = 0.72f), Cream),
                ),
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = Gold.copy(alpha = 0.055f),
                radius = size.width * 0.62f,
                center = Offset(size.width * 1.08f, -size.height * 0.02f),
            )
            drawCircle(
                color = DeepGreen.copy(alpha = 0.035f),
                radius = size.width * 0.5f,
                center = Offset(-size.width * 0.14f, size.height * 0.96f),
            )
            drawCircle(
                color = Gold.copy(alpha = 0.05f),
                radius = size.width * 0.24f,
                center = Offset(size.width * 0.05f, size.height * 0.16f),
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = DeepGreen.copy(alpha = 0.04f),
                radius = size.width * 0.34f,
                center = Offset(size.width * 0.94f, size.height * 0.88f),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        content()
    }
}

@Composable
fun LogoBadge(
    size: Dp = 52.dp,
    content: @Composable BoxScope.() -> Unit = {
        MishjarMark(Modifier.fillMaxSize().padding(size * 0.19f))
    },
) {
    Box(
        modifier = Modifier
            .size(size)
            .background(CardCream, CircleShape)
            .border(1.2.dp, Gold.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
fun GoldOrnamentDivider(modifier: Modifier = Modifier, width: Dp = 120.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Box(
            Modifier
                .height(1.dp)
                .weight(1f)
                .background(Gold.copy(alpha = 0.45f)),
        )
        Box(
            Modifier
                .padding(horizontal = 8.dp)
                .size(7.dp)
                .background(Gold.copy(alpha = 0.7f), RoundedCornerShape(1.dp)),
        )
        Box(
            Modifier
                .height(1.dp)
                .weight(1f)
                .background(Gold.copy(alpha = 0.45f)),
        )
    }
}

@Composable
fun LoadingDialog() {
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = CardCream,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(color = DeepGreen, strokeWidth = 3.dp)
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.export_loading_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepGreen,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.export_loading_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun GoldDiamondDot(modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Canvas(modifier.size(size)) {
        val path = Path().apply {
            moveTo(this@Canvas.size.width / 2f, 0f)
            lineTo(this@Canvas.size.width, this@Canvas.size.height / 2f)
            lineTo(this@Canvas.size.width / 2f, this@Canvas.size.height)
            lineTo(0f, this@Canvas.size.height / 2f)
            close()
        }
        drawPath(path, GoldSoft)
        drawPath(path, Gold, style = Stroke(width = 1.dp.toPx()))
    }
}
