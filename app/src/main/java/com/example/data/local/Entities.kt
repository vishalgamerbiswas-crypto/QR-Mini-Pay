package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "qr_history")
data class QrHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val upiId: String,
    val payeeName: String,
    val amount: Double,
    val paymentUri: String,
    val createdAtMillis: Long,
    val createdDateIst: String
)

@Entity(tableName = "upi_profiles")
data class UpiProfileEntity(
    @PrimaryKey val id: String = "default",
    val upiId: String,
    val payeeName: String,
    val updatedAtMillis: Long
)
