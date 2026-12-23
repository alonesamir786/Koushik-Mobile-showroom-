package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.AppLanguage
import com.example.core.LocalAppStrings
import com.example.core.stringsFor
import com.example.ui.AppScreen
import com.example.ui.AppViewModel
import com.example.ui.components.ShowroomLogoBanner
import com.example.ui.screens.AddUserScreen
import com.example.ui.screens.AttendanceCaptureScreen
import com.example.ui.screens.FirstRunSetupScreen
import com.example.ui.screens.ForgotPasswordScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.RoleDashboardScreen
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PresentGreen

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val vm: AppViewModel = viewModel()
      val state by vm.uiState.collectAsStateWithLifecycle()
      val isBengali = state.language == AppLanguage.BENGALI
      val snackbarHostState = remember { SnackbarHostState() }

      LaunchedEffect(state.errorMessage, state.successMessage) {
        state.errorMessage?.let { msg ->
          snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Long)
          vm.clearMessages()
        }
        state.successMessage?.let { msg ->
          snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
          vm.clearMessages()
        }
      }

      val isErrorToast = state.errorMessage != null

      MyApplicationTheme(isBengali = isBengali) {
        CompositionLocalProvider(LocalAppStrings provides stringsFor(state.language)) {
          Box(modifier = Modifier.fillMaxSize()) {
            when (val screen = state.screen) {
              AppScreen.Loading -> LoadingSplash()

              AppScreen.FirstRunSetup -> FirstRunSetupScreen(
                suggestedId = state.suggestedUserId,
                language = state.language,
                isSupabaseConnected = state.isSupabaseConnected,
                isBusy = state.isBusy,
                isInternetAvailable = state.isInternetAvailable,
                onToggleLanguage = vm::toggleLanguage,
                onRoleSelected = vm::refreshSuggestedId,
                onSubmit = vm::completeFirstRunSetup
              )

              AppScreen.Login -> LoginScreen(
                rememberedUserId = state.rememberedUserId,
                language = state.language,
                isSupabaseConnected = state.isSupabaseConnected,
                isBusy = state.isBusy,
                isInternetAvailable = state.isInternetAvailable,
                onToggleLanguage = vm::toggleLanguage,
                onLogin = vm::login,
                onForgotPassword = { vm.navigateTo(AppScreen.ForgotPassword) }
              )

              AppScreen.ForgotPassword -> ForgotPasswordScreen(
                language = state.language,
                isBusy = state.isBusy,
                onToggleLanguage = vm::toggleLanguage,
                onBack = { vm.navigateBack() },
                onResetSubmit = vm::resetPassword
              )

              AppScreen.Dashboard -> {
                val user = state.currentUser
                if (user != null) {
                  RoleDashboardScreen(
                    currentUser = user,
                    users = state.users,
                    attendance = state.attendance,
                    language = state.language,
                    isSupabaseConnected = state.isSupabaseConnected,
                    isInternetAvailable = state.isInternetAvailable,
                    onToggleLanguage = vm::toggleLanguage,
                    onRefresh = vm::syncData,
                    onOpenProfile = vm::openProfile,
                    onOpenAddUser = vm::openAddUser,
                    onOpenCapture = vm::openCapture,
                    onOpenReports = { vm.navigateTo(AppScreen.Reports) },
                    onToggleUserStatus = vm::toggleUserStatus,
                    onRemoveUser = vm::removeUser,
                    onDeleteAttendance = vm::deleteAttendance,
                    onLogout = vm::logout
                  )
                } else {
                  LoadingSplash()
                }
              }

              is AppScreen.AddUser -> {
                val actor = state.currentUser
                if (actor != null) {
                  AddUserScreen(
                    actor = actor,
                    initialRole = screen.defaultRole,
                    suggestedId = state.suggestedUserId,
                    isBusy = state.isBusy,
                    onRoleChanged = vm::refreshSuggestedId,
                    onBack = { vm.navigateBack() },
                    onSubmit = vm::createUser
                  )
                }
              }

              is AppScreen.Profile -> {
                val actor = state.currentUser
                val target = state.users.firstOrNull { it.userId == screen.targetUserId }
                  ?: actor?.takeIf { it.userId == screen.targetUserId }
                if (actor != null && target != null) {
                  ProfileScreen(
                    actor = actor,
                    target = target,
                    records = state.attendance,
                    onBack = { vm.navigateBack() },
                    onUpdatePhoto = { path -> vm.updateProfilePhoto(target, path) },
                    onChangePassword = vm::changeOwnPassword,
                    onDeleteAttendance = vm::deleteAttendance
                  )
                }
              }

              is AppScreen.CaptureAttendance -> {
                val actor = state.currentUser
                if (actor != null) {
                  AttendanceCaptureScreen(
                    userId = actor.userId,
                    isCheckOut = screen.isCheckOut,
                    isBusy = state.isBusy,
                    onCancel = { vm.navigateBack() },
                    onConfirm = { photoPath, location ->
                      vm.submitAttendance(screen.isCheckOut, photoPath, location)
                    }
                  )
                }
              }

              AppScreen.Reports -> {
                ReportsScreen(
                  users = state.users,
                  attendance = state.attendance,
                  onNotify = vm::notifyMessage,
                  onBack = { vm.navigateBack() }
                )
              }
            }

            SnackbarHost(
              hostState = snackbarHostState,
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
            ) { data ->
              Snackbar(
                snackbarData = data,
                containerColor = if (isErrorToast) AbsentRed else PresentGreen,
                contentColor = Color.White
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LoadingSplash() {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .padding(32.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      ShowroomLogoBanner(maxLogoHeight = 90.dp)
      Spacer(Modifier.height(24.dp))
      CircularProgressIndicator(modifier = Modifier.size(36.dp))
    }
  }
}
