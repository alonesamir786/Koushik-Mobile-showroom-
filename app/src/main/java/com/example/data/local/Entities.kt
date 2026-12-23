package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.AccountStatus
import com.example.core.AttendanceRecord
import com.example.core.UserProfile
import com.example.core.UserRole

@Entity(tableName = "users")
data class UserEntity(
  @PrimaryKey val userId: String,
  val fullName: String,
  val role: String,
  val mobileNumber: String,
  val dateOfBirth: String,
  val address: String,
  val joiningDate: String,
  val profilePhotoPath: String?,
  val passwordHash: String,
  val status: String,
  val createdBy: String?,
  val createdAtMillis: Long
) {
  fun toDomain(): UserProfile = UserProfile(
    userId = userId,
    fullName = fullName,
    role = UserRole.fromDb(role),
    mobileNumber = mobileNumber,
    dateOfBirth = dateOfBirth,
    address = address,
    joiningDate = joiningDate,
    profilePhotoPath = profilePhotoPath,
    status = AccountStatus.fromDb(status),
    createdBy = createdBy,
    createdAtMillis = createdAtMillis
  )
}

@Entity(
  tableName = "attendance",
  foreignKeys = [
    ForeignKey(
      entity = UserEntity::class,
      parentColumns = ["userId"],
      childColumns = ["userId"],
      onDelete = ForeignKey.CASCADE
    )
  ],
  indices = [
    Index(value = ["userId", "attendanceDate"], unique = true),
    Index(value = ["attendanceDate"])
  ]
)
data class AttendanceEntity(
  @PrimaryKey val id: String,
  val userId: String,
  val attendanceDate: String,
  val checkInTimeMillis: Long?,
  val checkInPhotoPath: String?,
  val checkInLat: Double?,
  val checkInLng: Double?,
  val checkInAccuracyMeters: Double?,
  val checkInAddress: String?,
  val checkOutTimeMillis: Long?,
  val checkOutPhotoPath: String?,
  val checkOutLat: Double?,
  val checkOutLng: Double?,
  val checkOutAccuracyMeters: Double?,
  val checkOutAddress: String?,
  val totalDurationMinutes: Int?,
  @ColumnInfo(defaultValue = "1") val checkInSynced: Boolean = true,
  @ColumnInfo(defaultValue = "1") val checkOutSynced: Boolean = true
) {
  fun toDomain(): AttendanceRecord = AttendanceRecord(
    id = id,
    userId = userId,
    attendanceDate = attendanceDate,
    checkInTimeMillis = checkInTimeMillis,
    checkInPhotoPath = checkInPhotoPath,
    checkInLat = checkInLat,
    checkInLng = checkInLng,
    checkInAccuracyMeters = checkInAccuracyMeters,
    checkInAddress = checkInAddress,
    checkOutTimeMillis = checkOutTimeMillis,
    checkOutPhotoPath = checkOutPhotoPath,
    checkOutLat = checkOutLat,
    checkOutLng = checkOutLng,
    checkOutAccuracyMeters = checkOutAccuracyMeters,
    checkOutAddress = checkOutAddress,
    totalDurationMinutes = totalDurationMinutes
  )
}

fun UserProfile.toEntity(passwordHash: String = ""): UserEntity = UserEntity(
  userId = userId,
  fullName = fullName,
  role = role.dbValue,
  mobileNumber = mobileNumber,
  dateOfBirth = dateOfBirth,
  address = address,
  joiningDate = joiningDate,
  profilePhotoPath = profilePhotoPath,
  passwordHash = passwordHash,
  status = status.dbValue,
  createdBy = createdBy,
  createdAtMillis = createdAtMillis
)

fun AttendanceRecord.toEntity(): AttendanceEntity = AttendanceEntity(
  id = id,
  userId = userId,
  attendanceDate = attendanceDate,
  checkInTimeMillis = checkInTimeMillis,
  checkInPhotoPath = checkInPhotoPath,
  checkInLat = checkInLat,
  checkInLng = checkInLng,
  checkInAccuracyMeters = checkInAccuracyMeters,
  checkInAddress = checkInAddress,
  checkOutTimeMillis = checkOutTimeMillis,
  checkOutPhotoPath = checkOutPhotoPath,
  checkOutLat = checkOutLat,
  checkOutLng = checkOutLng,
  checkOutAccuracyMeters = checkOutAccuracyMeters,
  checkOutAddress = checkOutAddress,
  totalDurationMinutes = totalDurationMinutes
)
