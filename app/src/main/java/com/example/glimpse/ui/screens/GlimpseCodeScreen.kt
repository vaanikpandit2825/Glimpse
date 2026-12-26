package com.example.glimpse.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import kotlinx.coroutines.delay

/** Your permanent GLIMPSE code: type it, copy it, share it or let someone scan it. */
@Composable
fun GlimpseCodeScreen(navController: NavController) {
    val firebaseRepository = remember { FirebaseRepository() }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val c = GlimpseTheme.colors

    var username by remember { mutableStateOf("") }
    var photoUrl by remember { mutableStateOf("") }
    var glimpseId by remember { mutableStateOf("") }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        loading = true
        loadError = null
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            loading = false
            loadError = "You are logged out. Please log in again."
            return@LaunchedEffect
        }
        firebaseRepository.getCurrentUserProfile(onResult = { name, photo -> username = name; photoUrl = photo })
        firebaseRepository.ensureProfile(
            uid = user.uid,
            fallbackName = user.displayName.orEmpty(),
            onSuccess = { id -> glimpseId = id; loading = false; loadError = null },
            onFailure = { error ->
                Diag.fail("glimpseCode.load", error)
                loading = false
                loadError = Diag.friendly(error)
            }
        )
        delay(15_000)
        if (loading) {
            loading = false
            loadError = "This is taking too long. Check your connection and try again."
        }
    }

    val qr = remember(glimpseId) { if (glimpseId.isNotEmpty()) generateQrCode(glimpseId) else null }

    GlimpseScaffold(title = "Your GLIMPSE code", onBack = { navController.popBackStack() }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (glimpseId.isEmpty() && loading) {
                GlimpseCard {
                    SkeletonBox(width = 200.dp, height = 22.dp)
                    Spacer(Modifier.height(16.dp))
                    SkeletonBox(height = 220.dp)
                }
            } else if (glimpseId.isEmpty()) {
                ErrorState(
                    message = loadError ?: "Your code is not available yet.",
                    onRetry = { attempt++ }
                )
            } else {
                GlimpseCard {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        GlimpseAvatar(name = username.ifBlank { "?" }, photoUrl = photoUrl.ifBlank { null }, size = 64.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(username.ifBlank { "You" }, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Spacer(Modifier.height(20.dp))
                        // QR codes need a light background to scan, in dark mode too.
                        Box(
                            Modifier.clip(RoundedCornerShape(20.dp)).background(androidx.compose.ui.graphics.Color.White).padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (qr != null) {
                                Image(bitmap = qr.asImageBitmap(), contentDescription = "Your GLIMPSE QR code", modifier = Modifier.size(200.dp))
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Text(
                            glimpseId,
                            style = MaterialTheme.typography.headlineMedium,
                            color = c.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Only share it with people you want to connect with.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                GlimpseButton(
                    text = "Copy code",
                    leadingIcon = Icons.Rounded.ContentCopy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        clipboard.setText(AnnotatedString(glimpseId))
                        Toast.makeText(context, "GLIMPSE code copied", Toast.LENGTH_SHORT).show()
                    }
                )
                GlimpseButton(
                    text = "Share",
                    leadingIcon = Icons.Rounded.Share,
                    style = GlimpseButtonStyle.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Add me on GLIMPSE with this code: $glimpseId")
                        }
                        context.startActivity(Intent.createChooser(send, "Share your GLIMPSE code"))
                    }
                )
            }
        }
    }
}

private fun generateQrCode(
    content: String
): Bitmap {

    val size = 512

    val bitMatrix = MultiFormatWriter().encode(
        content,
        BarcodeFormat.QR_CODE,
        size,
        size
    )

    val bitmap = Bitmap.createBitmap(
        size,
        size,
        Bitmap.Config.ARGB_8888
    )

    for (x in 0 until size) {
        for (y in 0 until size) {
            bitmap.setPixel(
                x,
                y,
                if (bitMatrix[x, y]) {
                    android.graphics.Color.BLACK
                } else {
                    android.graphics.Color.WHITE
                }
            )
        }
    }

    return bitmap
}