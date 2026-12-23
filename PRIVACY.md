# Privacy Policy — FrameCraft

**Last updated:** 2026-12-23  
**App ID:** `com.framecraft.camera`  
**License:** Apache-2.0

FrameCraft is built to be **offline-first, private, and free of tracking**.

## What FrameCraft Does NOT Collect
- **No analytics, telemetry, crash reporting, or ads.**
- **No Google Play Services (GMS), Firebase, Crashlytics, Play Billing, or ML Kit.**
- **No FrameCraft account, login, or developer-operated cloud backend.**
- **No background uploads.** Photos and metadata never leave your device unless *you* explicitly tap **✦ AI Scan** or share an exported photo yourself.

## Offline Mode (Default)
- Camera capture, Draw-to-Zoom IMU tracking, manual exposure controls, Pose Guides, the AGSL Develop Editor, `.cube` LUT imports, `Specs` EXIF mats, and Contact Sheet export run **100% locally on your device**.

## Optional BYOK AI Framing (`✦`)
If you configure a Bring-Your-Own-Key (BYOK) vision provider in Settings:
- Requests go **directly from your phone** to the HTTPS provider endpoint you chose (e.g., Google AI Studio, OpenRouter, NVIDIA Build, OpenCode Go, OpenAI, Anthropic, Groq, Together AI, or your own HTTPS OpenAI-compatible server).
- Before sending, `FrameSanitizer` decodes, downsizes (default 1024 px long edge), and **re-encodes the frame as a fresh JPEG**, stripping **100% of EXIF, GPS location, timestamps, and camera maker notes**.
- Your chosen provider's own privacy policy governs how it processes that image. Note that some free-tier APIs may allow provider model-training outside certain regions; FrameCraft displays provider-specific notices in Settings.
- Custom endpoints must use `https://`. Plaintext `http://` is blocked by both `network_security_config.xml` and runtime validation.

## On-Device API Key Storage
- BYOK API keys are stored encrypted inside app-private storage using **Jetpack DataStore + Google Tink (`AES256_GCM`)**, with the master key held in the hardware-backed **Android Keystore**.
- The Settings screen enables `FLAG_SECURE` to block screenshots, screen recording, and Recents thumbnails while viewing or editing keys.
- You can erase all stored credentials at any time via **Settings → Wipe Keys**.

## Android OS Backup & Device Transfer
FrameCraft has no cloud backup service of its own. For Android's built-in OS Auto Backup and Device-to-Device Transfer (`allowBackup="true"`), FrameCraft explicitly **excludes**:
- `datastore/framecraft_vault.pb` (encrypted API key vault)
- `framecraft_tink_keyset_prefs.xml` (Tink keyset)
- `originals/` (untouched private originals containing full EXIF/GPS metadata)

Exported photos saved to `Pictures/FrameCraft` are standard MediaStore Gallery files managed by your device.

## Contact & Source Verification
FrameCraft is open-source. You can inspect every line of code, permission, and dependency in this repository or report privacy issues at:  
https://github.com/Shreyas-Daptare/FrameCraft/issues
