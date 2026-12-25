#include <jni.h>
#include <string>
#include <vector>
#include <fstream>
#include <cstdint>
#include <cstdio>
#include "whisper.h"

static bool read_wav_pcm16(const std::string &path, std::vector<float> &out, int &rate) {
    std::ifstream f(path, std::ios::binary); if (!f) return false;
    char riff[4], wave[4]; uint32_t size; f.read(riff,4); f.read((char*)&size,4); f.read(wave,4);
    if (!f || std::string(riff,4)!="RIFF" || std::string(wave,4)!="WAVE") return false;
    uint16_t format=0, channels=0, bits=0; uint32_t dataSize=0; bool gotFmt=false, gotData=false;
    while (f && !(gotFmt && gotData)) {
        char id[4]; uint32_t n; f.read(id,4); f.read((char*)&n,4); if(!f) break;
        std::string tag(id,4);
        if(tag=="fmt ") { f.read((char*)&format,2); f.read((char*)&channels,2); f.read((char*)&rate,4); f.seekg(6,std::ios::cur); f.read((char*)&bits,2); if(n>16) f.seekg(n-16,std::ios::cur); gotFmt=true; }
        else if(tag=="data") { if(format!=1 || bits!=16 || channels<1) return false; std::vector<int16_t> pcm(n/2); f.read((char*)pcm.data(),n); if(!f) return false; out.reserve(pcm.size()/channels); for(size_t i=0;i+channels-1<pcm.size();i+=channels){ float s=0; for(int c=0;c<channels;c++) s += pcm[i+c]/32768.0f; out.push_back(s/channels); } gotData=true; }
        else f.seekg(n,std::ios::cur);
        if(n&1) f.seekg(1,std::ios::cur);
    }
    return gotFmt && gotData && rate==16000;
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_mediaaioffline_app_WhisperNative_transcribeWav(JNIEnv *env, jobject, jstring modelJ, jstring wavJ, jstring langJ) {
    const char *m=env->GetStringUTFChars(modelJ,nullptr), *w=env->GetStringUTFChars(wavJ,nullptr), *l=env->GetStringUTFChars(langJ,nullptr);
    std::string model(m), wav(w), lang(l); env->ReleaseStringUTFChars(modelJ,m); env->ReleaseStringUTFChars(wavJ,w); env->ReleaseStringUTFChars(langJ,l);
    std::vector<float> samples; int rate=0;
    if(!read_wav_pcm16(wav,samples,rate)) return env->NewStringUTF("ERROR: Chỉ hỗ trợ WAV PCM 16-bit, 16 kHz ở bản tích hợp đầu tiên.");
    whisper_context_params cp=whisper_context_default_params(); cp.use_gpu=false;
    whisper_context *ctx=whisper_init_from_file_with_params(model.c_str(),cp); if(!ctx) return env->NewStringUTF("ERROR: Không nạp được model Whisper.");
    whisper_full_params params=whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_progress=false; params.print_realtime=false; params.print_timestamps=false; params.translate=false;
    params.language=(lang=="auto"?nullptr:lang.c_str()); params.n_threads=4; params.single_segment=false;
    int rc=whisper_full(ctx,params,samples.data(),(int)samples.size());
    std::string srt;
    if(rc==0){ int n=whisper_full_n_segments(ctx); char buf[64]; for(int i=0;i<n;i++){ int64_t a=whisper_full_get_segment_t0(ctx,i)*10, b=whisper_full_get_segment_t1(ctx,i)*10; auto ts=[](int64_t t){ char x[32]; snprintf(x,sizeof(x),"%02lld:%02lld:%02lld,%03lld",(long long)(t/3600000),(long long)((t/60000)%60),(long long)((t/1000)%60),(long long)(t%1000)); return std::string(x); }; srt += std::to_string(i+1)+"\n"+ts(a)+" --> "+ts(b)+"\n"+whisper_full_get_segment_text(ctx,i)+"\n\n"; } }
    whisper_free(ctx);
    return env->NewStringUTF(rc==0 ? srt.c_str() : "ERROR: Whisper không xử lý được âm thanh.");
}
