package com.example.glimpse.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** Subtle haptics. Honours the system "touch feedback" setting automatically. */
class GlimpseHaptics(private val feedback: HapticFeedback) {
    /** Light tick for toggles, selection and chip taps. */
    fun tick() = feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    /** Firmer response for primary actions, confirmations and sheet snaps. */
    fun press() = feedback.performHapticFeedback(HapticFeedbackType.LongPress)
}

@Composable
fun rememberGlimpseHaptics(): GlimpseHaptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { GlimpseHaptics(feedback) }
}
