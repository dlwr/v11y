package com.v11n.shared.domain.model

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
data class Recording(
    val id: String,
    val name: String,
    val filePath: String,
    val processedFilePath: String? = null,
    val duration: Long, // milliseconds
    val createdAt: Instant,
    val sampleRate: Int = 48000,
    val isNoiseReduced: Boolean = false,
    val isVoiceSeparated: Boolean = false,
    val isNormalized: Boolean = false,
    val fileSize: Long
)
