package com.example.glimpse.firebase
import com.example.glimpse.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.database.FirebaseDatabase
object GlimpseDatabase {
    private const val PRODUCTION_URL =
        "https://glimpse-e0aab-default-rtdb.asia-southeast1.firebasedatabase.app"
    private const val STAGING_URL =
        "https://glimpse-staging-28022505-default-rtdb.asia-southeast1.firebasedatabase.app"
    private const val EMULATOR_URL =
        "https://demo-glimpse-default-rtdb.firebaseio.com"
    val instance: FirebaseDatabase by lazy {
        val app = FirebaseApp.getInstance()
        val expectedProjectId = when {
            BuildConfig.USE_FIREBASE_EMULATOR -> "demo-glimpse"
            BuildConfig.IS_STAGING -> "glimpse-staging-28022505"
            else -> "glimpse-e0aab"
        }
        check(app.options.projectId == expectedProjectId) {
            "Firebase project configuration mismatch"
        }
        val databaseUrl = when {
            BuildConfig.USE_FIREBASE_EMULATOR -> EMULATOR_URL
            BuildConfig.IS_STAGING -> STAGING_URL
            else -> PRODUCTION_URL
        }
        FirebaseDatabase.getInstance(app, databaseUrl).apply {
            if (BuildConfig.USE_FIREBASE_EMULATOR) {
                useEmulator("127.0.0.1", 9000)
            }
        }
    }
}