package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MuseDao {
    // Site Credentials
    @Query("SELECT * FROM site_credentials ORDER BY createdAt DESC")
    fun observeCredentials(): Flow<List<SiteCredentialEntity>>

    @Query("SELECT * FROM site_credentials ORDER BY createdAt DESC")
    suspend fun getAllCredentialsOnce(): List<SiteCredentialEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCredential(entity: SiteCredentialEntity): Long

    @Query("DELETE FROM site_credentials WHERE id = :id")
    suspend fun deleteCredential(id: Long)

    // Saved Missions
    @Query("SELECT * FROM saved_missions ORDER BY isPreset ASC, createdAt DESC")
    fun observeMissions(): Flow<List<SavedMissionEntity>>

    @Query("SELECT COUNT(*) FROM saved_missions")
    suspend fun countMissions(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMission(entity: SavedMissionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMissions(entities: List<SavedMissionEntity>)

    @Query("DELETE FROM saved_missions WHERE id = :id")
    suspend fun deleteMission(id: Long)

    // Run History
    @Query("SELECT * FROM run_history ORDER BY timestamp DESC LIMIT 40")
    fun observeRunHistory(): Flow<List<RunHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRunHistory(entity: RunHistoryEntity): Long

    @Query("DELETE FROM run_history WHERE id = :id")
    suspend fun deleteRunHistory(id: Long)
}
