# Media AI Offline — Android prototype, iteration 2

Target: Xiaomi Redmi Note 11S, ARM64, 8 GB RAM, Android 10+.

## What changed in this iteration
- Added a Model AI screen.
- Added Android DownloadManager-based download for Whisper Medium ggml model from a pinned Hugging Face revision.
- Shows download state, percentage and transferred bytes; Android owns background transfer notifications/retries.
- Keeps the model in the app's external-files `models` directory across app restarts.
- Adds local SHA-256 verification and model deletion.
- The download is not considered valid unless the full expected SHA-256 matches.

## Important limitations
- This is still **not a complete media-processing app**. Whisper inference/JNI is not connected to the UI; downloading the weights alone does not transcribe audio.
- NLLB download is intentionally not enabled yet. A usable NLLB package needs all tokenizer/config/vocabulary assets, a compatible Android ARM64 inference runtime, verified file hashes, and memory/performance testing. The upstream NLLB 1.3B model is CC-BY-NC 4.0 and is non-commercial; the user confirmed personal use.
- FFmpeg media conversion, splitting, muxing, SRT generation/translation, persistent job queue and true background processing are not integrated yet.
- The five original workflow tabs remain UI prototypes; the processing button does not execute real media processing.
- Android DownloadManager handles transfer retries and background notifications, but this iteration does not provide an in-app pause/resume control.

## Whisper asset
- File: `ggml-medium.bin` (about 1.53 GB).
- Source: `ggerganov/whisper.cpp`, pinned revision `0b364b566045a405be7225ee1e415a073e04da77`.
- SHA-256: `6c14d5adee5f86394037b4e4e1e415a073b6cee10e3cf0b11bbdbee79c156208`.
- License shown by the model repository: MIT.

## Build
Open this folder in Android Studio with JDK 17 and Android SDK Platform 35, then build `app` > `assembleDebug`. GitHub Actions workflow in the outer repository extracts this project ZIP and builds the debug APK.
