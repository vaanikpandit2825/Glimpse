package com.example.glimpse.auth

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private val OtpBackground = Color(0xFFF7F9FF)
private val OtpInk = Color(0xFF151C24)
private val OtpMuted = Color(0xFF495B70)
private val OtpBlue = Color(0xFF0077BE)
private val OtpSoft = Color(0xFFF1F3F9)
private val OtpOutline = Color(0xFFC0C7D2)
private val OtpError = Color(0xFFBA1A1A)

@Composable
fun EmailOtpScreen(
    onVerified: () -> Unit,
    onExit: () -> Unit
) {
    val auth = remember { FirebaseAuth.getInstance() }
    var user by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener {
            user = it.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val activeUser = user
    val email = activeUser?.email.orEmpty()

    if (activeUser == null || email.isBlank() || !EmailOtpBackend.isEnabledForProject()) {
        Column(
            modifier = Modifier.fillMaxSize().background(OtpBackground)
                .statusBarsPadding().navigationBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Sign in again to verify your email.", color = OtpInk)
            TextButton(onClick = onExit) {
                Text("Return to sign in", color = OtpBlue)
            }
        }
        return
    }

    key(activeUser.uid, email) {
        EmailOtpContent(activeUser, email, onVerified, onExit)
    }
}

@Composable
private fun EmailOtpContent(
    user: FirebaseUser,
    email: String,
    onVerified: () -> Unit,
    onExit: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val latestVerified by rememberUpdatedState(onVerified)
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    var completed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var resendUntil by remember { mutableLongStateOf(0L) }
    var clock by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val secondsLeft = ((resendUntil - clock + 999L) / 1000L)
        .coerceAtLeast(0L)

    fun setCooldown(seconds: Int) {
        if (seconds <= 0) return
        clock = SystemClock.elapsedRealtime()
        resendUntil = clock + seconds * 1000L
    }

    fun finishVerification() {
        completed = true
        latestVerified()
    }

    fun reportFailure(exception: Exception) {
        val otpError = exception as? EmailOtpException
        if (otpError != null) setCooldown(otpError.retryAfterSeconds)
        message = otpError?.message ?: "Connection failed. Please try again."
        error = true
    }

    suspend fun requestCode(checkFirst: Boolean) {
        busy = true
        error = false
        message = ""
        try {
            if (checkFirst && EmailOtpBackend.refreshVerified(user, email)) {
                finishVerification()
                return
            }
            val result = EmailOtpBackend.send(user, email)
            if (result.verified) {
                finishVerification()
            } else {
                setCooldown(result.resendAfterSeconds)
                code = ""
                message = "Verification email sent. Check your inbox or spam folder."
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            reportFailure(exception)
        } finally {
            busy = false
        }
    }

    LaunchedEffect(user.uid, email) {
        requestCode(checkFirst = true)
    }

    LaunchedEffect(resendUntil) {
        while (SystemClock.elapsedRealtime() < resendUntil) {
            clock = SystemClock.elapsedRealtime()
            delay(250)
        }
        clock = SystemClock.elapsedRealtime()
    }

    fun submit() {
        if (busy || completed || code.length != 6) return
        focusManager.clearFocus()
        busy = true
        error = false
        message = ""
        val submittedCode = code

        scope.launch {
            try {
                EmailOtpBackend.verify(user, email, submittedCode)
                finishVerification()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                reportFailure(exception)
            } finally {
                busy = false
            }
        }
    }

    BackHandler {
        if (!busy && !completed) onExit()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(OtpBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        val availableHeight = maxHeight
        val radarHeight = (availableHeight * 0.42f).coerceIn(116.dp, 340.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = availableHeight)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 12.dp)
                ) {
                    IconButton(
                        onClick = onExit,
                        enabled = !busy && !completed,
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Return to sign in",
                            tint = OtpInk,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Text(
                        text = "G L I M P S E",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OtpInk,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                RadarScanner(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(radarHeight)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "One step\ncloser.",
                    fontSize = 40.sp,
                    lineHeight = 44.sp,
                    letterSpacing = (-1.2).sp,
                    fontWeight = FontWeight.Bold,
                    color = OtpInk,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "Enter the 6-digit code sent to",
                    fontSize = 14.sp,
                    color = OtpMuted,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = email,
                        modifier = Modifier.weight(1f, fill = false),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OtpInk,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.width(5.dp))
                    TextButton(
                        onClick = onExit,
                        enabled = !busy && !completed
                    ) {
                        Text(
                            text = "Change",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = OtpBlue
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                OtpCells(
                    code = code,
                    onCodeChange = {
                        code = it
                        if (error) {
                            error = false
                            message = ""
                        }
                    },
                    enabled = !busy && !completed,
                    error = error,
                    onSubmit = ::submit
                )

                if (message.isNotBlank()) {
                    Spacer(Modifier.height(9.dp))
                    Text(
                        text = message,
                        color = if (error) OtpError else OtpMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Didn't receive a code?",
                        fontSize = 12.sp,
                        color = OtpMuted
                    )
                    TextButton(
                        enabled = !busy && !completed && secondsLeft == 0L,
                        onClick = {
                            if (!busy && !completed && secondsLeft == 0L) {
                                busy = true
                                scope.launch { requestCode(checkFirst = true) }
                            }
                        }
                    ) {
                        val seconds = (secondsLeft % 60).toString().padStart(2, '0')
                        val timer = "${secondsLeft / 60}:$seconds"
                        Text(
                            text = if (secondsLeft > 0L) "Resend in $timer" else "Resend code",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (secondsLeft > 0L || busy || completed) OtpMuted else OtpBlue
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Button(
                    onClick = ::submit,
                    enabled = !busy && !completed && code.length == 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OtpBlue,
                        contentColor = Color.White,
                        disabledContainerColor = OtpBlue.copy(alpha = 0.56f),
                        disabledContentColor = Color.White
                    )
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = "Verify & continue",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(Modifier.height(15.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = OtpBlue,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Verification codes expire after 5 minutes.",
                        color = OtpMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun OtpCells(
    code: String,
    onCodeChange: (String) -> Unit,
    enabled: Boolean,
    error: Boolean,
    onSubmit: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(enabled) {
        if (enabled) focusRequester.requestFocus()
    }

    BasicTextField(
        value = code,
        onValueChange = { input ->
            onCodeChange(input.filter { it in '0'..'9' }.take(6))
        },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused },
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(color = Color.Transparent, fontSize = 24.sp),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OtpSoft, RoundedCornerShape(19.dp))
                    .border(1.dp, OtpOutline.copy(alpha = 0.35f), RoundedCornerShape(19.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    repeat(6) { index ->
                        val current = focused && enabled &&
                                index == code.length.coerceAtMost(5)
                        val digit = code.getOrNull(index)
                        val borderColor = when {
                            error -> OtpError
                            current -> OtpBlue
                            else -> OtpOutline.copy(alpha = 0.72f)
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .background(Color.White, RoundedCornerShape(10.dp))
                                .border(
                                    width = if (current) 1.8.dp else 1.dp,
                                    color = borderColor,
                                    shape = RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (digit != null) {
                                Text(
                                    text = digit.toString(),
                                    color = OtpInk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 23.sp
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    innerTextField()
                }
            }
        }
    )
}

@Composable
private fun RadarScanner(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "glimpseRadar")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanAngle"
    )

    Canvas(modifier = modifier) {
        val origin = Offset(size.width / 2f, size.height * 0.48f)
        val radius = size.minDimension * 0.47f
        val stroke = 0.9.dp.toPx()
        val bounds = Size(radius * 2f, radius * 2f)
        val topLeft = Offset(origin.x - radius, origin.y - radius)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    OtpBlue.copy(alpha = 0.14f),
                    OtpBlue.copy(alpha = 0.045f),
                    Color.Transparent
                ),
                center = origin,
                radius = radius
            ),
            radius = radius,
            center = origin
        )

        for (fraction in listOf(0.24f, 0.45f, 0.68f, 0.98f)) {
            drawCircle(
                color = OtpBlue.copy(alpha = if (fraction == 0.45f) 0.48f else 0.14f),
                radius = radius * fraction,
                center = origin,
                style = Stroke(width = if (fraction == 0.45f) 1.2.dp.toPx() else stroke)
            )
        }

        drawLine(
            color = OtpBlue.copy(alpha = 0.10f),
            start = Offset(origin.x - radius, origin.y),
            end = Offset(origin.x + radius, origin.y),
            strokeWidth = stroke
        )
        drawLine(
            color = OtpBlue.copy(alpha = 0.10f),
            start = Offset(origin.x, origin.y - radius),
            end = Offset(origin.x, origin.y + radius),
            strokeWidth = stroke
        )

        val scanAngle = rotation - 90f
        for (index in 0 until 75) {
            val strength = (index + 1) / 75f
            drawArc(
                color = OtpBlue.copy(alpha = strength * strength * 0.25f),
                startAngle = scanAngle - 75f + index,
                sweepAngle = 1.05f,
                useCenter = true,
                topLeft = topLeft,
                size = bounds
            )
        }

        val radians = Math.toRadians(scanAngle.toDouble())
        drawLine(
            color = OtpBlue.copy(alpha = 0.62f),
            start = origin,
            end = Offset(
                origin.x + cos(radians).toFloat() * radius,
                origin.y + sin(radians).toFloat() * radius
            ),
            strokeWidth = 1.2.dp.toPx()
        )

        val signals = listOf(
            0.43f to 255f,
            0.60f to 152f,
            0.68f to 320f,
            0.84f to 22f
        )

        for ((distance, bearing) in signals) {
            val angle = Math.toRadians(bearing.toDouble())
            val point = Offset(
                origin.x + cos(angle).toFloat() * radius * distance,
                origin.y + sin(angle).toFloat() * radius * distance
            )
            val trail = ((scanAngle - bearing) % 360f + 360f) % 360f
            val brightness = (1f - trail / 75f).coerceIn(0f, 1f)
            drawCircle(
                color = OtpBlue.copy(alpha = 0.06f + brightness * 0.14f),
                radius = 7.dp.toPx(),
                center = point
            )
            drawCircle(
                color = OtpBlue.copy(alpha = 0.32f + brightness * 0.68f),
                radius = 2.3.dp.toPx(),
                center = point
            )
        }
    }
}
