package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

import androidx.room.Transaction

@Dao
interface AppDao {
    @Query("SELECT * FROM protected_profiles ORDER BY addedAt DESC")
    fun observeProtectedProfiles(): Flow<List<ProtectedProfileEntity>>

    @Query("SELECT userId FROM protected_profiles")
    fun observeProtectedIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProtectedProfile(profile: ProtectedProfileEntity)

    @Query("DELETE FROM protected_profiles WHERE userId = :userId")
    suspend fun removeProtectedProfile(userId: String)

    @Query("SELECT * FROM action_logs WHERE ownerUserId = :ownerUserId ORDER BY createdAt DESC LIMIT 100")
    fun observeRecentLogs(ownerUserId: String): Flow<List<ActionLogEntity>>

    @Insert
    suspend fun insertActionLog(log: ActionLogEntity)

    @Query("SELECT * FROM analytics_snapshots WHERE ownerUserId = :ownerUserId ORDER BY recordedAt ASC LIMIT 20")
    fun observeAnalyticsSnapshots(ownerUserId: String): Flow<List<AnalyticsSnapshotEntity>>

    @Query("SELECT COUNT(*) FROM action_logs WHERE ownerUserId = :ownerUserId AND actionType IN ('FOLLOW', 'UNFOLLOW')")
    fun observeCompletedActionCount(ownerUserId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM action_logs WHERE ownerUserId = :ownerUserId AND actionType IN ('FOLLOW', 'UNFOLLOW')")
    suspend fun getCompletedActionCount(ownerUserId: String): Int

    @Insert
    suspend fun insertSnapshot(snapshot: AnalyticsSnapshotEntity)

    @Query("SELECT * FROM saved_accounts ORDER BY lastUsedAt DESC")
    fun observeSavedAccounts(): Flow<List<SavedAccountEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedAccount(account: SavedAccountEntity)

    @Query("DELETE FROM saved_accounts WHERE userId = :userId")
    suspend fun deleteSavedAccount(userId: String)

    @Query("SELECT * FROM service_packages WHERE active = 1 ORDER BY serviceType ASC, quantity ASC, priceSom ASC")
    fun observeActiveServicePackages(): Flow<List<ServicePackageEntity>>

    @Query("SELECT * FROM service_packages ORDER BY serviceType ASC, quantity ASC, priceSom ASC")
    fun observeAllServicePackages(): Flow<List<ServicePackageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertServicePackages(packages: List<ServicePackageEntity>)

    @Query("DELETE FROM service_packages")
    suspend fun clearAllServicePackages()

    @Transaction
    suspend fun replaceAllServicePackages(packages: List<ServicePackageEntity>) {
        clearAllServicePackages()
        if (packages.isNotEmpty()) {
            upsertServicePackages(packages)
        }
    }
}
