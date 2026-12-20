package dtv.mobile.ui.system

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Fullscreen system-bar + orientation handling.
 * landscapeVideo = true rotates to sensor-landscape; portrait streams stay sensor-portrait.
 * Orientation is only changed when fullscreen is toggled, never on initial player entry.
 */
@Composable
fun FullscreenEffect(
  enabled: Boolean,
  landscapeVideo: Boolean,
) {
  val view = LocalView.current
  val activity = view.context.findActivity() ?: return
  val window = activity.window
  val display = view.display ?: return
  val context = view.context

  var wasFullscreen by remember { mutableStateOf(false) }

  DisposableEffect(view, window, enabled, landscapeVideo) {
    val controller = WindowCompat.getInsetsController(window, view)
    val prevBehavior = controller.systemBarsBehavior
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

    if (enabled) {
      wasFullscreen = true
      controller.hide(WindowInsetsCompat.Type.systemBars())
      view.post { controller.hide(WindowInsetsCompat.Type.systemBars()) }
      activity.requestedOrientation = if (landscapeVideo) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
      } else {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
      }
    } else {
      controller.show(WindowInsetsCompat.Type.systemBars())
      view.post { controller.show(WindowInsetsCompat.Type.systemBars()) }
      if (wasFullscreen) {
        wasFullscreen = false
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
      }
    }

    onDispose {
      controller.systemBarsBehavior = prevBehavior
      controller.show(WindowInsetsCompat.Type.systemBars())
      if (wasFullscreen) {
        wasFullscreen = false
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
      }
    }
  }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}
