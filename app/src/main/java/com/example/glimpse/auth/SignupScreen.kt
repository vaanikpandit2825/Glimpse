package com.example.glimpse.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseButtonStyle
import com.example.glimpse.ui.designsystem.GlimpseField
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.InlineBanner
import com.example.glimpse.ui.theme.GlimpseTheme

/** Create account. A verification email is sent by the repository after the account exists. */
@Composable
fun SignupScreen(navController: NavController) {
    val c = GlimpseTheme.colors
    val viewModel: AuthViewModel = viewModel()
    val focus = LocalFocusManager.current

    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }

    fun submit() {
        focus.clearFocus()
        when {
            name.isBlank() -> error = "Enter your name."
            email.isBlank() -> error = "Enter your email."
            password.length < 6 -> error = "Use a password with at least 6 characters."
            else -> {
                error = null
                creating = true
                viewModel.signUp(
                    name = name.trim(),
                    email = email.trim(),
                    password = password,
                    onSuccess = {
                        creating = false
                        navController.navigate("home") { popUpTo("signup") { inclusive = true } }
                    },
                    onFailure = {
                        creating = false
                        error = AuthErrors.forSignup(it)
                    }
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Text("GLIMPSE", style = MaterialTheme.typography.titleMedium, color = c.accent)
        Spacer(Modifier.height(36.dp))
        Text(
            text = "Create your account",
            style = MaterialTheme.typography.displaySmall,
            color = c.textPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Share your location only with people you choose, and only when you want to.",
            style = MaterialTheme.typography.bodyLarge,
            color = c.textSecondary
        )
        Spacer(Modifier.height(28.dp))

        GlimpseField(
            value = name,
            onValueChange = { name = it; error = null },
            label = "Name",
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) })
        )
        Spacer(Modifier.height(14.dp))
        GlimpseField(
            value = email,
            onValueChange = { email = it; error = null },
            label = "Email",
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) })
        )
        Spacer(Modifier.height(14.dp))
        GlimpseField(
            value = password,
            onValueChange = { password = it; error = null },
            label = "Password",
            helperText = "At least 6 characters",
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                        tint = c.textSecondary
                    )
                }
            }
        )
        Spacer(Modifier.height(16.dp))
        if (error != null) {
            InlineBanner(text = error ?: "", tone = GlimpseTone.Safety, modifier = Modifier.padding(bottom = 12.dp))
        }
        GlimpseButton(
            text = "Create account",
            onClick = { submit() },
            modifier = Modifier.fillMaxWidth(),
            loading = creating
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Already have an account?", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            GlimpseButton(
                text = "Sign in",
                onClick = { navController.navigate("login") },
                style = GlimpseButtonStyle.Text
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}
