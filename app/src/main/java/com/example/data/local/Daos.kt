package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
  @Query("SELECT COUNT(*) FROM users")
  suspend fun countUsers(): Int

  @Query("SELECT * FROM users ORDER BY CASE role WHEN 'owner' THEN 0 WHEN 'manager' THEN 1 ELSE 2 END, userId ASC")
  fun observeAllUsers(): Flow<List<UserEntity>>

  @Query("SELECT * FROM users WHERE userId = :userId LIMIT 1")
  fun observeUserById(userId: String): Flow<UserEntity?>

  @Query("SELECT * FROM users WHERE userId = :userId LIMIT 1")
  suspend fun getUserById(userId: String): UserEntity?

  @Query("SELECT userId FROM users")
  suspend fun getAllUserIds(): List<String>

  @Query("SELECT * FROM users WHERE userId IN (:userIds)")
  suspend fun getUsersByIds(userIds: List<String>): List<UserEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertUser(user: UserEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertUsers(users: List<UserEntity>)

  @Query("UPDATE users SET status = :status WHERE userId = :userId")
  suspend fun updateStatus(userId: String, status: String)

  @Query("UPDATE users SET profilePhotoPath = :photoPath WHERE userId = :userId")
  suspend fun updateProfilePhoto(userId: String, photoPath: String?)

  @Query("UPDATE users SET passwordHash = :passwordHash WHERE userId = :userId")
  suspend fun updatePasswordHash(userId: String, passwordHash: String)

  @Query("DELETE FROM users WHERE userId = :userId")
  suspend fun deleteUser(userId: String)

  @Query("DELETE FROM users")
  suspend fun clearAll()
}

@Dao
interface AttendanceDao {
  @Query("SELECT * FROM attendance ORDER BY attendanceDate DESC, checkInTimeMillis DESC")
  fun observeAllAttendance(): Flow<List<AttendanceEntity>>

  @Query("SELECT * FROM attendance WHERE userId = :userId ORDER BY attendanceDate DESC, checkInTimeMillis DESC")
  fun observeAttendanceForUser(userId: String): Flow<List<AttendanceEntity>>

  @Query("SELECT * FROM attendance WHERE userId = :userId AND attendanceDate = :date LIMIT 1")
  suspend fun getForUserAndDate(userId: String, date: String): AttendanceEntity?

  @Query("SELECT * FROM attendance WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): AttendanceEntity?

  @Query("SELECT * FROM attendance WHERE checkInSynced = 0 OR checkOutSynced = 0 ORDER BY attendanceDate ASC, checkInTimeMillis ASC")
  suspend fun getPendingSync(): List<AttendanceEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(entity: AttendanceEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entities: List<AttendanceEntity>)

  @Update
  suspend fun update(entity: AttendanceEntity)

  @Query("DELETE FROM attendance WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM attendance")
  suspend fun clearAll()
}
