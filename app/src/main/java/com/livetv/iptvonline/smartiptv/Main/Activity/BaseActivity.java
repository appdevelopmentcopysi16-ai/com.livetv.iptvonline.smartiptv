package com.livetv.iptvonline.smartiptv.Main.Activity;

import android.app.ActivityManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.view.MotionEvent;

import androidx.appcompat.app.AppCompatActivity;

import com.livetv.iptvonline.smartiptv.Main.Other.ExternalAppOpenWatcher;
import com.livetv.iptvonline.smartiptv.Main.adsmanege.QuizAdManege;

public class BaseActivity extends AppCompatActivity {

    /** Intent extra: open the quiz once this screen is up (Home button pressed on an intro screen). */
    public static final String EXTRA_HOME_QUIZ = "home_intro_quiz";

    /**
     * Default Home only, on every screen of the app: an app opened from the notification panel / quick settings gets the
     * Quiz ad (ExternalAppAdActivity) over it.
     */
    protected final ExternalAppOpenWatcher externalAppWatcher = new ExternalAppOpenWatcher(this);

    /** False for screens that must not trigger the ad (the splash). */
    protected boolean isExternalAdScreen() {
        return true;
    }

    /** For AppControllerManege (isExternalAdScreen is protected): may this screen, or an ad shown over it, trigger the ad. */
    public static boolean reso__isExternalAdScreen(android.app.Activity activity) {
        return activity instanceof BaseActivity && ((BaseActivity) activity).isExternalAdScreen();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // intro 1-13: no system open / close / Home transition (the Home key there must not animate or blink)
        if (getClass().getName().contains(".Main.intro.")) {
            getWindow().setWindowAnimations(com.livetv.iptvonline.smartiptv.R.style.NoTransitionAnimation);
        }
    }

    /** Intro 1-13. */
    private boolean isIntroScreen() {
        return getClass().getName().contains(".Main.intro.");
    }

    @Override
    protected void onPause() {
        // the Home key may close this intro screen now: the launcher shows this picture of it, so nothing blinks
        if (isIntroScreen()) HomeLaunchScreen.saveIntroSnapshot(this);
        externalAppWatcher.onPause();
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        externalAppWatcher.onWindowFocusChanged(hasFocus);
    }

    @Override
    public void startActivityForResult(Intent intent, int requestCode, Bundle options) {
        externalAppWatcher.onOwnStart();
        super.startActivityForResult(intent, requestCode, options);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev != null && ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            externalAppWatcher.onTouchDown();
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // the quiz page is now in front of the app: the next resume is the user coming back from it
        // (a screen that is closing, e.g. the permission screen behind the launcher, does not count)
        if (QuizAdManege.isQuizOpen && !isFinishing()) QuizAdManege.isQuizWaitingForStop = false;
        externalAppWatcher.onStop(isExternalAdScreen());
    }

    @Override
    protected void onDestroy() {
        externalAppWatcher.onDestroy();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (!(this instanceof HomeLaunchScreen)) HomeLaunchScreen.onOtherScreenResumed();
        if (isIntroScreen()) HomeLaunchScreen.clearIntroSnapshot(); // on screen again: an older picture is out of date
        // Home button on intro: this screen (intro one) opens the quiz in its own task, so nothing slides sideways
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_HOME_QUIZ, false)) {
            getIntent().removeExtra(EXTRA_HOME_QUIZ);
            getWindow().getDecorView().post(() -> {
                if (!isFinishing()) {
                    com.livetv.iptvonline.smartiptv.Main.adsmanege.InterstitialAdScreen.reso__FullScreenQuizAd(this, b -> { });
                }
            });
        }
        externalAppWatcher.onResume();
        updateRecents();

        // not for a quiz the ad screen opened a moment ago: a screen resuming under it is not the user coming back
        // and not before the quiz page has actually covered the app (a resume right after launching it from onCreate)
        if (QuizAdManege.isQuizOpen
                && !QuizAdManege.isQuizWaitingForStop
                && android.os.SystemClock.elapsedRealtime() - ExternalAppAdActivity.Companion.getLastStartAt() > 1500) {

            QuizAdManege.isQuizOpen = false;


                if (QuizAdManege.pendingQuizCallback != null) {

                    QuizAdManege.pendingQuizCallback
                            .onCompeteAds(true);

                }

        }
    }

    // Hide from Recent Apps only while this app is the default launcher.
    private void updateRecents() {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_HOME);
        ResolveInfo info = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        boolean isDefault = info != null && info.activityInfo != null
                && getPackageName().equals(info.activityInfo.packageName);
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (am == null) return;
        for (ActivityManager.AppTask task : am.getAppTasks()) {
            // Not default: only the task of the running screen stays in Recents.
            task.setExcludeFromRecents(isDefault || task.getTaskInfo().id != getTaskId());
        }
    }
}
