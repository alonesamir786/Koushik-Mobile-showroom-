package com.example.core

enum class UserRole(val dbValue: String, val idPrefix: String) {
  OWNER("owner", "OWN"),
  MANAGER("manager", "MGR"),
  STAFF("staff", "KMS");

  companion object {
    fun fromDb(value: String): UserRole =
      entries.firstOrNull { it.dbValue.equals(value, ignoreCase = true) } ?: STAFF
  }
}

const val INITIAL_OWNER_USER_ID = "KOUSHIK1"

enum class AccountStatus(val dbValue: String) {
  ACTIVE("active"),
  INACTIVE("inactive");

  companion object {
    fun fromDb(value: String): AccountStatus =
      if (value.equals("inactive", ignoreCase = true)) INACTIVE else ACTIVE
  }
}

enum class AppLanguage(val code: String, val displayLabel: String) {
  ENGLISH("en", "EN"),
  BENGALI("bn", "বাংলা");

  companion object {
    fun fromCode(code: String): AppLanguage =
      if (code == "bn") BENGALI else ENGLISH
  }
}

enum class ReportPeriod {
  DAILY,
  WEEKLY,
  MONTHLY
}

enum class UserFilter {
  ALL,
  ACTIVE,
  INACTIVE,
  STAFF,
  MANAGER
}

data class UserProfile(
  val userId: String,
  val fullName: String,
  val role: UserRole,
  val mobileNumber: String,
  val dateOfBirth: String,
  val address: String,
  val joiningDate: String,
  val profilePhotoPath: String?,
  val status: AccountStatus,
  val createdBy: String? = null,
  val createdAtMillis: Long = 0L
)

data class AttendanceRecord(
  val id: String,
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
  val totalDurationMinutes: Int?
) {
  val isCheckedIn: Boolean get() = checkInTimeMillis != null
  val isCheckedOut: Boolean get() = checkOutTimeMillis != null
  val isPendingCheckOut: Boolean get() = isCheckedIn && !isCheckedOut
}

data class LocationSnapshot(
  val latitude: Double,
  val longitude: Double,
  val accuracyMeters: Double,
  val address: String
)

data class MonthSummary(
  val monthIndexZeroBased: Int,
  val year: Int,
  val presentDays: Int,
  val absentDays: Int,
  val pendingDays: Int
)

sealed interface AppResult<out T> {
  data class Success<T>(val data: T) : AppResult<T>
  data class Error(val message: String) : AppResult<Nothing>
}
