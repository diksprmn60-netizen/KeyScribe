package com.example.scanner

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.awaitTask
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.File

private const val TAG = "BarcodeScannerHelper"

/**
 * Offline bundled ML Kit Barcode & QR Code decoder.
 * Supports QR, EAN-8/13, UPC-A/E, Code 128/39/93, PDF417, DataMatrix, Aztec, and Codabar.
 */
object BarcodeScannerHelper {
    private val scanner by lazy {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }

    suspend fun scanInputImage(image: InputImage): List<DetectedBarcode> {
        return try {
            scanner.process(image).awaitTask().mapNotNull { it.toDetectedBarcode() }
        } catch (e: Exception) {
            Log.e(TAG, "Barcode scan failed", e)
            emptyList()
        }
    }

    suspend fun scanFile(context: Context, file: File): List<DetectedBarcode> {
        return try {
            val image = InputImage.fromFilePath(context, Uri.fromFile(file))
            scanInputImage(image)
        } catch (e: Exception) {
            Log.e(TAG, "Barcode file scan failed", e)
            emptyList()
        }
    }

    fun scanFrameCallback(
        image: InputImage,
        onResult: (List<DetectedBarcode>) -> Unit,
        onComplete: () -> Unit,
    ) {
        scanner.process(image)
            .addOnSuccessListener { list ->
                onResult(list.mapNotNull { it.toDetectedBarcode() })
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Frame barcode scan failed", e)
            }
            .addOnCompleteListener {
                onComplete()
            }
    }

    private fun Barcode.toDetectedBarcode(): DetectedBarcode? {
        val raw = rawValue?.trim().orEmpty()
        val display = displayValue?.trim().orEmpty().ifBlank { raw }
        if (raw.isEmpty() && display.isEmpty()) return null
        val formatLabel = when (format) {
            Barcode.FORMAT_QR_CODE -> "QR Code"
            Barcode.FORMAT_EAN_13 -> "EAN-13"
            Barcode.FORMAT_EAN_8 -> "EAN-8"
            Barcode.FORMAT_UPC_A -> "UPC-A"
            Barcode.FORMAT_UPC_E -> "UPC-E"
            Barcode.FORMAT_CODE_128 -> "Code 128"
            Barcode.FORMAT_CODE_39 -> "Code 39"
            Barcode.FORMAT_CODE_93 -> "Code 93"
            Barcode.FORMAT_CODABAR -> "Codabar"
            Barcode.FORMAT_ITF -> "ITF"
            Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
            Barcode.FORMAT_PDF417 -> "PDF417"
            Barcode.FORMAT_AZTEC -> "Aztec"
            else -> "Barcode"
        }
        val typeLabel = when (valueType) {
            Barcode.TYPE_URL -> "URL"
            Barcode.TYPE_WIFI -> "Wi-Fi"
            Barcode.TYPE_EMAIL -> "Email"
            Barcode.TYPE_PHONE -> "Phone"
            Barcode.TYPE_SMS -> "SMS"
            Barcode.TYPE_CONTACT_INFO -> "Contact"
            Barcode.TYPE_GEO -> "Location"
            Barcode.TYPE_PRODUCT -> "Product"
            Barcode.TYPE_ISBN -> "ISBN"
            else -> "Text"
        }
        return DetectedBarcode(
            rawValue = raw.ifBlank { display },
            displayValue = display.ifBlank { raw },
            formatLabel = formatLabel,
            typeLabel = typeLabel,
        )
    }
}
