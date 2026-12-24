package com.maxrave.media3.service.download

import com.maxrave.common.MERGING_DATA_TYPE

internal class DownloadBatch {
    private val finished = mutableSetOf<String>()
    private val failed = mutableSetOf<String>()

    fun completed(id: String) {
        val song = id.removePrefix(MERGING_DATA_TYPE.VIDEO)
        failed -= song
        finished += song
    }

    fun failed(id: String) {
        val song = id.removePrefix(MERGING_DATA_TYPE.VIDEO)
        finished -= song
        failed += song
    }

    fun removed(id: String) {
        val song = id.removePrefix(MERGING_DATA_TYPE.VIDEO)
        finished -= song
        failed -= song
    }

    fun take(): Summary? {
        if (finished.isEmpty() && failed.isEmpty()) return null
        return Summary(finished.size, failed.size).also {
            finished.clear()
            failed.clear()
        }
    }

    data class Summary(
        val finished: Int,
        val failed: Int,
    )
}
