package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun ReelLessEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    strokeColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val description = stringResource(R.string.cd_app_emblem)
    Surface(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description },
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
    ) {
        Canvas(modifier = Modifier.padding(size * 0.2f)) {
            val w = this.size.width
            val h = this.size.height
            val stroke = Stroke(
                width = w * 0.1f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )

            // Outer calm frame
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(w * 0.04f, h * 0.04f),
                size = Size(w * 0.92f, h * 0.92f),
                cornerRadius = CornerRadius(w * 0.22f, h * 0.22f),
                style = stroke,
            )

            // Subtle calm wave in lower half
            val wave = Path().apply {
                moveTo(w * 0.22f, h * 0.66f)
                cubicTo(
                    w * 0.36f, h * 0.54f,
                    w * 0.48f, h * 0.78f,
                    w * 0.78f, h * 0.64f,
                )
            }
            drawPath(path = wave, color = strokeColor, style = stroke)

            // Small play triangle with mute slash in upper right
            val tri = Path().apply {
                moveTo(w * 0.48f, h * 0.24f)
                lineTo(w * 0.72f, h * 0.36f)
                lineTo(w * 0.48f, h * 0.48f)
                close()
            }
            drawPath(path = tri, color = strokeColor.copy(alpha = 0.75f))

            drawLine(
                color = strokeColor,
                start = Offset(w * 0.44f, h * 0.48f),
                end = Offset(w * 0.74f, h * 0.22f),
                strokeWidth = w * 0.09f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun CalmSectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}
