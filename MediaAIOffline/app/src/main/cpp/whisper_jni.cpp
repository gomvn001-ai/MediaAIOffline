#include <jni.h>
#include <string>
#include <vector>
#include <fstream>
#include <cstdint>
#include <cstdio>
#include <climits>
#include "whisper.h"

static uint16_t read_u16(const unsigned char* p) {
    return static_cast<uint16_t>(p[0] | (p[1] << 8));
}

static uint32_t read_u32(const unsigned char* p) {
    return static_cast<uint32_t>(p[0])
        | (static_cast<uint32_t>(p[1]) << 8)
        | (static_cast<uint32_t>(p[2]) << 16)
        | (static_cast<uint32_t>(p[3]) << 24);
}

static bool read_wav_pcm16(
    const std::string& path,
    std::vector<float>& out,
    int& rate
) {
    std::ifstream f(path, std::ios::binary);
    if (!f) return false;

    f.seekg(0, std::ios::end);
    const std::streamoff fileSize = f.tellg();
    if (fileSize < 12) return false;
    f.seekg(0);

    unsigned char header[12];
    f.read(reinterpret_cast<char*>(header), 12);

    if (!f || std::string(reinterpret_cast<char*>(header), 4) != "RIFF"
        || std::string(reinterpret_cast<char*>(header + 8), 4) != "WAVE") {
        return false;
    }

    const uint64_t riffEnd = 8ULL + read_u32(header + 4);
    if (riffEnd > static_cast<uint64_t>(fileSize) || riffEnd < 12) {
        return false;
    }

    uint16_t format = 0;
    uint16_t channels = 0;
    uint16_t bits = 0;
    uint16_t blockAlign = 0;
    uint32_t sampleRate = 0;

    bool gotFmt = false;
    bool gotData = false;
    uint64_t dataOffset = 0;
    uint32_t dataSize = 0;

    uint64_t pos = 12;

    // Scan chunks first, so fmt and data can appear in either order.
    while (pos + 8 <= riffEnd) {
        f.seekg(static_cast<std::streamoff>(pos));

        unsigned char chunkHeader[8];
        f.read(reinterpret_cast<char*>(chunkHeader), 8);
        if (!f) return false;

        const uint32_t chunkSize = read_u32(chunkHeader + 4);
        const uint64_t chunkData = pos + 8;
        const uint64_t chunkEnd = chunkData + chunkSize;

        if (chunkEnd > riffEnd || chunkEnd > static_cast<uint64_t>(fileSize)) {
            return false;
        }

        const std::string tag(
            reinterpret_cast<char*>(chunkHeader), 4
        );

        if (tag == "fmt " && !gotFmt) {
            if (chunkSize < 16) return false;

            unsigned char fmt[16];
            f.seekg(static_cast<std::streamoff>(chunkData));
            f.read(reinterpret_cast<char*>(fmt), 16);
            if (!f) return false;

            format = read_u16(fmt);
            channels = read_u16(fmt + 2);
            sampleRate = read_u32(fmt + 4);
            blockAlign = read_u16(fmt + 12);
            bits = read_u16(fmt + 14);
            gotFmt = true;
        } else if (tag == "data" && !gotData) {
            dataOffset = chunkData;
            dataSize = chunkSize;
            gotData = true;
        }

        pos = chunkEnd + (chunkSize & 1U);
    }

    if (!gotFmt || !gotData) return false;
    if (format != 1 || bits != 16) return false;
    if (channels < 1 || channels > 8) return false;
    if (sampleRate != 16000) return false;
    if (blockAlign != channels * 2) return false;
    if (dataSize == 0 || dataSize % blockAlign != 0) return false;

    const uint64_t frameCount = dataSize / blockAlign;
    if (frameCount == 0 || frameCount > INT_MAX) return false;

    std::vector<unsigned char> pcm(dataSize);
    f.seekg(static_cast<std::streamoff>(dataOffset));
    f.read(reinterpret_cast<char*>(pcm.data()), dataSize);
    if (!f) return false;

    out.clear();
    out.reserve(static_cast<size_t>(frameCount));

    for (uint64_t i = 0; i < frameCount; ++i) {
        float sum = 0.0f;

        for (uint16_t c = 0; c < channels; ++c) {
            const size_t offset =
                static_cast<size_t>(i * blockAlign + c * 2);

            const uint16_t raw = read_u16(pcm.data() + offset);
            const int16_t sample = static_cast<int16_t>(raw);

            sum += static_cast<float>(sample) / 32768.0f;
        }

        out.push_back(sum / channels);
    }

    rate = static_cast<int>(sampleRate);
    return true;
}

