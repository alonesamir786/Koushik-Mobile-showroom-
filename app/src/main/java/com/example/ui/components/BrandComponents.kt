package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.AccountStatus
import com.example.core.AppLanguage
import com.example.core.AttendanceRecord
import com.example.core.DateUtils
import com.example.core.LocalAppStrings
import com.example.core.UserProfile
import com.example.core.UserRole
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.AbsentRedBg
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.PendingAmberBg
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PresentGreenBg
import com.example.util.LocationHelper
import java.io.File
import java.util.Locale

@Composable
fun ShowroomLogoBanner(
  modifier: Modifier = Modifier,
  maxLogoHeight: Dp = 76.dp
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    color = Color.White,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shadowElevation = 2.dp
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Image(
        painter = painterResource(id = R.drawable.koushik_logo),
        contentDescription = stringResource(R.string.logo_content_description),
        modifier = Modifier
          .fillMaxWidth()
          .height(maxLogoHeight),
        contentScale = ContentScale.Fit
      )
    }
  }
}

@Composable
fun LanguageToggleChip(
  language: AppLanguage,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier
      .testTag("language_toggle_button")
      .clip(RoundedCornerShape(50))
      .clickable(onClick = onToggle),
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.primaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
  ) {
    Row(
      modifier = Modifier
        .height(48.dp)
        .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Icon(
        imageVector = Icons.Outlined.Translate,
        contentDescription = "Switch language",
        modifier = Modifier.size(18.dp),
        tint = MaterialTheme.colorScheme.primary
      )
      Text(
        text = if (language == AppLanguage.ENGLISH) "বাংলা" else "EN",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
      )
    }
  }
}

@Composable
fun BackendStatusBadge(
  isSupabase: Boolean,
  isOnline: Boolean = true,
  modifier: Modifier = Modifier
) {
  val strings = LocalAppStrings.current
  val isSupabaseOnline = isSupabase && isOnline
  val bg = if (isSupabaseOnline) PresentGreenBg else MaterialTheme.colorScheme.primaryContainer
  val fg = if (isSupabaseOnline) PresentGreen else MaterialTheme.colorScheme.primary
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = bg
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      Icon(
        imageVector = if (isSupabaseOnline) Icons.Outlined.CloudDone else Icons.Outlined.Storage,
        contentDescription = null,
        modifier = Modifier.size(14.dp),
        tint = fg
      )
      Text(
        text = when {
          !isSupabase -> strings.localModeBadge
          isOnline -> strings.supabaseModeBadge
          else -> strings.offlineModeBadge
        },
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        fontWeight = FontWeight.SemiBold
      )
    }
  }
}

@Composable
fun UserAvatar(
  fullName: String,
  photoPath: String?,
  size: Dp = 52.dp,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val initial = fullName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "K"
  val model: Any? = remember(photoPath) {
    when {
      photoPath.isNullOrBlank() -> null
      photoPath.startsWith("http://") || photoPath.startsWith("https://") -> photoPath
      else -> File(photoPath).takeIf { it.exists() }
    }
  }

  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(MaterialTheme.colorScheme.primary)
      .border(2.dp, Color.White, CircleShape),
    contentAlignment = Alignment.Center
  ) {
    if (model != null) {
      AsyncImage(
        model = ImageRequest.Builder(context)
          .data(model)
          .crossfade(true)
          .build(),
        contentDescription = "$fullName photo",
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
      )
    } else {
      Text(
        text = initial,
        style = if (size >= 72.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
        color = Color.White,
        fontWeight = FontWeight.Bold
      )
    }
  }
}

