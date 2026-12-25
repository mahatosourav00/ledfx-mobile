# LedFx Mobile

**Music-reactive LED light shows, made on your Android phone.**

LedFx Mobile listens to music, either through the microphone or from apps playing on the phone
(Spotify, YouTube, …). It turns the sound into real-time effects and streams them over Wi‑Fi to
[WLED](https://kno.wled.ge/) LED controllers at 60 frames per second. It's a native Android app
inspired by [LedFx](https://github.com/LedFx/LedFx). It brings LedFx's effects, settings and
presets to the phone, so you don't need a PC running in the background.

> Unofficial project. It isn't affiliated with or endorsed by the LedFx team.

## Features

- **41 effects.** All 39 of LedFx's strip (1D) effects are ported from its source, plus Ripples and Sparkle:
  | Category | Effects |
  |---|---|
  | Classic | Energy, Spectrum, Wavelength, Scroll, Scroll+, Power, Magnitude, Pitch Spectrum, Blade Power+, Rain, Strobe, Scan, Scan and Flare, Scan Multi, Spotlight |
  | Beat synced | Bar, Multicolor Bar, BPM Strobe |
  | Atmospheric | Fire, Block Reflections, Crawler, Energy 2, Glitch, Lava lamp, Marching, Melt, Melt and Sparkle, Water |
  | Simple | Filter, Hierarchy, VU Meter |
  | Bands | Bands, Bands Matrix, Blocks, Equalizer |
  | No audio | Gradient, Fade, Rainbow, Single Color, Random Flash |
  | Extras | Ripples, Sparkle |
- **LedFx settings for every effect.** Each effect has the same options, defaults and ranges as
  LedFx, plus blur, mirror, reverse and gradient roll. Each effect remembers its own settings.
- **98 LedFx presets** built in. You can also save your own.
- **Colours:** LedFx's 13 gradients (Dancefloor, Plasma, Borealis, Winamp, …), 8 extra palettes,
  and a colour picker.
- **Audio engine:** 32-band spectrum, bass/mid/high levels, kick and onset detection, a tempo
  tracker for beat-synced effects, and pitch detection.
- **WLED:** found automatically on your Wi‑Fi (mDNS), or added by IP address. Pixels are sent over
  DDP, and long strips are split across packets.
- **No router needed:** the app can join a light's own Wi‑Fi (`WLED-AP`) by itself, so other apps
  keep using mobile data. Works with standard WLED on ESP8266 and ESP32, one light at a time.
- **The WLED web page opens inside the app.** Streaming to that device pauses while you're on the
  page, so you can change WLED settings.
- **Brightness:** a master slider for all lights, and a slider on each device.
- **Virtual strips** preview any effect on the phone screen without LED hardware.
- **Floating controls (optional):** a small bubble over other apps such as YouTube, so you can change
  effects, presets and brightness without leaving the video. Turn it on in the Audio tab; it tucks
  itself into an edge arrow when idle.
- **Updates:** the app checks GitHub Releases for a newer version and can download and install it.
- **Background mode:** runs as a foreground service with the screen off, with a Stop button in
  the notification.

## Install

1. Download the latest `LedFxMobile-*.apk` from **[Releases](../../releases/latest)**.
2. Open it on your phone and allow installing from this source when Android asks.
3. Requires **Android 10 or newer**.

### Install warnings

Android may warn you when you install the APK. LedFx Mobile is distributed here on GitHub, not through
Google Play, so your phone may not have seen it before.

- **"File might be harmful"** (when downloading): browsers show this for APK files.
- **"Install unknown apps"**: allow it for the browser or file manager you're opening the APK with.
- **Play Protect "App scan recommended"**: you can send the app to Google for a scan and then install it.

**Check that the APK is genuine.** Releases are signed with this certificate:

```
SHA-256: a9476072bbd4e9014df8734f130bf79c90d5224447329b21af243c72cce4ae7a
```

To check a downloaded file, run `apksigner verify --print-certs LedFxMobile-*.apk` (part of the Android
SDK build tools). If the fingerprint is different, don't install it.

**What the app asks for, and why:**

| Permission | Used for |
|---|---|
| Microphone, screen/audio capture | Making effects react to music |
| Display over other apps | The optional floating controls |
| Install unknown apps | The optional in-app updater |
| Precise location | Only **Find nearby Wi-Fi**; Android ties Wi-Fi names to location |

## Quick start

1. Open the app and tap **Start**, pick **Phone audio** or **Microphone**, then allow what Android asks for.
   While it runs, the Lights tab shows which one is in use, with a **Change** button.
   The engine is off when you open the app; it runs only after you tap **Start**.
2. On the **Lights** tab, add a device to get started.
3. Tap **Add device** to find WLED controllers on the same Wi‑Fi, or enter an IP address.
   No router? Use **Connect directly** in the same place and approve Android's connection prompt.
   **Find nearby Wi-Fi** lists the names in range if you don't remember the light's (needs Location).
4. Tap a device to pick an **effect**, try its **presets**, choose **colours**, and adjust its
   **settings**.
5. **Phone audio** reacts to music playing on the phone; Android asks for permission each time you start.
   The **Audio** tab shows the live spectrum. **Reactivity** sets how punchy the lights are, and
   **Advanced** holds the level below which sound counts as silence. With the
   microphone, turn on **Manual sensitivity** if background noise makes the lights react.

> Some apps block audio capture, for example certain DRM-protected streaming apps. Use the
> microphone for those.

## Building

You need Android Studio, or JDK 17+ and the Android SDK (platform 35).

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # engine and effect tests
```

### Debugging on a phone

Enable Developer options and USB debugging on the phone, connect it, then:

```bash
adb devices                      # the phone should be listed as "device"
./gradlew installDebug           # build and install the debug APK
adb logcat -s WledWeb            # WLED webview console messages and HTTP errors
```

`local.properties` (git-ignored) must point `sdk.dir` at your Android SDK; Android Studio creates it on first open.

Release builds are signed when a `keystore.properties` file exists in the project root
(it's ignored by git):
```properties
storeFile=/path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## How it works

```
Mic / phone audio ─► AudioCapture ─► AudioAnalyzer (FFT, bands, beats, tempo, pitch)
                                            │  60 fps
                                            ▼
                        LightEngine ─► effect per device ─► blur / mirror / flip / brightness
                                            │                          │
                                     on-screen previews        DDP over UDP ─► WLED
```

| Path | Contents |
|---|---|
| `app/src/main/java/.../audio` | Audio capture, FFT and the analyser |
| `.../effects` | Effect catalogue, implementations, settings framework, palettes, presets |
| `.../engine` | Render loop, devices, presets and persistence |
| `.../net` | DDP sender, WLED discovery and JSON API |
| `.../service` | Foreground service and the phone-audio permission screen |
| `.../ui` | Jetpack Compose screens |
| `tools/convert_ledfx_presets.py` | Regenerates `LedFxPresets.kt` from LedFx's `presets.py` |

To add an effect, write a class in one of the `effects/Effects*.kt` files and register an
`EffectInfo` (name, category, settings) in `Effects.all`. The settings screen is built from that
entry automatically.

## Roadmap

- LedFx 2D matrix effects (Flame, Plasma, Digital Rain, GIFs, …) with an LED panel layout
- More output protocols (E1.31/sACN, Art-Net)
- Scenes across several devices

## Credits and licence

Effects, setting names and built-in presets are adapted from
[LedFx](https://github.com/LedFx/LedFx) (GPL-3.0) by the LedFx developers. This project is
therefore licensed under the **GNU General Public License v3.0**; see [LICENSE](LICENSE).
