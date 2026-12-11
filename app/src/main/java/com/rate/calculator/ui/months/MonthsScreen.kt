package com.rate.calculator.ui.months

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rate.calculator.data.Money
import com.rate.calculator.data.SyncStatus
import com.rate.calculator.ui.theme.HolidayRed
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val fullMonth = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val monthName = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
private val shortMonth = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MonthsScreen(
    vm: MonthsViewModel,
    onMonthClick: (YearMonth) -> Unit,
    onWorkTypes: () -> Unit,
    onSettings: () -> Unit,
    onAddEntry: () -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val syncStatus by vm.syncStatus.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Work Tracker") },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Work types") },
                            onClick = { menuOpen = false; onWorkTypes() },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddEntry,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add entry") },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (syncStatus is SyncStatus.Syncing) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            SyncBanner(syncStatus, onRetry = vm::retrySync, onOpenSettings = onSettings)

            val state = ui
            when {
                state == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                state.hero == null -> EmptyState()
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "hero") {
                        HeroCard(state.hero, onClick = { onMonthClick(state.hero.summary.month) })
                    }
                    state.groups.forEach { group ->
                        stickyHeader(key = "year-${group.year}") { YearHeader(group) }
                        items(group.rows, key = { it.summary.month.toString() }) { row ->
                            MonthCard(row, onClick = { onMonthClick(row.summary.month) })
                        }
                    }
                }
            }
        }
    }
}

// ---------- Sync status ----------

@Composable
private fun SyncBanner(status: SyncStatus, onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    val (text, action, onAction) = when (status) {
        is SyncStatus.Failed -> Triple("Couldn't sync. Will retry automatically.", "Retry now", onRetry)
        is SyncStatus.NeedsAttention -> Triple(status.message, "Settings", onOpenSettings)
        else -> return
    }
    Card(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

// ---------- Empty state ----------

@Composable
private fun EmptyState() {
    Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("No entries yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "Tap Add entry to log your first day, or open Settings to import your old rate-data.json or sync from your gist.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------- Summary card for the newest month ----------

@Composable
private fun HeroCard(row: MonthRowUi, onClick: () -> Unit) {
    val m = row.summary
    val shape = RoundedCornerShape(28.dp)
    val isCurrent = m.month == YearMonth.now()
    Card(
        modifier = Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Column(Modifier.padding(24.dp)) {
            Text(
                if (isCurrent) "THIS MONTH" else "LATEST MONTH",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.alpha(0.8f),
            )
            Text(m.month.format(fullMonth), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                Money.format(m.totalPaise),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            row.avgChangePercent?.let { change ->
                Spacer(Modifier.height(8.dp))
                Text(
                    changeText(change) + " avg/day vs " + m.month.minusMonths(1).format(shortMonth),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth()) {
                HeroStat("Working days", m.workingDays.toString(), Modifier.weight(1f))
                HeroStat("Holidays", m.holidays.toString(), Modifier.weight(1f))
                HeroStat("Avg / day", Money.format(m.avgPaise), Modifier.weight(1.3f))
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.alpha(0.8f))
    }
}

// ---------- Year header ----------

@Composable
private fun YearHeader(group: YearGroup) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 4.dp, top = 12.dp, end = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            group.year.toString(),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(Money.format(group.totalPaise), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "${group.workingDays} working days",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------- One month ----------

@Composable
private fun MonthCard(row: MonthRowUi, onClick: () -> Unit) {
    val m = row.summary
    val shape = RoundedCornerShape(20.dp)
    Card(
        modifier = Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        m.month.format(shortMonth).uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.month.format(monthName), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${m.workingDays} working · ${m.holidays} holiday",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(Money.format(m.totalPaise), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            Money.format(m.avgPaise) + "/day",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        row.avgChangePercent?.let { change ->
                            Spacer(Modifier.width(6.dp))
                            Text(
                                changeText(change),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = changeColor(change),
                            )
                        }
                    }
                }
            }
            // Bar: this month's total compared with the best month
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(row.fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

private fun changeText(percent: Int): String = when {
    percent > 0 -> "▲ $percent%"
    percent < 0 -> "▼ ${abs(percent)}%"
    else -> "= 0%"
}

@Composable
private fun changeColor(percent: Int): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when {
        percent > 0 -> if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)
        percent < 0 -> if (dark) Color(0xFFEF9A9A) else HolidayRed
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
