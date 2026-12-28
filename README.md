# Zel Cursor

Zel Cursor is an Android TV **accessibility-service based virtual mouse cursor**. You pick the apps
(e.g. YouTube) that should get a cursor; whenever one of them is in the foreground, Zel Cursor draws
a mouse pointer on top of it and lets you drive it with the TV remote.

It is an `AccessibilityService` (not a plain overlay app) because only an accessibility service can
filter key events, draw `TYPE_ACCESSIBILITY_OVERLAY` windows, inspect other apps' window nodes and
dispatch gestures over them.

## How it works

- A master switch enables/disables the whole thing. Disabling it hides the overlay and stops all key handling immediately.
- When a selected target app comes to the foreground the cursor overlay is shown. When you switch to any other app it is hidden and **all keys pass through untouched**.
- Keys are only consumed while the overlay is actually visible, so the remote never feels dead.
- OK clicks the clickable accessibility node under the cursor, falling back to a tap gesture.
- Holding OK for 5 seconds toggles **Scroll Mode**, where the D-pad scrolls the scrollable view under the cursor (or swipes the screen if none is found).

## Build

```
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The GitHub Actions workflow
(`.github/workflows/build-debug-apk.yml`) builds it on every push and uploads it as the
`zel-cursor-debug-apk` artifact.

## Install via ADB

```
adb connect <TV_IP>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## On-TV setup

1. Open **Zel Cursor**.
2. Turn on the master switch (**Enable Zel Cursor**).
3. Check the target apps you want the cursor in.
4. Select **Open Accessibility Settings**.
5. Enable the **Zel Cursor** accessibility service.
6. Open a target app – the cursor appears.

## Controls

| Action | Result |
| --- | --- |
| D-pad Up/Down/Left/Right | Move the cursor (accelerates the longer you hold) |
| OK / D-pad Center | Click under the cursor |
| Hold OK for 5 seconds | Toggle Scroll Mode on/off |
| D-pad (in Scroll Mode) | Scroll the content under the cursor quickly |
| BACK / EXIT (in Scroll Mode) | Leave Scroll Mode, back to normal cursor mode |
| BACK / EXIT (normal mode) | Passed through to the app |

## Recovery if the remote gets stuck

```
adb shell settings put secure enabled_accessibility_services ""
adb shell settings put secure accessibility_enabled 0
adb shell am force-stop com.zel.cursor
```

## Note

Accessibility-overlay cursor apps like this are **side-loaded**; they are not Play Store apps.
