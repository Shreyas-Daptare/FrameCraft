<div align="center">

<p>
  <img src="assets/readme/hero-dark.png" alt="FrameCraft — the open-source Android camera you actually own" width="100%">
</p>

<a href="https://github.com/Shreyas-Daptare/FrameCraft/stargazers"><img src="https://img.shields.io/github/stars/Shreyas-Daptare/FrameCraft?logo=github&logoColor=white&label=stars&style=flat-square&labelColor=0D0D12&color=67A7E5" alt="Stars"></a>
<a href="https://github.com/Shreyas-Daptare/FrameCraft/releases/latest"><img src="https://img.shields.io/github/v/release/Shreyas-Daptare/FrameCraft?label=release&style=flat-square&labelColor=0D0D12&color=67A7E5" alt="Latest Release"></a>
<a href="https://github.com/Shreyas-Daptare/FrameCraft/releases"><img src="https://img.shields.io/github/downloads/Shreyas-Daptare/FrameCraft/total?label=downloads&style=flat-square&labelColor=0D0D12&color=67A7E5" alt="Downloads"></a>
<a href="https://github.com/Shreyas-Daptare/FrameCraft/actions/workflows/release.yml"><img src="https://img.shields.io/github/actions/workflow/status/Shreyas-Daptare/FrameCraft/release.yml?label=release%20build&style=flat-square&labelColor=0D0D12&color=67A7E5" alt="Release Build"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache--2.0-67A7E5?style=flat-square&labelColor=0D0D12" alt="Apache-2.0 License"></a>
<a href="PRIVACY.md"><img src="https://img.shields.io/badge/GMS-zero-34D399?style=flat-square&labelColor=0D0D12" alt="Zero GMS"></a>

<br>

<a href="https://github.com/Shreyas-Daptare/FrameCraft/releases/latest"><img src="https://img.shields.io/badge/Download%20APK-Android%2013%2B-67A7E5?style=for-the-badge&logo=android&logoColor=0D0D12&labelColor=F5F5F7" alt="Download Android APK"></a>

<br>

