package com.screentimegame.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.screentimegame.app.data.AppUsage
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The app's own colors, beyond what the Material color scheme covers. */
data class Palette(
    val good: Color, val goodSoft: Color,
    val warn: Color, val warnSoft: Color,
    val bad: Color, val badSoft: Color,
    val gold: Color, val goldSoft: Color,
    val bgTop: Color, val bgBottom: Color,
    val cardTop: Color, val cardBottom: Color,
    val border: Color,
    val track: Color,
    val muted: Color,
)

private val DarkPalette = Palette(
    good = Color(0xFF3DDBC8), goodSoft = Color(0xFF9AF5E9),
    warn = Color(0xFFF5B544), warnSoft = Color(0xFFFFDF9E),
    bad = Color(0xFFFF6B6B), badSoft = Color(0xFFFFAA9E),
    gold = Color(0xFFF5C25B), goldSoft = Color(0xFFFFE3A6),
    bgTop = Color(0xFF0D1326), bgBottom = Color(0xFF06080F),
    cardTop = Color(0xFF182039), cardBottom = Color(0xFF11172B),
    border = Color(0x14FFFFFF),
    track = Color(0x12FFFFFF),
    muted = Color(0xFF8E9BB5),
)

private val LightPalette = Palette(
    good = Color(0xFF0E8F83), goodSoft = Color(0xFF35C2B3),
    warn = Color(0xFFB87400), warnSoft = Color(0xFFE9A830),
    bad = Color(0xFFD14343), badSoft = Color(0xFFF08A7C),
    gold = Color(0xFFA9760B), goldSoft = Color(0xFFD9A52F),
    bgTop = Color(0xFFF7F9FC), bgBottom = Color(0xFFEAEEF5),
    cardTop = Color(0xFFFFFFFF), cardBottom = Color(0xFFFBFCFE),
    border = Color(0x12000000),
    track = Color(0x0F000000),
    muted = Color(0xFF66708A),
)

@Composable
fun palette(): Palette = if (isSystemInDarkTheme()) DarkPalette else LightPalette

private val Light = lightColorScheme(
    primary = LightPalette.good,
    onPrimary = Color.White,
    secondary = LightPalette.gold,
    secondaryContainer = Color(0xFFD5F1ED),
    onSecondaryContainer = Color(0xFF0B3B38),
    background = LightPalette.bgTop,
    onBackground = Color(0xFF111827),
    surface = Color.White,
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE6EBF2),
    onSurfaceVariant = LightPalette.muted,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFEDF1F6),
    outline = Color(0xFFC4CCDA),
    outlineVariant = Color(0xFFE1E6EE),
)

private val Dark = darkColorScheme(
    primary = DarkPalette.good,
    onPrimary = Color(0xFF04211E),
    secondary = DarkPalette.gold,
    secondaryContainer = Color(0xFF1B4A4C),
    onSecondaryContainer = Color(0xFFD6F5F1),
    background = DarkPalette.bgTop,
    onBackground = Color(0xFFF1F4FA),
    surface = DarkPalette.bgTop,
    onSurface = Color(0xFFF1F4FA),
    surfaceVariant = Color(0xFF1E2742),
    onSurfaceVariant = DarkPalette.muted,
    surfaceContainer = DarkPalette.cardTop,
    surfaceContainerHigh = DarkPalette.cardTop,
    surfaceContainerHighest = Color(0xFF1E2742),
    outline = Color(0xFF3A4563),
    outlineVariant = Color(0xFF242D48),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Digits that all take the same width, so numbers do not jitter as they change. */
val Numeric = TextStyle(fontFeatureSettings = "tnum")

val CardShape = RoundedCornerShape(24.dp)

/** Full-screen gradient that sits behind every screen. */
@Composable
fun ScreenBackground(content: @Composable () -> Unit) {
    val p = palette()
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))
    ) {
        // Without this, text that sets no color of its own would default to black.
        CompositionLocalProvider(
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
            content = content,
        )
    }
}

