# new-flow-set-ad: implementation report

Project: `com.livetv.iptvonline.smartiptv` (versionCode 2 -> Remote Config parameter **`versionCodeMain2`**).
Build check: `./gradlew :app:assembleDebug` -> BUILD SUCCESSFUL. Not tested on a device.

## Flows implemented

| # | Flow | Switch |
|---|---|---|
| 1 | Settings / app from top drawer, notification panel, quick settings (also over the quiz page); intro 1-13 repeat rule | `Recent_Quiz_Show` (+ `Back_Quiz_Show` for intro repeat) |
| 2 | Recents key | `Recent_Quiz_Show` |
| 3 | Home key (intro: launcher cover + intro one opens quiz) | `Recent_Quiz_Show` |
| 4 | Back: intro one quiz, intro 2-13 back-ad sequence, launcher home page, return to Home | `Back_Quiz_Show`, back-ad keys |
| 5 | Timer ad | `Timer_Quiz_Show`, `Timer_Quiz_Time` (seconds) |
| 6 | Launcher opens on left page (LeftFragment) | none |
| 7 | Intro option / language tap ad | `intro_option_ad_show`, `Option_AD_Show_List` |

## Files added (copied from skill templates, package renamed)

- `Main/Activity/ExternalAppAdActivity.kt` (also holds `SolidQuizAdActivity`)
- `Main/Other/ExternalAppOpenWatcher.kt`, `QuizTabWatcher.kt`, `QuizTimerAd.kt`
- `Main/adsmanege/CommonAds.java`
- `res/values/no_transition_animation.xml`, `res/anim/reso_no_anim.xml`

## Files replaced with the template (project had the pre-ad version)

- `Main/Activity/BaseActivity.java` (watcher hooks, quiz-return callback, intro snapshot, no-anim)
- `Main/adsmanege/AppControllerManege.java` (Recents/Home receiver, intro tracking, return-to-Home ad, timer + tab watcher start). **OneSignal App ID restored to this project's `3efb9682-...`** (the template carried another app's ID).
- `Main/Adapters/LanguageAdapter.kt` (now takes the activity, tap runs `CommonAds.showIntroOptionAd`)
- `Main/intro/IntroOneScreen.kt`, `IntroTwoActivity.kt`, `IntroDesignThree/Four/Five/Six/Seven/Eight/Nine/TenScreen` (Back + option cards). Eleven/Twelve/Thirteen already identical to the template, left unchanged.

## Files merged by hand (snippets)

- `Main/Activity/HomeLaunchScreen.kt`: `bounceToIntroOne`, `onNewIntent`, `isExternalAdScreen`, `onResume`/`onCreate` start, intro cover + snapshot (`setIntroCover`, `refreshIntroCover`, `saveIntroSnapshot`, `introAdOnScreen`), ads before intro one, Back callback (Back_Quiz_Show on home page), `openLeftPage`, `hideSwipeHints`, `handleHomePressed` (left page), `setupViewPager` (opens on left page, no page-change ad from intro), `updateSystemBars`/`updateLeftPageBars`, `showQuiz` (no-anim, no instant apps, watcher attach), `onStop`, `onDestroy`, companion. `LanguageAdapter(this, list)`.
- `Main/adsmanege/QuizAdManege.java`: `pendingQuizCallback`, `isQuizWaitingForStop`, `reso__openOutsideIfRecents`, no-anim helpers, `InterQuizManege` rewritten, `EventQuizManege` / `AppOpenQuizManege` link branches (Recents-outside check + `QuizTabWatcher.attach`), quiz picks reuse (`reso__quizPick`), `NativeManegeView.reso__noteQuizNativeShown` call.
- `Main/adsmanege/InterstitialAdScreen.java`: `option_inter_ad_show`, `optionshowAdsSequentially` (other methods already matched).
- `Main/adsmanege/NativeManegeView.java`: `reso__Keep_Shown_Ad_Once`, `reso__Show_Same_Ad`, shown-ad bookkeeping.
- `Main/adsmanege/ManegeParameter.java`, `AppControlPreference.java`, `ManegeVariView.java`: new key names, getters/setters, JSON parsing (normal / marketing / exclude branches).
- `Main/Activity/SplashActivity.java`: `isExternalAdScreen()` returns false.

