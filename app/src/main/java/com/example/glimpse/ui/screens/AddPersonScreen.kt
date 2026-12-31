package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.glimpse.domain.GlimpseCode
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPersonScreen(navController: NavController) {
    val c = GlimpseTheme.colors
    val context = LocalContext.current
    val repository = remember { FirebaseRepository() }
    val myUid = FirebaseAuth.getInstance().currentUser?.uid

    var showCodeSheet by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var looking by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun lookup(raw: String) {
        if (looking) return
        if (myUid == null) {
            error = "You are signed out. Log in again."
            return
        }
        val normalized = GlimpseCode.normalize(raw)
        if (normalized == null) {
            error = "That doesn't look like a GLIMPSE code. Codes have 8 letters and numbers."
            return
        }
        val entry = navController.currentBackStackEntry
        looking = true
        error = null
        repository.findUidByGlimpseId(
            glimpseId = normalized,
            onSuccess = { uid ->
                looking = false
                if (navController.currentBackStackEntry !== entry) return@findUidByGlimpseId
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
        if (looking || scanning) return
        val entry = navController.currentBackStackEntry
        error = null
        scanning = true
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        val task: Task<Barcode> = GmsBarcodeScanning.getClient(context, options).startScan()
        task.addOnSuccessListener { barcode ->
            scanning = false
            if (navController.currentBackStackEntry === entry) {
                lookup(barcode.rawValue.orEmpty())
            }
        }
        task.addOnCanceledListener { scanning = false }
        task.addOnFailureListener {
            scanning = false
            val cancelled = it.message?.contains("cancel", ignoreCase = true) == true
            if (!cancelled && navController.currentBackStackEntry === entry) {
                error = "Scanning isn't available on this device. Enter the code instead."
                showCodeSheet = true
            }
        }
    }

    val background = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val textColor = MaterialTheme.colorScheme.onSurface
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val outlineVariant = MaterialTheme.colorScheme.outline
    val qrBackground = if (c.isDark) c.accentSoft else Color(0xFFE8EEF5)
    val primaryContainer = if (c.isDark) c.accent else Color(0xFF0077BE)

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
                .height(64.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            IconButton(
                onClick = {
                    navController.popBackStack()
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Go back",
                    tint = primaryContainer
                )
            }

            Text(
                text = "Add Person",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 26.sp,
                fontWeight = FontWeight.Medium,
                color = textColor
            )

            Spacer(
                modifier = Modifier.size(40.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(
                    top = 8.dp,
                    bottom = 32.dp
                )
        ) {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Text(
                    text = "Add someone to your circle",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontSize = 24.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor
                )

                Spacer(
                    modifier = Modifier.height(8.dp)
                )

                Text(
                    text = "Connect with someone you trust using their Glimpse Code or QR code.",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontSize = 15.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Normal,
                    color = secondary
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(surface)
                    .clickable(enabled = !looking && !scanning) { scan() }
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Box(
                    modifier = Modifier
                        .size(192.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .background(qrBackground),
                    contentAlignment = Alignment.Center
                ) {

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    ) {

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .size(32.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(primaryContainer)
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(primaryContainer)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(32.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(primaryContainer)
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(primaryContainer)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .size(32.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(primaryContainer)
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(primaryContainer)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(32.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(primaryContainer)
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(primaryContainer)
                            )
                        }

                        Icon(
                            imageVector = Icons.Outlined.QrCode2,
                            contentDescription = null,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(64.dp),
                            tint = primaryContainer
                        )

                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .height(2.dp)
                                .background(primaryContainer)
                        )
                    }
                }

                Spacer(
                    modifier = Modifier.height(24.dp)
                )

                Text(
                    text = "Scan QR Code",
                    fontSize = 22.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                )

                Spacer(
                    modifier = Modifier.height(4.dp)
                )

                Text(
                    text = "Scan their Glimpse QR to find them and send a request.",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = secondary,
                    textAlign = TextAlign.Center
                )
            }

            if (looking || scanning) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = primaryContainer, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(if (scanning) "Opening scanner…" else "Finding person…", color = secondary, fontSize = 13.sp)
                }
            }
            if (error != null && !showCodeSheet) {
                Text(
                    text = error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 16.dp,
                        vertical = 24.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(outlineVariant)
                )

                Text(
                    text = "OR",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = secondary
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(outlineVariant)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(surface)
                    .height(60.dp)
                    .clickable(enabled = !looking && !scanning) {
                        code = ""
                        error = null
                        showCodeSheet = true
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(qrBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Keyboard,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = primaryContainer
                    )
                }

                Spacer(
                    modifier = Modifier.width(16.dp)
                )

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = "Enter Glimpse Code",
                        fontSize = 16.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor
                    )

                    Text(
                        text = "Enter their unique code manually.",
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = secondary
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = outlineVariant
                )
            }

            TextButton(
                onClick = { navController.navigate("glimpseCode") },
                enabled = !looking && !scanning,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                Text("Share your Glimpse Code", color = primaryContainer, fontSize = 14.sp)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = 24.dp,
                        bottom = 16.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = secondary
                    )

                    Spacer(
                        modifier = Modifier.width(15.dp)
                    )

                    Text(
                        text = "Private by design",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = secondary
                    )
                }

                Spacer(
                    modifier = Modifier.height(6.dp)
                )

                Text(
                    text = "People can only connect with you using your Glimpse Code or QR code.",
                    modifier = Modifier.widthIn(max = 280.dp),
                    textAlign = TextAlign.Center,
                    fontSize = 12.sp,
                    lineHeight = 20.sp,
                    color = secondary
                )
            }
        }
    }

    if (showCodeSheet) {

        ModalBottomSheet(
            onDismissRequest = {
                if (!looking) showCodeSheet = false
            },
            containerColor = surface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(
                topStart = 24.dp,
                topEnd = 24.dp
            ),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFD9DDE2))
                )
            }
        ) {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 24.dp,
                        end = 24.dp,
                        bottom = 28.dp
                    )
            ) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Text(
                        text = "Enter Glimpse Code",
                        modifier = Modifier.weight(1f),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor
                    )

                    IconButton(
                        onClick = {
                            if (!looking) showCodeSheet = false
                        },
                        enabled = !looking
                    ) {
                        Text(
                            text = "×",
                            fontSize = 28.sp,
                            color = secondary
                        )
                    }
                }

                Text(
                    text = "Enter the 8-character code shared with\nyou to find your connection.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = secondary
                )

                Spacer(
                    modifier = Modifier.height(14.dp)
                )

                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = GlimpseCode.clean(it)
                        error = null
                    },
                    enabled = !looking,
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "AB12CD34",
                            color = secondary,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    trailingIcon = {
                        Text(
                            text = "${code.length}/${GlimpseCode.LENGTH}",
                            fontSize = 11.sp,
                            color = secondary
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = { if (code.length == GlimpseCode.LENGTH && !looking) lookup(code) }
                    ),
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = primaryContainer,
                        unfocusedBorderColor = if (c.isDark) outlineVariant else Color(0xFF90CAF9),
                        focusedContainerColor = surface,
                        unfocusedContainerColor = surface
                    )
                )

                Spacer(
                    modifier = Modifier.height(16.dp)
                )

                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                Button(
                    onClick = { lookup(code) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    enabled = code.length == GlimpseCode.LENGTH && !looking,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryContainer)
                ) {
                    if (looking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = if (looking) "Finding person…" else "Continue",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
