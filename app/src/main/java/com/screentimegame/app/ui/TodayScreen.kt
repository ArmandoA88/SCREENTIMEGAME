package com.screentimegame.app.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings as SystemSettings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screentimegame.app.data.DAILY_POINTS
import com.screentimegame.app.data.DayRecord
import com.screentimegame.app.data.TodayState
import com.screentimegame.app.data.freeHoursStatus
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

fun openUsageAccessSettings(ctx: Context) {
    ctx.startActivity(
        Intent(SystemSettings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

@Composable
fun TodayScreen(
    state: TodayState?,
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    onOpenRewards: (() -> Unit)? = null,
) {
    if (state == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val ctx = LocalContext.current
    val p = palette()
    val day = state.day
    val now = ZonedDateTime.now()
    val freeHours = state.settings.freeHoursStatus(now)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            ScreenHeader(
                eyebrow = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d")),
                title = "Today",
            ) { BankChip(state.bank) }
        }

        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Updated ${android.text.format.DateFormat.getTimeFormat(ctx).format(Date(state.updatedAt))}",
                    modifier = Modifier.weight(1f),
                    color = p.muted,
                    fontSize = 13.sp,
                )
                if (onRefresh != null) {
                    TextButton(onClick = onRefresh, enabled = !refreshing) {
                        if (refreshing) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (refreshing) "Refreshing" else "Refresh")
                    }
                }
            }
        }

        if (!state.hasPermission) {
            item {
                PremiumCard(tint = p.warn) {
                    Text("One step before the game starts", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "To count screen time, the app needs Usage access. Tap the button, " +
                            "find Screen Time Game in the list and switch it on.",
                        color = p.muted,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = { openUsageAccessSettings(ctx) }) { Text("Allow usage access") }
                }
            }
        }

        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                PointsRing(day.pointsLeft.takeIf { state.hasPermission })
                if (state.hasPermission) StatusPill(day.pointsLeft)
            }
        }

        item { TodayTimeCard(state) }

        if (freeHours != null) {
            item {
                PremiumCard(tint = if (freeHours.isFree) p.good else null) {
                    Label("Free hours")
                    Spacer(Modifier.height(6.dp))
                    val time = android.text.format.DateFormat.getTimeFormat(ctx)
                        .format(Date.from(freeHours.nextChange.toInstant()))
                    val whenNext = if (freeHours.nextChange.toLocalDate().isAfter(now.toLocalDate())) {
                        "tomorrow $time"
                    } else time
                    Text(
                        if (freeHours.isFree) "Free until $whenNext" else "Next free period $whenNext",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (freeHours.isFree) "Screen time in this period does not cost points."
                        else "Screen time in your free period does not cost points.",
                        color = p.muted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
            }
        }

        val goal = state.goal
        if (goal != null) {
            item {
                PremiumCard(tint = p.gold) {
                    Label("Pinned reward goal", color = p.gold)
                    Spacer(Modifier.height(6.dp))
                    RewardGoalProgress(goal, state.bank)
                    if (onOpenRewards != null) {
                        Spacer(Modifier.height(4.dp))
                        TextButton(onClick = onOpenRewards) { Text("View rewards") }
                    }
                }
            }
        } else if (onOpenRewards != null) {
            item {
                PremiumCard {
                    Label("Reward goal")
                    Spacer(Modifier.height(6.dp))
                    Text("Pin a reward to see what you are saving for.", color = p.muted, fontSize = 14.sp)
                    TextButton(onClick = onOpenRewards) { Text("Choose a reward goal") }
                }
            }
        }

        item {
            PremiumCard(padding = 0.dp) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 16.dp)) {
                    Stat("Screen time", if (state.hasPermission) fmtDuration(day.screenMs) else "—")
                    StatDivider()
                    Stat("Counted", if (state.hasPermission) fmtDuration(day.countedMs) else "—")
                }
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 16.dp)) {
                    Stat("Lost", if (state.hasPermission) "−${fmtPoints(day.pointsLost)}" else "—", p.bad)
                    StatDivider()
                    Stat("Bonus", if (state.hasPermission) "+${fmtPoints(day.bonus)}" else "—", p.good)
                }
            }
        }

        if (state.hasPermission && day.freeMs > 0) {
            item {
                Text(
                    "${fmtDuration(day.freeMs)} of screen time fell in your free hours.",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    color = p.muted,
                )
            }
        }

        if (state.hasPermission && day.topApps.isNotEmpty()) {
            item {
                PremiumCard {
                    Label("Where the points went")
                    Spacer(Modifier.height(6.dp))
                    val max = day.topApps.maxOf { it.pointsLost }.coerceAtLeast(1)
                    day.topApps.forEach { AppUsageRow(it, it.pointsLost.toFloat() / max) }
                }
            }
        } else if (state.hasPermission) {
            item {
                PremiumCard {
                    Text(
                        "No counted screen time yet today. Every point is still yours.",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        color = p.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayTimeCard(state: TodayState) {
    val p = palette()
    PremiumCard(tint = if (state.hasPermission) pointsColor(state.day.pointsLeft, DAILY_POINTS) else null) {
        Label("Screen time left today")
        Spacer(Modifier.height(6.dp))
        Text(
            if (state.hasPermission) remainingTime(state.remainingMinutes) else "Unavailable",
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            style = Numeric,
        )
        Spacer(Modifier.height(8.dp))
        if (state.hasPermission) {
            GradientBar(
                state.remainingMinutes.toFloat() / state.allowanceMinutes.coerceAtLeast(1),
                p.good, p.goodSoft,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "At the normal rate, from your ${remainingTime(state.allowanceMinutes.toLong())} daily allowance.",
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = p.muted,
            )
            if (state.settings.costlyApps.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Your 2× apps use this time twice as fast.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = p.muted,
                )
            }
        } else {
            Text("Allow usage access to see your remaining time.", color = p.muted, fontSize = 14.sp)
        }
    }
}

private fun remainingTime(totalMinutes: Long): String =
    String.format(Locale.getDefault(), "%dh %02dm", totalMinutes / 60, totalMinutes % 60)

@Composable
private fun PointsRing(left: Int?) {
    val p = palette()
    val colors = pointsGradient(left ?: 0, DAILY_POINTS)
    val main = if (left == null) p.muted else colors.first
    val soft = if (left == null) p.muted else colors.second
    val progress by animateFloatAsState(
        targetValue = (left ?: 0).toFloat() / DAILY_POINTS,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "ring",
    )
    val shown by animateIntAsState(left ?: 0, tween(900, easing = FastOutSlowInEasing), label = "points")

    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(280.dp)) {
            val stroke = 14.dp.toPx()
            val inset = 30.dp.toPx()
            val topLeft = Offset(inset, inset)
            val arc = Size(size.width - inset * 2, size.height - inset * 2)

            // Soft halo behind the ring.
            drawCircle(
                Brush.radialGradient(
                    0.5f to Color.Transparent,
                    0.78f to main.copy(alpha = 0.13f),
                    1f to Color.Transparent,
                )
            )
            drawArc(p.track, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
            // Rotated so the arc starts at the top, where the gradient's seam is hidden.
            rotate(-90f) {
                drawArc(
                    color = main.copy(alpha = 0.16f), startAngle = 0f, sweepAngle = 360f * progress,
                    useCenter = false, topLeft = topLeft, size = arc,
                    style = Stroke(stroke * 2.4f, cap = StrokeCap.Round),
                )
                drawArc(
                    brush = Brush.sweepGradient(listOf(main, soft, main)),
                    startAngle = 0f, sweepAngle = 360f * progress,
                    useCenter = false, topLeft = topLeft, size = arc,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (left == null) "—" else fmtPoints(shown),
                fontSize = 68.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-2.5).sp,
                color = main,
                style = Numeric,
            )
            Label(if (left == null) "Points unavailable" else "Points left")
        }
    }
}

@Composable
private fun StatusPill(left: Int) {
    val color = pointsColor(left, DAILY_POINTS)
    val text = when {
        left <= 0 -> "Out of points for today"
        left <= DAILY_POINTS / 4 -> "Almost out"
        left <= DAILY_POINTS / 2 -> "Running low"
        left <= DAILY_POINTS * 3 / 4 -> "On track"
        else -> "Great pace"
    }
    Text(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun RowScope.Stat(label: String, value: String, color: Color = Color.Unspecified) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color, style = Numeric, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Label(label)
    }
}

@Composable
private fun StatDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(palette().border))
}

