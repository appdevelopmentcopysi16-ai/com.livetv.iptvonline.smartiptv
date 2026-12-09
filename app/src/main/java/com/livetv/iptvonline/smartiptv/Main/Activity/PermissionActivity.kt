package com.livetv.iptvonline.smartiptv.Main.Activity

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.util.Log
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import com.google.firebase.analytics.FirebaseAnalytics
import com.livetv.iptvonline.smartiptv.R
import com.livetv.iptvonline.smartiptv.Main.adsmanege.AppControlPreference
import com.livetv.iptvonline.smartiptv.Main.adsmanege.AppControllerManege
import com.livetv.iptvonline.smartiptv.Main.adsmanege.ExitDialogViewAd
import com.livetv.iptvonline.smartiptv.Main.adsmanege.InterstitialAdScreen
import com.livetv.iptvonline.smartiptv.Main.intro.IntroOneScreen
import kotlin.apply


class PermissionActivity : BaseActivity() {

    private lateinit var btnPermission: TextView
    private var awaitingPermissionResult = false

    private val launcherRoleResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        awaitingPermissionResult = false
//        Log.d(TAG, "role resultCode=${result.resultCode} homeHeld=${isHomeRoleHeld()} default=${isDefaultLauncher()}")

        when {
            // RESULT_OK = role granted. Settings path often returns CANCELED even after allow.
            result.resultCode == RESULT_OK || isHomeRoleHeld() || isDefaultLauncher() -> {
                onDefaultPermissionAllowed()
            }

            result.resultCode == RESULT_CANCELED -> {
//                Log.d(TAG, ": cancel")
                clearAwaitingDefaultPermission()
                logDefaultPermissionEvent("default_permission_cancel")
                handleDefaultPermissionCancel()
            }

            else -> {
//                Log.d(TAG, ": denied resultCode=${result.resultCode}")
                clearAwaitingDefaultPermission()
                logDefaultPermissionEvent("default_permission_denied")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_permission)
        btnPermission = findViewById(R.id.btnPermission)
        btnPermission.setOnClickListener {
            setPermissionDefault(this, this@PermissionActivity)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                backClick()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        // ROLE_HOME grant often opens HomeLaunchScreen and skips ActivityResult.
        if (awaitingPermissionResult && (isHomeRoleHeld() || isDefaultLauncher())) {
            awaitingPermissionResult = false
            onDefaultPermissionAllowed()
        }
    }

    private fun onDefaultPermissionAllowed() {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_OPEN_INTRO, true)
            .putBoolean(KEY_AWAITING, false)
            .apply()

        if (!prefs.getBoolean(KEY_ALLOW_LOGGED, false)) {
            prefs.edit().putBoolean(KEY_ALLOW_LOGGED, true).apply()
//            Log.d(TAG, ": allow")
            logDefaultPermissionEvent("default_permission_allow")
        } else {
//            Log.d(TAG, ": allow already logged")
        }

        if (!isFinishing) finish()
    }

    private fun logDefaultPermissionEvent(eventName: String) {
        val firebaseAnalytics = FirebaseAnalytics.getInstance(this)
        val bundle = Bundle().apply { putBoolean(eventName, true) }
        firebaseAnalytics.logEvent(eventName, bundle)
    }

    private fun handleDefaultPermissionCancel() {
        if (!AppControlPreference.getDefault_Cancel_To_Next_Pass()) return

        InterstitialAdScreen.reso__Fullscreen_ADS_Display(
            this@PermissionActivity,
            object : InterstitialAdScreen.OnCompeteAds {
                override fun onCompeteAds(b: Boolean) {
                    AppControlPreference.setDefaultPermissionCancel(true)
                    if (AppControlPreference.getreso__Intro_Screen_Display() == 0) {
                        startActivity(Intent(this@PermissionActivity, HomeScreen2::class.java))
                    } else {
                        startActivity(Intent(this@PermissionActivity, IntroOneScreen::class.java))
                    }
                }
            },
            false
        )
    }

    private fun markAwaitingDefaultPermission() {
        getSharedPreferences(PREFS, MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AWAITING, true)
            .putBoolean(KEY_ALLOW_LOGGED, false)
            .putBoolean(KEY_OPEN_INTRO, true)
            .apply()
        awaitingPermissionResult = true
    }

