package com.rate.calculator.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rate.calculator.data.Accent
import com.rate.calculator.data.AppData
import com.rate.calculator.data.FontSize
import com.rate.calculator.data.SyncStatus
import com.rate.calculator.data.ThemeMode
import com.rate.calculator.data.LegacyImporter
import com.rate.calculator.ui.theme.accentSwatch
import com.rate.calculator.ui.theme.dynamicColorAvailable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val stampFormat = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)

private fun stamp(millis: Long): String =
    if (millis <= 0) "unknown" else Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(stampFormat)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val syncing = status is SyncStatus.Syncing
    val message by vm.message.collectAsStateWithLifecycle()
    val pendingLegacy by vm.pendingLegacy.collectAsStateWithLifecycle()
    val conflict by vm.conflict.collectAsStateWithLifecycle()
    val pendingReplace by vm.pendingReplace.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var tokenInput by rememberSaveable { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
        if (text != null) vm.onFilePicked(text)
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.export(context.contentResolver, it) }
    }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.message.value = null }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---------- Appearance ----------
            SectionTitle("Appearance")

            Text("Theme", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = { vm.setThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    ) { Text(mode.label, maxLines = 1) }
                }
            }

            Text("Accent colour", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Accent.entries
                    .filter { it != Accent.DYNAMIC || dynamicColorAvailable }
                    .forEach { accent ->
                        AccentSwatch(accent, selected = settings.accent == accent) { vm.setAccent(accent) }
                    }
            }

            Text("Text size", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                FontSize.entries.forEachIndexed { i, size ->
                    SegmentedButton(
                        selected = settings.fontSize == size,
                        onClick = { vm.setFontSize(size) },
                        shape = SegmentedButtonDefaults.itemShape(i, FontSize.entries.size),
                    ) { Text(size.label, maxLines = 1) }
                }
            }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text("October 2026", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("₹10,787.5", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "22 working · 4 holiday",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 4.dp))

            // ---------- Gist sync ----------
            SectionTitle("Sync with GitHub gist")

            OutlinedTextField(
                value = settings.gistId,
                onValueChange = vm::setGistId,
                label = { Text("Gist ID or URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = settings.gistFileName,
                onValueChange = vm::setGistFileName,
                label = { Text("File name in the gist") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = { Text("GitHub personal access token") },
                placeholder = { if (settings.hasToken) Text("••••••••  (saved)") },
                supportingText = {
                    Text(
                        if (settings.hasToken) "A token is saved on this phone (encrypted). Enter a new one to replace it."
                        else "Needs the \"gist\" permission. Stored encrypted on this phone.",
                    )
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = tokenInput.isNotBlank(),
                    onClick = { vm.saveToken(tokenInput); tokenInput = "" },
                ) { Text("Save token") }
                if (settings.hasToken) {
                    TextButton(onClick = vm::clearToken) { Text("Remove token") }
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Sync automatically", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Uploads after every change and checks the gist when the app opens.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.autoSync, onCheckedChange = vm::setAutoSync)
            }

            Button(
                onClick = vm::syncNow,
                enabled = !syncing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (syncing) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text("Sync now")
                }
            }
            Text(
                if (settings.lastSyncAt > 0) "Last synced ${stamp(settings.lastSyncAt)}" else "Not synced yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (val st = status) {
                is SyncStatus.Failed -> Text(
                    "${st.message}. Will retry automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                is SyncStatus.NeedsAttention -> Text(
                    st.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                else -> Unit
            }

            HorizontalDivider(Modifier.padding(vertical = 4.dp))

            // ---------- Files ----------
            SectionTitle("Backup file")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { exporter.launch("work-tracker-${LocalDate.now()}.json") },
                    modifier = Modifier.weight(1f),
                ) { Text("Export JSON") }
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    modifier = Modifier.weight(1f),
                ) { Text("Import file") }
            }
            Text(
                "Import accepts a file exported from this app or your old rate-data.json.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    pendingLegacy?.let { p ->
        LegacyRatesDialog(
            slots = remember(p.json) { LegacyImporter.slotCount(p.json) },
            replacingExisting = vm.hasData,
            convertsGist = p.fromGist,
            onConfirm = vm::confirmLegacyImport,
            onDismiss = vm::cancelLegacyImport,
        )
    }

    conflict?.let { c ->
        AlertDialog(
            onDismissRequest = vm::dismissConflict,
            title = { Text("Phone and gist both changed") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Both have changes the other doesn't. Which one should win?")
                    Text("This phone: ${describe(c.local)}")
                    Text("Gist: ${describe(c.remote)}")
                    Text(
                        "The other side is overwritten. Tap outside to cancel.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { vm.resolveConflict(useGist = false) }) { Text("Upload phone data") } },
            dismissButton = { TextButton(onClick = { vm.resolveConflict(useGist = true) }) { Text("Download gist data") } },
        )
    }

    pendingReplace?.let { data ->
        AlertDialog(
            onDismissRequest = vm::dismissReplace,
            title = { Text("Replace data on this phone?") },
            text = { Text("The file has ${data.days.size} days. Everything currently in the app will be replaced.") },
            confirmButton = { TextButton(onClick = vm::confirmReplace) { Text("Replace") } },
            dismissButton = { TextButton(onClick = vm::dismissReplace) { Text("Cancel") } },
        )
    }
}

private fun describe(d: AppData): String =
    "${d.days.size} days, last changed ${stamp(d.updatedAt)}"

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun AccentSwatch(accent: Accent, selected: Boolean, onClick: () -> Unit) {
    val fill = if (accent == Accent.DYNAMIC) {
        Modifier.background(
            Brush.sweepGradient(listOf(Color(0xFF4285F4), Color(0xFF34A853), Color(0xFFFBBC05), Color(0xFFEA4335), Color(0xFF4285F4))),
        )
    } else {
        Modifier.background(accentSwatch(accent))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .then(fill)
                .then(if (selected) Modifier.border(BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface), CircleShape) else Modifier)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color.White)
        }
        Text(accent.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
