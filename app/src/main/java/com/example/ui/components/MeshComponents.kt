package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.formatPen
import com.example.domain.DaySalesPoint
import com.example.ui.theme.MeshAccent
import com.example.ui.theme.MeshBorder
import com.example.ui.theme.MeshError
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshLogoFontFamily
import com.example.ui.theme.MeshPrimaryContainer
import com.example.ui.theme.MeshSuccess
import com.example.ui.theme.MeshSurface
import com.example.ui.theme.MeshSurfaceElevated
import com.example.ui.theme.MeshTextPrimary
import com.example.ui.theme.MeshTextSecondary

/** Wordmark logo: exclusively the word "Mesh" in Plus Jakarta Sans with zero symbols or extra icons. */
@Composable
fun MeshWordmark(
    fontSize: TextUnit = 24.sp,
    color: Color = MeshTextPrimary,
    modifier: Modifier = Modifier,
) {
    Text(
        text = "Mesh",
        fontFamily = MeshLogoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = fontSize,
        letterSpacing = (-0.6).sp,
        color = color,
        modifier = modifier,
    )
}

@Composable
fun MeshCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MeshSurface,
    borderColor: Color = MeshBorder,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
                else Modifier
            ),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
fun MeshKpiCard(
    label: String,
    amount: Double,
    modifier: Modifier = Modifier,
    valueColor: Color = MeshTextPrimary,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MeshHighlight,
    onClick: (() -> Unit)? = null,
) {
    MeshCard(
        modifier = modifier,
        padding = 14.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MeshTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = formatPen(amount),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MeshTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun MeshStatusPill(
    text: String,
    textColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(100.dp))
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(12.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
fun MeshPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    containerColor: Color = MeshHighlight,
    contentColor: Color = Color(0xFF100E16),
    testTag: String? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 50.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = MeshPrimaryContainer,
            disabledContentColor = MeshTextSecondary,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MeshSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color = MeshTextPrimary,
    testTag: String? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MeshBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MeshSurfaceElevated,
            contentColor = contentColor,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MeshTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    prefixText: String? = null,
    testTag: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder, color = MeshTextSecondary.copy(alpha = 0.65f)) }) else null,
        prefix = if (prefixText != null) ({ Text(prefixText, color = MeshHighlight, fontWeight = FontWeight.SemiBold) }) else null,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MeshHighlight,
            unfocusedBorderColor = MeshBorder,
            focusedContainerColor = MeshSurfaceElevated,
            unfocusedContainerColor = MeshSurfaceElevated,
            focusedTextColor = MeshTextPrimary,
            unfocusedTextColor = MeshTextPrimary,
            focusedLabelColor = MeshHighlight,
            unfocusedLabelColor = MeshTextSecondary,
            cursorColor = MeshHighlight,
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    )
}

@Composable
fun MeshSegmentedToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF13101B))
            .border(1.dp, MeshBorder, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) MeshPrimaryContainer else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (selected) MeshHighlight else MeshTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun MeshEmptyState(
    icon: ImageVector,
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MeshPrimaryContainer)
                .border(1.dp, MeshBorder, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MeshHighlight,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MeshTextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MeshTextSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            MeshPrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun MeshSalesBarChart(
    points: List<DaySalesPoint>,
    showExpenses: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val maxVal = points.maxOfOrNull { maxOf(it.sales, if (showExpenses) it.expenses else 0.0) }
        ?.takeIf { it > 0.0 } ?: 100.0

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            val w = size.width
            val h = size.height
            val bottomPad = 6f
            val chartH = h - bottomPad - 8f

            // Subtle baseline grid lines
            val lineColor = MeshBorder.copy(alpha = 0.6f)
            drawLine(lineColor, Offset(0f, chartH + 4f), Offset(w, chartH + 4f), strokeWidth = 1.5f)
            drawLine(lineColor.copy(alpha = 0.35f), Offset(0f, chartH * 0.5f), Offset(w, chartH * 0.5f), strokeWidth = 1f)

            if (points.isEmpty()) return@Canvas
            val slotW = w / points.size
            val barW = if (showExpenses) (slotW * 0.30f).coerceAtMost(24f) else (slotW * 0.48f).coerceAtMost(34f)
            val gap = 4f

            points.forEachIndexed { idx, pt ->
                val cx = slotW * idx + slotW / 2f
                val saleH = ((pt.sales / maxVal) * chartH).toFloat().coerceAtLeast(if (pt.sales > 0) 6f else 2f)
                val saleLeft = if (showExpenses) cx - barW - gap / 2f else cx - barW / 2f
                val isToday = idx == points.lastIndex
                drawRoundRect(
                    color = if (isToday) MeshHighlight else MeshAccent,
                    topLeft = Offset(saleLeft, chartH + 4f - saleH),
                    size = Size(barW, saleH),
                    cornerRadius = CornerRadius(6f, 6f),
                )
                if (showExpenses) {
                    val expH = ((pt.expenses / maxVal) * chartH).toFloat().coerceAtLeast(if (pt.expenses > 0) 5f else 0f)
                    if (expH > 0f) {
                        drawRoundRect(
                            color = MeshError.copy(alpha = 0.72f),
                            topLeft = Offset(cx + gap / 2f, chartH + 4f - expH),
                            size = Size(barW, expH),
                            cornerRadius = CornerRadius(6f, 6f),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEachIndexed { idx, pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (idx == points.lastIndex) MeshHighlight else MeshTextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
            }
        }
        if (showExpenses) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChartLegendDot(color = MeshHighlight, label = "Ventas")
                ChartLegendDot(color = MeshError.copy(alpha = 0.8f), label = "Gastos")
            }
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
        )
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MeshTextPrimary,
        )
        if (actionText != null && onAction != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .heightIn(min = 36.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MeshHighlight,
                )
            }
        }
    }
}

@Composable
fun DividerLine(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MeshBorder)
    )
}

@Composable
fun MoneyRow(
    label: String,
    amount: Double,
    valueColor: Color = MeshTextPrimary,
    bold: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            else MaterialTheme.typography.bodyMedium,
            color = if (bold) MeshTextPrimary else MeshTextSecondary,
        )
        Text(
            text = formatPen(amount),
            style = (if (bold) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                .copy(fontFeatureSettings = "tnum"),
            color = valueColor,
        )
    }
}

@Composable
fun MethodBadge(method: String) {
    val isYape = method == "YAPE"
    MeshStatusPill(
        text = if (isYape) "Yape" else "Efectivo",
        textColor = if (isYape) MeshHighlight else MeshSuccess,
        backgroundColor = if (isYape) MeshPrimaryContainer else Color(0xFF162C25),
    )
}
