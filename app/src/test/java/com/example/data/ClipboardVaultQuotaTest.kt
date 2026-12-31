package com.example.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardVaultQuotaTest {

    @Test
    fun actualCopiedBytesMustFitConfiguredTotalQuota() {
        val limit = 250L * 1024L * 1024L
        val current = 240L * 1024L * 1024L
        val incomingActual = 15L * 1024L * 1024L

        assertFalse(
            canFitVaultQuota(
                currentBytes = current,
                incomingBytes = incomingActual,
                totalLimitBytes = limit,
                reclaimableBytes = 0L,
            )
        )
    }

    @Test
    fun pinnedDataThatCannotBeReclaimedPreventsImport() {
        val limit = 100L
        val current = 150L
        val reclaimableUnpinned = 20L

        assertFalse(
            canFitVaultQuota(
                currentBytes = current,
                incomingBytes = 1L,
                totalLimitBytes = limit,
                reclaimableBytes = reclaimableUnpinned,
            )
        )
    }

    @Test
    fun sufficientUnpinnedDataCanBeReclaimedToFitIncomingItem() {
        assertTrue(
            canFitVaultQuota(
                currentBytes = 140L,
                incomingBytes = 30L,
                totalLimitBytes = 100L,
                reclaimableBytes = 80L,
            )
        )
    }

    @Test
    fun negativeSizesAreRejectedAndReclaimableBytesAreBounded() {
        assertFalse(
            canFitVaultQuota(
                currentBytes = 10L,
                incomingBytes = -1L,
                totalLimitBytes = 100L,
                reclaimableBytes = 0L,
            )
        )
        assertTrue(
            canFitVaultQuota(
                currentBytes = 10L,
                incomingBytes = 90L,
                totalLimitBytes = 100L,
                reclaimableBytes = Long.MAX_VALUE,
            )
        )
    }
}
