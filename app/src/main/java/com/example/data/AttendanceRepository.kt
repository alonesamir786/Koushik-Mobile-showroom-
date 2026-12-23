package com.example.data

import androidx.room.withTransaction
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Unified repository enforcing Owner / Manager / Staff RBAC on EVERY action.
 * Automatically syncs with Supabase RPC + Storage when SUPABASE_URL and
 * SUPABASE_ANON_KEY are configured in Secrets; otherwise it uses the local Room database.
 */
class AttendanceRepository(
  private val database: AppDatabase,
  private val preferences: PreferencesManager,
  val remote: SupabaseRemoteDataSource = SupabaseRemoteDataSource(),
  private val connectivity: NetworkStatus? = null
) {
  private val userDao = database.userDao()
  private val attendanceDao = database.attendanceDao()

  val isSupabaseConnected: Boolean get() = remote.isConfigured
  val isInternetAvailable: Boolean get() = connectivity?.isOnline() ?: true
  val internetAvailability: Flow<Boolean> = connectivity?.status ?: flowOf(true)

  private var activeToken: String? = null
  private var activeUserId: String? = null

  fun observeUsers(): Flow<List<UserProfile>> =
    userDao.observeAllUsers().map { list -> list.map { it.toDomain() } }

  fun observeAllAttendance(): Flow<List<AttendanceRecord>> =
    attendanceDao.observeAllAttendance().map { list -> list.map { it.toDomain() } }

  fun observeAttendanceForUser(userId: String): Flow<List<AttendanceRecord>> =
    attendanceDao.observeAttendanceForUser(userId).map { list -> list.map { it.toDomain() } }

  suspend fun hasAnyUser(): Boolean = withContext(Dispatchers.IO) {
    if (isSupabaseConnected && isInternetAvailable) {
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
    activeUserId = userId
    if (isSupabaseConnected && isInternetAvailable && !stored.token.isNullOrBlank()) {
      syncCurrentUserData()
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
    if (!isInternetAvailable) return@withContext AppResult.Error("Internet connection is unavailable.")
    when (val pending = syncPendingAttendance(token, activeUserId ?: return@withContext AppResult.Success(Unit))) {
      is AppResult.Error -> return@withContext pending
      is AppResult.Success -> Unit
    }
    syncFromRemote(token)
  }

  private suspend fun syncFromRemote(token: String): AppResult<Unit> {
    val usersRes = remote.listUsers(token)
    val attRes = remote.listAttendance(token)
    return if (usersRes is AppResult.Success && attRes is AppResult.Success) {
      val pending = attendanceDao.getPendingSync()
      val pendingUserIds = pending.map { it.userId }.distinct()
      val cachedPendingUsers = userDao.getUsersByIds(pendingUserIds)
      val remoteUsers = usersRes.data.map { it.toEntity(passwordHash = "") }
      val remoteUserIds = remoteUsers.mapTo(mutableSetOf()) { it.userId }
      val retainedUsers = cachedPendingUsers.filterNot { it.userId in remoteUserIds }
      val pendingDates = pending.mapTo(mutableSetOf()) { it.userId to it.attendanceDate }
      val remoteAttendance = attRes.data
        .filterNot { (it.userId to it.attendanceDate) in pendingDates }
        .map { it.toEntity() }

      database.withTransaction {
        userDao.clearAll()
        userDao.upsertUsers(remoteUsers + retainedUsers)
        attendanceDao.clearAll()
        attendanceDao.upsertAll(remoteAttendance + pending)
      }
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
      if (!isInternetAvailable) {
        return@withContext AppResult.Error("An internet connection is required to create the first account.")
      }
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
          activeUserId = res.data.user.userId
          preferences.saveSession(res.data.user.userId, res.data.token, true)
          syncCurrentUserData()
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
    activeUserId = cleanId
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
      if (!isInternetAvailable) {
        return@withContext AppResult.Error("An internet connection is required to log in.")
      }
      return@withContext when (val res = remote.login(cleanId, password)) {
        is AppResult.Success -> {
          activeToken = res.data.token
          activeUserId = res.data.user.userId
          preferences.saveSession(res.data.user.userId, res.data.token, rememberMe)
          syncCurrentUserData()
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
    activeUserId = cleanId
    preferences.saveSession(cleanId, token, rememberMe)
    AppResult.Success(entity.toDomain())
  }

  suspend fun logout() = withContext(Dispatchers.IO) {
    val token = activeToken
    if (isSupabaseConnected && !token.isNullOrBlank()) {
      remote.logout(token)
    }
    activeToken = null
    activeUserId = null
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
    if (!isInternetAvailable) {
      return@withContext AppResult.Error("An internet connection is required to change passwords.")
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
    if (!isInternetAvailable) {
      return@withContext AppResult.Error("An internet connection is required to reset passwords.")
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
    if (!isInternetAvailable) {
      return@withContext AppResult.Error("An internet connection is required to create accounts.")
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
    if (!isInternetAvailable) {
      return@withContext AppResult.Error("An internet connection is required to change account status.")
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
      if (!isInternetAvailable) {
        return@withContext AppResult.Error("An internet connection is required to delete accounts.")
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
    if (!isInternetAvailable) {
      return@withContext AppResult.Error("An internet connection is required to update profile photos.")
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

    if (isSupabaseConnected && isInternetAvailable) {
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
          address = location.address,
          attendanceId = record.id,
          eventTimeMillis = timestampMillis
        )
      ) {
        is AppResult.Success -> {
          attendanceDao.upsertAll(listOf(res.data.toEntity()))
          res
        }
        is AppResult.Error -> {
          if (isInternetAvailable) return@withContext res
          attendanceDao.insert(record.toEntity().copy(checkInSynced = false))
          AppResult.Success(record)
        }
      }
    }

    attendanceDao.insert(record.toEntity().copy(checkInSynced = !isSupabaseConnected))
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

    if (isSupabaseConnected && isInternetAvailable) {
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
          address = location.address,
          attendanceId = existing.id,
          eventTimeMillis = timestampMillis
        )
      ) {
        is AppResult.Success -> {
          attendanceDao.upsertAll(listOf(res.data.toEntity()))
          res
        }
        is AppResult.Error -> {
          if (isInternetAvailable) return@withContext res
          val offlineUpdate = existing.copy(
            checkOutTimeMillis = timestampMillis,
            checkOutPhotoPath = photoPath,
            checkOutLat = location.latitude,
            checkOutLng = location.longitude,
            checkOutAccuracyMeters = location.accuracyMeters,
            checkOutAddress = location.address,
            totalDurationMinutes = DateUtils.minutesBetween(checkInTime, timestampMillis),
            checkOutSynced = false
          )
          attendanceDao.update(offlineUpdate)
          AppResult.Success(offlineUpdate.toDomain())
        }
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
      totalDurationMinutes = duration,
      checkOutSynced = !isSupabaseConnected
    )
    attendanceDao.update(updated)
    AppResult.Success(updated.toDomain())
  }

  suspend fun deleteAttendance(actor: UserProfile, recordId: String): AppResult<Unit> =
    withContext(Dispatchers.IO) {
      if (!AuthorizationPolicy.canDeleteAttendance(actor)) {
        return@withContext AppResult.Error("Permission denied: only Owner or Manager can delete attendance")
      }
      if (!isInternetAvailable) {
        return@withContext AppResult.Error("An internet connection is required to delete attendance.")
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

  private suspend fun syncPendingAttendance(token: String, userId: String): AppResult<Unit> {
    val pending = attendanceDao.getPendingSync().filter { it.userId == userId }
    for (record in pending) {
      var current = record

      if (!current.checkInSynced) {
        val checkInTime = current.checkInTimeMillis
          ?: return AppResult.Error("Pending attendance is missing its check-in time.")
        val photo = uploadPendingPhoto(
          current.checkInPhotoPath,
          "checkins/${current.userId}_${current.attendanceDate}_in.jpg"
        )
        if (photo is AppResult.Error) return photo
        when (
          val result = remote.checkIn(
            token = token,
            dateIso = current.attendanceDate,
            photoUrl = (photo as AppResult.Success).data,
            lat = current.checkInLat ?: 0.0,
            lng = current.checkInLng ?: 0.0,
            accuracy = current.checkInAccuracyMeters ?: 0.0,
            address = current.checkInAddress.orEmpty(),
            attendanceId = current.id,
            eventTimeMillis = checkInTime
          )
        ) {
          is AppResult.Error -> return result
          is AppResult.Success -> {
            val remoteRecord = result.data.copy(
              checkOutTimeMillis = current.checkOutTimeMillis,
              checkOutPhotoPath = current.checkOutPhotoPath,
              checkOutLat = current.checkOutLat,
              checkOutLng = current.checkOutLng,
              checkOutAccuracyMeters = current.checkOutAccuracyMeters,
              checkOutAddress = current.checkOutAddress,
              totalDurationMinutes = current.totalDurationMinutes
            )
            current = remoteRecord.toEntity().copy(
              checkInSynced = true,
              checkOutSynced = current.checkOutSynced
            )
            attendanceDao.upsertAll(listOf(current))
          }
        }
      }

      if (current.checkOutTimeMillis != null && !current.checkOutSynced) {
        val checkOutTime = current.checkOutTimeMillis
        val photo = uploadPendingPhoto(
          current.checkOutPhotoPath,
          "checkouts/${current.userId}_${current.attendanceDate}_out.jpg"
        )
        if (photo is AppResult.Error) return photo
        when (
          val result = remote.checkOut(
            token = token,
            dateIso = current.attendanceDate,
            photoUrl = (photo as AppResult.Success).data,
            lat = current.checkOutLat ?: 0.0,
            lng = current.checkOutLng ?: 0.0,
            accuracy = current.checkOutAccuracyMeters ?: 0.0,
            address = current.checkOutAddress.orEmpty(),
            attendanceId = current.id,
            eventTimeMillis = checkOutTime
          )
        ) {
          is AppResult.Error -> return result
          is AppResult.Success -> {
            current = result.data.toEntity()
            attendanceDao.upsertAll(listOf(current))
          }
        }
      }
    }
    return AppResult.Success(Unit)
  }

  private suspend fun uploadPendingPhoto(localPath: String?, objectPath: String): AppResult<String?> {
    if (localPath.isNullOrBlank()) return AppResult.Success(null)
    val file = File(localPath)
    if (!file.exists()) return AppResult.Error("Pending attendance photo is missing from this device.")
    return when (val result = remote.uploadPhoto(file, objectPath)) {
      is AppResult.Success -> AppResult.Success(result.data)
      is AppResult.Error -> result
    }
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
