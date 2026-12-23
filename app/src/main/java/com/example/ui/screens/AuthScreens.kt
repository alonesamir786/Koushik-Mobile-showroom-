package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.DateUtils
import com.example.core.INITIAL_OWNER_USER_ID
import com.example.core.LocalAppStrings
import com.example.core.UserRole
import com.example.ui.components.BackendStatusBadge
import com.example.ui.components.CenteredFormContainer
import com.example.ui.components.DatePickerField
import com.example.ui.components.LanguageToggleChip
import com.example.ui.components.PasswordTextField
import com.example.ui.components.ShowroomLogoBanner
import com.example.ui.components.UserAvatar
import com.example.ui.theme.ShowroomBlue
import com.example.ui.theme.ShowroomBlueContainer
import com.example.util.PhotoStorageHelper
import kotlinx.coroutines.launch

@Composable
fun FirstRunSetupScreen(
  suggestedId: String,
  language: AppLanguage,
  isSupabaseConnected: Boolean,
  isBusy: Boolean,
  isInternetAvailable: Boolean = true,
  onToggleLanguage: () -> Unit,
  onRoleSelected: (UserRole) -> Unit,
  onSubmit: (
    userId: String,
    fullName: String,
    role: UserRole,
    mobile: String,
    dob: String,
    address: String,
    joiningDate: String,
    password: String,
    photoPath: String?
  ) -> Unit
) {
  val strings = LocalAppStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var role by remember { mutableStateOf(UserRole.OWNER) }
  var userId by remember { mutableStateOf(suggestedId.ifBlank { INITIAL_OWNER_USER_ID }) }
  var fullName by remember { mutableStateOf("") }
  var mobile by remember { mutableStateOf("") }
  var dob by remember { mutableStateOf("1995-01-01") }
  var address by remember { mutableStateOf("") }
  var joiningDate by remember { mutableStateOf(DateUtils.todayIso()) }
  var password by remember { mutableStateOf("") }
  var photoPath by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(suggestedId) {
    if (suggestedId.isNotBlank()) userId = suggestedId
  }

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        photoPath = PhotoStorageHelper.copyUriToInternalStorage(context, uri, "profile_setup")
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(ShowroomBlueContainer, MaterialTheme.colorScheme.background)
        )
      )
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    CenteredFormContainer {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        BackendStatusBadge(isSupabase = isSupabaseConnected, isOnline = isInternetAvailable)
        LanguageToggleChip(language = language, onToggle = onToggleLanguage)
      }
      Spacer(Modifier.height(12.dp))
      ShowroomLogoBanner(maxLogoHeight = 72.dp)
      Spacer(Modifier.height(16.dp))

      Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Column {
            Text(
              text = strings.firstTimeSetup,
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
              color = ShowroomBlue
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = strings.setupSubtitle,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
              selected = role == UserRole.OWNER,
              onClick = {
                role = UserRole.OWNER
                userId = INITIAL_OWNER_USER_ID
              },
              label = { Text(strings.owner) },
              modifier = Modifier.testTag("setup_role_owner")
            )
            FilterChip(
              selected = role == UserRole.MANAGER,
              onClick = {
                role = UserRole.MANAGER
                userId = "MGR001"
                onRoleSelected(UserRole.MANAGER)
              },
              label = { Text(strings.manager) },
              modifier = Modifier.testTag("setup_role_manager")
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            UserAvatar(fullName = fullName.ifBlank { role.name }, photoPath = photoPath, size = 60.dp)
            OutlinedButton(
              onClick = {
                photoPicker.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              modifier = Modifier.testTag("setup_pick_photo_button")
            ) {
              Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings.choosePhoto)
            }
          }

          OutlinedTextField(
            value = userId,
            onValueChange = { userId = it.uppercase() },
            label = { Text(strings.userId) },
            leadingIcon = { Icon(Icons.Outlined.Badge, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("setup_user_id_input")
          )
          OutlinedTextField(
            value = fullName,
            onValueChange = { fullName = it },
            label = { Text(strings.fullName) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("setup_name_input")
          )
          OutlinedTextField(
            value = mobile,
            onValueChange = { mobile = it.filter { ch -> ch.isDigit() || ch == '+' } },
            label = { Text(strings.mobileNumber) },
            leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("setup_mobile_input")
          )
          DatePickerField(
            label = strings.dateOfBirth,
            selectedIsoDate = dob,
            onDateSelected = { dob = it },
            testTag = "setup_dob_input"
          )
          OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(strings.address) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("setup_address_input")
          )
          DatePickerField(
            label = strings.joiningDate,
            selectedIsoDate = joiningDate,
            onDateSelected = { joiningDate = it },
            testTag = "setup_joining_input"
          )
          PasswordTextField(
            value = password,
            onValueChange = { password = it },
            label = strings.passwordHint,
            testTag = "setup_password_input"
          )

          Button(
            onClick = {
              onSubmit(userId, fullName, role, mobile, dob, address, joiningDate, password, photoPath)
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(54.dp)
              .testTag("setup_submit_button")
          ) {
            if (isBusy) {
              CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
              Text(strings.createAccount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}

@Composable
fun LoginScreen(
  rememberedUserId: String,
  language: AppLanguage,
  isSupabaseConnected: Boolean,
  isBusy: Boolean,
  isInternetAvailable: Boolean = true,
  onToggleLanguage: () -> Unit,
  onLogin: (userId: String, password: String, rememberMe: Boolean) -> Unit,
  onForgotPassword: () -> Unit
) {
  val strings = LocalAppStrings.current
  var userId by remember { mutableStateOf(rememberedUserId) }
  var password by remember { mutableStateOf("") }
  var rememberMe by remember { mutableStateOf(rememberedUserId.isNotBlank()) }

  LaunchedEffect(rememberedUserId) {
    if (rememberedUserId.isNotBlank() && userId.isBlank()) {
      userId = rememberedUserId
      rememberMe = true
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(ShowroomBlueContainer, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)
        )
      )
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 20.dp),
    verticalArrangement = Arrangement.Center
  ) {
    CenteredFormContainer {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        BackendStatusBadge(isSupabase = isSupabaseConnected, isOnline = isInternetAvailable)
        LanguageToggleChip(language = language, onToggle = onToggleLanguage)
      }
      Spacer(Modifier.height(16.dp))
      ShowroomLogoBanner(maxLogoHeight = 84.dp)
      Spacer(Modifier.height(18.dp))

      Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
      ) {
        Column(
          modifier = Modifier.padding(22.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Column {
            Text(
              text = strings.staffManagement,
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = strings.appTitle,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary
            )
          }

          OutlinedTextField(
            value = userId,
            onValueChange = { userId = it.uppercase() },
            label = { Text(strings.userId) },
            placeholder = { Text("OWN001 / MGR001 / KMS001") },
            leadingIcon = { Icon(Icons.Outlined.Badge, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("login_user_id_input")
          )

          PasswordTextField(
            value = password,
            onValueChange = { password = it },
            label = strings.password,
            testTag = "login_password_input"
          )

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { rememberMe = !rememberMe },
            verticalAlignment = Alignment.CenterVertically
          ) {
            Checkbox(
              checked = rememberMe,
              onCheckedChange = { rememberMe = it },
              modifier = Modifier.testTag("login_remember_checkbox")
            )
            Text(text = strings.rememberMe, style = MaterialTheme.typography.bodyMedium)
          }

          Button(
            onClick = { onLogin(userId, password, rememberMe) },
            enabled = !isBusy,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(54.dp)
              .testTag("login_submit_button")
          ) {
            if (isBusy) {
              CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
              Text(strings.login, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
          }

          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(
              onClick = onForgotPassword,
              modifier = Modifier.testTag("forgot_password_button")
            ) {
              Icon(Icons.Outlined.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings.forgotPassword, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }
    }
  }
}

@Composable
fun ForgotPasswordScreen(
  language: AppLanguage,
  isBusy: Boolean,
  onToggleLanguage: () -> Unit,
  onBack: () -> Unit,
  onResetSubmit: (userId: String, dob: String, mobile: String, newPassword: String) -> Unit
) {
  BackHandler(onBack = onBack)
  val strings = LocalAppStrings.current
  var userId by remember { mutableStateOf("") }
  var dob by remember { mutableStateOf("2000-01-01") }
  var mobile by remember { mutableStateOf("") }
  var newPassword by remember { mutableStateOf("") }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 16.dp)
  ) {
    CenteredFormContainer {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("forgot_back_button")) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.back)
        }
        LanguageToggleChip(language = language, onToggle = onToggleLanguage)
      }
      Spacer(Modifier.height(8.dp))
      ShowroomLogoBanner(maxLogoHeight = 68.dp)
      Spacer(Modifier.height(16.dp))

      Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Text(
            text = strings.resetPasswordTitle,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
          )
          Text(
            text = strings.resetPasswordSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )

          OutlinedTextField(
            value = userId,
            onValueChange = { userId = it.uppercase() },
            label = { Text(strings.userId) },
            leadingIcon = { Icon(Icons.Outlined.Badge, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("reset_user_id_input")
          )
          DatePickerField(
            label = strings.dateOfBirth,
            selectedIsoDate = dob,
            onDateSelected = { dob = it },
            testTag = "reset_dob_input"
          )
          OutlinedTextField(
            value = mobile,
            onValueChange = { mobile = it.filter { ch -> ch.isDigit() || ch == '+' } },
            label = { Text(strings.mobileNumber) },
            leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("reset_mobile_input")
          )
          PasswordTextField(
            value = newPassword,
            onValueChange = { newPassword = it },
            label = strings.newPassword,
            testTag = "reset_password_input"
          )

          Button(
            onClick = { onResetSubmit(userId, dob, mobile, newPassword) },
            enabled = !isBusy,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(54.dp)
              .testTag("reset_submit_button")
          ) {
            if (isBusy) {
              CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
              Text(strings.saveNewPassword, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}
