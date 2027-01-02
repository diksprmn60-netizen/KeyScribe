package com.example.ime

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.ai.OcrScriptPack
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DocumentScanBridgeTest {

    @After
    fun tearDown() {
        ImeEventBus.clearLastScan()
        ImeEventBus.consumePendingEvent()
    }

    @Test
    fun scanProcessingStateThenReadyClearsProcessingAndStoresMetadata() {
        ImeEventBus.emit(
            ImeBridgeEvent.ScanProcessingState(
                isProcessing = true,
                message = "Reading text from 2 page(s)…",
            )
        )
        assertTrue(ImeEventBus.isScanProcessing.value)
        assertEquals("Reading text from 2 page(s)…", ImeEventBus.scanStatusMessage.value)

        ImeEventBus.emit(
            ImeBridgeEvent.ScannedTextReady(
                fullText = "Invoice #1042\nTotal: $49.00",
                blocks = listOf("Invoice #1042", "Total: $49.00"),
                pageCount = 2,
                source = "ML Kit Document Scanner",
            )
        )

        assertFalse(ImeEventBus.isScanProcessing.value)
        assertEquals("", ImeEventBus.scanStatusMessage.value)
        assertEquals("Invoice #1042\nTotal: $49.00", ImeEventBus.lastScannedFullText.value)
        assertEquals(listOf("Invoice #1042", "Total: $49.00"), ImeEventBus.lastScannedBlocks.value)
        assertEquals(2, ImeEventBus.lastScanPageCount.value)
        assertEquals("ML Kit Document Scanner", ImeEventBus.lastScanSource.value)

        val pending = ImeEventBus.consumePendingEvent()
        assertTrue(pending is ImeBridgeEvent.ScannedTextReady)
        assertNull(ImeEventBus.consumePendingEvent())
    }

    @Test
    fun clearLastScanResetsAllScanStateFlows() {
        ImeEventBus.emit(
            ImeBridgeEvent.ScannedTextReady(
                fullText = "Sample text",
                blocks = listOf("Sample text"),
                pageCount = 1,
                source = "ML Kit Document Scanner",
            )
        )
        ImeEventBus.emit(
            ImeBridgeEvent.ScanProcessingState(isProcessing = true, message = "Working")
        )

        ImeEventBus.clearLastScan()

        assertEquals("", ImeEventBus.lastScannedFullText.value)
        assertTrue(ImeEventBus.lastScannedBlocks.value.isEmpty())
        assertEquals(0, ImeEventBus.lastScanPageCount.value)
        assertEquals("", ImeEventBus.lastScanSource.value)
        assertFalse(ImeEventBus.isScanProcessing.value)
        assertEquals("", ImeEventBus.scanStatusMessage.value)
    }

    @Test
    fun buildDocumentScannerOptionsClampsPageLimitSafely() {
        val low = TrampolineActivity.buildDocumentScannerOptions(pageLimit = 0, allowGalleryImport = true)
        val mid = TrampolineActivity.buildDocumentScannerOptions(pageLimit = 5, allowGalleryImport = false)
        val high = TrampolineActivity.buildDocumentScannerOptions(pageLimit = 99, allowGalleryImport = true)

        assertNotNull(low)
        assertNotNull(mid)
        assertNotNull(high)
    }

    @Test
    fun startDocumentScannerCreatesIntentWithScriptAndClampedPageLimit() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        TrampolineActivity.startDocumentScanner(
            context = app,
            scriptPackName = OcrScriptPack.JAPANESE.name,
            pageLimit = 99,
        )

        val launched = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(launched)
        assertEquals(TrampolineActivity.ACTION_SCAN_DOCUMENT, launched.action)
        assertEquals(OcrScriptPack.JAPANESE.name, launched.getStringExtra(TrampolineActivity.EXTRA_OCR_SCRIPT))
        assertEquals(
            TrampolineActivity.MAX_PAGE_LIMIT,
            launched.getIntExtra(TrampolineActivity.EXTRA_PAGE_LIMIT, -1),
        )
        assertTrue(launched.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun startDocumentScannerClampsZeroPageLimitToMinimum() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        TrampolineActivity.startDocumentScanner(
            context = app,
            scriptPackName = OcrScriptPack.LATIN.name,
            pageLimit = 0,
        )

        val launched = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(launched)
        assertEquals(
            TrampolineActivity.MIN_PAGE_LIMIT,
            launched.getIntExtra(TrampolineActivity.EXTRA_PAGE_LIMIT, -1),
        )
    }
}
