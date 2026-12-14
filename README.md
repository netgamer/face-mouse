<div align="center">

<img src="docs/assets/face-mouse-v4-icon.png" width="112" alt="Face Mouse icon">

# Face Mouse

**A hands-free Android cursor you drive with your head — and click with your mouth.**

[![CI](https://github.com/netgamer/face-mouse/actions/workflows/ci.yml/badge.svg)](https://github.com/netgamer/face-mouse/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/netgamer/face-mouse?color=12B886)](https://github.com/netgamer/face-mouse/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-12B886.svg)](LICENSE)
[![Min SDK](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)](#requirements)
[![No internet permission](https://img.shields.io/badge/permissions-zero%20internet-12B886.svg)](#privacy-100-on-device)
[![Website](https://img.shields.io/badge/website-netgamer.github.io%2Fface--mouse-191F28.svg)](https://netgamer.github.io/face-mouse/)

[**Website**](https://netgamer.github.io/face-mouse/) · [**Download APK**](https://github.com/netgamer/face-mouse/releases/latest) · [**한국어 README**](README.ko.md)

</div>

---

Face Mouse turns an ordinary Android phone into an input device for people who cannot use their hands. Prop the phone up on a stand, and the front camera reads your head rotation to move a cursor around the screen. Tilt your head to aim, then **open and close your mouth** to click at that spot. The cursor and a small control panel float **on top of other apps** through an accessibility service, so it works in a browser, a messenger, a video player — anything.

Everything runs on the device. The ML Kit face model ships inside the APK, and the app declares **no `INTERNET` permission at all**.

## Screenshots

| Home | Test pad | Settings | Cursor over other apps |
|:---:|:---:|:---:|:---:|
| <img src="docs/assets/face-mouse-v4-home.png" width="200"> | <img src="docs/assets/face-mouse-v4-test.png" width="200"> | <img src="docs/assets/face-mouse-v4-settings.png" width="200"> | <img src="docs/assets/face-mouse-v4-overlay.png" width="200"> |
| Hero power toggle, permission bento, live mouth ratio | Live cursor pad with angles and click count | Cursor speed, smoothing, mouth sensitivity, mirror axes | Floating cursor + panel above a video app |

## Features

| | |
|---|---|
| **Head-tracked cursor** | ML Kit face contours + Euler angles from the front camera drive a normalized cursor (`0..1`), drawn as a white disc with a teal double ring and a reticle. |
| **Mouth-gesture click** | Open your mouth ≥ 100 ms and close it — that is one tap at the cursor position, dispatched with `dispatchGesture()`. No eye-blink false clicks. |
| **Works above every app** | An `AccessibilityService` with `TYPE_ACCESSIBILITY_OVERLAY` and `canPerformGestures="true"` draws the cursor and injects touches; `canRetrieveWindowContent="false"`, so screen content is never read. |
| **Survives leaving the app** | A `ForegroundService` of type `camera` keeps tracking while you use other apps (required on Android 14+). |
| **Rock-steady cursor** | Three-stage `CursorPipeline` (median → One-Euro → hysteresis dead zone) keeps the cursor **pixel-still when you hold your head steady**, and still follows a deliberate head turn within ~0.2 s. |
| **In-app test pad** | A live cursor pad plus angle, mouth-ratio, threshold and click-count tiles, so you can verify tracking and tune sensitivity without enabling accessibility. |
| **Auto zero-point** | The first 8 frames are averaged as your neutral pose; the **Zero** button in the floating panel re-centers instantly. |
| **Tunable** | Cursor speed, smoothing (0.08–3.0 Hz cutoff), mouth threshold (0.05–0.14), mirror X / flip Y, reset to defaults. |
| **Zero network** | Bundled face model, no `INTERNET` / `ACCESS_NETWORK_STATE` permission (removed from the merged manifest), camera frames never leave the device. |

## How it works

### Cursor: `CursorPipeline`

```mermaid
flowchart LR
    A["Front camera<br/>CameraX 960×720"] --> B["ML Kit face detection<br/>CONTOUR_MODE_ALL<br/>Euler Y / X"]
    B --> C["Median filter<br/>5 frames"]
    C --> D["Zero-point calibration<br/>auto 8 frames / manual"]
    D --> E["One-Euro filter<br/>minCutoff 0.30 Hz<br/>beta 7.0"]
    E --> F{"Hysteresis dead zone<br/>start 1.2% · stop 0.6%"}
    F -->|"head steady"| G["Cursor frozen<br/>0 px movement"]
    F -->|"deliberate turn"| H["Cursor 0..1<br/>→ screen px"]
    H --> I["Accessibility overlay<br/>+ dispatchGesture()"]
```

| Stage | What it removes | Key numbers |
|---|---|---|
| **1. Median filter** | One-frame spikes from detection jitter | window of 5 frames, per axis |
| **2. One-Euro filter** (Casiez et al., 2012) | Tremor while still, lag while moving | `cutoff = minCutoff + beta·\|speed\|`, `minCutoff = 0.30 Hz`, `beta = 7.0`, derivative cutoff 1 Hz |
| **3. Hysteresis dead zone** | Sub-pixel drift and boundary chatter | start moving at 1.2% of the screen, stop within 0.6% — asymmetric on purpose |

Because the dead zone is hysteretic, a head held still produces **literally zero cursor movement** (asserted by a 300-frame unit test with ±0.5° noise and 2.5° spikes), while a 0.2 s deliberate turn is tracked.

### Click: `MouthClickDetector`

`MouthOpenCalculator` takes the ML Kit mouth contour, compares the vertical gap between the middle three points of `UPPER_LIP_BOTTOM` and `LOWER_LIP_TOP`, and divides by the face bounding-box height → `mouthOpenRatio`. Mouth corners (which swing wildly when the head turns) are ignored, and a median of three points absorbs a single bad landmark.

The click is a small state machine with hysteresis and a cooldown:

| Step | Condition | Result |
|---|---|---|
| **Armed** | `ratio < 0.035` for 3 consecutive frames | detection starts (no click can happen before this) |
| **Opened** | `ratio ≥ 0.075` held ≥ 100 ms **and** ≥ 2 frames | open accepted |
| **Closed** | from open, `ratio < 0.045` | **one click** + 700 ms cooldown |
| Too short | < 100 ms (includes single-frame spikes) | ignored, back to arming |
| Too long | > 2000 ms (yawn / distraction) | ignored, back to arming |
| No contour | `ratio` invalid | frame skipped; reset if it lasts > 1 s |
| Face lost | detection dropout | judgement reset, cursor frozen |

The close threshold (0.045) sits below the open threshold (0.075) so a value hovering at the boundary cannot produce two clicks.

## Privacy: 100% on-device

* The ML Kit `face-detection` artifact (bundled, **not** the `play-services` variant) carries the model inside the APK — no model download, no first-run network call.
* `AndroidManifest.xml` explicitly **removes** `INTERNET` and `ACCESS_NETWORK_STATE` that the library would otherwise merge in:

  ```xml
  <uses-permission android:name="android.permission.INTERNET" tools:node="remove" />
  <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" tools:node="remove" />
  ```

  You can check it yourself with `aapt2 dump badging app-release.apk` — no `uses-permission: android.permission.INTERNET`.
* The accessibility service is declared with `canRetrieveWindowContent="false"`: it can draw and tap, but it cannot read what is on your screen.

| Permission | Why |
|---|---|
| `CAMERA` | read head pose and mouth from the front camera |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CAMERA` | keep tracking while you are in another app (Android 14+) |
| `POST_NOTIFICATIONS` | the ongoing “tracking” notification (Android 13+) |
| Accessibility service | draw the cursor on top of other apps and perform the tap |

## Requirements

* Android 8.0 (API 26) or newer, with a front camera.
* The screen stays in portrait; a stand or a propped-up phone is assumed.
* Release APK is ~39 MB (the face model is inside it).

## Install

1. Download `face-mouse-v1.0.3.apk` from [Releases](https://github.com/netgamer/face-mouse/releases/latest).
2. Allow installing from this source when Android asks, then open the app.
3. On the **Home** tab, tap the **Camera** card and allow the camera, then tap the **Accessibility** card and enable **Face Mouse**.
4. Press the big power toggle. Hold your head in a comfortable pose — that becomes the zero point.
5. Move your head to steer, and open-then-close your mouth to click. The **Test** tab shows the live ratio and click count.

The floating panel shows **Zero**, **Pause/Resume** and **Stop**.

## Build from source

```bash
git clone https://github.com/netgamer/face-mouse.git
cd face-mouse
./build-apk.sh            # unit tests, then a debug APK
./build-apk.sh test       # JVM unit tests only
./gradlew :assembleRelease  # unsigned release APK
```

Requirements: **JDK 17** and the **Android SDK** with platform 36 (`ANDROID_HOME` or `sdk.dir` in `local.properties`). Gradle 8.13 comes from the wrapper; AGP 8.13.2 and the dependencies are fetched by Gradle.

Release signing is never stored in this repository. To build a signed release, point at your own keystore:

```bash
export FACE_MOUSE_KEYSTORE=/absolute/path/release.jks
export FACE_MOUSE_STORE_PASSWORD=…
export FACE_MOUSE_KEY_ALIAS=…
export FACE_MOUSE_KEY_PASSWORD=…
./gradlew :assembleRelease
```

The same values can be passed as Gradle properties (`-PfaceMouse.keystore=…`) or kept in `local.properties`. Without them the release APK is built unsigned and the build still succeeds.

## Project structure

This repository is a single-module Android project where the **root project is the app module** (see `sourceSets` in `build.gradle.kts`).

```
app/src/main/java/com/netgamer/facemouse/
  MainActivity.java                  Home / Test / Settings tabs
  CameraTrackerService.java          CameraX + ML Kit tracking + mouth judgement (foreground service)
  FaceMouseAccessibilityService.java Overlay cursor and floating panel, gesture dispatch
  CursorOverlayView.java             Cursor and click-ripple rendering
  TestPadView.java                   In-app test pad
  FaceMouseState.java                Shared zero point, smoothing, cursor, mouth ratio
  FaceMouseBus.java                  In-process event bus
  TrackingSnapshot.java              Per-frame result (angles, mouth ratio, face size)
  Prefs.java                         Persisted settings
  ui/PowerToggleView.java            Hero power toggle
  ui/MeterView.java                  Mouth-ratio gauge with threshold tick
  ui/ToggleSwitchView.java           Mirror / flip switches
  core/                              Pure Java, unit-tested on the JVM
    CursorPipeline.java              median → zero point → One-Euro → hysteresis dead zone
    MedianFilter.java                5-frame median pre-filter
    OneEuroFilter.java               Speed-adaptive low-pass filter
    HeadCursorMapper.java            Euler angles → cursor, zero point, clamping
    MouthOpenCalculator.java         Contours → mouthOpenRatio
    MouthClickDetector.java          Arming → open → close state machine
    CursorSettings.java              Settings value object
    SmoothingFilter.java             EMA helper + clamp utilities
app/src/test/java/…                  99 JVM unit tests (core logic + Robolectric UI renders)
docs/                                GitHub Pages landing page (served at /face-mouse/)
```

## Testing

**99 JVM tests, 0 failures**, run by CI on every push and pull request:

* Filters: median spike rejection, One-Euro stillness/speed behaviour, frame-time guards.
* Pipeline: 300 frames of ±0.5° noise plus 2.5° spikes → **cursor never moves**; a deliberate 0.2 s turn is followed; zero point, clamping, duplicate frames.
* Mouth ratio: closed/open, distance independence, mouth corners ignored, single bad landmark, missing points, zero face height, inverted contour.
* Click detector: arming, 150 ms open → close = exactly one click, single-frame and 66 ms flicks ignored, 2.5 s yawn ignored, cooldown, hysteresis band, threshold limits, stale contours, face loss, three clicks in a row.
* Robolectric renders the Home/Test/Settings screens, the overlay and the launcher icon to PNGs (`build/preview/`) so layout regressions are visible without a device.

```bash
./gradlew :testDebugUnitTest
```

## Known limitations

* Built and validated with Robolectric renders and an emulator-free test suite; the mouth ratio range of a real face varies with camera distance — that is exactly why the Test tab shows live numbers and the threshold is adjustable (0.05–0.14).
* `PERFORMANCE_MODE_ACCURATE` is used because ML Kit does not report head Euler angles in the `FAST` + `CONTOUR_MODE_ALL` + `LANDMARK_MODE_NONE` + `CLASSIFICATION_MODE_NONE` combination. Switching to `FAST` requires enabling `LANDMARK_MODE_ALL` as well.
* No extra gestures (winks, double blinks); portrait orientation only.
* The UI strings are currently Korean; English strings are on the roadmap.

## Contributing

Issues and pull requests are welcome — especially reports from real devices with the mouth-ratio numbers the Test tab shows. See [CONTRIBUTING.md](CONTRIBUTING.md) and [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).

## License

[MIT](LICENSE) © 2026 netgamer
