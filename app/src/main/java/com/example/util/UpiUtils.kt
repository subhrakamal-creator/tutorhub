package com.example.util

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.text.NumberFormat
import java.util.Locale

data class UpiIntentResult(
    val status: String?,
    val txnId: String?,
    val approvalRefNo: String?,
    val txnRef: String?,
    val rawResponse: String
) {
    val isSuccess: Boolean
        get() = status.equals("SUCCESS", ignoreCase = true)

    val capturedReference: String?
        get() = listOfNotNull(txnId, approvalRefNo)
            .map { it.trim() }
            .firstOrNull { it.length >= 6 }
}

object UpiUtils {
    private val upiRegex = Regex("^[a-zA-Z0-9._\\-]{2,64}@[a-zA-Z0-9]{2,64}$")
    private val indianCurrencyFormat = NumberFormat.getNumberInstance(Locale("en", "IN"))

    fun isValidUpiId(upiId: String): Boolean = upiRegex.matches(upiId.trim())

    fun isValidHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.isEmpty() || (trimmed.startsWith("https://") && trimmed.length <= 300)
    }

    fun formatInr(amountInr: Long): String {
        return if (amountInr <= 0L) {
            "Free"
        } else {
            "₹${indianCurrencyFormat.format(amountInr)}"
        }
    }

    fun buildUpiPaymentUri(
        payeeUpiId: String,
        payeeName: String,
        txnRef: String,
        note: String,
        amountInr: Long
    ): Uri {
        return Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", payeeUpiId.trim())
            .appendQueryParameter("pn", payeeName.trim().take(50))
            .appendQueryParameter("tr", txnRef.trim())
            .appendQueryParameter("tn", note.trim().take(60))
            .appendQueryParameter("am", "$amountInr.00")
            .appendQueryParameter("cu", "INR")
            .build()
    }

    fun parseUpiIntentResponse(raw: String?): UpiIntentResult {
        val safeRaw = raw?.trim().orEmpty()
        if (safeRaw.isEmpty()) {
            return UpiIntentResult(null, null, null, null, "")
        }
        val params = mutableMapOf<String, String>()
        safeRaw.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = Uri.decode(pair.substring(0, idx)).trim().lowercase(Locale.ROOT)
                val value = Uri.decode(pair.substring(idx + 1)).trim()
                params[key] = value
            }
        }
        return UpiIntentResult(
            status = params["status"],
            txnId = params["txnid"],
            approvalRefNo = params["approvalrefno"],
            txnRef = params["txnref"],
            rawResponse = safeRaw.take(280)
        )
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        } catch (_: Exception) {
            null
        }
    }
}
