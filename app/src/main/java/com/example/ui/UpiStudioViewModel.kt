package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.UpiStudioRepository
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.QrHistoryEntity
import com.example.data.local.UpiProfileEntity
import com.example.domain.IstDateTimeUtils
import com.example.domain.ParsedUpiUri
import com.example.domain.UpiUriUtils
import com.example.qr.DiagnosticRoundTripResult
import com.example.qr.QrCodeEngine
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AmountFilter(val label: String) {
    ALL("All"),
    UP_TO_50("≤ ₹50"),
    FROM_51_TO_500("₹51–₹500"),
    ABOVE_500("> ₹500")
}

enum class DateFilter(val label: String) {
    ALL("All Dates"),
    TODAY("Today (IST)"),
    LAST_7_DAYS("7 Days"),
    LAST_30_DAYS("30 Days")
}

data class StudioStats(
    val totalGeneratedLifetime: Int = 0,
    val todayGeneratedIst: Int = 0,
    val savedHistoryCount: Int = 0
)

data class GeneratedQrPayload(
    val upiId: String,
    val payeeName: String,
    val amount: Double,
    val paymentUri: String,
    val createdAtMillis: Long,
    val qrBitmap: Bitmap
)

data class ImportedQrInspection(
    val decodedRawText: String,
    val parsedUpi: ParsedUpiUri?,
    val errorMessage: String?
)

data class GeneratorUiState(
    val upiIdInput: String = "",
    val payeeNameInput: String = "",
    val amountInput: String = "",
    val upiIdError: String? = null,
    val amountError: String? = null,
    val isGenerating: Boolean = false,
    val generatedQr: GeneratedQrPayload? = null,
    val isDecodingUpload: Boolean = false,
    val importedInspection: ImportedQrInspection? = null
)

data class HistoryFilterState(
    val searchQuery: String = "",
    val amountFilter: AmountFilter = AmountFilter.ALL,
    val dateFilter: DateFilter = DateFilter.ALL
)

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class LaunchShareIntent(val uri: Uri, val summaryText: String) : UiEvent
}

