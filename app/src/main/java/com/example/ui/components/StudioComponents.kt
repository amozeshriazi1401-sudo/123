package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.ActiveBackgroundTask
import com.example.media.BackgroundTaskKind
import com.example.ui.theme.AmberSecondary
import com.example.ui.theme.CardStrokeSubtle
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnSurfaceMuted
import com.example.ui.theme.OnSurfaceText
import com.example.ui.theme.SurfaceBrightDark
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceVariantDark
import java.util.Locale

fun formatDuration(ms: Long, showTenths: Boolean = false): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSec = safeMs / 1000L
    val mins = (totalSec / 60L) % 60L
    val hrs = totalSec / 3600L
    val secs = totalSec % 60L
    val tenths = (safeMs % 1000L) / 100L
    return when {
        hrs > 0 -> String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        showTenths -> String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths)
        else -> String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

fun formatFileSize(bytes: Long): String {
    val mb = bytes / (1024f * 1024f)
    return if (mb >= 1f) String.format(Locale.US, "%.1f MB", mb)
    else String.format(Locale.US, "%d KB", (bytes / 1024L).coerceAtLeast(1L))
}

@Composable
fun LtrText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = OnSurfaceText,
    fontSizeSp: Float = 12f,
    fontWeight: FontWeight = FontWeight.Medium,
    useMono: Boolean = true
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = text,
            modifier = modifier,
            color = color,
            fontSize = fontSizeSp.sp,
            fontWeight = fontWeight,
            fontFamily = if (useMono) JetBrainsMonoFamily else MaterialTheme.typography.bodyMedium.fontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StudioSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    formattedValue: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = CyanPrimary,
    onReset: (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = OnSurfaceText
                )
                if (onReset != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(onClick = onReset) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "بازنشانی $label",
                            tint = OnSurfaceMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceBrightDark)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                LtrText(
                    text = formattedValue,
                    color = accentColor,
                    fontSizeSp = 11f,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = onValueChange,
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = SurfaceBrightDark
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun GradientActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    colors: List<Color> = listOf(CyanPrimary, Color(0xFF00A8CC)),
    contentColor: Color = Color(0xFF001A21),
    height: Dp = 52.dp,
    enabled: Boolean = true
) {
    val brush = if (enabled) {
        Brush.horizontalGradient(colors)
    } else {
        Brush.horizontalGradient(listOf(SurfaceBrightDark, SurfaceBrightDark))
    }
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(brush)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (enabled) contentColor else OnSurfaceMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StudioChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = CyanPrimary
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentColor.copy(alpha = 0.18f) else SurfaceVariantDark,
        modifier = modifier
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accentColor else Color(0xFF283145),
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accentColor else OnSurfaceText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlowingProgressRing(
    progressPercent: Int,
    modifier: Modifier = Modifier,
    ringSize: Dp = 180.dp,
    strokeWidth: Dp = 12.dp
) {
    val sweep = (progressPercent.coerceIn(0, 100) / 100f) * 360f
    Box(
        modifier = modifier
            .size(ringSize)
            .semantics { contentDescription = "پیشرفت خروجی $progressPercent درصد" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(ringSize)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = Color(0xFF1F2738),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(CyanPrimary, AmberSecondary, CyanPrimary)
                ),
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LtrText(
                text = "${progressPercent.coerceIn(0, 100)}%",
                color = OnSurfaceText,
                fontSizeSp = 36f,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(CyanPrimary)
            )
        }
    }
}

@Composable
fun ActiveBackgroundTaskBanner(
    task: ActiveBackgroundTask,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (task.kind == BackgroundTaskKind.COMPRESS) EmeraldSuccess else CyanPrimary
    val label = if (task.kind == BackgroundTaskKind.COMPRESS) "در حال کاهش حجم" else "در حال ادغام"
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        modifier = modifier
            .fillMaxWidth()
            .border(1.4.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (task.kind == BackgroundTaskKind.COMPRESS) {
                            Icons.Rounded.Compress
                        } else {
                            Icons.Rounded.MovieCreation
                        },
                        contentDescription = label,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$label: ${task.title}",
                            style = MaterialTheme.typography.titleSmall,
                            color = OnSurfaceText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        LtrText(
                            text = "${task.progressPercent}%",
                            color = accent,
                            fontSizeSp = 12.5f,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = task.stageTextFa,
                        style = MaterialTheme.typography.labelMedium,
                        color = OnSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "لغو پردازش پس‌زمینه",
                        tint = CrimsonError,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (task.progressPercent / 100f).coerceIn(0.02f, 1f) },
                color = accent,
                trackColor = SurfaceBrightDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
        }
    }
}

@Composable
fun NotificationPermissionBanner(
    onEnableClick: () -> Unit,
    modifier: Modifier = Modifier,
    onBatterySettingsClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AmberSecondary.copy(alpha = 0.1f),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, AmberSecondary.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(AmberSecondary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = "مجوز اعلان",
                        tint = AmberSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "نمایش پیشرفت در نوار اعلان",
                        style = MaterialTheme.typography.titleSmall,
                        color = OnSurfaceText,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "برای دیدن درصد پیشرفت و اعلان اتمام کار هنگام خروج از برنامه، مجوز اعلان را فعال کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnSurfaceMuted
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBatterySettingsClick != null) {
                    TextButton(
                        onClick = onBatterySettingsClick,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("تنظیمات باتری", color = OnSurfaceMuted, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Surface(
                    onClick = onEnableClick,
                    shape = RoundedCornerShape(12.dp),
                    color = AmberSecondary,
                    modifier = Modifier.height(48.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "فعال‌سازی اعلان",
                            style = MaterialTheme.typography.labelLarge,
                            color = ObsidianBg,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

