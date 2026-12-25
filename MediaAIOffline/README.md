# Media AI Offline — working source snapshot

This is an in-progress Android ARM64 project. It is **not yet a complete application**.

## Present in this snapshot
- Android application shell and tab layout for the originally requested workflows.
- ARM64 NDK/CMake integration that fetches whisper.cpp v1.7.6 at build time.
- JNI entry point for transcription of local PCM 16-bit WAV audio sampled at 16 kHz.
- DownloadManager model downloads saved in app-specific external storage.
- Download status polling, retry of failed model downloads, and model deletion controls.
- Whisper and NLLB downloads are pinned to known Hugging Face revisions.
- NLLB readiness requires all listed files and the expected exact weight-file size (5,482,882,236 bytes).

## Known incomplete work — do not treat as release-ready
- The selected media file is not yet decoded/resampled through FFmpeg before Whisper. The current JNI path accepts only WAV PCM 16-bit 16 kHz.
- Whisper checksum verification and robust partial-file recovery still need implementation and device testing.
- NLLB's original PyTorch checkpoint and tokenizer files can be downloaded, but an Android inference runtime and a mobile-compatible exported/quantized model are not integrated. Downloading the files does not enable translation.
- SRT translation, bilingual subtitle generation, and up to five translated subtitle tracks are not implemented.
- FFmpeg pipelines for media-to-video, media splitting, video-to-audio, resolution conversion, and WAV 16 kHz normalization are not implemented.
- The foreground service is only a shell; durable task queue, process recovery, progress, and log streaming are not implemented.
- No end-to-end tests on a physical Redmi Note 11S have been completed.

## Build
The GitHub Actions workflow builds a debug ARM64 APK. A successful build only proves compilation; it does not prove the incomplete pipelines above work.
