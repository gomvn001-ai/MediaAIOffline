# Media AI Offline – iteration 2

## Integrated in this iteration
- Android ARM64 build configuration.
- whisper.cpp native C++ library fetched at build time (v1.7.6) and JNI wrapper.
- Whisper transcription entry point for PCM16 WAV, 16 kHz mono/stereo input after channel averaging. Output is SRT text.
- Download Manager actions for `ggml-medium.bin` and the complete original `facebook/nllb-200-distilled-1.3B` file set. Downloads are stored in app-specific external Downloads/models.

## Important limitations
- UI exposes model downloads. Download completion status/progress UI and checksum verification still need a dedicated implementation. Android Download Manager notifications provide basic background progress.
- The current UI does not yet route selected media through an audio decoder into the JNI method. JNI currently accepts a local WAV path; MP3/MP4 decoding/resampling is not integrated.
- NLLB original PyTorch weights/tokenizer are downloadable but **not executable on Android in this build**. A compatible inference runtime and model conversion/export are still required. The app must not claim offline translation is working yet.
- FFmpeg/media conversion, splitting, video generation, and SRT translation are not implemented.

NLLB model: https://huggingface.co/facebook/nllb-200-distilled-1.3B (CC-BY-NC-4.0; non-commercial use only subject to the license). Whisper.cpp: https://github.com/ggml-org/whisper.cpp
