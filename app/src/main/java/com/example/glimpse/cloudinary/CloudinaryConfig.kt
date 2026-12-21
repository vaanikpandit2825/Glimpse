package com.example.glimpse.cloudinary

import android.content.Context
import com.cloudinary.android.MediaManager

object CloudinaryConfig{
    const val CLOUD_NAME = "qlkzpatg"

    @Volatile
    var appContext: Context? = null
        private set

    fun initialize(context: Context) {
        appContext = context.applicationContext
        val config=mapOf(
        "cloud_name" to CLOUD_NAME,
        "secure" to true
        )
        MediaManager.init(context, config)
    }
}