/** Shown the first time the app is opened after a day has ended. */
@Composable
fun DaySummaryDialog(day: DayRecord, bank: Int, onDismiss: () -> Unit) {
    val p = palette()
    val color = pointsColor(day.pointsLeft, DAILY_POINTS)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.cardTop,
        shape = RoundedCornerShape(28.dp),
        confirmButton = { TextButton(onClick = onDismiss) { Text("Nice") } },
        title = {
            Column {
                Label("Day finished")
                Text(fmtDate(day.date), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column {
                Text(
                    "+${fmtPoints(day.pointsLeft)}",
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.5).sp,
                    color = color,
                    style = Numeric,
                )
                Text("added to your bank, now ★ ${fmtPoints(bank)}", color = p.muted)
                Spacer(Modifier.height(16.dp))
                SummaryLine("Screen time", fmtDuration(day.screenMs))
                SummaryLine("Counted time", fmtDuration(day.countedMs))
                SummaryLine("Points lost", "−${fmtPoints(day.pointsLost)}")
                SummaryLine("Break bonus", "+${fmtPoints(day.bonus)}")
                if (day.topApps.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    day.topApps.take(3).forEach { AppUsageRow(it) }
                }
            }
        },
    )
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = palette().muted)
        Text(value, fontWeight = FontWeight.SemiBold, style = Numeric)
    }
}
