package com.screentimegame.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screentimegame.app.data.Badge
import com.screentimegame.app.data.DAILY_POINTS
import com.screentimegame.app.data.DayRecord
import com.screentimegame.app.data.GameEngine
import com.screentimegame.app.data.Store
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun StatsScreen(version: Int) {
    val ctx = LocalContext.current
    val p = palette()
    val store = remember { Store.get(ctx) }
    val history = remember(version) { store.history() }
    val badges = remember(version) { GameEngine.badges(history, store.redemptions()) }
    val newestFirst = remember(history) { history.sortedByDescending { it.date } }
    var expanded by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            ScreenHeader(
                eyebrow = if (history.isEmpty()) "No finished days yet" else "${history.size} days played",
                title = "Stats",
            )
        }

        item { LevelCard(history) }

        item {
            PremiumCard {
                Label("Last 7 days")
                Spacer(Modifier.height(14.dp))
                if (history.isEmpty()) {
                    Text(
                        "Your first day is still in progress. Its result shows up here after midnight.",
                        color = p.muted,
                        lineHeight = 22.sp,
                    )
                } else {
                    WeekChart(newestFirst.take(7).reversed())
                }
            }
        }

        item {
            val earned = badges.count { it.earned }
            SectionTitle("Badges · $earned of ${badges.size}")
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                badges.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { BadgeTile(it, Modifier.weight(1f)) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        if (newestFirst.isNotEmpty()) {
            item {
                PremiumCard(padding = 0.dp) {
                    Label("Every day", Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp))
                    newestFirst.forEach { day ->
                        DayRow(day, expanded == day.date) {
                            expanded = if (expanded == day.date) null else day.date
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun LevelCard(history: List<DayRecord>) {
    val p = palette()
    val life = GameEngine.lifetimePoints(history)
    val level = GameEngine.level(history)
    val into = life % GameEngine.POINTS_PER_LEVEL
    PremiumCard(tint = p.good) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Label("Level")
                Text(
                    "$level",
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1).sp,
                    style = Numeric,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Label("Streak")
                Text(
                    "🔥 ${GameEngine.currentStreak(history)}",
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1).sp,
                    style = Numeric,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        GradientBar(into.toFloat() / GameEngine.POINTS_PER_LEVEL, p.good, p.goodSoft)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "${fmtPoints(GameEngine.POINTS_PER_LEVEL - into)} to level ${level + 1}",
                fontSize = 13.sp, color = p.muted, style = Numeric,
            )
            Text(
                "${fmtPoints(life)} earned · best streak ${GameEngine.bestStreak(history)}",
                fontSize = 13.sp, color = p.muted, style = Numeric,
            )
        }
    }
}

/** One bar per day; bar height is the points kept that day. */
@Composable
private fun WeekChart(days: List<DayRecord>) {
    val p = palette()
    val dayName = remember { DateTimeFormatter.ofPattern("EEE") }
    Row(
        Modifier.fillMaxWidth().height(170.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        days.forEach { day ->
            val (main, soft) = pointsGradient(day.pointsLeft, DAILY_POINTS)
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("${day.pointsLeft}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, style = Numeric)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.track),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(maxOf(0.03f, day.pointsLeft.toFloat() / DAILY_POINTS))
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.verticalGradient(listOf(soft, main)))
                    )
                }
                Spacer(Modifier.height(8.dp))
                Label(runCatching { LocalDate.parse(day.date).format(dayName) }.getOrDefault(""))
            }
        }
        // Keep bars the same width when there are fewer than 7 days of history.
        repeat(7 - days.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun BadgeTile(badge: Badge, modifier: Modifier) {
    val p = palette()
    PremiumCard(
        modifier = modifier.alpha(if (badge.earned) 1f else 0.55f),
        padding = 12.dp,
        tint = if (badge.earned) p.gold else null,
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (badge.earned) p.gold.copy(alpha = 0.16f) else p.track)
                    .border(1.dp, if (badge.earned) p.gold.copy(alpha = 0.4f) else p.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (badge.earned) badge.emoji else "🔒", fontSize = 22.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                badge.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                badge.how,
                fontSize = 11.sp,
                color = p.muted,
                textAlign = TextAlign.Center,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun DayRow(day: DayRecord, expanded: Boolean, onClick: () -> Unit) {
    val p = palette()
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(fmtDate(day.date), fontWeight = FontWeight.Medium)
                Text(
                    "Screen ${fmtDuration(day.screenMs)} · counted ${fmtDuration(day.countedMs)}",
                    fontSize = 13.sp,
                    color = p.muted,
                    style = Numeric,
                )
            }
            Text(
                "+${fmtPoints(day.pointsLeft)}",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = pointsColor(day.pointsLeft, DAILY_POINTS),
                style = Numeric,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            if (day.topApps.isEmpty()) {
                Text("No counted apps that day.", fontSize = 13.sp, color = p.muted)
            } else {
                day.topApps.forEach { AppUsageRow(it) }
            }
        }
    }
}
