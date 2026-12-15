package com.example.glimpse.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.auth.AuthViewModel

/** Email verification status, log out and permanent account deletion. */
@Composable
fun AccountSection(navController: NavController) {
    val context = LocalContext.current
    val viewModel: AuthViewModel = viewModel()

    var verified by remember { mutableStateOf(viewModel.isEmailVerified()) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var deleteError by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refreshEmailVerified { verified = it } }

    fun goToLogin() {
        navController.navigate("login") { popUpTo(0) { inclusive = true } }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {

        if (!verified) {
            Text(
                text = "Your email is not verified",
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Verify it so you can recover your account if you forget your password.",
                fontSize = 12.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    viewModel.resendVerificationEmail(
                        onSuccess = {
                            Toast.makeText(context, "Verification email sent", Toast.LENGTH_SHORT).show()
                        },
                        onFailure = {
                            Toast.makeText(context, "Could not send. Try again later", Toast.LENGTH_SHORT).show()
                        }
                    )
                }) { Text("Resend email") }
                TextButton(onClick = {
                    viewModel.refreshEmailVerified {
                        verified = it
                        if (!it) Toast.makeText(context, "Not verified yet", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("I verified it") }
            }
            Spacer(Modifier.height(12.dp))
        }

        Button(onClick = { navController.navigate("journey") }, modifier = Modifier.fillMaxWidth()) {
            Text("Safe Journey")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { navController.navigate("trips") }, modifier = Modifier.fillMaxWidth()) {
            Text("My trips")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { navController.navigate("activity") }, modifier = Modifier.fillMaxWidth()) {
            Text("Activity")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { navController.navigate("timeline") }, modifier = Modifier.fillMaxWidth()) {
            Text("My timeline")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { navController.navigate("meetups") }, modifier = Modifier.fillMaxWidth()) {
            Text("Meet-ups")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { navController.navigate("speedAlerts") }, modifier = Modifier.fillMaxWidth()) {
            Text("Speed alerts")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { navController.navigate("placeAlerts") }, modifier = Modifier.fillMaxWidth()) {
            Text("Place alert history")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { showLogoutDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Log out")
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { password = ""; deleteError = ""; showDeleteDialog = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
        ) { Text("Delete account") }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Log out?") },
            text = { Text("You will stop sharing your location and stop receiving alerts on this device until you log in again.") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    com.example.glimpse.timeline.TimelineStore.clear(context)
                    viewModel.signOut { goToLogin() }
                }) { Text("Log out") }
            },
            dismissButton = { TextButton(onClick = { showLogoutDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { if (!deleting) showDeleteDialog = false },
            title = { Text("Delete account permanently?") },
            text = {
                Column {
                    Text("This removes your profile, saved places, location and connections. It cannot be undone. Enter your password to confirm.")
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; deleteError = "" },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    if (deleteError.isNotEmpty()) {
                        Text(deleteError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = password.isNotBlank() && !deleting,
                    onClick = {
                        deleting = true
                        viewModel.deleteAccount(
                            password = password,
                            onSuccess = {
                                deleting = false
                                showDeleteDialog = false
                                com.example.glimpse.timeline.TimelineStore.clear(context)
                                Toast.makeText(context, "Account deleted", Toast.LENGTH_LONG).show()
                                goToLogin()
                            },
                            onFailure = {
                                deleting = false
                                deleteError = if (it.message?.contains("password", true) == true ||
                                    it.message?.contains("credential", true) == true
                                ) "Incorrect password" else "Could not delete the account. Try again later"
                            }
                        )
                    }
                ) { Text(if (deleting) "Deleting…" else "Delete") }
            },
            dismissButton = {
                TextButton(enabled = !deleting, onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }
}
