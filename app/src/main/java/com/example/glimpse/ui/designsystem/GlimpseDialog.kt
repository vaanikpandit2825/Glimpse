package com.example.glimpse.ui.designsystem

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.glimpse.ui.theme.GlimpseTheme

/** Confirmation dialog. Use [destructive] for irreversible actions (delete, block, stop SOS). */
@Composable
fun GlimpseConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String = "Cancel",
    destructive: Boolean = false,
) {
    val c = GlimpseTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceOverlay,
        titleContentColor = c.textPrimary,
        textContentColor = c.textSecondary,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            GlimpseButton(
                text = confirmText,
                onClick = onConfirm,
                style = if (destructive) GlimpseButtonStyle.Destructive else GlimpseButtonStyle.Primary
            )
        },
        dismissButton = {
            GlimpseButton(text = dismissText, onClick = onDismiss, style = GlimpseButtonStyle.Text)
        }
    )
}
