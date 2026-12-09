package com.livetv.iptvonline.smartiptv.Main.Activity

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.window.SplashScreen
import androidx.appcompat.app.AppCompatActivity
import com.livetv.iptvonline.smartiptv.Main.adsmanege.AppControllerManege
import com.livetv.iptvonline.smartiptv.Main.adsmanege.InterstitialAdScreen
import com.livetv.iptvonline.smartiptv.Main.adsmanege.QuizAdManege

/**
 * Transparent screen that shows the Quiz ad on top of an app the user opened outside the launcher (notification
 * panel, quick settings gear, ...) while this app is the default Home. Closing the ad finishes it, so the opened app is
 * visible again underneath.
 */
open class ExternalAppAdActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private val closeRunnable = Runnable { close() }
    /** Solid screen's short wait before leaving; its own timer, the focus safety net must not replace it. */
    private val leaveRunnable = Runnable { close() }
    private var adStarted = false
    /** Started from the launcher by the Recents / Home key: land on the launcher afterwards, not on an empty Recents. */
    private var goHome = false
    /** True once the quiz ad or a loading dialog took the window focus away from this screen. */
    private var covered = false
    /** Intro screens: set by Back, so the next close returns to the intro screen instead of showing the ad again. */
    private var leave = false

    private val onDone = InterstitialAdScreen.OnCompeteAds { close() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        goHome = intent.getBooleanExtra(EXTRA_GO_HOME, false)
        // no task open / close animation for this screen (nor for the quiz page that opens and closes over it)
        window.setWindowAnimations(com.livetv.iptvonline.smartiptv.R.style.NoTransitionAnimation)
        alive = true
        AppControllerManege.reso__noteQuiz()
        // a new screen has opened no quiz yet: a flag left by an earlier quiz page would close it in onResume
        if (savedInstanceState == null) QuizAdManege.isQuizOpen = false
        overridePendingTransition(0, 0)
        Log.d(TAG, "on screen")
    }

    /** Started again (Recents key while this ad is still open): show the Quiz ad once more. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handler.removeCallbacks(leaveRunnable) // a pending close belongs to the quiz before this one
        setIntent(intent)
        goHome = intent.getBooleanExtra(EXTRA_GO_HOME, false)
        adStarted = false
        leave = false
        QuizAdManege.isQuizOpen = false
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        leave = true
        close()
    }

    override fun onResume() {
        super.onResume()
        // a browser quiz ad has no close callback of its own (see BaseActivity)
        if (QuizAdManege.isQuizOpen) {
            QuizAdManege.isQuizOpen = false
            // solid screen: let it draw before leaving, else the wallpaper shows while the quiz page closes
            if (this is SolidQuizAdActivity) handler.postDelayed(leaveRunnable, SOLID_DRAW_MS) else close()
            return
        }
        if (adStarted) return
        adStarted = true
        Log.d(TAG, "showing quiz ad")
        lastShownAt = android.os.SystemClock.elapsedRealtime()
        covered = false
        InterstitialAdScreen.reso__FullScreenQuizAd(this, onDone)
    }

    /**
     * Safety net: if the quiz ad never calls back, this invisible screen (it swallows touches) must not stay: close it
     * when it has had the focus for a while with no ad on it.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        handler.removeCallbacks(closeRunnable)
        if (hasFocus) {
            handler.postDelayed(closeRunnable, if (covered) CLOSE_AFTER_AD_MS else CLOSE_WITHOUT_AD_MS)
        } else {
            covered = true
        }
    }

    override fun onDestroy() {
        alive = false
        handler.removeCallbacks(closeRunnable)
        handler.removeCallbacks(leaveRunnable)
        super.onDestroy()
    }

    private fun close() {
        handler.removeCallbacks(closeRunnable)
        handler.removeCallbacks(leaveRunnable)
        if (isFinishing) return
        Log.d(TAG, "closing, goHome=$goHome")
        AppControllerManege.reso__introAdClosed()
        val backTo = intent.getStringExtra(EXTRA_BACK_TO)
        // goHome + backTo = Home / Recents key on an intro screen: one ad, then intro one (no repeat)
        if (backTo != null && !leave && !goHome) {
            // intro screens: every close shows the quiz ad again (Settings stays hidden); Back leaves to the intro screen
            Log.d(TAG, "intro: showing quiz ad again")
            InterstitialAdScreen.reso__FullScreenQuizAd(this, onDone)
            return
        }
        if (backTo != null && !backTo.contains(".Main.")) {
            // interstitial / app open ad over an intro screen: its task comes back as it is; never start that screen
            bringToFront(backTo)
        } else if (backTo != null && this is SolidQuizAdActivity && bringToFront(backTo)) {
            Log.d(TAG, "intro: showing the open intro screen")
        } else if (backTo != null) {
            // intro screen: bring it back in front of the opened app (Settings)
            try {
                // no app-icon loading screen when intro one has to be created again
                val options = if (Build.VERSION.SDK_INT >= 33) {
                    ActivityOptions.makeBasic()
                        .setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_SOLID_COLOR).toBundle()
                } else null
                startActivity(
                    Intent(this, Class.forName(backTo))
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                        ),
                    options
                )
            } catch (e: Exception) {
                Log.d(TAG, "back to intro failed: ${e.message}")
            }
        } else if (goHome) {
            // our own tasks are hidden from Recents, so without this the user lands on a blank Recents screen
            try {
                startActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .setPackage(packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                        // not a Home key press: the launcher must not show its own Home quiz on top of this one
                        .putExtra(EXTRA_FROM_QUIZ_AD, true)
                )
            } catch (e: Exception) {
                Log.d(TAG, "go home failed: ${e.message}")
            }
        }
        if (!goHome) AppControllerManege.reso__noteQuizAdClosed()
        finishAndRemoveTask()
        overridePendingTransition(
            com.livetv.iptvonline.smartiptv.R.anim.reso_no_anim,
            com.livetv.iptvonline.smartiptv.R.anim.reso_no_anim
        )
    }

    /** Brings the task that already has this screen on top to the front: no new screen to create and draw. */
    private fun bringToFront(className: String): Boolean = try {
        val task = getSystemService(ActivityManager::class.java)?.appTasks?.firstOrNull {
            it.taskInfo?.topActivity?.className == className
        }
        task?.moveToFront()
        task != null
    } catch (e: Exception) {
        Log.d(TAG, "bring to front failed: ${e.message}")
        false
    }

    companion object {
        const val TAG = "ExternalAppAd"
        private const val CLOSE_AFTER_AD_MS = 1_500L
        private const val SOLID_DRAW_MS = 300L
        private const val CLOSE_WITHOUT_AD_MS = 10_000L

        private const val EXTRA_GO_HOME = "go_home"
        private const val EXTRA_BACK_TO = "back_to"
        /** On the Home intent this screen sends when it closes (goHome): the quiz for that key press was already shown. */
        const val EXTRA_FROM_QUIZ_AD = "from_quiz_ad"

        /** True while an ExternalAppAdActivity exists (the ad is on screen or just closing). */
        @Volatile
        var alive = false
            private set

        /** elapsedRealtime of the last start request. */
        var lastStartAt = 0L
            private set

        /** elapsedRealtime when the quiz ad was last actually shown. */
        var lastShownAt = 0L
            private set

        @JvmOverloads
        fun start(context: Context, goHome: Boolean = false, backTo: Class<*>? = null, solid: Boolean = false) {
            val screen = if (solid) SolidQuizAdActivity::class.java else ExternalAppAdActivity::class.java
            val intent = Intent(context, screen)
                .putExtra(EXTRA_GO_HOME, goHome)
                .putExtra(EXTRA_BACK_TO, backTo?.name)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK
                            or Intent.FLAG_ACTIVITY_NO_ANIMATION
                            or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            try {
                lastStartAt = android.os.SystemClock.elapsedRealtime()
                // it opens in a task of its own: no app-icon splash screen and no open animation
                val noAnim = com.livetv.iptvonline.smartiptv.R.anim.reso_no_anim
                val options = if (Build.VERSION.SDK_INT >= 33) {
                    ActivityOptions.makeCustomAnimation(context, noAnim, noAnim)
                        .setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_SOLID_COLOR).toBundle()
                } else {
                    ActivityOptions.makeCustomAnimation(context, noAnim, noAnim).toBundle()
                }
                context.startActivity(intent, options)
                Log.d(TAG, "start requested")
            } catch (e: Exception) {
                Log.d(TAG, "start rejected: ${e.message}")
            }
        }
    }
}

/**
 * Same quiz screen, solid black instead of see-through: Home button on an intro screen. Nothing of the app is behind
 * the quiz then, so a see-through screen shows the wallpaper when the quiz is closed, before intro one is up.
 */
class SolidQuizAdActivity : ExternalAppAdActivity()