class UpiStudioViewModel(
    private val repository: UpiStudioRepository
) : ViewModel() {

    private val _events = MutableSharedFlow<UiEvent>()
    val events = _events.asSharedFlow()

    val savedProfile: StateFlow<UpiProfileEntity?> = repository.activeProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val themePreference: StateFlow<ThemePreference> = repository.themePreference
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemePreference.SYSTEM)

    val stats: StateFlow<StudioStats> = combine(
        repository.totalGeneratedLifetime,
        repository.observeTodayCount(),
        repository.savedHistoryCount
    ) { lifetime, today, saved ->
        StudioStats(
            totalGeneratedLifetime = maxOf(lifetime, saved),
            todayGeneratedIst = today,
            savedHistoryCount = saved
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StudioStats())

    private val _generatorState = MutableStateFlow(GeneratorUiState())
    val generatorState: StateFlow<GeneratorUiState> = _generatorState.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilterState())
    val historyFilter: StateFlow<HistoryFilterState> = _historyFilter.asStateFlow()

    val allHistory: StateFlow<List<QrHistoryEntity>> = repository.allHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val filteredHistory: StateFlow<List<QrHistoryEntity>> = combine(
        repository.allHistory,
        _historyFilter
    ) { items, filter ->
        val query = filter.searchQuery.trim().lowercase()
        val todayKey = IstDateTimeUtils.todayDateKey()
        val sevenDaysCutoff = IstDateTimeUtils.startOfIstDayDaysAgo(6)
        val thirtyDaysCutoff = IstDateTimeUtils.startOfIstDayDaysAgo(29)

        items.filter { item ->
            val matchesQuery = if (query.isEmpty()) {
                true
            } else {
                item.upiId.lowercase().contains(query) ||
                    item.payeeName.lowercase().contains(query) ||
                    UpiUriUtils.formatAmountForUri(item.amount).contains(query) ||
                    item.paymentUri.lowercase().contains(query)
            }

            val matchesAmount = when (filter.amountFilter) {
                AmountFilter.ALL -> true
                AmountFilter.UP_TO_50 -> item.amount <= 50.0
                AmountFilter.FROM_51_TO_500 -> item.amount > 50.0 && item.amount <= 500.0
                AmountFilter.ABOVE_500 -> item.amount > 500.0
            }

            val matchesDate = when (filter.dateFilter) {
                DateFilter.ALL -> true
                DateFilter.TODAY -> item.createdDateIst == todayKey
                DateFilter.LAST_7_DAYS -> item.createdAtMillis >= sevenDaysCutoff
                DateFilter.LAST_30_DAYS -> item.createdAtMillis >= thirtyDaysCutoff
            }

            matchesQuery && matchesAmount && matchesDate
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedHistoryEntry = MutableStateFlow<QrHistoryEntity?>(null)
    val selectedHistoryEntry: StateFlow<QrHistoryEntity?> = _selectedHistoryEntry.asStateFlow()

    private val _selectedHistoryBitmap = MutableStateFlow<Bitmap?>(null)
    val selectedHistoryBitmap: StateFlow<Bitmap?> = _selectedHistoryBitmap.asStateFlow()

    private val _diagnosticResult = MutableStateFlow<DiagnosticRoundTripResult?>(null)
    val diagnosticResult: StateFlow<DiagnosticRoundTripResult?> = _diagnosticResult.asStateFlow()

    private var profileSyncedOnce = false

    init {
        viewModelScope.launch {
            repository.activeProfile.collect { profile ->
                if (profile != null && (!profileSyncedOnce || _generatorState.value.upiIdInput.isBlank())) {
                    profileSyncedOnce = true
                    _generatorState.update { state ->
                        state.copy(
                            upiIdInput = profile.upiId,
                            payeeNameInput = profile.payeeName,
                            upiIdError = null
                        )
                    }
                }
            }
        }
    }

    fun updateUpiIdInput(value: String) {
        _generatorState.update { it.copy(upiIdInput = value, upiIdError = null) }
    }

    fun updatePayeeNameInput(value: String) {
        _generatorState.update { it.copy(payeeNameInput = value) }
    }

    fun updateAmountInput(value: String) {
        // Never modify UPI ID when amount changes
        val filtered = value.filter { it.isDigit() || it == '.' }
        val dotCount = filtered.count { it == '.' }
        val sanitized = if (dotCount <= 1) filtered else _generatorState.value.amountInput
        _generatorState.update { it.copy(amountInput = sanitized, amountError = null) }
    }

    fun saveUpiProfile(upiIdRaw: String, payeeNameRaw: String, onSuccess: () -> Unit = {}) {
        val validation = UpiUriUtils.validateUpiId(upiIdRaw)
        if (!validation.isValid) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage(validation.errorMessage ?: "Invalid UPI ID format."))
            }
            return
        }
        val cleanName = payeeNameRaw.trim()
        viewModelScope.launch {
            repository.saveUpiProfile(validation.normalizedUpiId, cleanName)
            _generatorState.update {
                it.copy(
                    upiIdInput = validation.normalizedUpiId,
                    payeeNameInput = cleanName,
                    upiIdError = null
                )
            }
            _events.emit(UiEvent.ShowMessage("UPI profile saved on device."))
            onSuccess()
        }
    }

    fun selectQuickAmount(amount: Double) {
        val formatted = UpiUriUtils.formatAmountForUri(amount)
        _generatorState.update { it.copy(amountInput = formatted, amountError = null) }
        generateQr()
    }

    fun generateQr() {
        val current = _generatorState.value
        val upiValidation = UpiUriUtils.validateUpiId(current.upiIdInput)
        val parsedAmount = UpiUriUtils.parsePositiveAmount(current.amountInput)

        val amountError = when {
            current.amountInput.isBlank() -> "Enter a payment amount."
            parsedAmount == null -> "Enter a valid positive amount (up to ₹10,00,000)."
            else -> null
        }

        if (!upiValidation.isValid || parsedAmount == null) {
            _generatorState.update {
                it.copy(
                    upiIdError = upiValidation.errorMessage,
                    amountError = amountError
                )
            }
            return
        }

        val normalizedUpi = upiValidation.normalizedUpiId
        val payeeName = current.payeeNameInput.trim()

        viewModelScope.launch {
            _generatorState.update { it.copy(isGenerating = true, upiIdError = null, amountError = null) }
            val paymentUri = UpiUriUtils.buildUpiPaymentUri(
                upiId = normalizedUpi,
                payeeName = payeeName,
                amount = parsedAmount
            )
            val bitmap = withContext(Dispatchers.Default) {
                QrCodeEngine.generateQrBitmap(paymentUri, 720)
            }
            val now = System.currentTimeMillis()
            repository.recordGeneratedQr(
                upiId = normalizedUpi,
                payeeName = payeeName,
                amount = parsedAmount,
                paymentUri = paymentUri
            )
            // Also remember UPI ID automatically if user didn't have one saved yet
            if (savedProfile.value == null) {
                repository.saveUpiProfile(normalizedUpi, payeeName)
            }
            _generatorState.update {
                it.copy(
                    upiIdInput = normalizedUpi,
                    isGenerating = false,
                    generatedQr = GeneratedQrPayload(
                        upiId = normalizedUpi,
                        payeeName = payeeName,
                        amount = parsedAmount,
                        paymentUri = paymentUri,
                        createdAtMillis = now,
                        qrBitmap = bitmap
                    )
                )
            }
        }
    }

    fun resetForAnotherQr() {
        _generatorState.update {
            it.copy(
                amountInput = "",
                amountError = null,
                generatedQr = null
            )
        }
    }

    fun inspectUploadedQrImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            _generatorState.update { it.copy(isDecodingUpload = true, importedInspection = null) }
            val decodeResult = QrCodeEngine.decodeQrFromUri(context, uri)
            decodeResult.fold(
                onSuccess = { rawText ->
                    val parsed = UpiUriUtils.parseUpiPaymentUri(rawText)
                    val inspection = if (parsed == null) {
                        ImportedQrInspection(
                            decodedRawText = rawText,
                            parsedUpi = null,
                            errorMessage = "Decoded QR is not a UPI payment URI (must start with upi://pay)."
                        )
                    } else if (!parsed.isValidUpiId) {
                        ImportedQrInspection(
                            decodedRawText = rawText,
                            parsedUpi = parsed,
                            errorMessage = parsed.validationNote
                        )
                    } else {
                        ImportedQrInspection(
                            decodedRawText = rawText,
                            parsedUpi = parsed,
                            errorMessage = null
                        )
                    }
                    _generatorState.update {
                        it.copy(isDecodingUpload = false, importedInspection = inspection)
                    }
                },
                onFailure = { error ->
                    _generatorState.update {
                        it.copy(
                            isDecodingUpload = false,
                            importedInspection = ImportedQrInspection(
                                decodedRawText = "",
                                parsedUpi = null,
                                errorMessage = error.message ?: "Unable to decode QR code from image."
                            )
                        )
                    }
                }
            )
        }
    }

    fun applyInspectedUpiAndGenerate(parsed: ParsedUpiUri) {
        if (!parsed.isValidUpiId) return
        val amountText = parsed.amount?.let { UpiUriUtils.formatAmountForUri(it) }
            ?: _generatorState.value.amountInput.ifBlank { "100" }
        _generatorState.update {
            it.copy(
                upiIdInput = parsed.upiId,
                payeeNameInput = parsed.payeeName.ifBlank { it.payeeNameInput },
                amountInput = amountText,
                upiIdError = null,
                amountError = null,
                importedInspection = null
            )
        }
        generateQr()
    }

    fun dismissImportedInspection() {
        _generatorState.update { it.copy(importedInspection = null) }
    }

    fun downloadQrPng(
        context: Context,
        paymentUri: String,
        payeeName: String,
        upiId: String,
        amount: Double
    ) {
        viewModelScope.launch {
            val formattedAmount = UpiUriUtils.formatInrDisplay(amount)
            val cardBitmap = withContext(Dispatchers.Default) {
                QrCodeEngine.createShareableQrCardBitmap(
                    qrContent = paymentUri,
                    payeeName = payeeName,
                    upiId = upiId,
                    formattedAmount = formattedAmount
                )
            }
            val result = QrCodeEngine.saveQrPngToDevice(
                context = context,
                bitmap = cardBitmap,
                fileNamePrefix = "UPI_${UpiUriUtils.formatAmountForUri(amount)}"
            )
            cardBitmap.recycle()
            result.fold(
                onSuccess = { msg -> _events.emit(UiEvent.ShowMessage(msg)) },
                onFailure = { err -> _events.emit(UiEvent.ShowMessage(err.message ?: "Failed to save PNG.")) }
            )
        }
    }

    fun shareQrPng(
        context: Context,
        paymentUri: String,
        payeeName: String,
        upiId: String,
        amount: Double
    ) {
        viewModelScope.launch {
            val formattedAmount = UpiUriUtils.formatInrDisplay(amount)
            val cardBitmap = withContext(Dispatchers.Default) {
                QrCodeEngine.createShareableQrCardBitmap(
                    qrContent = paymentUri,
                    payeeName = payeeName,
                    upiId = upiId,
                    formattedAmount = formattedAmount
                )
            }
            val uriResult = QrCodeEngine.createShareQrUri(
                context = context,
                bitmap = cardBitmap,
                fileNamePrefix = "UPI_${UpiUriUtils.formatAmountForUri(amount)}"
            )
            cardBitmap.recycle()
            uriResult.fold(
                onSuccess = { uri ->
                    val label = payeeName.ifBlank { upiId }
                    val summary = "Pay $formattedAmount to $label ($upiId) via UPI.\n$paymentUri"
                    _events.emit(UiEvent.LaunchShareIntent(uri, summary))
                },
                onFailure = { err ->
                    _events.emit(UiEvent.ShowMessage(err.message ?: "Failed to prepare QR for sharing."))
                }
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _historyFilter.update { it.copy(searchQuery = query) }
    }

    fun updateAmountFilter(filter: AmountFilter) {
        _historyFilter.update { it.copy(amountFilter = filter) }
    }

    fun updateDateFilter(filter: DateFilter) {
        _historyFilter.update { it.copy(dateFilter = filter) }
    }

    fun openHistoryDetail(entry: QrHistoryEntity) {
        _selectedHistoryEntry.value = entry
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                QrCodeEngine.generateQrBitmap(entry.paymentUri, 720)
            }
            _selectedHistoryBitmap.value = bmp
        }
    }

    fun closeHistoryDetail() {
        _selectedHistoryEntry.value = null
        _selectedHistoryBitmap.value = null
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch {
            repository.deleteHistoryItem(id)
            if (_selectedHistoryEntry.value?.id == id) {
                closeHistoryDetail()
            }
            _events.emit(UiEvent.ShowMessage("History entry deleted."))
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllHistory()
            closeHistoryDetail()
            _events.emit(UiEvent.ShowMessage("All QR history cleared."))
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            repository.setThemePreference(preference)
        }
    }

    fun runRoundTripSelfTest() {
        val activeUpi = savedProfile.value?.upiId?.takeIf { it.isNotBlank() }
            ?: _generatorState.value.upiIdInput.takeIf { UpiUriUtils.validateUpiId(it).isValid }
            ?: "studio.verify@okaxis"
        val activeName = savedProfile.value?.payeeName?.takeIf { it.isNotBlank() }
            ?: "QR Mini Pay"
        val testAmount = 149.50

        viewModelScope.launch {
            val res = withContext(Dispatchers.Default) {
                QrCodeEngine.runSelfTestDiagnostics(activeUpi, activeName, testAmount)
            }
            _diagnosticResult.value = res
        }
    }

    fun showMessage(msg: String) {
        viewModelScope.launch {
            _events.emit(UiEvent.ShowMessage(msg))
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appContext = context.applicationContext
            val db = AppDatabase.getInstance(appContext)
            val prefs = PreferencesRepository(appContext)
            val repo = UpiStudioRepository(db.appDao(), prefs)
            return UpiStudioViewModel(repo) as T
        }
    }
}
