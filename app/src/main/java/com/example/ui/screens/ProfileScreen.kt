package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.AttendanceRecord
import com.example.core.AuthorizationPolicy
import com.example.core.DateUtils
import com.example.core.LocalAppStrings
import com.example.core.UserProfile
import com.example.core.UserRole
import com.example.ui.components.AttendancePhotosDialog
import com.example.ui.components.AttendanceRecordCard
import com.example.ui.components.CenteredFormContainer
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.PasswordTextField
import com.example.ui.components.RoleBadge
import com.example.ui.components.ShowroomLogoBanner
import com.example.ui.components.StatusBadge
import com.example.ui.components.UserAvatar
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.AbsentRedBg
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.PendingAmberBg
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PresentGreenBg
import com.example.util.PhotoStorageHelper
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
  actor: UserProfile,
  target: UserProfile,
  records: List<AttendanceRecord>,
  onBack: () -> Unit,
  onUpdatePhoto: (String) -> Unit,
  onChangePassword: (current: String, newPassword: String) -> Unit,
  onDeleteAttendance: (AttendanceRecord) -> Unit
) {
  BackHandler(onBack = onBack)
  val strings = LocalAppStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val isSelf = actor.userId == target.userId
  val canEditPhoto = AuthorizationPolicy.canUpdateProfilePhoto(actor, target)
  val canDeleteAtt = AuthorizationPolicy.canDeleteAttendance(actor)

  val (curMonth, curYear) = remember { DateUtils.currentMonthYear() }
  var selectedMonth by remember { mutableIntStateOf(curMonth) }
  var selectedYear by remember { mutableIntStateOf(curYear) }

  var showChangePassword by remember { mutableStateOf(false) }
  var photosRecord by remember { mutableStateOf<AttendanceRecord?>(null) }
  var pendingDeleteRecord by remember { mutableStateOf<AttendanceRecord?>(null) }

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        val saved = PhotoStorageHelper.copyUriToInternalStorage(context, uri, "profile_${target.userId}")
        if (saved != null) onUpdatePhoto(saved)
      }
    }
  }

  val userRecords = remember(records, target.userId) {
    records.filter { it.userId == target.userId }.sortedByDescending { it.attendanceDate }
  }
  val recordByDate = remember(userRecords) { userRecords.associateBy { it.attendanceDate } }
  val monthSummary = remember(selectedMonth, selectedYear, target.joiningDate, userRecords) {
    DateUtils.computeMonthSummary(selectedYear, selectedMonth, target.joiningDate, userRecords)
  }
  val yearlySummaries = remember(selectedYear, target.joiningDate, userRecords) {
    (0..11).map { m ->
      DateUtils.computeMonthSummary(selectedYear, m, target.joiningDate, userRecords)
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
        IconButton(onClick = onBack, modifier = Modifier.testTag("profile_back_button")) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.back)
        }
        Text(
          text = if (isSelf) strings.myProfile else strings.profileAndAttendance,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary
        )
      }

      Spacer(Modifier.height(8.dp))
      ShowroomLogoBanner(maxLogoHeight = 52.dp)
      Spacer(Modifier.height(14.dp))

      // Identity Card
      Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          UserAvatar(fullName = target.fullName, photoPath = target.profilePhotoPath, size = 96.dp)
          Spacer(Modifier.height(12.dp))
          Text(
            text = target.fullName,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
          )
          Spacer(Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoleBadge(target.role)
            StatusBadge(target.status)
          }
          if (canEditPhoto) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
              onClick = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              },
              modifier = Modifier.testTag("change_profile_photo_button")
            ) {
              Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings.changeMyPhoto)
            }
          }
        }
      }

      Spacer(Modifier.height(12.dp))

      // Profile Details (Read-only for Staff)
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          ProfileDetailRow(strings.userId, target.userId)
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          ProfileDetailRow(strings.mobileNumber, target.mobileNumber)
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          ProfileDetailRow(strings.dateOfBirth, DateUtils.formatDisplayDate(target.dateOfBirth))
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          ProfileDetailRow(strings.joiningDate, DateUtils.formatDisplayDate(target.joiningDate))
          if (target.address.isNotBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ProfileDetailRow(strings.address, target.address)
          }
          if (isSelf && target.role == UserRole.STAFF) {
            Spacer(Modifier.height(4.dp))
            Text(
              text = strings.staffCannotEditHint,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          if (isSelf) {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
              onClick = { showChangePassword = true },
              modifier = Modifier.fillMaxWidth().testTag("open_change_password_button")
            ) {
              Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings.changePassword)
            }
          }
        }
      }

      // Attendance Calendar & Annual Summary (for Staff & Manager; optional for Owner if they have records)
      if (target.role != UserRole.OWNER || userRecords.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              IconButton(
                onClick = {
                  if (selectedMonth == 0) {
                    selectedMonth = 11
                    selectedYear -= 1
                  } else selectedMonth -= 1
                }
              ) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
              }
              Text(
                text = DateUtils.monthYearLabel(selectedMonth, selectedYear),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
              )
              IconButton(
                onClick = {
                  if (selectedMonth == 11) {
                    selectedMonth = 0
                    selectedYear += 1
                  } else selectedMonth += 1
                }
              ) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              SummaryChip("${strings.present}: ${monthSummary.presentDays}", PresentGreenBg, PresentGreen)
              SummaryChip("${strings.absent}: ${monthSummary.absentDays}", AbsentRedBg, AbsentRed)
            }

            // Day-of-week header
            val daysHeader = listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")
            Row(modifier = Modifier.fillMaxWidth()) {
              daysHeader.forEach { d ->
                Text(
                  text = d,
                  modifier = Modifier.weight(1f),
                  textAlign = TextAlign.Center,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }

            val totalDays = DateUtils.daysInMonth(selectedMonth, selectedYear)
            val offset = DateUtils.firstDayOfWeekOffset(selectedMonth, selectedYear)
            val todayIso = DateUtils.todayIso()
            val totalCells = ((offset + totalDays + 6) / 7) * 7

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              for (week in 0 until (totalCells / 7)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  for (col in 0..6) {
                    val cellIdx = week * 7 + col
                    val dayNum = cellIdx - offset + 1
                    if (dayNum < 1 || dayNum > totalDays) {
                      Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                    } else {
                      val dateIso = DateUtils.isoDateFor(selectedYear, selectedMonth, dayNum)
                      val rec = recordByDate[dateIso]
                      val (bg, fg) = when {
                        rec != null && rec.isCheckedOut -> PresentGreen to Color.White
                        rec != null && rec.isCheckedIn -> PendingAmber to Color.White
                        dateIso <= todayIso && dateIso >= target.joiningDate -> AbsentRed to Color.White
                        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                      }
                      Box(
                        modifier = Modifier
                          .weight(1f)
                          .aspectRatio(1f)
                          .clip(RoundedCornerShape(8.dp))
                          .background(bg),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(
                          text = dayNum.toString(),
                          style = MaterialTheme.typography.labelMedium,
                          fontWeight = FontWeight.Bold,
                          color = fg
                        )
                      }
                    }
                  }
                }
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val totalPresentYear = yearlySummaries.sumOf { it.presentDays }
            val totalAbsentYear = yearlySummaries.sumOf { it.absentDays }
            Text(
              text = "$selectedYear ${strings.annualSummary}: ${strings.present} $totalPresentYear, ${strings.absent} $totalAbsentYear",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              yearlySummaries.forEach { ms ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Text(DateUtils.shortMonthName(ms.monthIndexZeroBased), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                  Text(
                    text = "${strings.present}: ${ms.presentDays}  •  ${strings.absent}: ${ms.absentDays}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }
          }
        }

        if (userRecords.isNotEmpty()) {
          Spacer(Modifier.height(14.dp))
          Text(
            text = strings.attendance,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
          )
          Spacer(Modifier.height(8.dp))
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            userRecords.forEach { rec ->
              AttendanceRecordCard(
                record = rec,
                user = target,
                canDelete = canDeleteAtt,
                onViewPhotos = { photosRecord = rec },
                onDelete = { pendingDeleteRecord = rec }
              )
            }
          }
        }
      }

      Spacer(Modifier.height(16.dp))
      Button(
        onClick = onBack,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(50.dp)
      ) {
        Text(strings.back, fontWeight = FontWeight.Bold)
      }
      Spacer(Modifier.height(16.dp))
    }
  }

  if (showChangePassword) {
    ChangePasswordDialog(
      onDismiss = { showChangePassword = false },
      onSubmit = { cur, next ->
        onChangePassword(cur, next)
        showChangePassword = false
      }
    )
  }

  photosRecord?.let { rec ->
    AttendancePhotosDialog(
      record = rec,
      staffName = target.fullName,
      onDismiss = { photosRecord = null }
    )
  }

  pendingDeleteRecord?.let { rec ->
    ConfirmActionDialog(
      title = strings.confirmDeleteAttendanceTitle,
      message = strings.confirmDeleteAttendanceMsg,
      confirmLabel = strings.deleteRecord,
      onConfirm = {
        onDeleteAttendance(rec)
        pendingDeleteRecord = null
      },
      onDismiss = { pendingDeleteRecord = null }
    )
  }
}

@Composable
private fun ProfileDetailRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.width(12.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.End
    )
  }
}

@Composable
private fun SummaryChip(text: String, bg: Color, fg: Color) {
  Surface(shape = RoundedCornerShape(8.dp), color = bg) {
    Text(
      text = text,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Bold,
      color = fg
    )
  }
}

@Composable
private fun ChangePasswordDialog(
  onDismiss: () -> Unit,
  onSubmit: (current: String, newPassword: String) -> Unit
) {
  val strings = LocalAppStrings.current
  var current by remember { mutableStateOf("") }
  var next by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.changePassword, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PasswordTextField(
          value = current,
          onValueChange = { current = it },
          label = strings.currentPassword,
          testTag = "change_pw_current"
        )
        PasswordTextField(
          value = next,
          onValueChange = { next = it },
          label = strings.newPassword,
          testTag = "change_pw_new"
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSubmit(current, next) },
        enabled = current.isNotBlank() && next.length >= 8,
        modifier = Modifier.testTag("change_pw_confirm")
      ) { Text(strings.save) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(strings.cancel) }
    }
  )
}
