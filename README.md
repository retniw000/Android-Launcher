# Android Launcher

A small, fast home-screen launcher for Android 8.0+ (Kotlin + Jetpack Compose).

![min sdk](https://img.shields.io/badge/minSdk-26-green) ![build](https://github.com/retniw000/Android-Launcher/actions/workflows/build.yml/badge.svg)

## Features

- **Frosted glass look** — the drawer, settings and widget picker blur your wallpaper for real on
  Android 12+. The dock and clock card use frosted glass tinted to match your wallpaper.
- **Clock card** — time, date, battery, and **now playing** (song, album art, previous/play/next).
  Tap the time for alarms, the date for your calendar, the song to open the player.
- **Swipeable home pages** — 4-column app grid plus a 5-app dock (pre-filled on first run).
- **Widgets** — long-press empty space → *Add widget*. Long-press a widget to make it taller or
  shorter, move it, or remove it.
- **App drawer** — swipe up. Search matches name prefixes, words and initials (`gm` → Google Maps).
  Use the **A–Z scrubber** on the right to jump to a letter.
- **Icon packs** — any pack made for Nova, Lawnchair or ADW (settings → Icon pack).
- **Hide apps** — long-press an app in the drawer → *Hide*. Unhide from settings.
- **Gestures**
  | Gesture | Action |
  |---|---|
  | Swipe up | Open the app drawer |
  | Swipe left / right | Change home page |
  | Swipe down | Pull down notifications |
  | Double-tap empty space | Lock the screen (optional) |
  | Long-press empty space | Settings, add widget, wallpaper |
  | Long-press an app or widget | Move, resize, hide, app info, uninstall |

**Permissions are optional:** notification access only lets the launcher read the active media
session for *now playing* (it never reads your notifications). Accessibility is used only for
double-tap to lock.

## Install

1. Download the newest `Launcher-v*.apk` from [Releases](../../releases).
2. Open it on your phone and allow installs from that app if Android asks.
3. Press **Home** and choose **Launcher → Always**
   (or *Settings → Apps → Default apps → Home app*).

Double-tap to lock uses an accessibility service that does nothing except call Android's
lock action, so fingerprint/face unlock keeps working (a device-admin lock would force a PIN).
Turn it on in launcher settings; Android will ask you to enable **Launcher** under Accessibility.

## Why it's light

- **Release builds go through R8** (code + resource shrinking) and ship only English resources.
- **Baseline profiles are installed** on sideloaded APKs (`profileinstaller`), so Compose and the
  launcher run AOT-compiled from the first launch instead of interpreted.
- **No polling.** App changes come from `LauncherApps.Callback`; the clock updates on the system's
  once-a-minute `TIME_TICK`; battery on `BATTERY_CHANGED` — and both are only registered
  while the home screen is visible.
- **Icons are decoded once** at the exact size they are drawn, on a 2-thread background
  dispatcher, into a memory-bounded LRU cache, and pre-warmed so the drawer opens fully drawn.
- **Search allocates nothing per keystroke** — lowercase labels, words and initials are computed
  once per app.
- The home grid is a plain non-scrolling layout; only the drawer uses a lazy grid with stable keys.
- Blur is animated outside of Compose (no recomposition per frame), and glass panels are flat
  draws with no offscreen layers.
- Widgets get size updates only when their size actually changes; widget previews in the picker
  are decoded lazily as you scroll.
- Now playing and battery are callback-driven and stop listening while an app is open.
- No images, fonts, analytics, network permission or third-party libraries beyond AndroidX.

## Stable signing (recommended)

Without a key, CI signs with a throwaway debug key, so each new build has to be installed after
uninstalling the previous one. To upgrade in place, add these repository secrets
(*Settings → Secrets and variables → Actions*):

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | `base64 -w0 release.jks` |
| `KEYSTORE_PASSWORD` | keystore password |
| `KEY_ALIAS` | key alias |
| `KEY_PASSWORD` | key password |

Create a key with:

```sh
keytool -genkeypair -v -keystore release.jks -alias launcher -keyalg RSA -keysize 4096 -validity 10000
```

## Build locally

Requires JDK 17 and the Android SDK (API 34).

```sh
gradle assembleRelease      # or open the folder in Android Studio
```

The APK lands in `app/build/outputs/apk/release/`.
