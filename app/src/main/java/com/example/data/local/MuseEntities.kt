package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "site_credentials")
data class SiteCredentialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val siteName: String,
    val domain: String,
    val loginUrl: String,
    val username: String,
    val encryptedPassword: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_missions")
data class SavedMissionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val prompt: String,
    val startUrl: String,
    val category: String,
    val isPreset: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "run_history")
data class RunHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goal: String,
    val startUrl: String,
    val finalUrl: String,
    val status: String,
    val summary: String,
    val stepCount: Int,
    val timestamp: Long = System.currentTimeMillis()
)
