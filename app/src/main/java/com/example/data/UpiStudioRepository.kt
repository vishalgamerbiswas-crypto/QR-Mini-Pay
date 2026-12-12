package com.example.data

import com.example.data.local.AppDao
import com.example.data.local.PreferencesRepository
import com.example.data.local.QrHistoryEntity
import com.example.data.local.UpiProfileEntity
import com.example.domain.IstDateTimeUtils
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow

class UpiStudioRepository(
    private val dao: AppDao,
    private val preferences: PreferencesRepository
) {
    val allHistory: Flow<List<QrHistoryEntity>> = dao.observeAllHistory()
    val savedHistoryCount: Flow<Int> = dao.observeHistoryCount()
    val activeProfile: Flow<UpiProfileEntity?> = dao.observeDefaultProfile()
    val themePreference: Flow<ThemePreference> = preferences.themePreference
    val totalGeneratedLifetime: Flow<Int> = preferences.totalGeneratedLifetime

    fun observeTodayCount(): Flow<Int> = dao.observeTodayCount(IstDateTimeUtils.todayDateKey())

    suspend fun saveUpiProfile(upiId: String, payeeName: String) {
        dao.upsertProfile(
            UpiProfileEntity(
                id = "default",
                upiId = upiId.trim().lowercase(),
                payeeName = payeeName.trim(),
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordGeneratedQr(
        upiId: String,
        payeeName: String,
        amount: Double,
        paymentUri: String
    ): Long {
        val now = System.currentTimeMillis()
        val entry = QrHistoryEntity(
            upiId = upiId,
            payeeName = payeeName,
            amount = amount,
            paymentUri = paymentUri,
            createdAtMillis = now,
            createdDateIst = IstDateTimeUtils.formatIstDateKey(now)
        )
        val id = dao.insertHistory(entry)
        preferences.incrementTotalGenerated()
        return id
    }

    suspend fun deleteHistoryItem(id: Long) {
        dao.deleteHistoryById(id)
    }

    suspend fun clearAllHistory() {
        dao.clearAllHistory()
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        preferences.setThemePreference(preference)
    }
}
