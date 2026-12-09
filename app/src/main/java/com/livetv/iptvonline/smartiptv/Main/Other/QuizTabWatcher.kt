package com.livetv.iptvonline.smartiptv.Main.Other

import android.app.Application
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.browser.customtabs.CustomTabsCallback
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsServiceConnection
import androidx.browser.customtabs.CustomTabsSession
import androidx.browser.customtabs.EngagementSignalsCallback
import com.livetv.iptvonline.smartiptv.Main.Activity.ExternalAppAdActivity
import com.livetv.iptvonline.smartiptv.Main.Activity.HomeLaunchScreen
import com.livetv.iptvonline.smartiptv.Main.adsmanege.AppControlPreference
import com.livetv.iptvonline.smartiptv.Main.adsmanege.AppControllerManege

/**
 * Default Home only: while the quiz page is open (a browser Custom Tab, not a screen of this app) the user opens an app
 * from the notification panel / quick settings, e.g. the Settings gear -> the Quiz ad ([ExternalAppAdActivity]) opens
 * again over that app.
 *
 * Android tells this app nothing when the panel opens over another app's window, and sends no broadcast when Settings
 * is opened from it (checked on OPPO, Android 16). Without a permission the only signal left is the browser's Custom
 * Tabs callback: every quiz link is opened with a session ([attach]) and the browser reports TAB_HIDDEN when the page
 * goes to the background. Hidden for one of these reasons -> no ad:
 * - the user closed the page: the browser's engagement signal onSessionEnded (it comes just before TAB_HIDDEN), or
 *   one of this app's screens resumed after the page was shown (also: the user went back to the app)
 * - the Home / Recents key (their own ads handle these), a link in the page (a page navigation just before)
 * - screen off / locked, a phone or VoIP call
 * Pages opened before the process (re)started have no live session and are not watched.
 */
object QuizTabWatcher {

    private const val TAG = ExternalAppAdActivity.TAG
    /** After TAB_HIDDEN: lets a screen of this app come back first when the user closed the page. */
    private const val CHECK_DELAY_MS = 300L
    /** Home / Recents key up to this long before the page was hidden: the key hid it. */
    private const val SYSTEM_KEY_MS = 2_000L
    /** Page navigation up to this long before the page was hidden: a link in the page opened something. */
    private const val LINK_MS = 1_500L
    /** Page navigation this soon after the page was shown is the page itself loading / redirecting, not a tap on a link. */
    private const val PAGE_LOAD_MS = 3_000L

    private val handler = Handler(Looper.getMainLooper())
    private val mainThread = java.util.concurrent.Executor { handler.post(it) }
    private val check = Runnable { showAdIfPageCovered() }
    private var app: Application? = null
    private var connection: CustomTabsServiceConnection? = null
    private var client: CustomTabsClient? = null
    private var session: CustomTabsSession? = null

    /** Id of the last session made; ids are never reused. */
    private var lastSessionId = 0
    /**
     * Session of the quiz page on screen: the one opened last, or an older one shown again (pages from the Home /
     * Recents key open in tasks of their own and can come back when a newer page closes). Others are ignored.
     */
    private var sessionId = 0
    private var shownAt = 0L
    private var hiddenAt = 0L
    private var navigationAt = 0L
    /** The watched page was closed (browser's engagement signal); 0 = not closed. */
    private var closedAt = 0L
    private var ownScreenAt = 0L
    private var systemKeyAt = 0L

    /** From Application.onCreate. */
    @JvmStatic
    fun start(application: Application) {
        app = application
        if (isAllowed(application)) bind(application)
    }

    /** A screen of this app resumed: the user closed the quiz page or went back to the app. */
    @JvmStatic
    fun onOwnScreenResumed() {
        ownScreenAt = SystemClock.elapsedRealtime()
        // e.g. the app became the default Home after it was started: connect before the first quiz page opens
        val application = app
        if (connection == null && application != null && isAllowed(application)) bind(application)
        prime(false)
    }

    /** System Home / Recents key. */
    @JvmStatic
    fun onSystemKey() {
        systemKeyAt = SystemClock.elapsedRealtime()
        prime(false)
    }

    /** Session made in advance, its quiz link already being loaded by the browser (mayLaunchUrl). */
    private var ready: CustomTabsSession? = null
    private var readyId = 0
    private var readyLink: String? = null
    private var primedAt = 0L
    /** The browser drops a pre-loaded page after a while: load it again when it is older than this. */
    private const val PRIME_REFRESH_MS = 60_000L
    private val primeAgain = Runnable { prime(true) }

