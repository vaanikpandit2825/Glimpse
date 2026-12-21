package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.VisualTransformation
import com.example.glimpse.ui.theme.GlimpseTheme

/** Themed text field with label, error and helper text. */
@Composable
fun GlimpseField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    errorText: String? = null,
    helperText: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val c = GlimpseTheme.colors
    val supporting = errorText ?: helperText
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        label = { Text(label) },
        singleLine = singleLine,
        isError = errorText != null,
        supportingText = supporting?.let { { Text(it) } },
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = MaterialTheme.shapes.small,
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = c.textPrimary,
            unfocusedTextColor = c.textPrimary,
            disabledTextColor = c.textDisabled,
            focusedContainerColor = c.surface,
            unfocusedContainerColor = c.surface,
            disabledContainerColor = c.surfaceSunken,
            errorContainerColor = c.surface,
            focusedBorderColor = c.accent,
            unfocusedBorderColor = c.hairlineStrong,
            disabledBorderColor = c.hairline,
            errorBorderColor = c.safety,
            focusedLabelColor = c.accent,
            unfocusedLabelColor = c.textSecondary,
            errorLabelColor = c.safety,
            cursorColor = c.accent,
            errorCursorColor = c.safety,
            focusedSupportingTextColor = c.textSecondary,
            unfocusedSupportingTextColor = c.textSecondary,
            errorSupportingTextColor = c.safety,
        )
    )
}
