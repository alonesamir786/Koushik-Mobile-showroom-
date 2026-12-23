package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.AccountStatus
import com.example.core.AuthorizationPolicy
import com.example.core.DateUtils
import com.example.core.LocalAppStrings
import com.example.core.UserProfile
import com.example.core.UserRole
import com.example.ui.components.CenteredFormContainer
import com.example.ui.components.DatePickerField
import com.example.ui.components.PasswordTextField
import com.example.ui.components.ShowroomLogoBanner
import com.example.ui.components.UserAvatar
import com.example.util.PhotoStorageHelper
import kotlinx.coroutines.launch

@Composable
fun AddUserScreen(
  actor: UserProfile,
  initialRole: UserRole,
  suggestedId: String,
  isBusy: Boolean,
  onRoleChanged: (UserRole) -> Unit,
  onBack: () -> Unit,
  onSubmit: (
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
  ) -> Unit
) {
  BackHandler(onBack = onBack)
  val strings = LocalAppStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val allowedRoles = remember(actor.role) { AuthorizationPolicy.creatableRoles(actor) }
  var selectedRole by remember(allowedRoles) {
    mutableStateOf(if (initialRole in allowedRoles) initialRole else allowedRoles.firstOrNull() ?: UserRole.STAFF)
  }
  var userId by remember { mutableStateOf(suggestedId) }
  var fullName by remember { mutableStateOf("") }
  var mobile by remember { mutableStateOf("") }
  var dob by remember { mutableStateOf("2000-01-01") }
  var address by remember { mutableStateOf("") }
  var joiningDate by remember { mutableStateOf(DateUtils.todayIso()) }
  var password by remember { mutableStateOf("") }
  var status by remember { mutableStateOf(AccountStatus.ACTIVE) }
  var photoPath by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(suggestedId) {
    if (suggestedId.isNotBlank()) userId = suggestedId
  }

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        photoPath = PhotoStorageHelper.copyUriToInternalStorage(context, uri, "profile_${selectedRole.dbValue}")
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 12.dp)
  ) {
    CenteredFormContainer {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("add_user_back_button")) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.back)
        }
        Text(
          text = if (selectedRole == UserRole.MANAGER) strings.addManager else strings.addStaff,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary
        )
      }
      Spacer(Modifier.height(8.dp))
      ShowroomLogoBanner(maxLogoHeight = 54.dp)
      Spacer(Modifier.height(14.dp))

      Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          // Role selector strictly restricted by RBAC
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(strings.role, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              allowedRoles.forEach { roleOption ->
                FilterChip(
                  selected = selectedRole == roleOption,
                  onClick = {
                    selectedRole = roleOption
                    onRoleChanged(roleOption)
                  },
                  label = {
                    Text(if (roleOption == UserRole.MANAGER) strings.manager else strings.staff)
                  },
                  modifier = Modifier.testTag("add_role_${roleOption.dbValue}")
                )
              }
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            UserAvatar(fullName = fullName.ifBlank { selectedRole.name }, photoPath = photoPath, size = 60.dp)
            OutlinedButton(
              onClick = {
                photoPicker.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              modifier = Modifier.testTag("add_user_photo_button")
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
            modifier = Modifier.fillMaxWidth().testTag("add_user_id_input")
          )
          OutlinedTextField(
            value = fullName,
            onValueChange = { fullName = it },
            label = { Text(strings.fullName) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("add_user_name_input")
          )
          OutlinedTextField(
            value = mobile,
            onValueChange = { mobile = it.filter { ch -> ch.isDigit() || ch == '+' } },
            label = { Text(strings.mobileNumber) },
            leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("add_user_mobile_input")
          )
          DatePickerField(
            label = strings.dateOfBirth,
            selectedIsoDate = dob,
            onDateSelected = { dob = it },
            testTag = "add_user_dob_input"
          )
          OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(strings.address) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("add_user_address_input")
          )
          DatePickerField(
            label = strings.joiningDate,
            selectedIsoDate = joiningDate,
            onDateSelected = { joiningDate = it },
            testTag = "add_user_joining_input"
          )
          PasswordTextField(
            value = password,
            onValueChange = { password = it },
            label = strings.passwordHint,
            testTag = "add_user_password_input"
          )

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(strings.accountStatus, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              FilterChip(
                selected = status == AccountStatus.ACTIVE,
                onClick = { status = AccountStatus.ACTIVE },
                label = { Text(strings.active) }
              )
              FilterChip(
                selected = status == AccountStatus.INACTIVE,
                onClick = { status = AccountStatus.INACTIVE },
                label = { Text(strings.inactive) }
              )
            }
          }

          Button(
            onClick = {
              onSubmit(userId, fullName, selectedRole, mobile, dob, address, joiningDate, password, status, photoPath)
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(54.dp)
              .testTag("add_user_submit_button")
          ) {
            if (isBusy) {
              CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
              Text(strings.createAccount, fontWeight = FontWeight.Bold)
            }
          }

          OutlinedButton(
            onClick = onBack,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
          ) {
            Text(strings.back)
          }
        }
      }
    }
  }
}
