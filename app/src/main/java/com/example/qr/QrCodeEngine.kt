package com.example.qr

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.domain.ParsedUpiUri
import com.example.domain.UpiUriUtils
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class DiagnosticRoundTripResult(
    val success: Boolean,
    val encodedUri: String,
    val decodedUri: String?,
    val parsedUpi: ParsedUpiUri?,
    val durationMs: Long,
    val message: String
)

object QrCodeEngine {

    fun generateQrBitmap(content: String, sizePx: Int = 720): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = bitMatrix.width
        val height = bitMatrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (bitMatrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    fun createShareableQrCardBitmap(
        qrContent: String,
        payeeName: String,
        upiId: String,
        formattedAmount: String
    ): Bitmap {
        val cardWidth = 1080
        val cardHeight = 1360
        val card = Bitmap.createBitmap(cardWidth, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(card)
        canvas.drawColor(Color.parseColor("#F8FAFC"))

        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val cardRect = RectF(48f, 48f, cardWidth - 48f, cardHeight - 48f)
        canvas.drawRoundRect(cardRect, 48f, 48f, cardBgPaint)
        canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint)

        // Header emerald accent pill
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
        }
        val badgeRect = RectF(cardWidth / 2f - 190f, 96f, cardWidth / 2f + 190f, 158f)
        canvas.drawRoundRect(badgeRect, 31f, 31f, badgePaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#065F46")
            textSize = 30f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("QR MINI PAY", cardWidth / 2f, 138f, badgeTextPaint)

        // Payee Name
        val displayPayee = payeeName.ifBlank { upiId }
        val payeePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 46f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(displayPayee.take(28), cardWidth / 2f, 226f, payeePaint)

        // Amount pill
        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#059669")
            textSize = 62f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(formattedAmount, cardWidth / 2f, 306f, amountPaint)

        // Crisp QR bitmap
        val qrSize = 740
        val qrBitmap = generateQrBitmap(qrContent, qrSize)
        val qrLeft = (cardWidth - qrSize) / 2f
        val qrTop = 344f
        val qrFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(
            RectF(qrLeft - 16f, qrTop - 16f, qrLeft + qrSize + 16f, qrTop + qrSize + 16f),
            28f,
            28f,
            qrFramePaint
        )
        canvas.drawBitmap(qrBitmap, qrLeft, qrTop, null)

        // UPI ID
        val upiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 34f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        canvas.drawText(upiId.take(40), cardWidth / 2f, 1170f, upiPaint)

        // Footer hint
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Scan with any UPI app to pay $formattedAmount", cardWidth / 2f, 1236f, footerPaint)

        return card
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val source: LuminanceSource = RGBLuminanceSource(width, height, pixels)
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        val reader = QRCodeReader()

        val candidates = listOf(
            BinaryBitmap(HybridBinarizer(source)),
            BinaryBitmap(GlobalHistogramBinarizer(source)),
            BinaryBitmap(HybridBinarizer(source.invert()))
        )

        for (candidate in candidates) {
            try {
                reader.reset()
                val result = reader.decode(candidate, hints)
                if (!result.text.isNullOrBlank()) {
                    return result.text
                }
            } catch (_: Exception) {
                // Try next binarizer
            }
        }
        return null
    }

    suspend fun decodeQrFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Unable to read selected image."))
            }

            val maxDim = 1280
            var sampleSize = 1
            while (boundsOptions.outWidth / sampleSize > maxDim || boundsOptions.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext Result.failure(IllegalArgumentException("Could not open image file."))

            val decoded = decodeQrFromBitmap(bitmap)
            bitmap.recycle()

            if (decoded.isNullOrBlank()) {
                Result.failure(IllegalStateException("No readable QR code was found in the selected image."))
            } else {
                Result.success(decoded)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveQrPngToDevice(
        context: Context,
        bitmap: Bitmap,
        fileNamePrefix: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val safeName = "${fileNamePrefix}_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/QR Mini Pay")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Failed to create MediaStore image entry."))

                resolver.openOutputStream(imageUri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        return@withContext Result.failure(IllegalStateException("Failed to encode PNG."))
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Failed to open output stream."))

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(imageUri, values, null, null)
                Result.success("Saved to Pictures/QR Mini Pay/$safeName")
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
                val studioDir = File(dir, "QR Mini Pay").apply { mkdirs() }
                val file = File(studioDir, safeName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                Result.success("Saved to ${file.absolutePath}")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createShareQrUri(
        context: Context,
        bitmap: Bitmap,
        fileNamePrefix: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val shareDir = File(context.cacheDir, "shared_qr").apply { mkdirs() }
            // Clean older temporary files so cache stays tidy
            shareDir.listFiles()?.forEach { oldFile ->
                if (System.currentTimeMillis() - oldFile.lastModified() > 3600_000L) {
                    oldFile.delete()
                }
            }
            val file = File(shareDir, "${fileNamePrefix}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    return@withContext Result.failure(IllegalStateException("Failed to encode PNG for sharing."))
                }
            }
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            Result.success(contentUri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun runSelfTestDiagnostics(
        upiId: String,
        payeeName: String,
        amount: Double
    ): DiagnosticRoundTripResult {
        val start = System.currentTimeMillis()
        val uri = UpiUriUtils.buildUpiPaymentUri(upiId, payeeName, amount)
        val bitmap = generateQrBitmap(uri, 512)
        val decoded = decodeQrFromBitmap(bitmap)
        bitmap.recycle()
        val parsed = decoded?.let { UpiUriUtils.parseUpiPaymentUri(it) }
        val duration = System.currentTimeMillis() - start

        val matches = decoded == uri &&
            parsed != null &&
            parsed.upiId == upiId.trim().lowercase() &&
            parsed.amount == amount

        return DiagnosticRoundTripResult(
            success = matches,
            encodedUri = uri,
            decodedUri = decoded,
            parsedUpi = parsed,
            durationMs = duration,
            message = if (matches) {
                "Round-trip QR encode + decode verified (${duration}ms). URI & amount match."
            } else {
                "Round-trip verification mismatch."
            }
        )
    }
}
