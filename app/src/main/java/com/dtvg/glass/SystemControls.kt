package com.dtvg.glass

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/** Real system brightness (window attribute) and media volume control for player gestures. */
class SystemControls(private val context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun currentBrightness(): Float {
        val activity = context as? ComponentActivity ?: return 0.5f
        val attrs = activity.window.attributes
        if (attrs.screenBrightness >= 0f) return attrs.screenBrightness
        return runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
        }.getOrDefault(0.5f)
    }

    fun setBrightness(value: Float) {
        val activity = context as? ComponentActivity ?: return
        val v = value.coerceIn(0.05f, 1f)
        activity.window.attributes = activity.window.attributes.apply {
            screenBrightness = v
        }
    }

    fun currentVolume(): Float {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    fun setVolume(value: Float) {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (value.coerceIn(0f, 1f) * max).toInt(), 0)
    }
}
