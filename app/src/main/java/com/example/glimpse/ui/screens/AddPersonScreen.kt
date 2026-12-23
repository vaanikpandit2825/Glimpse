package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.glimpse.domain.GlimpseCode
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseCard
import com.example.glimpse.ui.designsystem.GlimpseField
import com.example.glimpse.ui.designsystem.GlimpseIconBadge
import com.example.glimpse.ui.designsystem.GlimpseListRow
import com.example.glimpse.ui.designsystem.GlimpseModalSheet
import com.example.glimpse.ui.designsystem.GlimpseScaffold
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.InlineBanner
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Add a person by scanning their QR code or typing their 8-character GLIMPSE code.
 * Every outcome (not found, your own code, offline, scanner unavailable) shows a message.
 */
@Composable
fun AddPersonScreen(navController: NavController) {
    val c = GlimpseTheme.colors
    val context = LocalContext.current
    val repository = remember { FirebaseRepository() }
    val myUid = FirebaseAuth.getInstance().currentUser?.uid

    var showCodeSheet by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var looking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun lookup(raw: String) {
        val normalized = GlimpseCode.normalize(raw)
        if (normalized == null) {
            error = "That doesn't look like a GLIMPSE code. Codes have 8 letters and numbers."
            return
        }
        looking = true
        error = null
        repository.findUidByGlimpseId(
            glimpseId = normalized,
            onSuccess = { uid ->
                looking = false
                when {
                    uid == null -> error = "No one has that code. Check it and try again."
                    uid == myUid -> error = "That's your own code. Share it with someone else instead."
                    else -> {
                        showCodeSheet = false
                        navController.navigate("connectionRequest/$uid")
                    }
                }
            },
            onFailure = {
                looking = false
                error = Diag.friendly(it)
            }
        )
    }

    fun scan() {
        error = null
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        val task: Task<Barcode> = GmsBarcodeScanning.getClient(context, options).startScan()
        task.addOnSuccessListener { barcode -> lookup(barcode.rawValue.orEmpty()) }
        task.addOnFailureListener {
            // Cancelled scans also arrive here; only explain when the scanner truly cannot run.
            val cancelled = it.message?.contains("cancel", ignoreCase = true) == true
            if (!cancelled) {
                error = "Scanning isn't available on this device. Enter the code instead."
                showCodeSheet = true
            }
        }
    }

    GlimpseScaffold(title = "Add person", onBack = { navController.popBackStack() }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Connect with someone you trust. They will get a request and choose whether to accept.",
                style = MaterialTheme.typography.bodyLarge,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
            if (error != null && !showCodeSheet) {
                InlineBanner(text = error ?: "", tone = GlimpseTone.Safety)
            }
            GlimpseCard(onClick = { scan() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                GlimpseListRow(
                    title = "Scan a QR code",
                    subtitle = "Fastest. Ask them to open Me, then My code",
                    leading = { GlimpseIconBadge(Icons.Rounded.QrCodeScanner) }
                )
            }
            GlimpseCard(
                onClick = { error = null; showCodeSheet = true },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
            ) {
                GlimpseListRow(
                    title = "Enter a code",
                    subtitle = "Type their 8-character GLIMPSE code",
                    leading = { GlimpseIconBadge(Icons.Rounded.Keyboard) }
                )
            }
            GlimpseCard(
                onClick = { navController.navigate("glimpseCode") },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
            ) {
                GlimpseListRow(
                    title = "Share your code",
                    subtitle = "Show your QR or send your code",
                    leading = { GlimpseIconBadge(Icons.Rounded.QrCode2, tone = GlimpseTone.Neutral) }
                )
            }
            Text(
                text = "People can only connect with you using your code or QR. Nobody can search for you.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
        }
    }

    if (showCodeSheet) {
        GlimpseModalSheet(onDismiss = { if (!looking) showCodeSheet = false }, skipPartiallyExpanded = true) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Enter their code", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                Text(
                    "It's the 8 letters and numbers under their QR code.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary
                )
                GlimpseField(
                    value = code,
                    onValueChange = { code = GlimpseCode.clean(it); error = null },
                    label = "GLIMPSE code",
                    helperText = "${code.length}/${GlimpseCode.LENGTH}",
                    errorText = error,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (code.length == GlimpseCode.LENGTH) lookup(code) })
                )
                Spacer(Modifier.height(4.dp))
                GlimpseButton(
                    text = "Continue",
                    onClick = { lookup(code) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = code.length == GlimpseCode.LENGTH,
                    loading = looking
                )
            }
        }
    }
}
