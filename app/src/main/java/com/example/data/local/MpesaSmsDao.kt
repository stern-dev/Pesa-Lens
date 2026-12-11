package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MpesaSmsDao {

    @Query("SELECT * FROM mpesa_sms_records ORDER BY timestamp_millis DESC")
    fun observeAll(): Flow<List<MpesaSmsEntity>>

    @Query("SELECT COUNT(*) FROM mpesa_sms_records WHERE imported_to_ledger = 0")
    fun observeUnimportedCount(): Flow<Int>

    @Query("SELECT * FROM mpesa_sms_records WHERE imported_to_ledger = 0 ORDER BY timestamp_millis DESC")
    suspend fun getUnimported(): List<MpesaSmsEntity>

    @Query("SELECT * FROM mpesa_sms_records WHERE transaction_code = :code LIMIT 1")
    suspend fun findByTransactionCode(code: String): MpesaSmsEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreDuplicates(records: List<MpesaSmsEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreDuplicate(record: MpesaSmsEntity): Long

    @Query("UPDATE mpesa_sms_records SET imported_to_ledger = 1, linked_account_id = :accountId WHERE transaction_code IN (:codes)")
    suspend fun markAsImported(codes: List<String>, accountId: String)

    @Query("DELETE FROM mpesa_sms_records WHERE transaction_code = :code")
    suspend fun deleteByCode(code: String)

    @Query("DELETE FROM mpesa_sms_records")
    suspend fun clearAll()
}
