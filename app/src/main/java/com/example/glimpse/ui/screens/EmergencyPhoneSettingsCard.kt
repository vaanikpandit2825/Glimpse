package com.example.glimpse.ui.screens

import com.example.glimpse.ui.theme.GlimpseTheme
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.glimpse.ui.theme.OceanBlue
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit

private fun Context.findActivity(): Activity? {
    return when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}

@Composable
fun EmergencyPhoneSettingsCard() {
    val c = GlimpseTheme.colors
    val blue = if (c.isDark) c.accent else OceanBlue

    val context = LocalContext.current
    val activity = context.findActivity()
    val auth = remember { FirebaseAuth.getInstance() }

    val accountUid = auth.currentUser?.uid

    var phoneNumber by remember(accountUid) {
        mutableStateOf("")
    }

    var otp by remember(accountUid) {
        mutableStateOf("")
    }

    var verificationId by remember(accountUid) {
        mutableStateOf<String?>(null)
    }

    var verifiedPhone by remember(accountUid) {
        mutableStateOf(
            auth.currentUser?.phoneNumber.orEmpty()
        )
    }

    var loading by remember {
        mutableStateOf(false)
    }

    var message by remember {
        mutableStateOf("")
    }

    var isError by remember {
        mutableStateOf(false)
    }

    fun verifyCredential(
        credential: PhoneAuthCredential
    ) {
        val user = auth.currentUser

        if (user == null || user.uid != accountUid) {
            loading = false
            isError = true
            message = "Please log in again."
            return
        }

        loading = true

        user.linkWithCredential(credential)
            .addOnSuccessListener { result ->

                if (auth.currentUser?.uid != accountUid) {
                    loading = false
                    return@addOnSuccessListener
                }

                verifiedPhone =
                    result.user?.phoneNumber.orEmpty()

                loading = false
                verificationId = null
                otp = ""
                phoneNumber = ""

                isError = verifiedPhone.isBlank()

                message = if (verifiedPhone.isNotBlank()) {
                    "Phone number verified successfully."
                } else {
                    "Unable to confirm the linked number."
                }
            }
            .addOnFailureListener { error ->
                loading = false
                isError = true

                message = error.localizedMessage
                    ?: "Phone verification failed."
            }
    }

    fun sendOtp() {

        if (activity == null) {
            isError = true
            message = "Unable to start phone verification."
            return
        }

        if (auth.currentUser?.uid != accountUid ||
            accountUid == null
        ) {
            isError = true
            message = "Please log in first."
            return
        }

        if (!phoneNumber.matches(Regex("^[6-9][0-9]{9}$"))) {
            isError = true
            message = "Enter a valid 10-digit Indian mobile number."
            return
        }

        loading = true
        isError = false
        message = ""

        val fullNumber = "+91$phoneNumber"

        val callbacks = object :
            PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

            override fun onVerificationCompleted(
                credential: PhoneAuthCredential
            ) {
                verifyCredential(credential)
            }

            override fun onVerificationFailed(
                exception: FirebaseException
            ) {
                loading = false
                isError = true

                message = exception.localizedMessage
                    ?: "Unable to send OTP."
            }

            override fun onCodeSent(
                id: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                verificationId = id
                loading = false
                isError = false
                message = "Verification code sent."
            }

            override fun onCodeAutoRetrievalTimeOut(
                id: String
            ) {
                verificationId = id
                loading = false
            }
        }

        val options = PhoneAuthOptions
            .newBuilder(auth)
            .setPhoneNumber(fullNumber)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
            .build()

        try {
            PhoneAuthProvider.verifyPhoneNumber(options)
        } catch (error: Exception) {
            loading = false
            isError = true
            message = "Unable to start verification."
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = if (c.isDark) c.surface else Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {

            Text(
                text = if (verifiedPhone.isNotBlank()) "Emergency phone" else "Stay connected.",
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Verify your mobile number to enable " +
                        "emergency SOS calling.",
                fontSize = 13.sp,
                color = if (c.isDark) c.textSecondary else Color.Gray
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (verifiedPhone.isNotBlank()) {

                Text(
                    text = "Verified mobile number",
                    color = if (c.isDark) c.live else Color(0xFF388E3C),
                    fontSize = 14.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "••••••${verifiedPhone.takeLast(4)}",
                    fontSize = 18.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                EmergencyCallConsent(
                    verifiedPhone = verifiedPhone
                )

            } else {

                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { value ->
                        if (
                            value.length <= 10 &&
                            value.all { it.isDigit() }
                        ) {
                            phoneNumber = value
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Mobile number") },
                    shape = RoundedCornerShape(18.dp),
                    prefix = { Text("+91 ") },
                    singleLine = true,
                    enabled = !loading &&
                            verificationId == null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (verificationId == null) {

                    Button(
                        onClick = { sendOtp() },
                        enabled = !loading &&
                                phoneNumber.length == 10,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = blue,
                            contentColor = if (c.isDark) c.onAccent else Color.White
                        )
                    ) {
                        Text("Send verification code")
                    }

                } else {

                    Text("6-digit code", fontSize = 13.sp, color = c.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    BasicTextField(
                        value = otp,
                        onValueChange = { value ->
                            if (value.length <= 6 && value.all { it.isDigit() }) otp = value
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !loading,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.Transparent),
                        cursorBrush = SolidColor(Color.Transparent),
                        decorationBox = { inner ->
                            Box {
                                Box(Modifier.size(1.dp)) { inner() }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    repeat(6) { index ->
                                        val active = index == otp.length && !loading
                                        Box(Modifier.weight(1f).height(52.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(c.surfaceSunken)
                                            .border(1.dp, if (active) c.accent else c.hairline, RoundedCornerShape(14.dp)),
                                            contentAlignment = Alignment.Center) {
                                            Text(otp.getOrNull(index)?.toString().orEmpty(), color = c.textPrimary, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            val id = verificationId

                            if (id != null) {
                                val credential =
                                    PhoneAuthProvider.getCredential(
                                        id,
                                        otp
                                    )

                                verifyCredential(credential)
                            }
                        },
                        enabled = !loading && otp.length == 6,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = blue,
                            contentColor = if (c.isDark) c.onAccent else Color.White
                        )
                    ) {
                        Text("Verify and continue")
                    }

                    TextButton(
                        enabled = !loading,
                        onClick = {
                            verificationId = null
                            otp = ""
                            message = ""
                        }
                    ) {
                        Text("Change number")
                    }
                }
            }

            if (loading) {
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (message.isNotBlank()) {

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = message,
                    fontSize = 13.sp,
                    color = if (isError) {
                        if (c.isDark) c.safety else Color(0xFFD32F2F)
                    } else {
                        if (c.isDark) c.live else Color(0xFF388E3C)
                    }
                )
            }
        }
    }
}
