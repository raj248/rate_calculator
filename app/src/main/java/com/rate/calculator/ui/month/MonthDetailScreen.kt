package com.rate.calculator.ui.month

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rate.calculator.data.DayEntry
import com.rate.calculator.data.Money
import com.rate.calculator.ui.theme.HolidayRed
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.YearMonth
import java.util.Locale

private val titleFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val dayNameFormat = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

// Relative column widths for the table
private const val W_DATE = 0.8f
private const val W_DAY = 1f
private const val W_TYPE = 1.1f
private const val W_TOTAL = 1.4f

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MonthDetailScreen(
    vm: MonthDetailViewModel,
    onBack: () -> Unit,
    onAddEntry: (LocalDate) -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vm.month.format(titleFormat)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            state?.let { st ->
                ExtendedFloatingActionButton(
                    onClick = { onAddEntry(defaultEntryDate(st, vm.month)) },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Add entry") },
                )
            }
        },
    ) { padding ->
        val s = state
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            item { StatsCard(s) }
            if (s.columns.isNotEmpty()) item { WorkTypeCard(s.columns) }

            if (s.summary.days.isEmpty()) {
                item {
                    Text(
                        "No entries this month.",
                        modifier = Modifier.padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                stickyHeader { TableHeader(s.columns) }
                items(s.summary.days, key = { it.date.toString() }) { day ->
                    DayRow(day, s.columns, isToday = day.date == s.today, onClick = { onDayClick(day.date) })
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}

/** Today if we're looking at the current month, otherwise the first day of the month with no entry. */
private fun defaultEntryDate(s: MonthDetailState, month: YearMonth): LocalDate {
    if (YearMonth.from(s.today) == month) return s.today
    val entered = s.summary.days.map { it.date }.toSet()
    return (1..month.lengthOfMonth()).map { month.atDay(it) }.firstOrNull { it !in entered } ?: month.atDay(1)
}

// ---------- Stats ----------

@Composable
private fun StatsCard(s: MonthDetailState) {
    val sum = s.summary
    OutlinedCard(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("📊 Monthly Stats", style = MaterialTheme.typography.titleMedium)
            StatLine("Total earned", Money.format(sum.totalPaise), bold = true)
            StatLine("Working days", sum.workingDays.toString())
            StatLine("Holidays", sum.holidays.toString())
            StatLine("Avg work/day", Money.format(sum.avgPaise))
            StatLine("Today's total", s.todayPaise?.let { Money.format(it) } ?: "Not entered")
            StatLine("Yesterday's total", s.yesterdayPaise?.let { Money.format(it) } ?: "Not entered")
        }
    }
}

@Composable
private fun StatLine(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

/** Pieces and earnings per work type for the month. */
@Composable
private fun WorkTypeCard(columns: List<TypeColumn>) {
    OutlinedCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("By work type", style = MaterialTheme.typography.titleMedium)
            columns.forEach { c ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.type.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${c.totalPieces} pcs × ${ratesLabel(c.ratesUsed)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(Money.format(c.totalPaise), fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

private fun ratesLabel(rates: List<Double>): String =
    rates.joinToString(" / ") { "₹" + Money.formatRate(it) }

// ---------- Table ----------

@Composable
private fun TableHeader(columns: List<TypeColumn>) {
    Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderCell("Date", W_DATE)
            HeaderCell("Day", W_DAY)
            columns.forEach { c ->
                Column(Modifier.weight(W_TYPE), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        c.type.name,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        ratesLabel(c.ratesUsed),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            HeaderCell("Total", W_TOTAL)
        }
        HorizontalDivider(thickness = 1.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun RowScope.HeaderCell(text: String, weight: Float) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun DayRow(day: DayEntry, columns: List<TypeColumn>, isToday: Boolean, onClick: () -> Unit) {
    val bg = if (isToday) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.Transparent
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).background(bg).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cell("%02d".format(day.date.dayOfMonth), W_DATE)
        Cell(day.date.format(dayNameFormat), W_DAY)

        if (day.record.holiday) {
            Text(
                "Holiday",
                modifier = Modifier.weight(W_TYPE * columns.size + W_TOTAL),
                textAlign = TextAlign.Center,
                color = HolidayRed,
                fontWeight = FontWeight.Medium,
            )
        } else {
            val piecesByType = day.record.items.groupBy { it.type }.mapValues { (_, v) -> v.sumOf { it.pieces } }
            columns.forEach { c -> Cell((piecesByType[c.type.id] ?: 0).toString(), W_TYPE) }
            Cell(Money.formatPlain(day.totalPaise), W_TOTAL, bold = true)
        }
    }
}

@Composable
private fun RowScope.Cell(text: String, weight: Float, bold: Boolean = false) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal,
        maxLines = 1,
    )
}
