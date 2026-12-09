package com.livetv.iptvonline.smartiptv.Main.Other

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.livetv.iptvonline.smartiptv.Main.Activity.BaseActivity
import com.livetv.iptvonline.smartiptv.Main.Activity.ExternalAppAdActivity
import com.livetv.iptvonline.smartiptv.Main.Activity.HomeLaunchScreen
import com.livetv.iptvonline.smartiptv.Main.adsmanege.AppControlPreference
import com.livetv.iptvonline.smartiptv.Main.adsmanege.AppControllerManege

/**
 * Default Home only: notices that another app was opened from the notification panel / quick settings and shows the app
 * click ad over it ([ExternalAppAdActivity]).
 *
 * The panel takes the window focus from the launcher well before the launcher is paused. The Recents key, an incoming
 * call or an alarm pause it right away, so they do not count.
 *
 * Every BaseActivity screen has one. The ad libraries' full-screen ad screens get one from AppControllerManege (no
 * [onOwnStart] / [onTouchDown] there). The quiz page is a browser screen: [QuizTabWatcher] covers it.
 */
class ExternalAppOpenWatcher(private val activity: Activity) {

    private val handler = Handler(Looper.getMainLooper())
    private val check = Runnable { showAdIfExternalAppOpened() }
    private var focusLostAt = 0L
    private var panelClosedAt = 0L
    private var fromPanel = false
    private var ownStart = false
    private var resumed = false

    fun onResume() {
        handler.removeCallbacks(check)
        ownStart = false
        resumed = true
    }

    /** The launcher is starting something itself (app icon, dock, settings, ad, ...). */
    fun onOwnStart() {
        ownStart = true
    }

    /** A touch on the launcher: whatever follows was not started from the panel. */
    fun onTouchDown() {
        panelClosedAt = 0L
    }

    fun onWindowFocusChanged(hasFocus: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!hasFocus) {
            focusLostAt = if (resumed) now else 0L
        } else {
            // the panel may close (and give the focus back) just before the app it opened pauses the launcher
            if (focusLostAt != 0L && now - focusLostAt >= PANEL_MIN_MS) panelClosedAt = now
            focusLostAt = 0L
        }
    }

    fun onPause() {
        val now = SystemClock.elapsedRealtime()
        fromPanel = (focusLostAt != 0L && now - focusLostAt >= PANEL_MIN_MS) ||
                (panelClosedAt != 0L && now - panelClosedAt < PANEL_CLOSED_MS)
        resumed = false
    }

    /** [onHomeScreen]: false while the launcher still shows its first-run screens. */
    fun onStop(onHomeScreen: Boolean) {
        handler.removeCallbacks(check)
        focusLostAt = 0L
        panelClosedAt = 0L
        // also the Google ad after "set as default", although the launcher has no screen of its own yet
        val adScreen = onHomeScreen || HomeLaunchScreen.introAdOnScreen
        val watch = adScreen && fromPanel && !ownStart &&
                !activity.isChangingConfigurations && !activity.isFinishing &&
                !AppControlPreference.getreso__Ads_Free() && AppControlPreference.getRecent_Quiz_Show() &&
                isDefaultHome()
        Log.d(
            ExternalAppAdActivity.TAG,
            "screen stopped: fromPanel=$fromPanel, ownStart=$ownStart, adScreen=$adScreen, " +
                    "adsFree=${AppControlPreference.getreso__Ads_Free()}, recentQuizShow=${AppControlPreference.getRecent_Quiz_Show()}, " +
                    "defaultHome=${isDefaultHome()}, check=$watch"
        )
        if (watch) handler.postDelayed(check, CHECK_DELAY_MS)
    }

    fun onDestroy() {
        handler.removeCallbacks(check)
    }

    private fun isDefaultHome(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = activity.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName == activity.packageName
    }

    private fun showAdIfExternalAppOpened() {
        if (activity.isFinishing || activity.isDestroyed) return
        val userIsBack = resumed // a restart without resume yet is caught by ownScreen
        val screenOff = activity.getSystemService(PowerManager::class.java)?.isInteractive == false
        val locked = activity.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val ownScreen = AppControllerManege.hasStartedActivity()
        if (userIsBack || screenOff || locked || ownScreen) {
            Log.d(
                ExternalAppAdActivity.TAG,
                "no ad: userIsBack=$userIsBack, screenOff=$screenOff, locked=$locked, ownScreen=$ownScreen"
            )
            return
        }
        // Intro screens: after the ad, return to this intro screen instead of showing the opened app (Settings)
        // Also an interstitial / app open ad over an intro screen (an ad library's screen, not a BaseActivity), and the
        // ad between "set as default" and intro one
        val inIntro = activity.javaClass.name.contains(".Main.intro.") ||
                HomeLaunchScreen.introAdOnScreen ||
                (activity !is BaseActivity && AppControllerManege.reso__introUnderQuiz() != null)
        val backTo = if (AppControlPreference.getBack_Quiz_Show() && inIntro) activity.javaClass else null
        ExternalAppAdActivity.start(activity.applicationContext, backTo = backTo)
    }

    private companion object {
        const val PANEL_MIN_MS = 500L
        const val PANEL_CLOSED_MS = 1_500L
        const val CHECK_DELAY_MS = 50L
    }
}
