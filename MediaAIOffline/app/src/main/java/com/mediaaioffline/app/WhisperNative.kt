package com.mediaaioffline.app

object WhisperNative {
    init { System.loadLibrary("mediaaioffline") }
    external fun transcribeWav(modelPath: String, wavPath: String, language: String): String
}
