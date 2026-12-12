package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.NumberFormat
import java.util.Locale

data class UpiValidationResult(
    val isValid: Boolean,
    val normalizedUpiId: String,
    val errorMessage: String? = null
)

data class ParsedUpiUri(
    val rawUri: String,
    val upiId: String,
    val payeeName: String,
    val amount: Double?,
    val currency: String,
    val note: String,
    val isValidUpiId: Boolean,
    val validationNote: String
)

object UpiUriUtils {

    private val UPI_ID_REGEX = Regex("^[a-zA-Z0-9._\\-]{2,256}@[a-zA-Z]{2,64}$")
    const val MAX_UPI_AMOUNT = 1000000.0
    const val RECOMMENDED_UPI_LIMIT = 100000.0

    fun validateUpiId(rawInput: String): UpiValidationResult {
        val trimmed = rawInput.trim().lowercase(Locale.ROOT)
        if (trimmed.isEmpty()) {
            return UpiValidationResult(
                isValid = false,
                normalizedUpiId = "",
                errorMessage = "Enter a UPI ID (for example, merchant@okaxis)."
            )
        }
        if (trimmed.contains(" ")) {
            return UpiValidationResult(
                isValid = false,
                normalizedUpiId = trimmed,
                errorMessage = "UPI ID cannot contain spaces."
            )
        }
        val atCount = trimmed.count { it == '@' }
        if (atCount != 1) {
            return UpiValidationResult(
                isValid = false,
                normalizedUpiId = trimmed,
                errorMessage = "UPI ID must contain exactly one '@' symbol (example: name@bank)."
            )
        }
        if (!UPI_ID_REGEX.matches(trimmed)) {
            return UpiValidationResult(
                isValid = false,
                normalizedUpiId = trimmed,
                errorMessage = "Invalid UPI format. Use letters, numbers, '.', '_', '-' before '@' and letters after '@'."
            )
        }
        return UpiValidationResult(
            isValid = true,
            normalizedUpiId = trimmed,
            errorMessage = null
        )
    }

    fun parsePositiveAmount(rawInput: String): Double? {
        val cleaned = rawInput.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        val parsed = cleaned.toBigDecimalOrNull() ?: return null
        if (parsed <= BigDecimal.ZERO) return null
        val scaled = parsed.setScale(2, RoundingMode.HALF_UP)
        val doubleVal = scaled.toDouble()
        if (doubleVal <= 0.0 || doubleVal > MAX_UPI_AMOUNT) return null
        return doubleVal
    }

    fun formatAmountForUri(amount: Double): String {
        val bd = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (bd.scale() <= 0) {
            bd.toPlainString()
        } else {
            BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).toPlainString()
        }
    }

    fun formatInrDisplay(amount: Double): String {
        val indiaLocale = Locale("en", "IN")
        val formatter = NumberFormat.getNumberInstance(indiaLocale).apply {
            minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
            maximumFractionDigits = 2
        }
        return "₹${formatter.format(amount)}"
    }

    fun buildUpiPaymentUri(
        upiId: String,
        payeeName: String,
        amount: Double
    ): String {
        val encodedPa = encodeQueryParam(upiId.trim())
        val trimmedName = payeeName.trim()
        val encodedAm = encodeQueryParam(formatAmountForUri(amount))

        return buildString {
            append("upi://pay?pa=")
            append(encodedPa)
            if (trimmedName.isNotEmpty()) {
                append("&pn=")
                append(encodeQueryParam(trimmedName))
            }
            append("&am=")
            append(encodedAm)
            append("&cu=INR")
        }
    }

    fun parseUpiPaymentUri(rawText: String): ParsedUpiUri? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null

        val parsedUri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return null
        }

        val scheme = parsedUri.scheme?.lowercase(Locale.ROOT)
        val host = parsedUri.host?.lowercase(Locale.ROOT)
        if (scheme != "upi" || host != "pay") {
            return null
        }

        val queryParams = parseQueryParams(parsedUri.rawQuery.orEmpty())
        val pa = queryParams["pa"].orEmpty().trim()
        val pn = queryParams["pn"].orEmpty().trim()
        val amRaw = queryParams["am"].orEmpty().trim()
        val cu = queryParams["cu"].orEmpty().ifBlank { "INR" }
        val tn = queryParams["tn"].orEmpty().trim()

        val upiValidation = validateUpiId(pa)
        val parsedAmount = if (amRaw.isNotEmpty()) parsePositiveAmount(amRaw) else null

        val note = when {
            !upiValidation.isValid -> upiValidation.errorMessage ?: "Missing or invalid UPI ID (pa)."
            amRaw.isNotEmpty() && parsedAmount == null -> "Payment URI has an invalid amount parameter."
            else -> "Valid UPI payment URI structure (format only — does not verify account ownership)."
        }

        return ParsedUpiUri(
            rawUri = trimmed,
            upiId = upiValidation.normalizedUpiId,
            payeeName = pn,
            amount = parsedAmount,
            currency = cu,
            note = tn,
            isValidUpiId = upiValidation.isValid,
            validationNote = note
        )
    }

    private fun parseQueryParams(encodedQuery: String): Map<String, String> {
        if (encodedQuery.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        encodedQuery.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = decodeQueryParam(pair.substring(0, idx)).lowercase(Locale.ROOT)
                val value = decodeQueryParam(pair.substring(idx + 1))
                result[key] = value
            }
        }
        return result
    }

    private fun encodeQueryParam(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }

    private fun decodeQueryParam(value: String): String {
        return try {
            URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            value
        }
    }
}
