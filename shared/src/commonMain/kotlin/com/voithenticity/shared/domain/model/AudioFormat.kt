package com.voithenticity.shared.domain.model

data class AudioFormat(
    val sampleRate: Int = 48000,      // RNNoise requires 48kHz
    val channels: Int = 1,             // Mono
    val bitDepth: Int = 16,            // 16-bit PCM
    val encoding: AudioEncoding = AudioEncoding.PCM_16BIT
)

enum class AudioEncoding {
    PCM_16BIT,
    PCM_FLOAT
}
