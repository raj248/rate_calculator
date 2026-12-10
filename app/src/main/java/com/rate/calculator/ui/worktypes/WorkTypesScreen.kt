package com.rate.calculator.ui.worktypes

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rate.calculator.data.Money
import com.rate.calculator.data.WorkType

/** What the add/edit dialog is showing: null = closed, type == null = adding. */
private data class EditTarget(val type: WorkType?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkTypesScreen(vm: WorkTypesViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<EditTarget?>(null) }
    var confirmDelete by remember { mutableStateOf<WorkType?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Work types") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = EditTarget(null) },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add work type") },
            )
        },
    ) { padding ->
        val s = state
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            // bottom padding keeps the last card clear of the FAB
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "These appear on the Add Entry screen in this order. Changing a rate only " +
                        "affects entries saved after the change.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }

            if (s.active.isEmpty()) {
                item {
                    Text(
                        "No active work types. Tap “Add work type” to create one, e.g. “Collar – ₹2.75”.",
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }

            itemsIndexed(s.active, key = { _, r -> r.type.id }) { i, row ->
                WorkTypeCard(
                    row = row,
                    canMoveUp = i > 0,
                    canMoveDown = i < s.active.lastIndex,
                    onEdit = { editing = EditTarget(row.type) },
                    onMove = { vm.move(row.type.id, it) },
                    onArchive = { vm.setArchived(row.type.id, true) },
                    onDelete = { confirmDelete = row.type },
                )
            }

            if (s.archived.isNotEmpty()) {
                item {
                    TextButton(onClick = { showArchived = !showArchived }) {
                        Text(if (showArchived) "Hide archived (${s.archived.size})" else "Show archived (${s.archived.size})")
                    }
                }
                if (showArchived) {
                    itemsIndexed(s.archived, key = { _, r -> "a" + r.type.id }) { _, row ->
                        WorkTypeCard(
                            row = row,
                            canMoveUp = false,
                            canMoveDown = false,
                            onEdit = { editing = EditTarget(row.type) },
                            onMove = {},
                            onArchive = { vm.setArchived(row.type.id, false) },
                            onDelete = { confirmDelete = row.type },
                        )
                    }
                }
            }
        }

        editing?.let { target ->
            WorkTypeDialog(
                initial = target.type,
                takenNames = s.allNames.filterNot { it == target.type?.name },
                onDismiss = { editing = null },
                onSave = { name, rate ->
                    if (target.type == null) vm.add(name, rate) else vm.update(target.type.id, name, rate)
                    editing = null
                },
            )
        }
    }

    confirmDelete?.let { type ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete “${type.name}”?") },
            text = { Text("This work type has never been used, so it can be removed completely.") },
            confirmButton = {
                TextButton(onClick = { vm.delete(type.id); confirmDelete = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun WorkTypeCard(
    row: WorkTypeRow,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    val type = row.type
    var menuOpen by remember { mutableStateOf(false) }

    OutlinedCard(Modifier.fillMaxWidth().clickable(onClick = onEdit)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    type.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (type.archived) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (row.usedOnDays == 0) "Not used yet" else "Used on ${row.usedOnDays} days",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "₹" + Money.formatRate(type.rate),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            if (!type.archived) {
                IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up")
                }
                IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down")
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Edit") }, onClick = { menuOpen = false; onEdit() })
                    DropdownMenuItem(
                        text = { Text(if (type.archived) "Restore" else "Archive") },
                        onClick = { menuOpen = false; onArchive() },
                    )
                    // Used types can only be archived, so old months keep their columns
                    if (row.usedOnDays == 0) {
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; onDelete() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkTypeDialog(
    initial: WorkType?,
    takenNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (name: String, rate: Double) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var rateText by rememberSaveable { mutableStateOf(initial?.rate?.let { Money.formatRate(it) } ?: "") }

    val trimmed = name.trim()
    val nameError = when {
        trimmed.isEmpty() -> "Enter a name"
        takenNames.any { it.equals(trimmed, ignoreCase = true) } -> "Name already used"
        else -> null
    }
    val rate = rateText.trim().toDoubleOrNull()
    val rateError = when {
        rate == null || rate <= 0 -> "Enter a rate above 0"
        rateText.substringAfter('.', "").length > 2 -> "Max 2 decimal places"
        else -> null
    }
    val rateChanged = initial != null && rate != null && Money.toPaise(rate) != Money.toPaise(initial.rate)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add work type" else "Edit work type") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g. Collar") },
                    singleLine = true,
                    isError = name.isNotEmpty() && nameError != null,
                    supportingText = { if (name.isNotEmpty() && nameError != null) Text(nameError) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it },
                    label = { Text("Rate per piece (₹)") },
                    singleLine = true,
                    isError = rateText.isNotEmpty() && rateError != null,
                    supportingText = { if (rateText.isNotEmpty() && rateError != null) Text(rateError) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (rateChanged) {
                    Text(
                        "New rate ₹${Money.formatRate(rate!!)} applies to entries saved from now on. " +
                            "Past days keep ₹${Money.formatRate(initial!!.rate)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = nameError == null && rateError == null,
                onClick = { onSave(trimmed, rate!!) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
