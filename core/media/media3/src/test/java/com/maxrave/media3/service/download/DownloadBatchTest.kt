package com.maxrave.media3.service.download

import com.maxrave.common.MERGING_DATA_TYPE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadBatchTest {
    @Test
    fun oneSummaryPerBatch() {
        val batch = DownloadBatch()
        batch.completed("a")
        batch.completed(MERGING_DATA_TYPE.VIDEO + "a")
        batch.completed("b")
        batch.failed("c")
        assertEquals(DownloadBatch.Summary(2, 1), batch.take())
        assertNull(batch.take())
    }

    @Test
    fun retriedSongCountsOnce() {
        val batch = DownloadBatch()
        batch.failed("a")
        batch.completed("a")
        batch.failed("b")
        batch.removed("b")
        assertEquals(DownloadBatch.Summary(1, 0), batch.take())
    }
}
