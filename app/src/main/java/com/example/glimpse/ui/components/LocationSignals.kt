package com.example.glimpse.ui.components

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.glimpse.Location.LocationAvailability
import com.example.glimpse.firebase.LocationConnectivity

/** True only when both the Android network and RTDB connection are available. */
@Composable
fun rememberLocationConnectionAvailable(): Boolean {
    val context = LocalContext.current
    var backend by remember { mutableStateOf(LocationConnectivity.connected) }
    var internet by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        var active = true
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val handler = Handler(Looper.getMainLooper())

        fun refreshNetwork() {
            handler.post {
                if (active) internet = try {
                    val caps = manager?.activeNetwork?.let { manager.getNetworkCapabilities(it) }
                    caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                } catch (_: Exception) { false }
            }
        }

        val stop = LocationConnectivity.observe { backend = it }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refreshNetwork()
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = refreshNetwork()
            override fun onLost(network: Network) = refreshNetwork()
        }
        val registered = try {
            if (manager != null) {
                manager.registerDefaultNetworkCallback(callback)
                true
            } else false
        } catch (_: Exception) { false }
        refreshNetwork()
        onDispose {
            active = false
            stop()
            if (registered) {
                try { manager?.unregisterNetworkCallback(callback) } catch (_: Exception) {}
            }
        }
    }
    return backend && internet
}

@Composable
fun rememberDeviceLocationEnabled(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(LocationAvailability.enabled(context)) }
    DisposableEffect(context) {
        val stop = LocationAvailability.observe(context) { enabled = it }
        onDispose { stop() }
    }
    return enabled
}
