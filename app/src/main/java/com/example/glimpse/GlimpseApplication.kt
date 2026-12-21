package com.example.glimpse

import android.app.Application
import com.example.glimpse.firebase.GlimpseDatabase
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics

class GlimpseApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // Crash reports only from real (non-debuggable) builds. No user data is attached.
        FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = !BuildConfig.DEBUG

        // App Check lets the backend reject calls from apps/devices that are not the genuine app.
        // Enforcement is switched on in the Firebase console, after the release build is registered.
        // Play Integrity only works for apps installed from Google Play, so it is skipped for
        // debug and staging builds (sideloaded on a phone it would only fail to get a token).
        // Keep App Check enforcement OFF for the staging project while testing.
        if (!BuildConfig.DEBUG) {
            FirebaseAppCheck.getInstance()
                .installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
        }

        if (BuildConfig.USE_FIREBASE_EMULATOR) {
            FirebaseAuth.getInstance().useEmulator("127.0.0.1", 9099)
        }
        GlimpseDatabase.instance
    }
}
