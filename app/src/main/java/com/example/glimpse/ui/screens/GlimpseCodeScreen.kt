package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.ui.designsystem.GlimpseAvatar
import com.example.glimpse.ui.theme.GlimpseTheme
import com.example.glimpse.ui.theme.OceanBlue
import com.google.firebase.auth.FirebaseAuth
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import kotlinx.coroutines.delay

@Composable
fun GlimpseCodeScreen(navController: NavController) {
    val firebaseRepository = remember { FirebaseRepository() }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val c = GlimpseTheme.colors

    var username by remember { mutableStateOf("") }
    var profilePhotoUrl by remember { mutableStateOf("") }
    var glimpseId by remember { mutableStateOf("") }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        loading = true
        loadError = null
        glimpseId = ""
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            loading = false
            loadError = "You are logged out. Please log in again."
            return@LaunchedEffect
        }
        username = user.displayName.orEmpty()
        firebaseRepository.getCurrentUserProfile(
            onResult = { name, photo -> username = name; profilePhotoUrl = photo }
        )
        firebaseRepository.ensureProfile(
            uid = user.uid,
            fallbackName = user.displayName.orEmpty(),
            onSuccess = { id ->
                glimpseId = id
                loading = false
                loadError = if (id.isBlank()) "Your code is not available yet." else null
            },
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

    val qrBitmap = remember(glimpseId) {
        if (glimpseId.isNotBlank()) runCatching { generateQrCode(glimpseId) }.getOrNull() else null
    }
    val background = if (c.isDark) c.canvas else Color(0xFFF5F8FC)
    val surface = if (c.isDark) c.surface else Color.White
    val primary = if (c.isDark) c.accent else OceanBlue
    val titleColor = if (c.isDark) c.textPrimary else Color(0xFF101820)
    val textColor = if (c.isDark) c.textPrimary else Color(0xFF263238)
    val secondary = if (c.isDark) c.textSecondary else Color(0xFF455A64)
    val codeBackground = if (c.isDark) c.accentSoft else Color(0xFFF1F3F5)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(coastalCanvasBrush())
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = 16.dp,
                    top = 12.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    navController.popBackStack()
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back"
                )
            }

            Text(
                text = "Your Glimpse Code",
                fontSize = 15.sp,
                color = primary
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Spacer(modifier = Modifier.height(32.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                GlimpseAvatar(
                    name = username.ifBlank { "You" },
                    photoUrl = profilePhotoUrl.ifBlank { null },
                    size = 52.dp
                )

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = username.ifBlank { "You" },
                        fontSize = 14.sp,
                        color = textColor
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = "Sharing securely",
                        fontSize = 12.sp,
                        color = secondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = surface
                ),
                elevation = CardDefaults.cardElevation(
                    defaultElevation = 1.dp
                )
            ) {

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = 18.dp,
                            vertical = 24.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Text(
                        text = "Your Glimpse Code",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = titleColor
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Share this code with someone you trust to\nconnect with you on Glimpse. Only share\nyour code with people you want to\nconnect with.",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = secondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF102941), Color(0xFF164B70))))
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (loading && glimpseId.isBlank()) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Text(
                                text = glimpseId.ifBlank { "Unavailable" },
                                fontSize = if (glimpseId.isBlank()) 16.sp else 28.sp,
                                letterSpacing = if (glimpseId.isBlank()) 0.sp else 2.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            if (glimpseId.isNotBlank() && !loading) {
                                clipboardManager.setText(
                                    AnnotatedString(glimpseId)
                                )

                                Toast.makeText(
                                    context,
                                    "Glimpse Code copied",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        enabled = glimpseId.isNotBlank() && !loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = "Copy Code",
                            fontSize = 13.sp
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            if (glimpseId.isNotBlank()) {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Add me on GLIMPSE with this code: $glimpseId")
                                }
                                context.startActivity(Intent.createChooser(send, "Share your GLIMPSE code"))
                            }
                        },
                        enabled = glimpseId.isNotBlank() && !loading,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = primary)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share Code", fontSize = 13.sp)
                    }

                    if (loadError != null && glimpseId.isBlank()) {
                        Text(
                            text = loadError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        TextButton(onClick = { attempt++ }, enabled = !loading) {
                            Text("Retry", color = primary)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = surface
                ),
                elevation = CardDefaults.cardElevation(
                    defaultElevation = 1.dp
                )
            ) {

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = 16.dp,
                            vertical = 24.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Text(
                        text = "OR SCAN QR CODE",
                        fontSize = 12.sp,
                        color = textColor,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    if (qrBitmap != null) {
                        Box(
                            modifier = Modifier
                                .size(190.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.foundation.Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Glimpse QR Code",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(190.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (c.isDark) c.accentSoft else Color(0xFFE8EEF5)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = primary
                                )
                            } else {
                                Text(
                                    text = "QR code unavailable",
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    color = secondary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Scan with the Glimpse app to send a connection request.",
                        fontSize = 11.sp,
                        color = secondary,
                        textAlign = TextAlign.Center
                    )
                }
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