## Config changes

1. `app/build.gradle.kts`: added `implementation("androidx.browser:browser:1.8.0")` (Custom Tabs `EngagementSignalsCallback`). `versionCode = 2` / `versionName = "1.1"` were already changed (uncommitted) before this work.
2. `AndroidManifest.xml`: added `ExternalAppAdActivity` and `SolidQuizAdActivity` (`excludeFromRecents`, `singleTask`, `taskAffinity=${applicationId}.externalad`, no `screenOrientation`).
3. `res/values/themes.xml`: added `Theme.ExternalAppAd` and `Theme.ExternalAppAd.Solid` (uses existing `bg_app_screen` drawable, `bg_color`).
4. No new permission. `RecentsPolicy` and `LeftFragment` / `HomePagerAdapter` were already identical to the template.

## Firebase Remote Config

Parameter `versionCodeMain2` (JSON string). **Merge these keys into the existing JSON, do not replace it.**
Every `extra_ad` key must exist (also the `_Marketing` twins): a missing one throws in `getBoolean`/`getLong` and stops parsing.
`Option_AD_Show_List*` use `optJSONArray` (missing = no option ad).

```json
{
  "Ads_Blocker": false,
  "Coming_Soon_Screen": false,
  "Ads_Click": 0,
  "Ads_Click_Marketing": 0,
  "Ads_Back_Click": 0,
  "Ads_Back_Click_Marketing": 0,
  "AdsShowType": "admob",
  "Open_Link_in_App": false,
  "Option_AD_Show_List": ["Interstitial"],
  "Option_AD_Show_List_Marketing": ["Quiz", "Interstitial"],
  "is_quiz_Home": false,
  "is_quiz_Home_Marketing": false,
  "is_quiz_Inter_Priority": false,
  "quiz_Inter_Priority_count": 2,
  "is_quiz_Both_Priority": false,
  "is_quiz_Both_Priority_Marketing": false,
  "is_multi_types_ads_Priority": false,
  "is_multi_types_ads_Priority_Marketing": false,
  "multi_types_ads_show": ["Quiz", "Interstitial"],
  "multi_types_ads_show_Marketing": ["Quiz", "Interstitial"],
  "click_manage": {
    "Quiz_Ads_Back_Click": 0,
    "Quiz_Ads_Back_Click_Marketing": 0,
    "App_Open_Ads_Back_Click": 0,
    "App_Open_Ads_Back_Click_Marketing": 0,
    "Interstitial_Ads_Back_Click": 0,
    "Interstitial_Ads_Back_Click_Marketing": 0,
    "Native_Ads_Back_Click": 0,
    "Native_Ads_Back_Click_Marketing": 0
  },
  "extra_ad": {
    "Recent_Quiz_Show": true,
    "Recent_Quiz_Show_Marketing": true,
    "Back_Quiz_Show": true,
    "Back_Quiz_Show_Marketing": true,
    "intro_option_ad_show": true,
    "intro_option_ad_show_Marketing": true,
    "Timer_Quiz_Show": true,
    "Timer_Quiz_Show_Marketing": true,
    "Timer_Quiz_Time": 60,
    "Timer_Quiz_Time_Marketing": 60
  },
  "quiz_ads_structure": {
    "Is_Quiz": true,
    "Is_Marketing_Quiz": true,
    "Is_Quiz_Web_Interstitial_Show": true
  },
  "app_proxy_structure": {
    "Quiz_link_list": ["https://example.com/quiz"],
    "Quiz_link_list_exclude": ["https://example.com/quiz"],
    "app_pro_xy_Quiz_ClickEvent": 0,
    "app_pro_xy_Quiz_Exclude_ClickEvent": 0
  },
  "quiz_ads_design": {
    "Quiz_interstitial_title": ["A", "B", "C"],
    "Quiz_interstitial_description": ["a", "b", "c"]
  }
}
```