static jstring make_error(JNIEnv* env, const char* message) {
    return env->NewStringUTF(message);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_mediaaioffline_app_WhisperNative_transcribeWav(
    JNIEnv* env,
    jobject,
    jstring modelJ,
    jstring wavJ,
    jstring langJ
) {
    if (!modelJ || !wavJ || !langJ) {
        return make_error(env, "ERROR: Tham số đầu vào không hợp lệ.");
    }

    const char* m = env->GetStringUTFChars(modelJ, nullptr);
    const char* w = env->GetStringUTFChars(wavJ, nullptr);
    const char* l = env->GetStringUTFChars(langJ, nullptr);

    if (!m || !w || !l) {
        if (m) env->ReleaseStringUTFChars(modelJ, m);
        if (w) env->ReleaseStringUTFChars(wavJ, w);
        if (l) env->ReleaseStringUTFChars(langJ, l);
        return make_error(env, "ERROR: Không đọc được tham số.");
    }

    const std::string model(m);
    const std::string wav(w);
    const std::string lang(l);

    env->ReleaseStringUTFChars(modelJ, m);
    env->ReleaseStringUTFChars(wavJ, w);
    env->ReleaseStringUTFChars(langJ, l);

    std::vector<float> samples;
    int rate = 0;

    if (!read_wav_pcm16(wav, samples, rate) || samples.empty()) {
        return make_error(
            env,
            "ERROR: Chỉ hỗ trợ WAV PCM 16-bit, 16 kHz ở bản đầu tiên."
        );
    }

    whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;

    whisper_context* ctx =
        whisper_init_from_file_with_params(model.c_str(), cp);

    if (!ctx) {
        return make_error(env, "ERROR: Không nạp được model Whisper.");
    }

    whisper_full_params params =
        whisper_full_default_params(WHISPER_SAMPLING_GREEDY);

    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.translate = false;
    params.language = (lang == "auto" ? nullptr : lang.c_str());
    params.n_threads = 4;
    params.single_segment = false;

    const int rc = whisper_full(
        ctx,
        params,
        samples.data(),
        static_cast<int>(samples.size())
    );

    std::string srt;

    if (rc == 0) {
        const int count = whisper_full_n_segments(ctx);

        auto timestamp = [](int64_t t) {
            char buf[48];
            snprintf(
                buf, sizeof(buf),
                "%02lld:%02lld:%02lld,%03lld",
                static_cast<long long>(t / 3600000),
                static_cast<long long>((t / 60000) % 60),
                static_cast<long long>((t / 1000) % 60),
                static_cast<long long>(t % 1000)
            );
            return std::string(buf);
        };

        for (int i = 0; i < count; ++i) {
            const int64_t start =
                whisper_full_get_segment_t0(ctx, i) * 10;
            const int64_t end =
                whisper_full_get_segment_t1(ctx, i) * 10;

            const char* segment =
                whisper_full_get_segment_text(ctx, i);

            srt += std::to_string(i + 1) + "\n";
            srt += timestamp(start) + " --> " + timestamp(end) + "\n";
            srt += (segment ? segment : "");
            srt += "\n\n";
        }
    }

    whisper_free(ctx);

    if (rc != 0) {
        return make_error(env, "ERROR: Whisper không xử lý được âm thanh.");
    }

    return env->NewStringUTF(srt.c_str());
}