@Composable
fun RoleBadge(role: UserRole, modifier: Modifier = Modifier) {
  val strings = LocalAppStrings.current
  val (label, bg, fg) = when (role) {
    UserRole.OWNER -> Triple(strings.owner.uppercase(), Color(0xFF062E6F), Color.White)
    UserRole.MANAGER -> Triple(strings.manager.uppercase(), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
    UserRole.STAFF -> Triple(strings.staff.uppercase(), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.secondary)
  }
  Surface(modifier = modifier, shape = RoundedCornerShape(8.dp), color = bg) {
    Text(
      text = label,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Bold,
      color = fg
    )
  }
}

@Composable
fun StatusBadge(status: AccountStatus, modifier: Modifier = Modifier) {
  val strings = LocalAppStrings.current
  val (label, bg, fg) = if (status == AccountStatus.ACTIVE) {
    Triple(strings.active, PresentGreenBg, PresentGreen)
  } else {
    Triple(strings.inactive, AbsentRedBg, AbsentRed)
  }
  Surface(modifier = modifier, shape = RoundedCornerShape(8.dp), color = bg) {
    Text(
      text = label,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = fg
    )
  }
}

@Composable
fun PasswordTextField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  testTag: String = "password_input"
) {
  val strings = LocalAppStrings.current
  var visible by remember { mutableStateOf(false) }
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    label = { Text(label) },
    singleLine = true,
    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
    trailingIcon = {
      IconButton(
        onClick = { visible = !visible },
        modifier = Modifier.testTag("${testTag}_toggle")
      ) {
        Icon(
          imageVector = if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
          contentDescription = if (visible) strings.hidePassword else strings.showPassword
        )
      }
    },
    shape = RoundedCornerShape(14.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag(testTag)
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
  label: String,
  selectedIsoDate: String,
  onDateSelected: (String) -> Unit,
  modifier: Modifier = Modifier,
  testTag: String = "date_picker_field"
) {
  var showDialog by remember { mutableStateOf(false) }
  Box(modifier = modifier.fillMaxWidth()) {
    OutlinedTextField(
      value = if (selectedIsoDate.isBlank()) "" else "${DateUtils.formatDisplayDate(selectedIsoDate)} ($selectedIsoDate)",
      onValueChange = {},
      readOnly = true,
      label = { Text(label) },
      trailingIcon = {
        IconButton(onClick = { showDialog = true }) {
          Icon(
            imageVector = Icons.Outlined.CalendarMonth,
            contentDescription = label
          )
        }
      },
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag(testTag)
    )
    // Transparent overlay captures full-field tap cleanly without breaking M3 styling
    Box(
      modifier = Modifier
        .matchParentSize()
        .clickable { showDialog = true }
    )
  }

  if (showDialog) {
    val initialMillis = remember(selectedIsoDate) {
      DateUtils.parseIsoDate(selectedIsoDate)?.time ?: System.currentTimeMillis()
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    val strings = LocalAppStrings.current
    DatePickerDialog(
      onDismissRequest = { showDialog = false },
      confirmButton = {
        TextButton(
          onClick = {
            datePickerState.selectedDateMillis?.let { millis ->
              onDateSelected(DateUtils.formatIsoDate(millis))
            }
            showDialog = false
          }
        ) { Text(strings.save) }
      },
      dismissButton = {
        TextButton(onClick = { showDialog = false }) { Text(strings.cancel) }
      }
    ) {
      DatePicker(state = datePickerState)
    }
  }
}

@Composable
fun AttendanceRecordCard(
  record: AttendanceRecord,
  user: UserProfile?,
  canDelete: Boolean,
  onViewPhotos: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val strings = LocalAppStrings.current
  val isPending = record.isPendingCheckOut

  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f)
        ) {
          UserAvatar(
            fullName = user?.fullName ?: record.userId,
            photoPath = user?.profilePhotoPath,
            size = 42.dp
          )
          Spacer(Modifier.width(12.dp))
          Column {
            Text(
              text = user?.fullName ?: record.userId,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = "${record.userId} • ${DateUtils.formatDisplayDate(record.attendanceDate)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (isPending) PendingAmberBg else PresentGreenBg
        ) {
          Text(
            text = if (isPending) strings.pending else DateUtils.formatDuration(record.totalDurationMinutes),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isPending) PendingAmber else PresentGreen
          )
        }
      }

      Spacer(Modifier.height(12.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Spacer(Modifier.height(10.dp))

      // Check-in block
      Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
          imageVector = Icons.Outlined.Schedule,
          contentDescription = null,
          modifier = Modifier.size(16.dp).padding(top = 2.dp),
          tint = PresentGreen
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${strings.myCheckIn}: ${DateUtils.formatTime(record.checkInTimeMillis)}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
          )
          record.checkInAddress?.takeIf { it.isNotBlank() }?.let { addr ->
            Text(
              text = "$addr" + (record.checkInAccuracyMeters?.let { " (${strings.accuracy}: ${"%.0f".format(Locale.US, it)}m)" } ?: ""),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        if (record.checkInLat != null && record.checkInLng != null) {
          TextButton(
            onClick = {
              LocationHelper.openInMaps(
                context,
                record.checkInLat,
                record.checkInLng,
                "${user?.fullName ?: record.userId} Check-In"
              )
            },
            modifier = Modifier.testTag("open_checkin_map_${record.id}")
          ) {
            Icon(Icons.Outlined.LocationOn, contentDescription = strings.openMap, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(2.dp))
            Text(strings.openMap)
          }
        }
      }

      Spacer(Modifier.height(8.dp))

      // Check-out block
      Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
          imageVector = Icons.Outlined.Schedule,
          contentDescription = null,
          modifier = Modifier.size(16.dp).padding(top = 2.dp),
          tint = if (record.isCheckedOut) MaterialTheme.colorScheme.primary else PendingAmber
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${strings.myCheckOut}: ${DateUtils.formatTime(record.checkOutTimeMillis)}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (record.isCheckedOut) MaterialTheme.colorScheme.onSurface else PendingAmber
          )
          if (record.isCheckedOut && !record.checkOutAddress.isNullOrBlank()) {
            Text(
              text = record.checkOutAddress + (record.checkOutAccuracyMeters?.let { " (${strings.accuracy}: ${"%.0f".format(Locale.US, it)}m)" } ?: ""),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        if (record.checkOutLat != null && record.checkOutLng != null) {
          TextButton(
            onClick = {
              LocationHelper.openInMaps(
                context,
                record.checkOutLat,
                record.checkOutLng,
                "${user?.fullName ?: record.userId} Check-Out"
              )
            }
          ) {
            Icon(Icons.Outlined.LocationOn, contentDescription = strings.openMap, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(2.dp))
            Text(strings.openMap)
          }
        }
      }

      Spacer(Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        OutlinedButton(
          onClick = onViewPhotos,
          modifier = Modifier
            .weight(1f)
            .testTag("view_photos_${record.id}")
        ) {
          Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings.viewPhotos)
        }
        if (canDelete) {
          OutlinedButton(
            onClick = onDelete,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AbsentRed),
            border = BorderStroke(1.dp, AbsentRed.copy(alpha = 0.4f)),
            modifier = Modifier.testTag("delete_attendance_${record.id}")
          ) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.deleteRecord, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.deleteRecord)
          }
        }
      }
    }
  }
}

