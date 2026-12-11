package com.rate.calculator.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rate.calculator.data.LegacyImporter
import java.time.YearMonth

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
fun LegacyRatesDialog(
    slots: Int,
    replacingExisting: Boolean,
    convertsGist: Boolean = false,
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
                if (convertsGist) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "After importing, the gist file is replaced with the new format " +
                            "(make sure you have a backup of the old one).",
                        style = MaterialTheme.typography.bodySmall,
                    )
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
