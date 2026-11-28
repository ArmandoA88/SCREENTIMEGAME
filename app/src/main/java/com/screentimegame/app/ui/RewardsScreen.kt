package com.screentimegame.app.ui

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screentimegame.app.data.Reward
import com.screentimegame.app.data.Store
import java.text.DateFormat
import java.util.Date
import java.util.UUID

@Composable
fun RewardsScreen(version: Int, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val p = palette()
    val haptics = LocalHapticFeedback.current
    val store = remember { Store.get(ctx) }
    val bank = remember(version) { store.bank }
    val rewards = remember(version) { store.rewards().sortedBy { it.cost } }
    val pinnedRewardId = remember(version) { store.pinnedRewardId }
    val goal = rewards.firstOrNull { it.id == pinnedRewardId }
    val redemptions = remember(version) { store.redemptions().sortedByDescending { it.timestamp } }
    val shownBank by animateIntAsState(bank, tween(700), label = "bank")

    var adding by remember { mutableStateOf(false) }
    var confirmRedeem by remember { mutableStateOf<Reward?>(null) }
    var confirmDelete by remember { mutableStateOf<Reward?>(null) }
    var celebrate by remember { mutableStateOf<Reward?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            val ready = rewards.count { bank >= it.cost }
            ScreenHeader(
                eyebrow = if (ready > 0) "$ready ready to redeem" else "Keep saving",
                title = "Rewards",
            )
        }

        item {
            PremiumCard(tint = p.gold, padding = 24.dp) {
                Label("Your bank", color = p.gold)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("★", color = p.gold, fontSize = 34.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        fmtPoints(shownBank),
                        fontSize = 52.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.5).sp,
                        color = p.gold,
                        style = Numeric,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text("Points you keep each day land here at midnight.", fontSize = 13.sp, color = p.muted)
            }
        }

        item {
            PremiumCard(tint = if (goal != null) p.gold else null) {
                Label("Your reward goal", color = if (goal != null) p.gold else p.muted)
                Spacer(Modifier.height(8.dp))
                if (goal != null) {
                    RewardGoalProgress(goal, bank)
                    TextButton(onClick = {
                        store.pinnedRewardId = null
                        onChanged()
                    }) { Text("Unpin goal") }
                } else {
                    Text(
                        "Choose Pin goal on a reward below. Your goal and bank progress will also appear on Today.",
                        color = p.muted,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label("Things to earn", Modifier.padding(start = 4.dp))
                OutlinedButton(onClick = { adding = true }) { Text("+ Add reward") }
            }
        }

        if (rewards.isEmpty()) {
            item {
                PremiumCard {
                    Text("No rewards yet. Add something you would enjoy and give it a price.", color = p.muted)
                }
            }
        }

        items(rewards, key = { it.id }) { reward ->
            val affordable = bank >= reward.cost
            val pinned = reward.id == pinnedRewardId
            PremiumCard(tint = if (affordable || pinned) p.gold else null, padding = 0.dp) {
                Column(Modifier.padding(start = 20.dp, top = 16.dp, end = 8.dp, bottom = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if (pinned) {
                                Text("Pinned goal", color = p.gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                            }
                            Text(reward.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (affordable) "★ ${fmtPoints(reward.cost)}"
                                else "★ ${fmtPoints(reward.cost)} · ${fmtPoints(reward.cost - bank)} to go",
                                fontSize = 13.sp,
                                color = if (affordable) p.gold else p.muted,
                                style = Numeric,
                            )
                        }
                        IconButton(onClick = { confirmDelete = reward }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "Delete ${reward.name}",
                                tint = p.muted,
                            )
                        }
                    }
                    if (!affordable) {
                        Spacer(Modifier.height(12.dp))
                        GradientBar(
                            bank.toFloat() / reward.cost, p.gold, p.goldSoft,
                            modifier = Modifier.padding(end = 12.dp), height = 6.dp,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(
                            onClick = {
                                store.pinnedRewardId = if (pinned) null else reward.id
                                onChanged()
                            },
                            modifier = Modifier.semantics {
                                contentDescription = if (pinned) "Unpin ${reward.name} goal"
                                else "Pin ${reward.name} as goal"
                            },
                        ) { Text(if (pinned) "Unpin goal" else "Pin goal") }
                        if (affordable) {
                            Button(onClick = { confirmRedeem = reward }) { Text("Redeem") }
                        }
                    }
                }
            }
        }

        if (redemptions.isNotEmpty()) {
            item {
                PremiumCard {
                    Label("Already enjoyed")
                    Spacer(Modifier.height(6.dp))
                    redemptions.forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(r.name, fontWeight = FontWeight.Medium)
                                Text(
                                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(r.timestamp)),
                                    fontSize = 13.sp,
                                    color = p.muted,
                                )
                            }
                            Text("−${fmtPoints(r.cost)}", color = p.muted, style = Numeric)
                        }
                    }
                }
            }
        }
    }

    if (adding) {
        AddRewardDialog(
            onDismiss = { adding = false },
            onAdd = { name, cost ->
                store.saveRewards(store.rewards() + Reward(UUID.randomUUID().toString(), name, cost))
                adding = false
                onChanged()
            },
        )
    }

    confirmRedeem?.let { reward ->
        AlertDialog(
            onDismissRequest = { confirmRedeem = null },
            containerColor = p.cardTop,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Redeem ${reward.name}?") },
            text = { Text("This spends ${fmtPoints(reward.cost)} of your ${fmtPoints(bank)} points.") },
            confirmButton = {
                TextButton(onClick = {
                    if (store.redeem(reward)) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        celebrate = reward
                    }
                    confirmRedeem = null
                    onChanged()
                }) { Text("Redeem") }
            },
            dismissButton = { TextButton(onClick = { confirmRedeem = null }) { Text("Cancel") } },
        )
    }

    confirmDelete?.let { reward ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = p.cardTop,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Delete ${reward.name}?") },
            text = { Text("The reward is removed from your list. Your points are not affected.") },
            confirmButton = {
                TextButton(onClick = {
                    store.saveRewards(store.rewards().filter { it.id != reward.id })
                    confirmDelete = null
                    onChanged()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }

    celebrate?.let { reward ->
        AlertDialog(
            onDismissRequest = { celebrate = null },
            containerColor = p.cardTop,
            shape = RoundedCornerShape(28.dp),
            title = {
                Column {
                    Text("🎉", fontSize = 40.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("You earned it", fontWeight = FontWeight.Bold)
                }
            },
            text = { Text("Go enjoy: ${reward.name}") },
            confirmButton = { TextButton(onClick = { celebrate = null }) { Text("Done") } },
        )
    }
}

/** The pinned goal always compares its price with banked points, excluding today's balance. */
@Composable
internal fun RewardGoalProgress(reward: Reward, bank: Int) {
    val p = palette()
    val ready = bank >= reward.cost
    Text(reward.name, fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
    Spacer(Modifier.height(8.dp))
    GradientBar(bank.toFloat() / reward.cost.coerceAtLeast(1), p.gold, p.goldSoft)
    Spacer(Modifier.height(8.dp))
    Text(
        "${fmtPoints(bank)} of ${fmtPoints(reward.cost)} bank points",
        fontSize = 13.sp,
        color = p.muted,
        style = Numeric,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        if (ready) "Ready to redeem" else "${fmtPoints(reward.cost - bank)} points to go",
        color = if (ready) p.gold else p.muted,
        fontSize = 14.sp,
        fontWeight = if (ready) FontWeight.SemiBold else FontWeight.Normal,
    )
}

@Composable
private fun AddRewardDialog(onDismiss: () -> Unit, onAdd: (String, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    val costValue = cost.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette().cardTop,
        shape = RoundedCornerShape(28.dp),
        title = { Text("New reward") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("What is it?") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = cost,
                    onValueChange = { v -> cost = v.filter { it.isDigit() }.take(7) },
                    label = { Text("Price in points") },
                    supportingText = { Text("A perfect day earns 1,000.") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(name.trim(), costValue!!) },
                enabled = name.isNotBlank() && costValue != null && costValue > 0,
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
