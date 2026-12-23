package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KoushikApplication
import com.example.core.AccountStatus
import com.example.core.AppLanguage
import com.example.core.AppResult
import com.example.core.AttendanceRecord
import com.example.core.AuthorizationPolicy
import com.example.core.DateUtils
import com.example.core.INITIAL_OWNER_USER_ID
import com.example.core.LocationSnapshot
import com.example.core.UserProfile
import com.example.core.UserRole
import com.example.core.stringsFor
import com.example.data.AttendanceRepository
import com.example.data.local.PreferencesManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AppScreen {
  data object Loading : AppScreen
  data object FirstRunSetup : AppScreen
  data object Login : AppScreen
  data object ForgotPassword : AppScreen
  data object Dashboard : AppScreen
  data class AddUser(val defaultRole: UserRole = UserRole.STAFF) : AppScreen
  data class Profile(val targetUserId: String) : AppScreen
  data class CaptureAttendance(val isCheckOut: Boolean) : AppScreen
  data object Reports : AppScreen
}

data class MainUiState(
  val screen: AppScreen = AppScreen.Loading,
  val language: AppLanguage = AppLanguage.ENGLISH,
  val currentUser: UserProfile? = null,
  val users: List<UserProfile> = emptyList(),
  val attendance: List<AttendanceRecord> = emptyList(),
  val rememberedUserId: String = "",
  val suggestedUserId: String = "",
  val isSupabaseConnected: Boolean = false,
  val isInternetAvailable: Boolean = true,
  val isBusy: Boolean = false,
  val errorMessage: String? = null,
  val successMessage: String? = null
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as KoushikApplication
  private val repository: AttendanceRepository = app.repository
  private val preferences: PreferencesManager = app.preferences

  private val _uiState = MutableStateFlow(
    MainUiState(
      isSupabaseConnected = repository.isSupabaseConnected,
      isInternetAvailable = repository.isInternetAvailable
    )
  )
  val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

  private val backStack = ArrayDeque<AppScreen>()
  private var observeJob: Job? = null

  init {
    viewModelScope.launch {
      repository.internetAvailability.collect { isOnline ->
        val wasOnline = _uiState.value.isInternetAvailable
        _uiState.update { it.copy(isInternetAvailable = isOnline) }
        if (!isOnline && wasOnline) {
          observeJob?.cancel()
          backStack.clear()
          _uiState.update {
            it.copy(
              currentUser = null,
              users = emptyList(),
              attendance = emptyList(),
              screen = AppScreen.Login,
              errorMessage = "Internet is required to use the app."
            )
          }
        } else if (isOnline && !wasOnline && repository.isSupabaseConnected) {
          initializeApp()
        }
      }
    }
    viewModelScope.launch {
      preferences.languageFlow.collect { lang ->
        _uiState.update { it.copy(language = lang) }
      }
    }
    initializeApp()
  }

  private fun initializeApp() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      if (!repository.isInternetAvailable || !repository.isSupabaseConnected) {
        _uiState.update {
          it.copy(
            screen = AppScreen.Login,
            currentUser = null,
            users = emptyList(),
            attendance = emptyList(),
            isBusy = false,
            errorMessage = if (!repository.isInternetAvailable) {
              "Internet is required to use the app."
            } else {
              "Online service is not configured."
            }
          )
        }
        return@launch
      }
      val remembered = repository.lastRememberedUserId()
      val hasUsers = when (val result = repository.hasAnyUser()) {
        is AppResult.Success -> result.data
        is AppResult.Error -> {
          _uiState.update {
            it.copy(
              screen = AppScreen.Login,
              rememberedUserId = remembered,
              isBusy = false,
              errorMessage = result.message
            )
          }
          return@launch
        }
      }
      if (!hasUsers) {
        _uiState.update {
          it.copy(
            screen = AppScreen.FirstRunSetup,
            rememberedUserId = remembered,
            suggestedUserId = INITIAL_OWNER_USER_ID,
            isBusy = false
          )
        }
        return@launch
      }

      val restored = repository.restoreSession()
      if (restored != null) {
        attachDataObservers(restored)
        _uiState.update {
          it.copy(
            currentUser = restored,
            screen = AppScreen.Dashboard,
            rememberedUserId = remembered,
            isBusy = false
          )
        }
      } else {
        _uiState.update {
          it.copy(
            screen = AppScreen.Login,
            rememberedUserId = remembered,
            isBusy = false
          )
        }
      }
    }
  }

  private fun attachDataObservers(user: UserProfile) {
    observeJob?.cancel()
    observeJob = viewModelScope.launch {
      launch {
        repository.observeUsers().collect { allUsers ->
          val visibleUsers = if (AuthorizationPolicy.canViewAllUsers(user)) {
            allUsers
          } else {
            allUsers.filter { it.userId == user.userId }
          }
          val refreshedSelf = allUsers.firstOrNull { it.userId == user.userId }
          _uiState.update {
            it.copy(
              users = visibleUsers,
              currentUser = refreshedSelf ?: it.currentUser
            )
          }
        }
      }
      launch {
        val flow = if (AuthorizationPolicy.canViewAllAttendance(user)) {
          repository.observeAllAttendance()
        } else {
          repository.observeAttendanceForUser(user.userId)
        }
        flow.collect { records ->
          _uiState.update { it.copy(attendance = records) }
        }
      }
    }
  }

  fun toggleLanguage() {
    val next = if (_uiState.value.language == AppLanguage.ENGLISH) {
      AppLanguage.BENGALI
    } else {
      AppLanguage.ENGLISH
    }
    viewModelScope.launch { preferences.setLanguage(next) }
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { preferences.setLanguage(language) }
  }

  fun clearMessages() {
    _uiState.update { it.copy(errorMessage = null, successMessage = null) }
  }

  fun navigateTo(screen: AppScreen) {
    val current = _uiState.value.screen
    if (current == screen) return
    backStack.addLast(current)
    _uiState.update { it.copy(screen = screen, errorMessage = null) }
  }

  fun navigateBack(): Boolean {
    val previous = backStack.removeLastOrNull() ?: return false
    _uiState.update { it.copy(screen = previous, errorMessage = null) }
    return true
  }

  fun openAddUser(defaultRole: UserRole) {
    val actor = _uiState.value.currentUser ?: return
    if (!AuthorizationPolicy.canCreateRole(actor, defaultRole)) {
      _uiState.update { it.copy(errorMessage = "You do not have permission to create ${defaultRole.dbValue} accounts.") }
      return
    }
    viewModelScope.launch {
      val nextId = repository.suggestNextId(defaultRole)
      _uiState.update { it.copy(suggestedUserId = nextId) }
      navigateTo(AppScreen.AddUser(defaultRole))
    }
  }

  fun refreshSuggestedId(role: UserRole) {
    viewModelScope.launch {
      val nextId = repository.suggestNextId(role)
      _uiState.update { it.copy(suggestedUserId = nextId) }
    }
  }

  fun openProfile(targetUserId: String) {
    val actor = _uiState.value.currentUser ?: return
    val target = _uiState.value.users.firstOrNull { it.userId == targetUserId } ?: return
    if (!AuthorizationPolicy.canViewUserProfile(actor, target)) {
      _uiState.update { it.copy(errorMessage = "Access denied.") }
      return
    }
    navigateTo(AppScreen.Profile(targetUserId))
  }

  fun openCapture(isCheckOut: Boolean) {
    val actor = _uiState.value.currentUser ?: return
    if (!AuthorizationPolicy.canPerformCheckInOut(actor)) {
      _uiState.update { it.copy(errorMessage = "Owner accounts do not perform check-in or check-out.") }
      return
    }
    val today = DateUtils.todayIso()
    val todayRec = _uiState.value.attendance.firstOrNull {
      it.userId == actor.userId && it.attendanceDate == today
    }
    if (!isCheckOut && todayRec?.isCheckedIn == true) {
      _uiState.update { it.copy(errorMessage = "You have already checked in today.") }
      return
    }
    if (isCheckOut && todayRec?.isCheckedIn != true) {
      _uiState.update { it.copy(errorMessage = "Please check in first before checking out.") }
      return
    }
    if (isCheckOut && todayRec?.isCheckedOut == true) {
      _uiState.update { it.copy(errorMessage = "You have already checked out today.") }
      return
    }
    navigateTo(AppScreen.CaptureAttendance(isCheckOut))
  }

  fun completeFirstRunSetup(
    userId: String,
    fullName: String,
    role: UserRole,
    mobile: String,
    dob: String,
    address: String,
    joiningDate: String,
    password: String,
    photoPath: String?
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (
        val res = repository.bootstrapFirstAccount(
          userId = userId,
          fullName = fullName,
          role = role,
          mobile = mobile,
          dob = dob,
          address = address,
          joiningDate = joiningDate,
          password = password,
          localPhotoPath = photoPath
        )
      ) {
        is AppResult.Success -> {
          backStack.clear()
          attachDataObservers(res.data)
          _uiState.update {
            it.copy(
              currentUser = res.data,
              screen = AppScreen.Dashboard,
              isBusy = false,
              successMessage = "Account ${res.data.userId} created successfully!"
            )
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
      }
    }
  }

  fun login(userId: String, password: String, rememberMe: Boolean) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.login(userId, password, rememberMe)) {
        is AppResult.Success -> {
          backStack.clear()
          attachDataObservers(res.data)
          _uiState.update {
            it.copy(
              currentUser = res.data,
              screen = AppScreen.Dashboard,
              rememberedUserId = if (rememberMe) res.data.userId else "",
              isBusy = false
            )
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
      }
    }
  }

  fun logout() {
    viewModelScope.launch {
      repository.logout()
      observeJob?.cancel()
      backStack.clear()
      val remembered = repository.lastRememberedUserId()
      _uiState.update {
        it.copy(
          currentUser = null,
          users = emptyList(),
          attendance = emptyList(),
          rememberedUserId = remembered,
          screen = AppScreen.Login,
          errorMessage = null,
          successMessage = null
        )
      }
    }
  }

  fun resetPassword(userId: String, dob: String, mobile: String, newPassword: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.resetPasswordWithVerification(userId, dob, mobile, newPassword)) {
        is AppResult.Success -> {
          backStack.clear()
          _uiState.update {
            it.copy(
              screen = AppScreen.Login,
              isBusy = false,
              successMessage = "Password reset successful. Please log in."
            )
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
      }
    }
  }

  fun changeOwnPassword(currentPassword: String, newPassword: String) {
    val actor = _uiState.value.currentUser ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.changeOwnPassword(actor, currentPassword, newPassword)) {
        is AppResult.Success -> _uiState.update {
          it.copy(isBusy = false, successMessage = "Password updated securely.")
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
      }
    }
  }

  fun createUser(
    userId: String,
    fullName: String,
    role: UserRole,
    mobile: String,
    dob: String,
    address: String,
    joiningDate: String,
    password: String,
    status: AccountStatus,
    photoPath: String?
  ) {
    val actor = _uiState.value.currentUser ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (
        val res = repository.createUser(
          actor = actor,
          userId = userId,
          fullName = fullName,
          role = role,
          mobile = mobile,
          dob = dob,
          address = address,
          joiningDate = joiningDate,
          password = password,
          status = status,
          localPhotoPath = photoPath
        )
      ) {
        is AppResult.Success -> {
          navigateBack()
          _uiState.update {
            it.copy(
              isBusy = false,
              successMessage = "${res.data.fullName} (${res.data.userId}) created!"
            )
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
      }
    }
  }

  fun toggleUserStatus(target: UserProfile) {
    val actor = _uiState.value.currentUser ?: return
    val newStatus = if (target.status == AccountStatus.ACTIVE) AccountStatus.INACTIVE else AccountStatus.ACTIVE
    viewModelScope.launch {
      when (val res = repository.setUserStatus(actor, target, newStatus)) {
        is AppResult.Success -> _uiState.update {
          it.copy(successMessage = "${target.fullName} marked ${newStatus.dbValue}.")
        }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun removeUser(target: UserProfile) {
    val actor = _uiState.value.currentUser ?: return
    viewModelScope.launch {
      when (val res = repository.removeUser(actor, target)) {
        is AppResult.Success -> _uiState.update {
          it.copy(successMessage = "${target.fullName} removed.")
        }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun updateProfilePhoto(target: UserProfile, localPhotoPath: String) {
    val actor = _uiState.value.currentUser ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      when (val res = repository.updateProfilePhoto(actor, target, localPhotoPath)) {
        is AppResult.Success -> _uiState.update {
          it.copy(isBusy = false, successMessage = "Profile photo updated.")
        }
        is AppResult.Error -> _uiState.update {
          it.copy(isBusy = false, errorMessage = res.message)
        }
      }
    }
  }

  fun submitAttendance(isCheckOut: Boolean, photoPath: String?, location: LocationSnapshot) {
    val actor = _uiState.value.currentUser ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      val res = if (isCheckOut) {
        repository.recordCheckOut(actor, photoPath, location)
      } else {
        repository.recordCheckIn(actor, photoPath, location)
      }
      when (res) {
        is AppResult.Success -> {
          backStack.clear()
          _uiState.update {
            it.copy(
              screen = AppScreen.Dashboard,
              isBusy = false,
              successMessage = if (isCheckOut) {
                "Checked out! Working time: ${DateUtils.formatDuration(res.data.totalDurationMinutes)}"
              } else {
                "Checked in at ${DateUtils.formatTime(res.data.checkInTimeMillis)}"
              }
            )
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
      }
    }
  }

  fun deleteAttendance(record: AttendanceRecord) {
    val actor = _uiState.value.currentUser ?: return
    viewModelScope.launch {
      when (val res = repository.deleteAttendance(actor, record.id)) {
        is AppResult.Success -> _uiState.update {
          it.copy(successMessage = "Attendance record deleted.")
        }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun syncData() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      when (val res = repository.syncCurrentUserData()) {
        is AppResult.Success -> _uiState.update {
          it.copy(
            isBusy = false,
            successMessage = "Synced with Supabase"
          )
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
      }
    }
  }

  fun notifyMessage(message: String, isError: Boolean = false) {
    _uiState.update {
      if (isError) it.copy(errorMessage = message) else it.copy(successMessage = message)
    }
  }
}
