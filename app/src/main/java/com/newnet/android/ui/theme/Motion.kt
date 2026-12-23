package com.newnet.android.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.compositionLocalOf

val LocalReducedMotion = compositionLocalOf { false }

fun isReducedMotionEnabled(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        scale == 0f
    } catch (_: Exception) {
        false
    }
}