[Why FrameCraft](#why-framecraft) · [Features](#features) · [Install](#install) · [AI Providers](#byok-ai-framing-optional) · [Privacy](#privacy--security) · [Build](#build-from-source)

</div>

## Why FrameCraft

Most modern camera apps lock basic framing tools, manual dials, or film looks behind weekly subscriptions, push cloud accounts, or ship analytics SDKs alongside your photos.

**FrameCraft** is a free, open-source (**Apache-2.0**), **zero-GMS** Android camera and non-destructive darkroom. Every core tool — Draw-to-Zoom IMU lock-on, manual exposure controls, pose guides, real-time AGSL film looks, `.cube` 3D LUTs, `Specs` EXIF mats, and contact sheets — runs **100% offline with no API key, no account, and no tracking**.

If you want composition suggestions, you can optionally connect your own **Bring-Your-Own-Key (BYOK)** vision provider. Frames are stripped of EXIF/GPS before upload, and keys stay encrypted locally in Android Keystore.

## Features

**Shooting & Tracking**

- **Offline Draw-to-Zoom + IMU Lock-On:** Drag a framing box directly on the viewfinder. FrameCraft tracks it at 60–144 fps using rotational homography (`K_to · C · R_rel · C · K_from⁻¹`), real sensor intrinsics, One Euro smoothing, a horizon level bar, an emerald alignment crosshair, and haptic ticks — zero internet required.
- **Post-Lock Fine Tuning:** Drag to reposition, resize corners, or double-tap to reset. Pinch-to-zoom and tap-to-focus reticles work smoothly alongside auto-zoom coaching cues.
- **Dynamic Hardware Probing:** Automatically adapts lens stop pills (`0.5x / 1x / 2x / 3x / 5x`), flash/torch modes, and dual **RAW+JPEG (DNG)** support from live CameraX capabilities — never assumes lenses or RAW exist.
- **Portrait & Landscape Ergonomics:** Dedicated pro side-rail layout in landscape (`ROTATION_90 / 270`), auto-flipping aspect ratios (`3:4 ↔ 4:3`, `4:5 ↔ 5:4`, `9:16 ↔ 16:9`, `1:1`), and rotation-aware horizon leveling.
- **Manual Exposure Ruler Dial:** Compact inline tick ruler dynamically gated on `Camera2Interop` (`EV | SS | ISO | WB | MF`) with live AE aperture/shutter/ISO readouts.
- **Pose Guide Sheet:** 18 original procedural Compose `Canvas` silhouettes (`Standing | Sitting | Walking | Close-ups`) plus **Copy a Photo** overlay with live opacity, drag/pinch positioning, and mirror controls.

**Non-Destructive Darkroom**

- **Real-Time AGSL Shader Pipeline (`Android 13+`):** Hardware-accelerated editing across **`Looks | Adjust | Effects | Frames`** with grouped Undo/Redo and live before/after responsiveness.
- **10 Original Starter Looks + `.cube` 3D LUT Import:** Clean-room starter film looks with adjustable intensity, plus persistent import of standard `.cube` LUT files (16 MB streaming safety cap).
- **Light, Color & Texture Controls:** Exposure, Contrast, Highlights, Shadows, Whites, Blacks, Fade, Temperature, Tint, Saturation, Grain, Halation, Glow, Light Leak, Vignette, Scratches, and Dust.
- **Frames & Retro Date Stamp:** `Plain`, `White`, textured `Paper`, `Black`, sprocketed `Negative`, and `Specs` museum-mat EXIF borders, plus an optional vector 7-segment **Retro Date Stamp**.
- **Room Non-Destructive Persistence:** Edits are stored as JSON recipes linked to untouched private originals so reopening photos from the Library never double-compresses them.
- **Library & Contact Sheet Export:** Filter by `All | Photos | Sheets`, multi-select frames, pick a hero shot, and export a dark film-strip **`FRAMECRAFT 400`** 3×3 contact sheet.

**Settings & Updates**

- **Separated `AI Providers` & `Settings` Screens:** Clean overflow `⋯` menu with quick toggles (`Grid`, `Shutter Sound`, `RAW+JPEG`) plus dedicated Settings for Camera, AI Privacy/Limits, Darkroom defaults, and **About**.
- **On-Demand Update Checker:** Check GitHub Releases directly from **Settings → About → Check for Updates** (HTTPS only, zero background polling, zero third-party updater SDKs).

## Install

Requires **Android 13 or newer** (`minSdk 33`).

1. Download the signed **`FrameCraft-vX.Y.Z.apk`** from [GitHub Releases](https://github.com/Shreyas-Daptare/FrameCraft/releases/latest).
2. *(Recommended)* Verify its `SHA-256` checksum against the accompanying `.sha256` file in the release notes.
3. Open the APK on your device and allow **Install unknown apps** when prompted (standard for direct GitHub APKs).
4. Start shooting immediately — **no account or API key needed**.

Every release is automatically tested, R8-shrunk, signed, and verified by [GitHub Actions](.github/workflows/release.yml) with strict Gradle SHA-256 dependency verification.

## BYOK AI Framing (Optional)

Tap **`✦`** on the viewfinder to ask a vision model for 2–3 distinct, scored framing compositions. FrameCraft crops the capture to match your active viewfinder aspect ratio (and front-camera mirror), asks the model to reason before outputting coordinates, snaps boxes cleanly to your aspect ratio, and lets you cycle alternate views right beside the coaching cue.

Add any key under **`⋯ → AI Providers`**:

| Provider | Best For | Key / Notes |
| :--- | :--- | :--- |
| **Google AI Studio (Gemini)** | Default · free tier & strong `0–1000` boxes | Defaults to `gemini-3.5-flash-lite` · dynamic model picker (`↻`) |
| **OpenRouter** | One key for many vision models (`:free` pool included) | OpenAI-compatible · dynamic model picker |
| **NVIDIA Build (NIM)** | Free prototyping rate limits | OpenAI-compatible · dynamic model picker |
| **OpenCode Go** | Personal OpenCode Go quota | Defaults to `gemini-4-argon` · bare model IDs |
| **OpenAI** | Strict JSON schema (`gpt-4.1-mini`, etc.) | Paid BYOK |
| **Anthropic Claude** | Aesthetic composition coaching | Paid BYOK (`Haiku 5.5 / Sonnet 5.5`) |
| **Groq / Together AI** | Fast inference & open-weight VLMs | Paid BYOK |
| **Custom / Ollama / LM Studio** | Self-hosted HTTPS endpoints (e.g. Tailscale Serve) | Strict `https://` required |
| **FrameAI Cloud** *(Coming Soon)* | Planned zero-retention managed model | Not live yet |

## Privacy & Security

- **Zero GMS / Firebase / Play Billing / Crashlytics / Ads.** Verified on every release build via CI classpath checks.
- **100% EXIF/GPS Stripping on AI Scans:** `FrameSanitizer` decodes, crops, resizes, and re-encodes frames as fresh JPEGs before leaving the device.
- **Hardware-Backed Encrypted Key Vault:** API keys are stored via **Jetpack DataStore `1.3.0` + Google Tink `1.24.0` (`AES256_GCM`)** using Android Keystore. `FLAG_SECURE` blocks screenshots/Recents thumbnails on the AI Providers screen.
- **Strict HTTPS Only:** `network_security_config.xml` sets `cleartextTrafficPermitted="false"`, reinforced by runtime `ProviderUrlValidator` checks.
- **Android OS Backup Exclusions:** Encrypted vault, Tink keysets, and untouched `originals/` are excluded from cloud backup and device transfer.

See [PRIVACY.md](PRIVACY.md) for the complete privacy policy.

## Architecture

Pure Kotlin + Jetpack Compose + AGSL (no NDK required), organized into four modules:

| Module | Responsibility |
| :--- | :--- |
| `:app` | Compose UI, Navigation 3, Viewfinder, Develop Editor, Library, Settings & AI Providers |
| `:core-camera` | CameraX `1.7.0`, `LensZoomManager`, `ImuTracker`, `HomographyEngine` (1-Euro Filter), `ManualExposureController` |
| `:core-ai` | `FrameSanitizer`, `CredentialVault` (DataStore + Tink), `VisionJsonParser`, multi-provider adapters & error mapper |
| `:core-editor` | `EditRecipe`, Room `2.8.5` persistence, `CubeLutParser`, `AgslFilmRenderer`, `FrameComposer`, `ContactSheetComposer` |

## Build from Source

Requires **JDK 17+** (Gradle targets JVM 17) and Android SDK (`compileSdk 37`, `targetSdk 36`, `minSdk 33`).

```powershell
# Windows (PowerShell)
$env:JAVA_HOME = "<path-to-jdk-17-or-jbr>"
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease
.\gradlew.bat app:dependencies --configuration releaseRuntimeClasspath | Select-String "play-services|firebase|billing|mlkit"
```

```bash
# macOS / Linux
./gradlew testDebugUnitTest assembleDebug assembleRelease
./gradlew app:dependencies --configuration releaseRuntimeClasspath | grep -iE "play-services|firebase|billing|mlkit"
```

## Contributing & Issues

Bug reports, device compatibility notes, and pull requests are welcome at [GitHub Issues](https://github.com/Shreyas-Daptare/FrameCraft/issues). Mention your Android version, phone model, and camera lens setup when reporting hardware issues.

## License

Licensed under the [Apache License, Version 2.0](LICENSE). Third-party libraries, fonts, and asset notices live in [NOTICE](NOTICE) and [ASSET_LICENSES.md](ASSET_LICENSES.md).

FrameCraft is an independent, clean-room project not affiliated with any commercial camera app, film stock, or hardware manufacturer. Third-party AI provider names are used solely for nominative identification of user-selected BYOK endpoints.

---

<div align="center">
  <sub>FrameCraft by <strong>Shreyas Daptare</strong></sub>
</div>