@Composable
fun AttendancePhotosDialog(
  record: AttendanceRecord,
  staffName: String,
  onDismiss: () -> Unit
) {
  val strings = LocalAppStrings.current
  val context = LocalContext.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = "$staffName • ${DateUtils.formatDisplayDate(record.attendanceDate)}",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PhotoSlotCard(
          label = "${strings.checkInSelfie} (${DateUtils.formatTime(record.checkInTimeMillis)})",
          pathOrUrl = record.checkInPhotoPath,
          subtitle = record.checkInAddress,
          context = context
        )
        PhotoSlotCard(
          label = "${strings.checkOutSelfie} (${DateUtils.formatTime(record.checkOutTimeMillis)})",
          pathOrUrl = record.checkOutPhotoPath,
          subtitle = record.checkOutAddress ?: if (!record.isCheckedOut) strings.pending else null,
          context = context
        )
      }
    },
    confirmButton = {
      Button(onClick = onDismiss) { Text(strings.close) }
    }
  )
}

@Composable
private fun PhotoSlotCard(
  label: String,
  pathOrUrl: String?,
  subtitle: String?,
  context: android.content.Context
) {
  val model: Any? = remember(pathOrUrl) {
    when {
      pathOrUrl.isNullOrBlank() -> null
      pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://") -> pathOrUrl
      else -> File(pathOrUrl).takeIf { it.exists() }
    }
  }
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 10f)
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center
    ) {
      if (model != null) {
        AsyncImage(
          model = ImageRequest.Builder(context).data(model).crossfade(true).build(),
          contentDescription = label,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop
        )
      } else {
        Text(
          text = "No photo",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
    subtitle?.takeIf { it.isNotBlank() }?.let {
      Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@Composable
fun ConfirmActionDialog(
  title: String,
  message: String,
  confirmLabel: String,
  isDestructive: Boolean = true,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit
) {
  val strings = LocalAppStrings.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, fontWeight = FontWeight.Bold) },
    text = { Text(message) },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors = if (isDestructive) {
          ButtonDefaults.buttonColors(containerColor = AbsentRed, contentColor = Color.White)
        } else {
          ButtonDefaults.buttonColors()
        },
        modifier = Modifier.testTag("confirm_dialog_button")
      ) {
        Text(confirmLabel)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(strings.cancel) }
    }
  )
}

@Composable
fun CenteredFormContainer(
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit
) {
  Box(
    modifier = modifier.fillMaxWidth(),
    contentAlignment = Alignment.TopCenter
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 560.dp)
    ) {
      content()
    }
  }
}