    /**
     * Quiz shows instantly: the browser is warmed up and the next quiz link is loaded in the background with the session
     * that will open it, so opening the quiz page (Home / Recents key, ...) only has to show the page already loaded.
     */
    private fun prime(force: Boolean) {
        val connected = client ?: return
        val application = app ?: return
        if (!isAllowed(application)) return
        val link = try {
            AppControlPreference.reso__peekQuizLink()
        } catch (e: Exception) {
            null
        }
        if (link.isNullOrEmpty()) return
        val now = SystemClock.elapsedRealtime()
        if (!force && ready != null && link == readyLink && now - primedAt < PRIME_REFRESH_MS) return
        try {
            var prepared = ready
            if (prepared == null) {
                val id = lastSessionId + 1
                prepared = connected.newSession(PageCallback(id)) ?: return
                lastSessionId = id
                readyId = id
                watchClose(prepared, id)
                ready = prepared
            }
            prepared.mayLaunchUrl(Uri.parse(link), null, null)
            readyLink = link
            primedAt = now
        } catch (e: Exception) {
            Log.d(TAG, "quiz page: pre-load failed: ${e.message}")
        }
    }

    /** Tells a closed page from a covered one when no screen of this app is under it (page in its own task). */
    private fun watchClose(session: CustomTabsSession, id: Int) {
        try {
            if (session.isEngagementSignalsApiAvailable(Bundle.EMPTY)) {
                session.setEngagementSignalsCallback(mainThread, PageEndCallback(id), Bundle.EMPTY)
            }
        } catch (e: Exception) {
            Log.d(TAG, "quiz page: no close signal: ${e.message}")
        }
    }

    /**
     * Call right before a quiz link is started: adds a Custom Tabs session to the intent, so that the browser reports
     * when the page is hidden. Not connected to the browser (yet): the page opens as before, the next one gets it.
     */
    @JvmStatic
    fun attach(intent: Intent) {
        AppControllerManege.reso__noteQuiz()
        val application = app ?: return
        val connected = client
        if (connected == null) {
            if (isAllowed(application)) bind(application)
            return
        }
        try {
            // the session prepared in advance has this link already loaded: the page shows at once
            val preparedSession = ready
            val id: Int
            val newSession: CustomTabsSession
            if (preparedSession != null) {
                id = readyId
                newSession = preparedSession
            } else {
                id = lastSessionId + 1
                newSession = connected.newSession(PageCallback(id)) ?: return
                lastSessionId = id
                watchClose(newSession, id)
            }
            ready = null
            readyLink = null
            // the next quiz: prepare it once this page is up
            handler.removeCallbacks(primeAgain)
            handler.postDelayed(primeAgain, 2_000L)
            // CustomTabsSession keeps its binder to itself: take it, and the browser package, from an intent built with it
            val sessionIntent = CustomTabsIntent.Builder(newSession).build().intent
            val binder = sessionIntent.extras?.getBinder(CustomTabsIntent.EXTRA_SESSION) ?: return
            intent.putExtras(Bundle().apply { putBinder(CustomTabsIntent.EXTRA_SESSION, binder) })
            sessionIntent.`package`?.let { intent.setPackage(it) }
            session = newSession
            sessionId = id
            shownAt = SystemClock.elapsedRealtime() // until the browser reports the page as shown
            hiddenAt = 0L
            navigationAt = 0L
            closedAt = 0L
            handler.removeCallbacks(check)
            Log.d(TAG, "quiz page: opening with session $id")
        } catch (e: Exception) {
            Log.d(TAG, "quiz page: opening without a session: ${e.message}")
        }
    }

    private class PageCallback(private val id: Int) : CustomTabsCallback() {
        override fun onNavigationEvent(navigationEvent: Int, extras: Bundle?) {
            handler.post { onPageEvent(id, navigationEvent) } // arrives on a binder thread
        }
    }

    private class PageEndCallback(private val id: Int) : EngagementSignalsCallback {
        override fun onSessionEnded(didUserInteract: Boolean, extras: Bundle) {
            Log.d(TAG, "quiz page: closed (session $id)") // on the main thread (mainThread executor)
            if (id == sessionId) closedAt = SystemClock.elapsedRealtime()
        }
    }