The values above are **test values** (every trigger shows an ad). Use your real quiz links and counters in production.
`click_manage` also needs `Quiz_Ads_Click`, `App_Open_Ads_Click`, `Interstitial_Ads_Click`, `Native_Ads_Click` (+ `_Marketing`); the project already reads them.

### Key table

| Key | Type | Test | Used by |
|---|---|---|---|
| `extra_ad.Recent_Quiz_Show` (+`_Marketing`) | bool | true | flows 1, 2, 3, return to Home; off = Home on intro stays on the screen |
| `extra_ad.Back_Quiz_Show` (+`_Marketing`) | bool | true | flow 4 (intro one, launcher home page), intro repeat of flow 1 |
| `extra_ad.Timer_Quiz_Show` (+`_Marketing`) | bool | true | flow 5 |
| `extra_ad.Timer_Quiz_Time` (+`_Marketing`) | int seconds | 60 | flow 5, `<= 0` = off |
| `extra_ad.intro_option_ad_show` (+`_Marketing`) | bool | true | flow 7 master switch |
| `Option_AD_Show_List` (+`_Marketing`) | string[] | ["Interstitial"] | flow 7: `Quiz`, `Appopen`, `Interstitial`, `Native`; `[]` = none |
| `Ads_Blocker` | bool | false | true = no ads in every flow |
| `Ads_Click` / `Ads_Click_Marketing` | int | 0 | quiz shows on the (N+1)th call (shared counter) |
| `quiz_ads_structure.Is_Quiz` / `Is_Marketing_Quiz` | bool | true | must be true or no quiz shows |
| `quiz_ads_structure.Is_Quiz_Web_Interstitial_Show` | bool | true | true = browser link, false = in-app dialog |
| `Open_Link_in_App` | bool | false | Custom Tab VIEW intent vs CustomTabsIntent |
| `app_proxy_structure.Quiz_link_list` / `_exclude` | string[] | 1 link | must not be empty |
| `app_proxy_structure.app_pro_xy_Quiz_ClickEvent` / `_Exclude_ClickEvent` | int | 0 | link opens on the (N+1)th quiz call |
| `is_quiz_Home`, `is_multi_types_ads_Priority`, `multi_types_ads_show`, `click_manage.*_Back_Click`, `is_quiz_Both_Priority`, `Ads_Back_Click` | | | back-ad sequence on intro 2-13 |
| `AdsShowType` | string | "admob" | AdMob branches (option `Interstitial` needs it) |

Quick switch-off (plain and `_Marketing`): `Recent_Quiz_Show` false = no panel / Recents / Home ads; `Back_Quiz_Show` false = no back quiz; `Timer_Quiz_Show` false (or `Timer_Quiz_Time` 0) = no timer ad; `intro_option_ad_show` false = no option ad; `Ads_Blocker` true = nothing.

Stored in SharedPreferences `advancediptv__livetv`? Use the project's own pref file name (unchanged, `AppControlPreference.manegePrefUtils()`).

## Not done / things to check

- `PermissionActivity.finishBehindLauncher(this)` (called from the skill's `onNewIntent` snippet) is not in the skill templates and does not exist here: skipped.
- `MainFragment.kt` and `AppAdapter.kt` still open the quiz link with their own Custom Tab code (not touched; they are in-app ad paths, not one of the 7 flows).
- Not tested on a device. Test steps: install, finish onboarding, set as default Home, press Home once, then `adb logcat -s ExternalAppAd`.
- Existing list parsing (`multi_types_ads_show` etc.) is not cleared between parses (pre-existing behaviour); only the new option lists are cleared.
- Policy risk: Google Play prohibits ads outside the app and ads that interfere with Home / Recents / Back; the timer ad most of all. This can get the app removed. Use the switches above to turn flows off remotely.
