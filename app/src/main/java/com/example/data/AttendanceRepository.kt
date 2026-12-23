package com.example.data

import com.example.core.AccountStatus
import com.example.core.AppResult
import com.example.core.AttendanceRecord
import com.example.core.AuthorizationPolicy
import com.example.core.DateUtils
import com.example.core.LocationSnapshot
import com.example.core.SecurityUtils
import com.example.core.UserProfile
import com.example.core.UserRole
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesManager
import com.example.data.local.UserEntity
import com.example.data.local.toEntity
import com.example.data.remote.SupabaseRemoteDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Unified repository enforcing Owner / Manager / Staff RBAC on EVERY action.
 * Automatically syncs with Supabase RPC + Storage when SUPABASE_URL and
 * SUPABASE_ANON_KEY are configured in Secrets; otherwise runs with full
 * functionality on the encrypted-password Room database.
 */
class AttendanceRepository(
  private val database: AppDatabase,
  private val preferences: PreferencesManager,
  val remote: SupabaseRemoteDataSource = SupabaseRemoteDataSource()
) {
  private val userDao = database.userDao()
  private val attendanceDao = database.attendanceDao()

  val isSupabaseConnected: Boolean get() = remote.isConfigured

  private var activeToken: String? = null

  fun observeUsers(): Flow<List<UserProfile>> =
    userDao.observeAllUsers().map { list -> list.map { it.toDomain() } }

  fun observeAllAttendance(): Flow<List<AttendanceRecord>> =
    attendanceDao.observeAllAttendance().map { list -> list.map { it.toDomain() } }

  fun observeAttendanceForUser(userId: String): Flow<List<AttendanceRecord>> =
    attendanceDao.observeAttendanceForUser(userId).map { list -> list.map { it.toDomain() } }

  suspend fun hasAnyUser(): Boolean = withContext(Dispatchers.IO) {
    if (isSupabaseConnected) {
      when (val res = remote.hasAnyUser()) {
        is AppResult.Success -> return@withContext res.data
        is AppResult.Error -> Unit
      }
    }
    userDao.countUsers() > 0
  }

  suspend fun restoreSession(): UserProfile? = withContext(Dispatchers.IO) {
    val stored = preferences.loadSession()
    val userId = stored.userId ?: return@withContext null
    activeToken = stored.token
    if (isSupabaseConnected && !stored.token.isNullOrBlank()) {
      syncFromRemote(stored.token)
    }
    val user = userDao.getUserById(userId)?.toDomain()
    if (user == null || user.status != AccountStatus.ACTIVE) {
      preferences.clearSession()
      activeToken = null
      null
    } else {
      user
    }
  }

  suspend fun lastRememberedUserId(): String = preferences.loadSession().let {
    if (it.rememberMe) it.lastUserId else ""
  }

  suspend fun suggestNextId(role: UserRole): String = withContext(Dispatchers.IO) {
    DateUtils.nextUserId(role, userDao.getAllUserIds())
  }

  suspend fun syncCurrentUserData(): AppResult<Unit> = withContext(Dispatchers.IO) {
    val token = activeToken ?: return@withContext AppResult.Success(Unit)
    if (!isSupabaseConnected) return@withContext AppResult.Success(Unit)
    syncFromRemote(token)
  }

  private suspend fun syncFromRemote(token: String): AppResult<Unit> {
    val usersRes = remote.listUsers(token)
    val attRes = remote.listAttendance(token)
    return if (usersRes is AppResult.Success && attRes is AppResult.Success) {
      userDao.clearAll()
      userDao.upsertUsers(usersRes.data.map { it.toEntity(passwordHash = "") })
      attendanceDao.clearAll()
      attendanceDao.upsertAll(attRes.data.map { it.toEntity() })
      AppResult.Success(Unit)
    } else {
      val msg = (usersRes as? AppResult.Error)?.message
        ?: (attRes as? AppResult.Error)?.message
        ?: "Sync failed"
      AppResult.Error(msg)
    }
  }

  suspend fun bootstrapFirstAccount(
    userId: String,
    fullName: String,
    role: UserRole,
    mobile: String,
    dob: String,
    address: String,
    joiningDate: String,
    password: String,
    localPhotoPath: String?
  ): AppResult<UserProfile> = withContext(Dispatchers.IO) {
    val cleanId = userId.trim().uppercase()
    if (cleanId.isBlank() || fullName.isBlank() || mobile.isBlank() || dob.isBlank()) {
      return@withContext AppResult.Error("Please fill all required fields")
    }
    if (role == UserRole.STAFF) {
      return@withContext AppResult.Error("Initial account must be Owner or Manager")
    }
    if (password.length < 8) {
      return@withContext AppResult.Error("Password must be at least 8 characters")
    }

    if (isSupabaseConnected) {
      val remotePhotoUrl = uploadPhotoIfPossible(localPhotoPath, "profiles/$cleanId.jpg")
      return@withContext when (
        val res = remote.bootstrapFirstUser(
          userId = cleanId,
          fullName = fullName.trim(),
          role = role,
          mobile = mobile.trim(),
          dob = dob.trim(),
          address = address.trim(),
          joiningDate = joiningDate.trim(),
          password = password,
          photoUrl = remotePhotoUrl
        )
      ) {
        is AppResult.Success -> {
          activeToken = res.data.token
          preferences.saveSession(res.data.user.userId, res.data.token, true)
          syncFromRemote(res.data.token)
          AppResult.Success(res.data.user)
        }
        is AppResult.Error -> res
      }
    }

    if (userDao.countUsers() > 0) {
      return@withContext AppResult.Error("Initial setup has already been completed")
    }
    val entity = UserEntity(
      userId = cleanId,
      fullName = fullName.trim(),
      role = role.dbValue,
      mobileNumber = mobile.trim(),
      dateOfBirth = dob.trim(),
      address = address.trim(),
      joiningDate = joiningDate.trim(),
      profilePhotoPath = localPhotoPath,
      passwordHash = SecurityUtils.hashPassword(password),
      status = AccountStatus.ACTIVE.dbValue,
      createdBy = null,
      createdAtMillis = System.currentTimeMillis()
    )
    userDao.insertUser(entity)
    val token = SecurityUtils.generateSessionToken()
    activeToken = token
    preferences.saveSession(cleanId, token, true)
    AppResult.Success(entity.toDomain())
  }

  suspend fun login(
    userId: String,
    password: String,
    rememberMe: Boolean
  ): AppResult<UserProfile> = withContext(Dispatchers.IO) {
    val cleanId = userId.trim().uppercase()
    if (cleanId.isBlank() || password.isBlank()) {
      return@withContext AppResult.Error("Enter both User ID and password")
    }

    if (isSupabaseConnected) {
      return@withContext when (val res = remote.login(cleanId, password)) {
        is AppResult.Success -> {
          activeToken = res.data.token
          preferences.saveSession(res.data.user.userId, res.data.token, rememberMe)
          syncFromRemote(res.data.token)
          AppResult.Success(res.data.user)
        }
        is AppResult.Error -> res
      }
    }

    val entity = userDao.getUserById(cleanId)
      ?: return@withContext AppResult.Error("Invalid User ID or password")
    if (!SecurityUtils.verifyPassword(password, entity.passwordHash)) {
      return@withContext AppResult.Error("Invalid User ID or password")
    }
    if (AccountStatus.fromDb(entity.status) != AccountStatus.ACTIVE) {
      return@withContext AppResult.Error("Account is deactivated. Contact Owner or Manager.")
    }
    val token = SecurityUtils.generateSessionToken()
    activeToken = token
    preferences.saveSession(cleanId, token, rememberMe)
    AppResult.Success(entity.toDomain())
  }

  suspend fun logout() = withContext(Dispatchers.IO) {
    val token = activeToken
    if (isSupabaseConnected && !token.isNullOrBlank()) {
      remote.logout(token)
    }
    activeToken = null
    preferences.clearSession()
  }

  suspend fun resetPasswordWithVerification(
    userId: String,
    dateOfBirth: String,
    mobileNumber: String,
    newPassword: String
  ): AppResult<Unit> = withContext(Dispatchers.IO) {
    val cleanId = userId.trim().uppercase()
    if (cleanId.isBlank() || dateOfBirth.isBlank() || mobileNumber.isBlank()) {
      return@withContext AppResult.Error("Fill all verification fields")
    }
    if (newPassword.length < 8) {
      return@withContext AppResult.Error("New password must be at least 8 characters")
    }

    if (isSupabaseConnected) {
      return@withContext remote.resetPassword(cleanId, dateOfBirth.trim(), mobileNumber.trim(), newPassword)
    }

    val entity = userDao.getUserById(cleanId)
      ?: return@withContext AppResult.Error("Verification details do not match")
    if (entity.dateOfBirth != dateOfBirth.trim() || entity.mobileNumber != mobileNumber.trim()) {
      return@withContext AppResult.Error("Verification details do not match")
    }
    userDao.updatePasswordHash(cleanId, SecurityUtils.hashPassword(newPassword))
    AppResult.Success(Unit)
  }

  suspend fun changeOwnPassword(
    actor: UserProfile,
    currentPassword: String,
    newPassword: String
  ): AppResult<Unit> = withContext(Dispatchers.IO) {
    if (newPassword.length < 8) {
      return@withContext AppResult.Error("New password must be at least 8 characters")
    }
    if (isSupabaseConnected) {
      val token = activeToken ?: return@withContext AppResult.Error("Session expired")
      return@withContext remote.changePassword(token, currentPassword, newPassword)
    }
    val entity = userDao.getUserById(actor.userId)
      ?: return@withContext AppResult.Error("Account not found")
    if (!SecurityUtils.verifyPassword(currentPassword, entity.passwordHash)) {
      return@withContext AppResult.Error("Current password is incorrect")
    }
    userDao.updatePasswordHash(actor.userId, SecurityUtils.hashPassword(newPassword))
    AppResult.Success(Unit)
  }

  suspend fun createUser(
    actor: UserProfile,
    userId: String,
    fullName: String,
    role: UserRole,
    mobile: String,
    dob: String,
    address: String,
    joiningDate: String,
    password: String,
    status: AccountStatus,
    localPhotoPath: String?
  ): AppResult<UserProfile> = withContext(Dispatchers.IO) {
    if (!AuthorizationPolicy.canCreateRole(actor, role)) {
      return@withContext AppResult.Error("Permission denied for creating ${role.dbValue} account")
    }
    val cleanId = userId.trim().uppercase()
    if (cleanId.isBlank() || fullName.isBlank() || mobile.isBlank() || dob.isBlank()) {
      return@withContext AppResult.Error("Please fill all required fields")
    }
    if (password.length < 8) {
      return@withContext AppResult.Error("Password must be at least 8 characters")
    }

    if (isSupabaseConnected) {
      val token = activeToken ?: return@withContext AppResult.Error("Session expired")
      val remotePhoto = uploadPhotoIfPossible(localPhotoPath, "profiles/$cleanId.jpg")
      return@withContext when (
        val res = remote.createUser(
          token = token,
          userId = cleanId,
          fullName = fullName.trim(),
          role = role,
          mobile = mobile.trim(),
          dob = dob.trim(),
          address = address.trim(),
          joiningDate = joiningDate.trim(),
          password = password,
          status = status,
          photoUrl = remotePhoto
        )
      ) {
        is AppResult.Success -> {
          userDao.upsertUsers(listOf(res.data.toEntity("")))
          res
        }
        is AppResult.Error -> res
      }
    }

    if (userDao.getUserById(cleanId) != null) {
      return@withContext AppResult.Error("User ID $cleanId already exists")
    }
    val entity = UserEntity(
      userId = cleanId,
      fullName = fullName.trim(),
      role = role.dbValue,
      mobileNumber = mobile.trim(),
      dateOfBirth = dob.trim(),
      address = address.trim(),
      joiningDate = joiningDate.trim(),
      profilePhotoPath = localPhotoPath,
      passwordHash = SecurityUtils.hashPassword(password),
      status = status.dbValue,
      createdBy = actor.userId,
      createdAtMillis = System.currentTimeMillis()
    )
    userDao.insertUser(entity)
    AppResult.Success(entity.toDomain())
  }

  suspend fun setUserStatus(
    actor: UserProfile,
    target: UserProfile,
    newStatus: AccountStatus
  ): AppResult<Unit> = withContext(Dispatchers.IO) {
    if (!AuthorizationPolicy.canChangeStatus(actor, target)) {
      return@withContext AppResult.Error("Permission denied: cannot modify ${target.role.dbValue} status")
    }
    if (isSupabaseConnected) {
      val token = activeToken ?: return@withContext AppResult.Error("Session expired")
      val res = remote.setUserStatus(token, target.userId, newStatus)
      if (res is AppResult.Success) {
        userDao.updateStatus(target.userId, newStatus.dbValue)
      }
      return@withContext res
    }
    userDao.updateStatus(target.userId, newStatus.dbValue)
    AppResult.Success(Unit)
  }

  suspend fun removeUser(actor: UserProfile, target: UserProfile): AppResult<Unit> =
    withContext(Dispatchers.IO) {
      if (!AuthorizationPolicy.canRemoveUser(actor, target)) {
        return@withContext AppResult.Error("Permission denied: cannot remove ${target.role.dbValue} account")
      }
      if (isSupabaseConnected) {
        val token = activeToken ?: return@withContext AppResult.Error("Session expired")
        val res = remote.removeUser(token, target.userId)
        if (res is AppResult.Success) {
          userDao.deleteUser(target.userId)
        }
        return@withContext res
      }
      userDao.deleteUser(target.userId)
      AppResult.Success(Unit)
    }

  suspend fun updateProfilePhoto(
    actor: UserProfile,
    target: UserProfile,
    localPhotoPath: String
  ): AppResult<String> = withContext(Dispatchers.IO) {
    if (!AuthorizationPolicy.canUpdateProfilePhoto(actor, target)) {
      return@withContext AppResult.Error("Permission denied")
    }
    if (isSupabaseConnected) {
      val token = activeToken ?: return@withContext AppResult.Error("Session expired")
      val remoteUrl = uploadPhotoIfPossible(localPhotoPath, "profiles/${target.userId}_${System.currentTimeMillis()}.jpg")
        ?: return@withContext AppResult.Error("Could not upload photo to Supabase Storage")
      val res = remote.updatePhoto(token, target.userId, remoteUrl)
      return@withContext when (res) {
        is AppResult.Success -> {
          userDao.updateProfilePhoto(target.userId, remoteUrl)
          AppResult.Success(remoteUrl)
        }
        is AppResult.Error -> res
      }
    }
    userDao.updateProfilePhoto(target.userId, localPhotoPath)
    AppResult.Success(localPhotoPath)
  }

  suspend fun recordCheckIn(
    actor: UserProfile,
    photoPath: String?,
    location: LocationSnapshot,
    dateIso: String = DateUtils.todayIso(),
    timestampMillis: Long = System.currentTimeMillis()
  ): AppResult<AttendanceRecord> = withContext(Dispatchers.IO) {
    if (!AuthorizationPolicy.canPerformCheckInOut(actor)) {
      return@withContext AppResult.Error("Owner accounts do not perform check-in")
    }
    val existing = attendanceDao.getForUserAndDate(actor.userId, dateIso)
    if (existing != null && existing.checkInTimeMillis != null) {
      return@withContext AppResult.Error("Already checked in today")
    }

    if (isSupabaseConnected) {
      val token = activeToken ?: return@withContext AppResult.Error("Session expired")
      val remotePhoto = uploadPhotoIfPossible(photoPath, "checkins/${actor.userId}_${dateIso}_in.jpg")
      return@withContext when (
        val res = remote.checkIn(
          token = token,
          dateIso = dateIso,
          photoUrl = remotePhoto,
          lat = location.latitude,
          lng = location.longitude,
          accuracy = location.accuracyMeters,
          address = location.address
        )
      ) {
        is AppResult.Success -> {
          attendanceDao.upsertAll(listOf(res.data.toEntity()))
          res
        }
        is AppResult.Error -> res
      }
    }

    val record = AttendanceRecord(
      id = UUID.randomUUID().toString(),
      userId = actor.userId,
      attendanceDate = dateIso,
      checkInTimeMillis = timestampMillis,
      checkInPhotoPath = photoPath,
      checkInLat = location.latitude,
      checkInLng = location.longitude,
      checkInAccuracyMeters = location.accuracyMeters,
      checkInAddress = location.address,
      checkOutTimeMillis = null,
      checkOutPhotoPath = null,
      checkOutLat = null,
      checkOutLng = null,
      checkOutAccuracyMeters = null,
      checkOutAddress = null,
      totalDurationMinutes = null
    )
    attendanceDao.insert(record.toEntity())
    AppResult.Success(record)
  }

  suspend fun recordCheckOut(
    actor: UserProfile,
    photoPath: String?,
    location: LocationSnapshot,
    dateIso: String = DateUtils.todayIso(),
    timestampMillis: Long = System.currentTimeMillis()
  ): AppResult<AttendanceRecord> = withContext(Dispatchers.IO) {
    if (!AuthorizationPolicy.canPerformCheckInOut(actor)) {
      return@withContext AppResult.Error("Owner accounts do not perform check-out")
    }
    val existing = attendanceDao.getForUserAndDate(actor.userId, dateIso)
      ?: return@withContext AppResult.Error("Cannot check out without checking in first")
    val checkInTime = existing.checkInTimeMillis
      ?: return@withContext AppResult.Error("Cannot check out without checking in first")
    if (existing.checkOutTimeMillis != null) {
      return@withContext AppResult.Error("Already checked out today")
    }

    if (isSupabaseConnected) {
      val token = activeToken ?: return@withContext AppResult.Error("Session expired")
      val remotePhoto = uploadPhotoIfPossible(photoPath, "checkouts/${actor.userId}_${dateIso}_out.jpg")
      return@withContext when (
        val res = remote.checkOut(
          token = token,
          dateIso = dateIso,
          photoUrl = remotePhoto,
          lat = location.latitude,
          lng = location.longitude,
          accuracy = location.accuracyMeters,
          address = location.address
        )
      ) {
        is AppResult.Success -> {
          attendanceDao.upsertAll(listOf(res.data.toEntity()))
          res
        }
        is AppResult.Error -> res
      }
    }

    val duration = DateUtils.minutesBetween(checkInTime, timestampMillis)
    val updated = existing.copy(
      checkOutTimeMillis = timestampMillis,
      checkOutPhotoPath = photoPath,
      checkOutLat = location.latitude,
      checkOutLng = location.longitude,
      checkOutAccuracyMeters = location.accuracyMeters,
      checkOutAddress = location.address,
      totalDurationMinutes = duration
    )
    attendanceDao.update(updated)
    AppResult.Success(updated.toDomain())
  }

  suspend fun deleteAttendance(actor: UserProfile, recordId: String): AppResult<Unit> =
    withContext(Dispatchers.IO) {
      if (!AuthorizationPolicy.canDeleteAttendance(actor)) {
        return@withContext AppResult.Error("Permission denied: only Owner or Manager can delete attendance")
      }
      if (isSupabaseConnected) {
        val token = activeToken ?: return@withContext AppResult.Error("Session expired")
        val res = remote.deleteAttendance(token, recordId)
        if (res is AppResult.Success) {
          attendanceDao.deleteById(recordId)
        }
        return@withContext res
      }
      attendanceDao.deleteById(recordId)
      AppResult.Success(Unit)
    }

  private suspend fun uploadPhotoIfPossible(localPath: String?, objectPath: String): String? {
    if (localPath.isNullOrBlank()) return null
    val file = File(localPath)
    if (!file.exists()) return null
    return when (val res = remote.uploadPhoto(file, objectPath)) {
      is AppResult.Success -> res.data
      is AppResult.Error -> null
    }
  }
}