/** The standard raised panel: soft gradient fill with a hairline border. */
@Composable
fun PremiumCard(
    modifier: Modifier = Modifier,
    padding: Dp = 20.dp,
    tint: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = palette()
    val fill = if (tint == null) listOf(p.cardTop, p.cardBottom)
    else listOf(tint.copy(alpha = 0.16f).compositeOverCard(p.cardTop), p.cardBottom)
    Column(
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(Brush.verticalGradient(fill))
            .border(1.dp, tint?.copy(alpha = 0.28f) ?: p.border, CardShape)
            .padding(padding),
        content = content,
    )
}

private fun Color.compositeOverCard(base: Color): Color {
    val a = alpha
    return Color(
        red = red * a + base.red * (1 - a),
        green = green * a + base.green * (1 - a),
        blue = blue * a + base.blue * (1 - a),
        alpha = 1f,
    )
}

/** Small, spaced-out capitals used above values and as card headings. */
@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = palette().muted) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.4.sp,
        maxLines = 1,
    )
}

@Composable
fun ScreenHeader(eyebrow: String, title: String, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Label(eyebrow)
            Text(
                title,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp,
            )
        }
        trailing()
    }
}

/** Gold pill showing the bank balance. */
@Composable
fun BankChip(bank: Int) {
    val p = palette()
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .background(p.gold.copy(alpha = 0.12f))
            .border(1.dp, p.gold.copy(alpha = 0.35f), shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("★", color = p.gold, fontSize = 14.sp)
        Spacer(Modifier.width(6.dp))
        Text(fmtPoints(bank), color = p.gold, fontWeight = FontWeight.Bold, style = Numeric)
    }
}

/** Rounded progress bar with a gradient fill. */
@Composable
fun GradientBar(progress: Float, from: Color, to: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    Box(
        modifier.fillMaxWidth().height(height).clip(CircleShape).background(palette().track)
    ) {
        if (progress > 0f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(from, to)))
            )
        }
    }
}

/** Green while most points remain, amber in the middle, red when nearly gone. */
@Composable
fun pointsColor(left: Int, total: Int): Color = pointsGradient(left, total).first

/** The main color for a points level, with a lighter partner for gradients. */
@Composable
fun pointsGradient(left: Int, total: Int): Pair<Color, Color> {
    val p = palette()
    return when {
        left > total / 2 -> p.good to p.goodSoft
        left > total / 4 -> p.warn to p.warnSoft
        else -> p.bad to p.badSoft
    }
}

fun fmtDuration(ms: Long): String {
    val totalMin = ms / 60_000
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m"
        else -> "${ms / 1000}s"
    }
}

fun fmtPoints(n: Int): String = String.format(Locale.getDefault(), "%,d", n)

fun fmtDate(iso: String): String = runCatching {
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("EEE, MMM d"))
}.getOrDefault(iso)

@Composable
fun AppIcon(pkg: String, size: Dp) {
    val ctx = LocalContext.current
    val bitmap = remember(pkg) {
        runCatching {
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(size))
    } else {
        Box(
            Modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    }
}

/** One app's cost. [fraction] draws a thin bar comparing it with the most expensive app. */
@Composable
fun AppUsageRow(app: AppUsage, fraction: Float? = null) {
    val p = palette()
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.pkg, 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    app.label,
                    modifier = Modifier.weight(1f, fill = false),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (app.mult > 1) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${app.mult}×",
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.bad.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        color = p.bad,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(fmtDuration(app.ms), fontSize = 13.sp, color = p.muted, style = Numeric)
            if (fraction != null) {
                Spacer(Modifier.height(6.dp))
                GradientBar(fraction, p.bad.copy(alpha = 0.55f), p.badSoft.copy(alpha = 0.8f), height = 3.dp)
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            "−${fmtPoints(app.pointsLost)}",
            color = p.bad,
            fontWeight = FontWeight.SemiBold,
            style = Numeric,
        )
    }
}

/** Heading that sits between cards. */
@Composable
fun SectionTitle(text: String) {
    Label(text, Modifier.padding(start = 4.dp, top = 8.dp))
}