    private fun clearAwaitingDefaultPermission() {
        getSharedPreferences(PREFS, MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AWAITING, false)
            .apply()
    }

    private fun isHomeRoleHeld(): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val roleManager = getSystemService(RoleManager::class.java) ?: return false
        return roleManager.isRoleAvailable(RoleManager.ROLE_HOME) &&
                roleManager.isRoleHeld(RoleManager.ROLE_HOME)
    }

    private fun isDefaultLauncher(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        val resolveInfo = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?: return false
        return resolveInfo.activityInfo?.packageName == packageName
    }

    fun setPermissionDefault(context: Context, permissionActivity: PermissionActivity?) {
        if (permissionActivity == null) {
            return
        }
        permissionActivity.markAwaitingDefaultPermission()
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val roleManager: RoleManager? = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    permissionActivity.launcherRoleResult.launch(
                        roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
                    )
                    return
                }
                val intent1 = Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS")
                if (intent1.resolveActivity(context.packageManager) != null) {
                    intentPermission(permissionActivity, intent1)
                    return
                }
                settingPermission(context, permissionActivity)
                return
            }
            val intent2 = Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS")
            val bundle = Bundle()
            bundle.putString(":settings:fragment_args_key", "default_home_app")
            intent2.putExtra(":settings:show_fragment_args", bundle)
            intentPermission(permissionActivity, intent2)
        } catch (unused: Exception) {
            Toast.makeText(
                context,
                "Could not open launcher settings directly, please select this app as default launcher manually from settings.",
                Toast.LENGTH_LONG
            ).show()
            settingPermission(context, permissionActivity)
        }
    }

    fun settingPermission(context: Context, cVar: PermissionActivity?) {
        val intent = Intent("android.settings.SETTINGS")
        if (intent.resolveActivity(context.packageManager) != null) {
            intentPermission(cVar!!, intent)
            return
        }
        Toast.makeText(context, "Could not open settings.", Toast.LENGTH_SHORT).show()
    }

    fun intentPermission(activity: PermissionActivity, intent: Intent?) {
        try {
            if (intent != null) {
                activity.launcherRoleResult.launch(intent)
            }
        } catch (exception: IllegalStateException) {
            Log.e(
                "LauncherDefaultSetter",
                "Activity is likely destroyed; cannot launch result.",
                exception
            )
        } catch (exception: Exception) {
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        AppControllerManege.removeListener()
    }

    var isFlag: Boolean = false

    private fun backClick() {
        if (AppControlPreference.reso__is_Exit_Dialog()) {
            ExitDialogViewAd.reso__App_Exit_Dialog(this@PermissionActivity)
        } else {
            if (isFlag) {
                finishAffinity()
            } else {
                isFlag = true
                Toast.makeText(this, "Please tap again!", Toast.LENGTH_SHORT).show()
                Handler().postDelayed(object : Runnable {
                    override fun run() {
                        isFlag = false
                    }
                }, 3000)
            }
        }
    }

    companion object {
        //        private const val TAG = "aspaspalspla"
        const val PREFS = "launcher_pref"
        const val KEY_OPEN_INTRO = "open_intro_after_launcher"
        const val KEY_AWAITING = "awaiting_default_permission_result"
        const val KEY_ALLOW_LOGGED = "default_permission_allow_logged"

        /** Backup: ROLE_HOME grant often opens home and skips PermissionActivity callback. */
        @JvmStatic
        fun logAllowIfPending(context: Context) {
            val prefs = context.getSharedPreferences(PREFS, MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_AWAITING, false)) return
            if (prefs.getBoolean(KEY_ALLOW_LOGGED, false)) {
                prefs.edit().putBoolean(KEY_AWAITING, false).apply()
                return
            }

            prefs.edit()
                .putBoolean(KEY_AWAITING, false)
                .putBoolean(KEY_ALLOW_LOGGED, true)
                .apply()

//            Log.d(TAG, ": allow (from home)")
            val firebaseAnalytics = FirebaseAnalytics.getInstance(context)
            val bundle = Bundle().apply { putBoolean("default_permission_allow", true) }
            firebaseAnalytics.logEvent("default_permission_allow", bundle)
        }
    }
}
