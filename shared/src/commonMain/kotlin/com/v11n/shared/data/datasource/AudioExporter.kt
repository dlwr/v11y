package com.v11n.shared.data.datasource

import com.v11n.shared.domain.model.Recording

/**
 * Interface for exporting audio recordings to external storage or sharing.
 */
interface AudioExporter {
    /**
     * Save recording to device's Downloads folder as WAV file.
     * @param recording The recording to export
     * @param useProcessed Whether to export the processed version (if available)
     * @return Result with the exported file path on success
     */
    suspend fun saveToDownloads(recording: Recording, useProcessed: Boolean = true): Result<String>

    /**
     * Share recording via system share sheet.
     * @param recording The recording to share
     * @param useProcessed Whether to share the processed version (if available)
     * @return Result indicating success or failure
     */
    suspend fun share(recording: Recording, useProcessed: Boolean = true): Result<Unit>
}

/**
 * Factory function to create platform-specific AudioExporter.
 */
expect fun createAudioExporter(): AudioExporter
