# Island

A Dynamic Island for Android (built and tuned on a Galaxy S25), with a Windows laptop version to follow.

- `design/index.html`: interactive design gallery (open in a browser)
- `android/`: the Android app (v0.1)
- `windows/`: later

## What v0.1 does

| Thing | How it shows |
|---|---|
| Spotify, Apple Music, any player | Album art + equaliser; expand for progress and prev / play-pause / next |
| Zomato, Swiggy, Zepto, Blinkit orders | Live while the order notification is ongoing; compact shows "8 min" |
| Play Store downloads, any progress | Live with % |
| Calls, timers, stopwatch | Live with a ticking timer; incoming calls auto-expand |
| WhatsApp, Signal, Messages, Telegram, ChatGPT, Instagram DMs | Opens fully so the whole message is readable, then closes by itself (6–14 s by length) |
| Everything else (Instagram likes, GPay, "order delivered"…) | Short 2.5 s pop in the bar |

- **Tap** the bar to expand. **Swipe left/right** to move through everything that's live. **Swipe down** to expand, **up** to close.
- Expanded closes itself after **12 s** untouched, or on any tap outside it. Tapping the card opens the app.
- On the **lock screen** it only shows what each app allows there (private message text stays hidden).
- It sits on the camera hole of any phone (read from the display cutout), and falls back to the top centre.

## Battery design

- **No polling, no timers in the background.** The system calls the app only when a notification or a media player changes.
- **Nothing drawn when idle or with the screen off.** The overlay window is removed completely.
- Animations run only during a morph (0.45 s). The equaliser redraws at ~6 fps only while music plays on screen. Call and timer clocks use Android's own `Chronometer`.
- Outside-tap listening is on only while expanded.
- Zero third-party libraries, plain Android views, release build shrunk with R8.

## Run it on the S25

1. Install **Android Studio**, open the `android/` folder, and let it sync. It downloads Gradle, the Android SDK and the build plugin. If it offers to upgrade the plugin versions, say yes.
2. On the phone: **Settings → About phone → Software information →** tap **Build number** 7 times. Then **Developer options → USB debugging** on.
3. Plug in the phone, pick it in Studio, press **Run**.
4. Open **Island** on the phone and turn on both switches:
   - **Notification access** → Island
   - **Accessibility → Installed apps → Island**
   If Android says the setting is restricted: **Settings → Apps → Island → ⋮ → Allow restricted settings**, then try again.
5. Optional, to free the lock screen: switch off Samsung's **Now Bar** in **Settings → Lock screen and AOD**.

Unit tests: `./gradlew test` (from `android/`).

## First push

From this folder, using your own git identity:

```
git init -b main
git add .
git commit -m "Island v0.1: design gallery + Android app"
git remote add origin https://github.com/imrishi007/dynamic_island.git
git push -u origin main
```
