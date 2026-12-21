# The swipe-left page in Lawnchair

Planner draws the page left of the home screen using the same overlay protocol Google's feed uses.
Tested with Lawnchair 15 Beta 3 (`v15.0.0-beta3.0`) on an Android 15 emulator, 2026-12-21.

## Setting it up on the phone

1. Install Lawnchair and make it your home app.
2. Lawnchair settings, Home screen, Feed: turn on **Show feed**.
3. Lawnchair only lists feeds it knows, so unlock its debug menu: open the app drawer and type
   `/lawnchairdebug` straight into the drawer search (typing it again turns it off). You land back on
   the home screen. A **wrench icon** now appears at the top of Lawnchair settings.
4. Tap the wrench and turn on **pref_ignoreFeedWhitelist**.
5. Home screen, Feed provider: choose **Planner**.
6. In Planner: Settings, Swipe-left page and widgets, **Open Planner from this page**, then allow
   **Display over other apps** for Planner. Android 11+ shows a list of apps; pick Planner.
   Without this the page still works, but tapping a card shows how to allow it instead of opening.

After Planner is updated, go to any app and back home once so Lawnchair reconnects.

## How it works

- `FeedService` is exported with the action `com.android.launcher3.WINDOW_OVERLAY` and a `<data
  android:scheme="app"/>` filter. Lawnchair binds with `app://<launcher package>:<launcher uid>?v=7&cv=9`.
  `onBind` checks the uid really belongs to that package; every call checks the calling uid.
- The AIDL files under `app/src/main/aidl/com/google/android/libraries/launcherclient/` keep the exact
  method order Lawnchair uses. Both `windowAttached` and `windowAttached2` are handled.
- The page is a window of type `TYPE_DRAWN_APPLICATION` on Lawnchair's window token. While hidden it
  is fully transparent and not touchable. Scroll progress (0 to 1) is reported continuously with
  `overlayScrollChanged`; status `1 | 8 | 16` after attach.
- Verified on the emulator: the window is owned by Planner's uid on Lawnchair's token while Lawnchair
  stays the resumed activity; swiping back closes it; cards open the matching screen.

## Why "Display over other apps" is needed

Android counts an app as visible for starting activities only through its own activities or
system-type windows (`WindowState.onSurfaceShownChanged`, types >= `FIRST_SYSTEM_WINDOW`). The page
is an application window on Lawnchair's token, so a tap that calls `startActivity` is refused as a
"background activity launch" (logged as `BAL_BLOCK`). A PendingIntent that opts in to background
starts as both creator and sender (what Neo Feed does) was also blocked on Android 15. Holding
`SYSTEM_ALERT_WINDOW` is the exemption a normal app can have (`BAL_ALLOW_SAW_PERMISSION`), confirmed
on the emulator. `tools/ui_lint.py` fails the build if the permission or the check in `open()` is
removed.

## Sources

- Lawnchair: `lawnchair/src/app/lawnchair/allapps/AllAppsSearchInput.kt` (the debug code),
  `PreferencesDashboard.kt` (the wrench), the feed whitelist preference.
- AOSP `BackgroundActivityStartController.java` and `WindowState.java` (frameworks/base).
- Neo Feed (NeoApplications/Neo-Feed), `utils/extensions/Context.kt`, for the PendingIntent attempt.
