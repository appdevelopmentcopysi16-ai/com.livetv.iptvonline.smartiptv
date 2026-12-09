package com.livetv.iptvonline.smartiptv.Main.Other

import android.app.Application
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import com.livetv.iptvonline.smartiptv.Main.Activity.ExternalAppAdActivity
import com.livetv.iptvonline.smartiptv.Main.adsmanege.AppControlPreference

/**
 * Timer Quiz ad: while this app is the default Home and Timer_Quiz_Show is on, the Quiz ad
 * ([ExternalAppAdActivity]) opens by itself every Timer_Quiz_Time seconds, whichever app or screen is on top.
 * Runs in the app process (no service, no extra permission); the default Home process is normally kept alive.
 */
object QuizTimerAd {

    private const val TAG = ExternalAppAdActivity.TAG
    /** How often to look again while the timer is off / not allowed. */
    private const val IDLE_POLL_MS = 5_000L

    private val handler = Handler(Looper.getMainLooper())
    private var app: Application? = null
    private var started = false
    /** False while the timer is off / not allowed (e.g. before the app is set as default Home). */
    private var running = false

    fun start(application: Application) {
        if (started) return
        started = true
        app = application
        schedule(IDLE_POLL_MS)
    }

    private fun schedule(delayMs: Long) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ tick() }, delayMs)
    }

    private fun tick() {
        val application = app ?: return
        val seconds = AppControlPreference.getTimer_Quiz_Time()
        if (!AppControlPreference.getTimer_Quiz_Show() || seconds <= 0 ||
            AppControlPreference.getreso__Ads_Free() || !isDefaultHome(application)
        ) {
            running = false
            schedule(IDLE_POLL_MS)
            return
        }
        // just became allowed (e.g. the app was set as default Home a moment ago and the user is going on to the
        // next screen): the first ad comes after a full Timer_Quiz_Time, not right away
        if (!running) {
            running = true
            Log.d(TAG, "timer: started, first ad in ${seconds}s")
            schedule(seconds * 1000L)
            return
        }
        val screenOn = application.getSystemService(PowerManager::class.java)?.isInteractive != false
        val locked = application.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        if (screenOn && !locked) {
            Log.d(TAG, "timer: showing quiz ad (every ${seconds}s)")
            ExternalAppAdActivity.start(application)
        } else {
            Log.d(TAG, "timer: skipped, screenOn=$screenOn, locked=$locked")
        }
        schedule(seconds * 1000L)
    }

    private fun isDefaultHome(application: Application): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = application.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName == application.packageName
    }
}
