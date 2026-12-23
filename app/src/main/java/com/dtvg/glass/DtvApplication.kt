package com.dtvg.glass

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Same predictive-back wiring as KernelSU: the stored switch flips
 * ApplicationInfo.setEnableOnBackInvokedCallback before any activity starts;
 * toggling it in theme settings recreates the activity.
 */
class DtvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val enable = getSharedPreferences("dtv_glass", Context.MODE_PRIVATE)
                .getBoolean("enable_predictive_back", false)
            runCatching {
                HiddenApiBypass.addHiddenApiExemptions(
                    "Landroid/content/pm/ApplicationInfo;->setEnableOnBackInvokedCallback"
                )
            }
            setEnableOnBackInvokedCallback(applicationInfo, enable)
        }
    }

    companion object {
        fun setEnableOnBackInvokedCallback(appInfo: ApplicationInfo, enable: Boolean) {
            try {
                val method = ApplicationInfo::class.java
                    .getDeclaredMethod("setEnableOnBackInvokedCallback", Boolean::class.javaPrimitiveType)
                method.isAccessible = true
                method.invoke(appInfo, enable)
            } catch (error: ReflectiveOperationException) {
                Log.w("DtvApplication", "Could not configure predictive back", error)
            }
        }
    }
}
