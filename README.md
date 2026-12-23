# FrameCraft

**Free, open-source (`Apache-2.0`), zero-GMS Android camera & non-destructive film-development app** with offline Draw-to-Zoom tracking, multi-provider Bring-Your-Own-Key (BYOK) AI framing, manual camera controls, pose guides, darkroom AGSL film looks, `Specs` EXIF mats, and film-strip contact sheets.

> **Status:** `v0.1.0` (MVP complete — Milestones M0–M6). Tested on `Medium_Phone_API_37.0` AVD and Infinix GT 20 Pro (108 MP Dimensity 8200 Ultimate, Android 16).

## Key Features
- **Offline Draw-to-Zoom + 60–144 fps IMU Lock-On:** Drag a box on the viewfinder to lock onto a subject using rotational homography (`K_to · C · R_rel · C · K_from⁻¹`), real sensor intrinsics, One Euro smoothing, horizon level bar, emerald lock-on crosshair, and haptic ticks — zero API key or internet required.
- **One-Shot BYOK AI Framing (`✦`):** Sends a resized, EXIF/GPS-stripped in-memory JPEG directly from device to your chosen provider — **Google AI Studio (Gemini)**, **NVIDIA Build**, **OpenRouter**, **OpenCode Go**, **OpenAI**, **Anthropic Claude**, **Groq / Together / Fireworks**, or custom **OpenAI-compatible / Ollama** endpoints. Keys are encrypted at rest with **DataStore `1.3.0` + Tink `1.24.0`** (excluded from cloud backup & D2D transfer, protected with `FLAG_SECURE`).
- **`FrameAI` Cloud *(Coming Soon)*:** Planned optional managed composition model (open-core model: free OSS base app forever, optional paid cloud convenience with zero image retention).
- **Manual Exposure Ruler Dial:** Dynamically gated on `Camera2Interop` V2 (`EV | SS | ISO | WB | MF`) — hides unsupported sensor knobs automatically.
- **Pose Guide Sheet:** 18 original procedural Compose `Canvas` silhouettes (`Standing | Sitting | Walking | Close-ups`) plus **"Copy a Photo"** reference overlay with live opacity control.
- **Non-Destructive Develop Editor (`Looks | Adjust | Effects | Frames`):** Real-time AGSL `RuntimeShader` (Android 13+), 10 original starter looks, `.cube` 3D LUT import, retro LED date stamp, `Specs` museum-mat EXIF borders, **Room `2.8.5`** recipe persistence linked to untouched private originals, and **`FRAMECRAFT 400`** 3×3 contact sheet export.

## Download & Install
- Grab the latest signed APK from [GitHub Releases](https://github.com/Shreyas-Daptare/FrameCraft/releases) (`Android 13+` / `minSdk 33`).
- Verify the APK `SHA-256` checksum listed in the release notes before installing.
- When sideloading, Android may prompt to allow **Install unknown apps** (normal for direct GitHub APKs).
- **No API key required:** Draw-to-Zoom, IMU lock-on, manual controls, pose guides, darkroom looks, `.cube` LUTs, frames, and contact sheets all work 100% offline. For optional `✦` AI Scan, add your own key in **Settings** (keys stay encrypted on-device).

## Build & Verify
Requires a JDK 17+ toolchain (Gradle targets JVM 17) and Android SDK (`compileSdk 37`, `targetSdk 36`, `minSdk 33`).

```powershell
$env:JAVA_HOME = "<path-to-jdk-17-or-jbr>"
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease
.\gradlew.bat app:dependencies --configuration releaseRuntimeClasspath | Select-String "play-services|firebase|billing|mlkit"
```

## Privacy & Licensing
- **Zero GMS / Firebase / Play Billing / Crashlytics.** See [PRIVACY.md](PRIVACY.md) for full details on local encryption, EXIF/GPS stripping, and Android OS backup exclusions.
- Licensed under [Apache-2.0](LICENSE). Third-party libraries, fonts, and asset attributions live in [NOTICE](NOTICE) and [ASSET_LICENSES.md](ASSET_LICENSES.md).
- Clean-room implementation inspired by analog darkroom ergonomics and computational photography — not affiliated with any commercial camera app, film stock, or hardware manufacturer. Third-party AI provider names are used solely for nominative identification of BYOK API endpoints.
- Bug reports & feature requests: [GitHub Issues](https://github.com/Shreyas-Daptare/FrameCraft/issues)
