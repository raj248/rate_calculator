package com.rate.calculator.ui.day

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rate.calculator.data.Money
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("EEE, d MMMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayEditScreen(vm: DayEditViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var confirmReplace by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val s = ui

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (s?.isEditing == true) "Edit entry" else "Add entry") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (s?.isEditing == true) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete entry")
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (s != null) {
                Surface(tonalElevation = 3.dp, modifier = Modifier.imePadding()) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Day total", style = MaterialTheme.typography.labelMedium)
                            Text(
                                Money.format(s.totalPaise),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Button(
                            enabled = s.canSave,
                            onClick = { if (s.replaces != null) confirmReplace = true else vm.save(onBack) },
                        ) { Text("Save") }
                    }
                }
            }
        },
    ) { padding ->
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Date
            OutlinedCard(Modifier.fillMaxWidth().clickable { showPicker = true }) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Date", style = MaterialTheme.typography.labelMedium)
                        Text(s.date.format(dateFormat), style = MaterialTheme.typography.titleMedium)
                    }
                    Icon(Icons.Default.DateRange, contentDescription = "Change date")
                }
            }

            s.replaces?.let {
                Text(
                    "This date already has an entry (" +
                        (if (it.holiday) "holiday" else Money.format(s.replacesPaise)) +
                        "). Saving will replace it.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            // Holiday
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Holiday", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = s.holiday, onCheckedChange = vm::setHoliday)
            }

            // One field per work type
            if (!s.holiday) {
                if (s.rows.isEmpty()) {
                    Text(
                        "No active work types. Add one from Work types in the ⋮ menu first.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                s.rows.forEach { r ->
                    Row(verticalAlignment = Alignment.Top) {
                        OutlinedTextField(
                            value = r.text,
                            onValueChange = { vm.setPieces(r.row.typeId, it) },
                            label = { Text(r.row.name + if (r.row.archived) " (archived)" else "") },
                            supportingText = { Text("₹${Money.formatRate(r.row.rate)} per piece") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (r.linePaise > 0) Money.format(r.linePaise) else "",
                            modifier = Modifier.width(96.dp).padding(start = 8.dp, top = 18.dp),
                            textAlign = TextAlign.End,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = s.note,
                onValueChange = vm::setNote,
                label = { Text("Note (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showPicker && s != null) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = s.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        vm.setDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = pickerState) }
    }

    if (confirmReplace && s?.replaces != null) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text("Replace existing entry?") },
            text = {
                Text(
                    s.date.format(dateFormat) + " already has an entry (" +
                        (if (s.replaces.holiday) "holiday" else Money.format(s.replacesPaise)) +
                        "). It will be replaced by this one.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmReplace = false; vm.save(onBack) }) { Text("Replace") }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("Cancel") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this entry?") },
            text = { Text("The entry for ${s?.date?.format(dateFormat) ?: "this day"} will be removed.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
