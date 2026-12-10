package com.rate.calculator.ui.months

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rate.calculator.data.LegacyImporter
import com.rate.calculator.data.Money
import com.rate.calculator.data.MonthSummary
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthsScreen(
    vm: MonthsViewModel,
    onMonthClick: (YearMonth) -> Unit,
    onWorkTypes: () -> Unit,
    onAddEntry: () -> Unit,
) {
    val months by vm.months.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val pendingLegacy by vm.pendingLegacyJson.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
        if (text != null) vm.onFilePicked(text)
    }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.message.value = null }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Work Tracker") },
                actions = {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Work types") },
                            onClick = { menuOpen = false; onWorkTypes() },
                        )
                        DropdownMenuItem(
                            text = { Text("Import data file") },
                            onClick = {
                                menuOpen = false
                                picker.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddEntry,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add entry") },
            )
        },
    ) { padding ->
        val list = months
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), Alignment.Center) {
                Text(
                    "No entries yet.\nTap Add entry, or use ⋮ → Import data file to bring in your old rate-data.json.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(list, key = { it.month.toString() }) { MonthRow(it, onClick = { onMonthClick(it.month) }) }
            }
        }
    }

    pendingLegacy?.let { json ->
        LegacyRatesDialog(
            slots = remember(json) { LegacyImporter.slotCount(json) },
            replacingExisting = vm.hasData,
            onConfirm = vm::confirmLegacyImport,
            onDismiss = vm::cancelLegacyImport,
        )
    }
}

@Composable
private fun MonthRow(summary: MonthSummary, onClick: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(summary.month.format(monthFormat), style = MaterialTheme.typography.titleMedium)
                Text(
                    "${summary.workingDays} working · ${summary.holidays} holiday",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                Money.format(summary.totalPaise),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Editable form state for one column of the old file. */
private data class ColumnForm(val current: String, val earlier: String = "", val from: String = "")

private val defaultForms = listOf(
    ColumnForm(current = "2.75", earlier = "2.5", from = "2026-06"),
    ColumnForm(current = "2"),
)

/** Returns the parsed rates, or null if the form has an error. */
private fun ColumnForm.toRates(): LegacyImporter.ColumnRates? {
    val cur = current.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
    if (earlier.isBlank()) return LegacyImporter.ColumnRates(cur)
    val old = earlier.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
    val month = runCatching { YearMonth.parse(from.trim()) }.getOrNull() ?: return null
    return LegacyImporter.ColumnRates(cur, old, month.atDay(1))
}

/**
 * The old file only has piece counts, so the user confirms which rate each
 * column was paid at (and when it changed). The rate is stored on every
 * imported entry, so later rate edits never change these days.
 */
@Composable
private fun LegacyRatesDialog(
    slots: Int,
    replacingExisting: Boolean,
    onConfirm: (List<LegacyImporter.ColumnRates>) -> Unit,
    onDismiss: () -> Unit,
) {
    val forms = remember {
        mutableStateListOf(*Array(slots) { defaultForms.getOrElse(it) { ColumnForm(current = "") } })
    }
    val parsed = forms.map { it.toRates() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import old data") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Rate (₹ per piece) for each column. If a rate changed, fill in the " +
                        "earlier rate and the month the new rate started (YYYY-MM).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                forms.forEachIndexed { i, f ->
                    Spacer(Modifier.height(16.dp))
                    Text("Column ${i + 1}", style = MaterialTheme.typography.titleSmall)
                    RateField("Current rate", f.current, isError = f.current.toDoubleOrNull() == null) {
                        forms[i] = f.copy(current = it)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RateField("Earlier rate", f.earlier, Modifier.weight(1f), isError = false) {
                            forms[i] = f.copy(earlier = it)
                        }
                        OutlinedTextField(
                            value = f.from,
                            onValueChange = { forms[i] = f.copy(from = it) },
                            label = { Text("New from") },
                            placeholder = { Text("2026-06") },
                            singleLine = true,
                            enabled = f.earlier.isNotBlank(),
                            isError = f.earlier.isNotBlank() && parsed[i] == null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (replacingExisting) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "This replaces all data currently in the app.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed.all { it != null },
                onClick = { onConfirm(parsed.map { it!! }) },
            ) { Text("Import") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RateField(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    isError: Boolean,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}
