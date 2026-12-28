package com.platescan.anpr.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platescan.anpr.ui.theme.Amber
import com.platescan.anpr.ui.theme.InkSoft
import com.platescan.anpr.ui.theme.Line
import com.platescan.anpr.ui.theme.Panel
import com.platescan.anpr.ui.theme.TextPrimary
import com.platescan.anpr.ui.theme.TextSecondary

@Composable
fun ManualSearchDialog(
    onSearch: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var plate by remember { mutableStateOf("") }
    val sanitized = sanitizePlateInput(plate)
    val alnumLength = sanitized.count { it.isLetterOrDigit() }
    val canSearch = alnumLength >= 3

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column {
                SectionLabel("Manual search")
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Search a plate",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Type a plate number to look up the vehicle and its document status.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                OutlinedTextField(
                    value = plate,
                    onValueChange = { plate = sanitizePlateInput(it) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Plate number") },
                    placeholder = {
                        Text(
                            text = "e.g. GWA 277 BR",
                            style = plateTextStyle(20.sp, TextSecondary.copy(alpha = 0.7f)),
                        )
                    },
                    textStyle = plateTextStyle(22.sp, TextPrimary),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Amber,
                        unfocusedBorderColor = Line,
                        focusedLabelColor = Amber,
                        unfocusedLabelColor = TextSecondary,
                        cursorColor = Amber,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = InkSoft,
                        unfocusedContainerColor = InkSoft,
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = { if (canSearch) onSearch(sanitized) },
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSearch(sanitized) }, enabled = canSearch) {
                Text(
                    text = "Search",
                    color = if (canSearch) Amber else TextSecondary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}