    private fun onPageEvent(id: Int, event: Int) {
        val now = SystemClock.elapsedRealtime()
        if (event == CustomTabsCallback.TAB_SHOWN) {
            if (id != sessionId) { // an older quiz page is on screen again: it is the one to watch
                navigationAt = 0L
                closedAt = 0L
            }
            sessionId = id
            AppControllerManege.reso__noteQuiz() // also an older quiz page coming back: closing it is not leaving an app
            shownAt = now
            handler.removeCallbacks(check)
            Log.d(TAG, "quiz page: shown (session $id)")
            return
        }
        if (id != sessionId) return
        when (event) {
            CustomTabsCallback.TAB_HIDDEN -> {
                hiddenAt = now
                handler.removeCallbacks(check)
                handler.postDelayed(check, CHECK_DELAY_MS)
                Log.d(TAG, "quiz page: hidden (session $id)")
            }
            CustomTabsCallback.NAVIGATION_STARTED -> navigationAt = now
        }
    }

    private fun showAdIfPageCovered() {
        val application = app ?: return
        if (shownAt > hiddenAt) return // shown again meanwhile
        val closed = closedAt != 0L
        val backInApp = ownScreenAt > shownAt || AppControllerManege.hasStartedActivity()
        val systemKey = hiddenAt - systemKeyAt < SYSTEM_KEY_MS
        val link = hiddenAt - navigationAt < LINK_MS && navigationAt - shownAt > PAGE_LOAD_MS
        val screenOff = application.getSystemService(PowerManager::class.java)?.isInteractive == false
        val locked = application.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val call = (application.getSystemService(AudioManager::class.java)?.mode
            ?: AudioManager.MODE_NORMAL) != AudioManager.MODE_NORMAL
        val adsFree = AppControlPreference.getreso__Ads_Free()
        val recentQuizShow = AppControlPreference.getRecent_Quiz_Show()
        val defaultHome = isDefaultHome(application)
        val show = !closed && !backInApp && !systemKey && !link && !screenOff && !locked && !call &&
                !adsFree && recentQuizShow && defaultHome
        Log.d(
            TAG,
            "quiz page covered: closed=$closed, backInApp=$backInApp, systemKey=$systemKey, link=$link, screenOff=$screenOff, " +
                    "locked=$locked, call=$call, adsFree=$adsFree, recentQuizShow=$recentQuizShow, " +
                    "defaultHome=$defaultHome, show=$show"
        )
        if (!show) return
        // Quiz page over intro 1-13 or the first-run screens after "set as default": as for Settings opened from an
        // intro screen, closing the quiz opens it again
        val under = AppControllerManege.reso__introUnderQuiz()
                ?: if (HomeLaunchScreen.introAdOnScreen) HomeLaunchScreen::class.java else null
        val backTo = if (AppControlPreference.getBack_Quiz_Show()) under else null
        ExternalAppAdActivity.start(application, backTo = backTo)
    }

    private fun bind(context: Context) {
        if (connection != null) return
        val browser = CustomTabsClient.getPackageName(context, null) ?: return
        val newConnection = object : CustomTabsServiceConnection() {
            override fun onCustomTabsServiceConnected(name: ComponentName, customTabsClient: CustomTabsClient) {
                client = customTabsClient
                ready = null // sessions belong to the connection
                Log.d(TAG, "quiz page: connected to $browser")
                try {
                    customTabsClient.warmup(0L) // browser process ready before the first quiz
                } catch (e: Exception) {
                    Log.d(TAG, "quiz page: warmup failed: ${e.message}")
                }
                prime(true)
            }

            override fun onServiceDisconnected(name: ComponentName) {
                client = null // the binding stays: Android connects again when the browser runs again
                ready = null
            }

            override fun onBindingDied(name: ComponentName) {
                client = null
                ready = null
                connection = null
                try {
                    context.unbindService(this)
                } catch (e: Exception) {
                    // already unbound
                }
            }
        }
        val bound = try {
            CustomTabsClient.bindCustomTabsService(context, browser, newConnection)
        } catch (e: Exception) {
            false
        }
        if (bound) connection = newConnection
    }

    /**
     * May connect to the browser. Not tied to being the default Home: the first quiz page after "set as default" opens
     * the moment this app becomes Home, before a connection made only then would be up, and a page opened without a
     * session is never watched (Settings opened over it got no ad). Whether to show the ad still checks default Home.
     */
    private fun isAllowed(@Suppress("UNUSED_PARAMETER") context: Context): Boolean =
        !AppControlPreference.getreso__Ads_Free() && AppControlPreference.getRecent_Quiz_Show()

    private fun isDefaultHome(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName == context.packageName
    }
}
