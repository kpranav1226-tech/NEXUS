package com.novapad.bthid.ecosystem.mobile

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ui.theme.NexusPaletteTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object MobileColors {
    val Background = NexusPaletteTokens.MainBackground
    val SecondaryBackground = NexusPaletteTokens.SecondaryBackground
    val Card = NexusPaletteTokens.PrimaryCard
    val SecondaryCard = NexusPaletteTokens.SecondaryCard
    val ElevatedCard = NexusPaletteTokens.ElevatedCard
    val Cyan = NexusPaletteTokens.PrimaryCyan
    val ElectricBlue = NexusPaletteTokens.ElectricBlue
    val DeepBlue = NexusPaletteTokens.DeepBlue
    val Purple = NexusPaletteTokens.PurpleAccent
    val TextPrimary = NexusPaletteTokens.PrimaryText
    val TextSecondary = NexusPaletteTokens.SecondaryText
    val MutedText = NexusPaletteTokens.MutedText
    val Connected = NexusPaletteTokens.Success
    val Border = NexusPaletteTokens.Border
    val Error = NexusPaletteTokens.Error
    val Warning = NexusPaletteTokens.Warning
}

@Composable
fun NexusInfinityLogo(
    modifier: Modifier = Modifier,
    strokeWidthDp: Dp = 6.dp
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val rx = w * 0.24f
        val ry = h * 0.30f

        val path = Path().apply {
            moveTo(cx, cy)
            cubicTo(cx - rx * 0.6f, cy - ry * 1.4f, cx - rx * 1.9f, cy - ry * 1.1f, cx - rx * 1.6f, cy)
            cubicTo(cx - rx * 1.3f, cy + ry * 1.1f, cx - rx * 0.4f, cy + ry * 0.8f, cx, cy)
            cubicTo(cx + rx * 0.4f, cy - ry * 0.8f, cx + rx * 1.3f, cy - ry * 1.1f, cx + rx * 1.6f, cy)
            cubicTo(cx + rx * 1.9f, cy + ry * 1.1f, cx + rx * 0.6f, cy + ry * 1.4f, cx, cy)
        }

        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(MobileColors.Cyan, MobileColors.ElectricBlue, MobileColors.Purple),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            ),
            style = Stroke(width = strokeWidthDp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun NexusBluePurpleWaveBackground(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        for (layer in 0..4) {
            val path = Path()
            val amp = h * (0.14f + layer * 0.025f)
            val baseY = h * (0.48f + layer * 0.08f)
            for (xStep in 0..60) {
                val x = (xStep / 60f) * w
                val angle = (xStep / 60f) * 2.5f * PI.toFloat() + phase + layer * 0.65f
                val y = baseY + sin(angle) * amp
                if (xStep == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val color = when {
                layer % 2 == 0 -> MobileColors.Cyan.copy(alpha = 0.22f - layer * 0.03f)
                else -> MobileColors.Purple.copy(alpha = 0.20f - layer * 0.025f)
            }
            drawPath(path = path, color = color, style = Stroke(width = 2.dp.toPx()))
        }
    }
}

@Composable
fun NexusTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    trailingIcon: ImageVector? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = MobileColors.TextPrimary
                )
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = title,
            color = MobileColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            textAlign = if (onBack != null) TextAlign.Center else TextAlign.Start,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (trailingIcon != null && onTrailingClick != null) {
            IconButton(onClick = onTrailingClick) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = "Menu",
                    tint = MobileColors.TextPrimary
                )
            }
        } else if (onBack != null) {
            Spacer(Modifier.width(48.dp))
        }
    }
}

enum class MobileNavTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Outlined.Home),
    CONTROL("Control", Icons.Outlined.TouchApp),
    TRANSFER("Transfer", Icons.Outlined.SwapHoriz),
    TOOLS("Tools", Icons.Outlined.GridView),
    SETTINGS("Settings", Icons.Outlined.Settings)
}

@Composable
fun NexusBottomNavigation(
    selectedTab: MobileNavTab,
    onSelectTab: (MobileNavTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .navigationBarsPadding()
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MobileNavTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val tint by animateColorAsState(
                targetValue = if (selected) MobileColors.Cyan else MobileColors.TextSecondary,
                label = "navTint"
            )
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(tab.icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(2.dp))
                Text(
                    tab.label,
                    color = tint,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun NexusConnectionIndicator(
    connected: Boolean,
    label: String,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dotAlpha"
    )
    val dotColor = if (connected) MobileColors.Connected.copy(alpha = alpha) else MobileColors.TextSecondary

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = if (connected) MobileColors.Connected else MobileColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun NexusDeviceCard(
    name: String,
    subtitle: String,
    signalStrength: Int = 3,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, label = "cardScale")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(14.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(14.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MobileColors.SecondaryCard),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Smartphone, contentDescription = null, tint = MobileColors.Cyan, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, color = MobileColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(subtitle, color = MobileColors.TextSecondary, fontSize = 12.sp)
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (bar in 1..4) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height((5 + bar * 3).dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (bar <= signalStrength) MobileColors.Connected else MobileColors.Border)
                )
            }
        }
    }
}

@Composable
fun NexusFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color = MobileColors.Cyan,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "featScale")

    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(16.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            color = MobileColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = subtitle,
            color = MobileColors.TextSecondary,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun NexusPrimaryButton(
    text: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val brush = if (enabled) {
        Brush.horizontalGradient(listOf(MobileColors.Cyan, MobileColors.ElectricBlue))
    } else {
        Brush.horizontalGradient(listOf(MobileColors.Border, MobileColors.Border))
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(brush)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = MobileColors.TextPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = MobileColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

@Composable
fun NexusSecondaryButton(
    text: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MobileColors.SecondaryCard)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = MobileColors.TextPrimary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, color = MobileColors.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 13.sp)
        }
    }
}

@Composable
fun NexusSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(24.dp))
            .padding(4.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        if (selected) {
                            Brush.horizontalGradient(listOf(MobileColors.ElectricBlue, MobileColors.Cyan))
                        } else {
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    )
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (selected) MobileColors.TextPrimary else MobileColors.TextSecondary,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
fun NexusLoadingIndicator(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            color = MobileColors.Cyan,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(message, color = MobileColors.TextSecondary, fontSize = 13.sp)
    }
}

@Composable
fun NexusEmptyState(title: String, subtitle: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(14.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Outlined.DevicesOther, contentDescription = null, tint = MobileColors.Cyan, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, color = MobileColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = MobileColors.TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(12.dp))
            NexusSecondaryButton(text = actionLabel, modifier = Modifier.fillMaxWidth(0.7f), onClick = onAction)
        }
    }
}

@Composable
fun NexusErrorState(message: String, onRetry: (() -> Unit)? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Error.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(16.dp)
    ) {
        Text(message, color = MobileColors.Error, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        if (onRetry != null) {
            Spacer(Modifier.height(8.dp))
            NexusSecondaryButton(text = "Retry", onClick = onRetry)
        }
    }
}

@Composable
fun NexusDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MobileColors.Card,
        title = { Text(title, color = MobileColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MobileColors.Cyan, contentColor = Color.Black)
            ) { Text(confirmText, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MobileColors.TextSecondary)
            }
        }
    )
}
