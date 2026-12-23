package com.example.glimpse.auth

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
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

/** Sign in. All state is local; errors are inline (no toasts) and the button shows progress. */
@Composable
fun LoginScreen(navController: NavController) {
    val c = GlimpseTheme.colors
    val viewModel: AuthViewModel = viewModel()
    val focus = LocalFocusManager.current

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var signingIn by remember { mutableStateOf(false) }
    var sendingReset by remember { mutableStateOf(false) }

    fun submit() {
        focus.clearFocus()
        info = null
        when {
            email.isBlank() -> error = "Enter your email."
            password.isBlank() -> error = "Enter your password."
            else -> {
                error = null
                signingIn = true
                viewModel.login(
                    email = email.trim(),
                    password = password,
                    onSuccess = {
                        signingIn = false
                        navController.navigate("home") { popUpTo("login") { inclusive = true } }
                    },
                    onFailure = {
                        signingIn = false
                        error = AuthErrors.forLogin(it)
                    }
                )
            }
        }
    }

    fun forgotPassword() {
        focus.clearFocus()
        info = null
        if (email.isBlank()) {
            error = "Enter your email above, then tap Forgot password."
            return
        }
        error = null
        sendingReset = true
        viewModel.sendPasswordReset(
            email = email.trim(),
            onSuccess = {
                sendingReset = false
                info = "If an account exists for this email, a reset link is on its way."
            },
            onFailure = {
                sendingReset = false
                error = AuthErrors.forReset(it)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            text = "GLIMPSE",
            style = MaterialTheme.typography.titleMedium,
            color = c.accent,
        )
        RadarHero(modifier = Modifier.fillMaxWidth().height(180.dp))
        Text(
            text = "Welcome back",
            style = MaterialTheme.typography.displaySmall,
            color = c.textPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Sign in to see the people who matter.",
            style = MaterialTheme.typography.bodyLarge,
            color = c.textSecondary
        )
        Spacer(Modifier.height(28.dp))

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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            GlimpseButton(
                text = "Forgot password?",
                onClick = { forgotPassword() },
                style = GlimpseButtonStyle.Text,
                loading = sendingReset,
                enabled = !signingIn
            )
        }

        if (error != null) {
            InlineBanner(text = error ?: "", tone = GlimpseTone.Safety, modifier = Modifier.padding(bottom = 12.dp))
        }
        if (info != null) {
            InlineBanner(text = info ?: "", tone = GlimpseTone.Success, modifier = Modifier.padding(bottom = 12.dp))
        }

        GlimpseButton(
            text = "Sign in",
            onClick = { submit() },
            modifier = Modifier.fillMaxWidth(),
            loading = signingIn,
            enabled = !sendingReset
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "New to GLIMPSE?",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary
            )
            GlimpseButton(
                text = "Create an account",
                onClick = { navController.navigate("signup") },
                style = GlimpseButtonStyle.Text
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Decorative radar rings: "presence" without a stock illustration. Hidden from screen readers. */
@Composable
private fun RadarHero(modifier: Modifier = Modifier) {
    val c = GlimpseTheme.colors
    val ring = c.accent
    val dotA = c.live
    val dotB = c.recent
    val transition = rememberInfiniteTransition(label = "radar")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart),
        label = "radarPhase"
    )
    Canvas(modifier = modifier.clearAndSetSemantics { }) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = size.minDimension / 2f
        for (i in 0..2) {
            val p = (phase + i / 3f) % 1f
            drawCircle(
                color = ring.copy(alpha = (1f - p) * 0.35f),
                radius = p * maxR,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
        drawCircle(color = ring, radius = 7.dp.toPx(), center = center)
        drawCircle(color = dotA, radius = 4.dp.toPx(), center = Offset(center.x + maxR * 0.62f, center.y - maxR * 0.35f))
        drawCircle(color = dotB, radius = 4.dp.toPx(), center = Offset(center.x - maxR * 0.55f, center.y + maxR * 0.42f))
    }
}
