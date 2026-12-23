package com.dtvg.glass

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import org.json.JSONArray

/**
 * 开播提醒 + 桌面小组件.
 *
 * A periodic WorkManager job (30 min, network required) refreshes the
 * followed streamers' live state through the same snapshot API the home
 * page uses, notifies about newly-live ones, and rewrites the widget
 * text. It reads SharedPreferences directly so it also works when the
 * app process was not running.
 */
object LiveNotifyScheduler {
    private const val WORK_NAME = "dtv_live_check"

    fun schedule(context: Context, enabled: Boolean) {
        // Never let background-reminder setup take the app down at startup:
        // WorkManager init (Room DB + JobScheduler) is the only new
        // synchronous startup work in v97, and it must be best-effort.
        runCatching { scheduleInternal(context, enabled) }
            .onFailure { android.util.Log.w("LiveNotify", "schedule failed", it) }
    }

    private fun scheduleInternal(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<LiveCheckWorker>(30, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class LiveCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = ctx.getSharedPreferences("dtv_glass", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("live_notify", false)) return Result.success()
        val followed = prefs.getStringSet("followed", emptySet()).orEmpty()
        if (followed.isEmpty()) return Result.success()
        val special = prefs.getStringSet("special_followed", emptySet()).orEmpty()
        val specialOnly = prefs.getBoolean("live_notify_special_only", false)
        val remarks = runCatching {
            val obj = org.json.JSONObject(prefs.getString("remarks", "{}")!!)
            obj.keys().asSequence().associateWith { obj.optString(it) }
        }.getOrDefault(emptyMap())
        // Names from the persisted snapshot cache.
        val snapshots = mutableMapOf<String, Streamer>()
        runCatching {
            val array = JSONArray(prefs.getString("streamer_snapshots", "[]")!!)
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val platform = Platform.entries.firstOrNull { it.name == o.optString("platform") } ?: continue
                val roomId = o.optString("roomId").trim()
                if (roomId.isBlank()) continue
                val s = Streamer(
                    platform = platform, roomId = roomId,
                    name = o.optString("name").ifBlank { roomId },
                    title = o.optString("title"), viewer = o.optString("viewer"),
                    isLive = o.optBoolean("isLive", false), tag = o.optString("tag"),
                    avatar = o.optString("avatar").takeIf { it.isNotBlank() && it != "null" },
                    cover = o.optString("cover").takeIf { it.isNotBlank() && it != "null" },
                )
                snapshots[s.key] = s
            }
        }
        val knownLive = prefs.getStringSet("known_live", emptySet()).orEmpty().toMutableSet()
        val api = PlatformApi(ctx)
        val nowLive = mutableSetOf<String>()
        val liveNames = mutableListOf<String>()
        // Special first, cap the fan-out so a huge follow list cannot
        // stampede the platform APIs from the background.
        val ordered = followed.sortedByDescending { it in special }.take(40)
        for (key in ordered) {
            val platform = Platform.entries.firstOrNull { it.name == key.substringBefore(":") }
                ?: continue
            val roomId = key.substringAfter(":", "")
            if (roomId.isBlank()) continue
            val base = snapshots[key] ?: Streamer(platform, roomId, roomId, "", "", false, "")
            val fresh = runCatching { api.fetchFollowedSnapshot(base) }.getOrNull() ?: continue
            if (!fresh.isLive) continue
            nowLive.add(key)
            val display = remarks[key]?.ifBlank { null } ?: fresh.name
            liveNames.add(display)
            val shouldNotify = key !in knownLive && (!specialOnly || key in special)
            if (shouldNotify) notifyLive(ctx, key, display, fresh)
        }
        prefs.edit()
            .putStringSet("known_live", nowLive)
            .putString("widget_live_text", widgetText(liveNames))
            .apply()
        DtvWidgetProvider.refreshAll(ctx)
        return Result.success()
    }

    private fun widgetText(liveNames: List<String>): String = when {
        liveNames.isEmpty() -> "暂无关注主播直播"
        liveNames.size <= 3 -> "直播中 ${liveNames.size}：${liveNames.joinToString("、")}"
        else -> "直播中 ${liveNames.size}：${liveNames.take(3).joinToString("、")} 等"
    }

    private fun notifyLive(ctx: Context, key: String, display: String, s: Streamer) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "live_notify"
        nm.createNotificationChannel(
            NotificationChannel(channelId, "开播提醒", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val intent = Intent(ctx, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_KEY, key)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            ctx, key.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("$display 开播了")
            .setContentText(s.title.ifBlank { "${s.platform.title}直播中" })
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(key.hashCode(), notification) }
    }

    companion object {
        const val EXTRA_OPEN_KEY = "open_streamer_key"
    }
}

/** Home-screen widget: followed streamers currently live. */
class DtvWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, buildViews(context))
    }

    companion object {
        fun buildViews(context: Context): RemoteViews {
            val prefs = context.getSharedPreferences("dtv_glass", Context.MODE_PRIVATE)
            val text = prefs.getString("widget_live_text", null) ?: "打开 DTV 查看关注直播"
            val views = RemoteViews(context.packageName, R.layout.widget_dtv)
            views.setTextViewText(R.id.widget_text, text)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(
                    context, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            return views
        }

        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, DtvWidgetProvider::class.java),
                )
                for (id in ids) manager.updateAppWidget(id, buildViews(context))
            }
        }
    }
}
