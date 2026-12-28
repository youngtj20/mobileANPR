package com.platescan.anpr.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.platescan.anpr.DeviceMessageUi
import com.platescan.anpr.ui.theme.Amber
import com.platescan.anpr.ui.theme.Cyan
import com.platescan.anpr.ui.theme.Panel
import com.platescan.anpr.ui.theme.Success
import com.platescan.anpr.ui.theme.TextPrimary
import com.platescan.anpr.ui.theme.TextSecondary

@Composable
fun DeviceMessageDialog(
    message: DeviceMessageUi,
    onDismiss: () -> Unit,
) {
    val categoryLabel = when (message.category) {
        "admin" -> "Admin message"
        "customer" -> "Customer message"
        "predefined" -> "Notification"
        else -> "Message"
    }
    val accent = when (message.category) {
        "admin" -> Amber
        "customer" -> Cyan
        else -> Success
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column {
                Text(
                    text = categoryLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            }
        },
        text = {
            Text(
                text = message.body,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Dismiss",
                    color = Amber,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        },
    )
}
