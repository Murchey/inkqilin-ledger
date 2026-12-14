package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.inkqilin.ledger.service.AiApiMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ApiModeSelector(mode: AiApiMode, onSelect: (AiApiMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded, { expanded = it }) {
        OutlinedTextField(
            value = mode.label,
            onValueChange = {},
            readOnly = true,
            label = { Text("API 协议") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded, { expanded = false }) {
            AiApiMode.entries.forEach { candidate ->
                DropdownMenuItem(text = { Text(candidate.label) }, onClick = { onSelect(candidate); expanded = false })
            }
        }
    }
}
