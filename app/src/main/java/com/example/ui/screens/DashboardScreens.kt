package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AccountStatus
import com.example.core.AppLanguage
import com.example.core.AttendanceRecord
import com.example.core.AuthorizationPolicy
import com.example.core.DateUtils
import com.example.core.LocalAppStrings
import com.example.core.UserFilter
import com.example.core.UserProfile
import com.example.core.UserRole
import com.example.ui.components.AttendancePhotosDialog
import com.example.ui.components.AttendanceRecordCard
import com.example.ui.components.BackendStatusBadge
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.LanguageToggleChip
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
import com.example.ui.theme.ShowroomBlue

@Composable
fun RoleDashboardScreen(
  currentUser: UserProfile,
  users: List<UserProfile>,
  attendance: List<AttendanceRecord>,
  language: AppLanguage,
  isSupabaseConnected: Boolean,
  isInternetAvailable: Boolean,
  onToggleLanguage: () -> Unit,
  onRefresh: () -> Unit,
  onOpenProfile: (String) -> Unit,
  onOpenAddUser: (UserRole) -> Unit,
  onOpenCapture: (isCheckOut: Boolean) -> Unit,
  onOpenReports: () -> Unit,
  onToggleUserStatus: (UserProfile) -> Unit,
  onRemoveUser: (UserProfile) -> Unit,
  onDeleteAttendance: (AttendanceRecord) -> Unit,
  onLogout: () -> Unit
) {
  if (currentUser.role == UserRole.STAFF) {
    StaffDashboardScreen(
      currentUser = currentUser,
      attendance = attendance,
      language = language,
      isSupabaseConnected = isSupabaseConnected,
      isInternetAvailable = isInternetAvailable,
      onToggleLanguage = onToggleLanguage,
      onRefresh = onRefresh,
      onOpenProfile = { onOpenProfile(currentUser.userId) },
      onOpenCapture = onOpenCapture,
      onLogout = onLogout
    )
  } else {
    AdminDashboardScreen(
      currentUser = currentUser,
      users = users,
      attendance = attendance,
      language = language,
      isSupabaseConnected = isSupabaseConnected,
      isInternetAvailable = isInternetAvailable,
      onToggleLanguage = onToggleLanguage,
      onRefresh = onRefresh,
      onOpenProfile = onOpenProfile,
      onOpenAddUser = onOpenAddUser,
      onOpenCapture = onOpenCapture,
      onOpenReports = onOpenReports,
      onToggleUserStatus = onToggleUserStatus,
      onRemoveUser = onRemoveUser,
      onDeleteAttendance = onDeleteAttendance,
      onLogout = onLogout
    )
  }
}

@Composable
private fun AdminDashboardScreen(
  currentUser: UserProfile,
  users: List<UserProfile>,
  attendance: List<AttendanceRecord>,
  language: AppLanguage,
  isSupabaseConnected: Boolean,
  isInternetAvailable: Boolean,
  onToggleLanguage: () -> Unit,
  onRefresh: () -> Unit,
  onOpenProfile: (String) -> Unit,
  onOpenAddUser: (UserRole) -> Unit,
  onOpenCapture: (isCheckOut: Boolean) -> Unit,
  onOpenReports: () -> Unit,
  onToggleUserStatus: (UserProfile) -> Unit,
  onRemoveUser: (UserProfile) -> Unit,
  onDeleteAttendance: (AttendanceRecord) -> Unit,
  onLogout: () -> Unit
) {
  val strings = LocalAppStrings.current
  var selectedTab by remember { mutableIntStateOf(0) }
  var searchQuery by remember { mutableStateOf("") }
  var userFilter by remember { mutableStateOf(UserFilter.ALL) }

  var pendingRemoveUser by remember { mutableStateOf<UserProfile?>(null) }
  var pendingDeleteRecord by remember { mutableStateOf<AttendanceRecord?>(null) }
  var photosRecord by remember { mutableStateOf<AttendanceRecord?>(null) }

  val todayIso = DateUtils.todayIso()
  val usersById = remember(users) { users.associateBy { it.userId } }
  val teamNonOwners = remember(users) { users.filter { it.role != UserRole.OWNER } }
  val todayAttendance = remember(attendance, todayIso) {
    attendance.filter { it.attendanceDate == todayIso }
  }
  val presentTodayCount = remember(todayAttendance) { todayAttendance.count { it.isCheckedIn } }
  val pendingOutCount = remember(todayAttendance) { todayAttendance.count { it.isPendingCheckOut } }
  val notCheckedInCount = (teamNonOwners.count { it.status == AccountStatus.ACTIVE } - presentTodayCount).coerceAtLeast(0)

  val myTodayRecord = remember(attendance, currentUser.userId, todayIso) {
    attendance.firstOrNull { it.userId == currentUser.userId && it.attendanceDate == todayIso }
  }

  val filteredUsers = remember(users, searchQuery, userFilter) {
    users.filter { u ->
      val matchQuery = searchQuery.isBlank() ||
        u.fullName.contains(searchQuery, ignoreCase = true) ||
        u.userId.contains(searchQuery, ignoreCase = true)
      val matchFilter = when (userFilter) {
        UserFilter.ALL -> true
        UserFilter.ACTIVE -> u.status == AccountStatus.ACTIVE
        UserFilter.INACTIVE -> u.status == AccountStatus.INACTIVE
        UserFilter.STAFF -> u.role == UserRole.STAFF
        UserFilter.MANAGER -> u.role == UserRole.MANAGER
      }
      matchQuery && matchFilter
    }
  }

  val filteredAttendance = remember(attendance, usersById, searchQuery) {
    attendance.filter { rec ->
      if (searchQuery.isBlank()) true
      else {
        val name = usersById[rec.userId]?.fullName.orEmpty()
        rec.userId.contains(searchQuery, ignoreCase = true) ||
          name.contains(searchQuery, ignoreCase = true) ||
          rec.attendanceDate.contains(searchQuery, ignoreCase = true)
      }
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isExpanded = maxWidth >= 840.dp

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      floatingActionButton = {
        if (selectedTab == 1) {
          FloatingActionButton(
            onClick = { onOpenAddUser(UserRole.STAFF) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            modifier = Modifier.testTag("fab_add_user")
          ) {
            Icon(Icons.Outlined.PersonAdd, contentDescription = strings.addNewUser)
          }
        }
      },
      bottomBar = {
        if (!isExpanded) {
          NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            NavigationBarItem(
              selected = selectedTab == 0,
              onClick = { selectedTab = 0 },
              icon = { Icon(Icons.Outlined.Dashboard, contentDescription = null) },
              label = { Text(strings.overview) },
              modifier = Modifier.testTag("nav_overview")
            )
            NavigationBarItem(
              selected = selectedTab == 1,
              onClick = { selectedTab = 1 },
              icon = { Icon(Icons.Outlined.Group, contentDescription = null) },
              label = { Text(strings.staff) },
              modifier = Modifier.testTag("nav_staff")
            )
            NavigationBarItem(
              selected = selectedTab == 2,
              onClick = { selectedTab = 2 },
              icon = { Icon(Icons.Outlined.EventAvailable, contentDescription = null) },
              label = { Text(strings.attendance) },
              modifier = Modifier.testTag("nav_attendance")
            )
            NavigationBarItem(
              selected = false,
              onClick = onOpenReports,
              icon = { Icon(Icons.Outlined.Assessment, contentDescription = null) },
              label = { Text(strings.reports) },
              modifier = Modifier.testTag("nav_reports")
            )
          }
        }
      }
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        if (isExpanded) {
          NavigationRail(
            modifier = Modifier.fillMaxHeight(),
            containerColor = MaterialTheme.colorScheme.surface
          ) {
            Spacer(Modifier.height(16.dp))
            NavigationRailItem(
              selected = selectedTab == 0,
              onClick = { selectedTab = 0 },
              icon = { Icon(Icons.Outlined.Dashboard, contentDescription = null) },
              label = { Text(strings.overview) }
            )
            NavigationRailItem(
              selected = selectedTab == 1,
              onClick = { selectedTab = 1 },
              icon = { Icon(Icons.Outlined.Group, contentDescription = null) },
              label = { Text(strings.staff) }
            )
            NavigationRailItem(
              selected = selectedTab == 2,
              onClick = { selectedTab = 2 },
              icon = { Icon(Icons.Outlined.EventAvailable, contentDescription = null) },
              label = { Text(strings.attendance) }
            )
            NavigationRailItem(
              selected = false,
              onClick = onOpenReports,
              icon = { Icon(Icons.Outlined.Assessment, contentDescription = null) },
              label = { Text(strings.reports) }
            )
          }
        }

        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          // Top Header Bar
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              BackendStatusBadge(isSupabase = isSupabaseConnected, isOnline = isInternetAvailable)
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("dashboard_refresh_button")) {
                  Icon(Icons.Outlined.Refresh, contentDescription = strings.refresh)
                }
                LanguageToggleChip(language = language, onToggle = onToggleLanguage)
              }
            }
          }

          item { ShowroomLogoBanner(maxLogoHeight = 60.dp) }

          // Identity Card
          item {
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
                  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    UserAvatar(
                      fullName = currentUser.fullName,
                      photoPath = currentUser.profilePhotoPath,
                      size = 54.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                      Text(
                        text = currentUser.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Spacer(Modifier.height(2.dp))
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(currentUser.userId, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        RoleBadge(currentUser.role)
                      }
                    }
                  }
                  IconButton(onClick = onLogout, modifier = Modifier.testTag("logout_button")) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = strings.logout, tint = AbsentRed)
                  }
                }

                OutlinedButton(
                  onClick = { onOpenProfile(currentUser.userId) },
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth().testTag("my_profile_button")
                ) {
                  Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(strings.myProfile, fontWeight = FontWeight.SemiBold)
                }
                ApkDownloadButton(
                  modifier = Modifier.fillMaxWidth().testTag("download_apk_button")
                )

                if (currentUser.role == UserRole.OWNER) {
                  Text(
                    text = strings.ownerNoCheckInHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }
          }

          // Manager personal check-in / out card (Owner is explicitly exempt!)
          if (selectedTab == 0 && AuthorizationPolicy.canPerformCheckInOut(currentUser)) {
            item {
              SelfCheckInOutCard(
                todayRecord = myTodayRecord,
                onOpenCapture = onOpenCapture
              )
            }
          }

          if (selectedTab == 0) {
            // KPI Grid
            item {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  KpiCard(strings.totalTeam, teamNonOwners.size.toString(), ShowroomBlue, MaterialTheme.colorScheme.primaryContainer, Modifier.weight(1f))
                  KpiCard(strings.presentToday, presentTodayCount.toString(), PresentGreen, PresentGreenBg, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  KpiCard(strings.pendingCheckOut, pendingOutCount.toString(), PendingAmber, PendingAmberBg, Modifier.weight(1f))
                  KpiCard(strings.notCheckedIn, notCheckedInCount.toString(), AbsentRed, AbsentRedBg, Modifier.weight(1f))
                }
              }
            }

            // Quick Actions
            item {
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                  onClick = { onOpenAddUser(UserRole.STAFF) },
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.weight(1f).height(50.dp).testTag("quick_add_staff_button")
                ) {
                  Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(strings.addStaff, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (AuthorizationPolicy.canCreateRole(currentUser, UserRole.MANAGER)) {
                  OutlinedButton(
                    onClick = { onOpenAddUser(UserRole.MANAGER) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp).testTag("quick_add_manager_button")
                  ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.addManager, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                } else {
                  OutlinedButton(
                    onClick = onOpenReports,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp).testTag("quick_reports_button")
                  ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.reports, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }

            if (AuthorizationPolicy.canExportReports(currentUser)) {
              item {
                OutlinedButton(
                  onClick = onOpenReports,
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reports_button")
                ) {
                  Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text(strings.pdfReports, fontWeight = FontWeight.SemiBold)
                }
              }
            }

            // Recent Attendance Preview
            item {
              Text(
                text = strings.attendance,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
              )
            }
            if (attendance.isEmpty()) {
              item { EmptyStateCard(strings.noAttendanceYet) }
            } else {
              items(attendance.take(5), key = { it.id }) { rec ->
                AttendanceRecordCard(
                  record = rec,
                  user = usersById[rec.userId],
                  canDelete = AuthorizationPolicy.canDeleteAttendance(currentUser),
                  onViewPhotos = { photosRecord = rec },
                  onDelete = { pendingDeleteRecord = rec }
                )
              }
            }
          }

          if (selectedTab == 1) {
            item {
              OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchHint) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("staff_search_input")
              )
            }
            item {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chips = listOf(
                  UserFilter.ALL to strings.all,
                  UserFilter.STAFF to strings.staff,
                  UserFilter.MANAGER to strings.manager,
                  UserFilter.ACTIVE to strings.active,
                  UserFilter.INACTIVE to strings.inactive
                )
                items(chips) { (filter, label) ->
                  FilterChip(
                    selected = userFilter == filter,
                    onClick = { userFilter = filter },
                    label = { Text(label) }
                  )
                }
              }
            }
            if (filteredUsers.isEmpty()) {
              item { EmptyStateCard(strings.noUsersMatch) }
            } else {
              items(filteredUsers, key = { it.userId }) { target ->
                ManagedUserCard(
                  actor = currentUser,
                  target = target,
                  onOpenProfile = { onOpenProfile(target.userId) },
                  onToggleStatus = { onToggleUserStatus(target) },
                  onRemove = { pendingRemoveUser = target }
                )
              }
            }
          }

          if (selectedTab == 2) {
            item {
              OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchHint) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("attendance_search_input")
              )
            }
            if (filteredAttendance.isEmpty()) {
              item { EmptyStateCard(strings.noAttendanceYet) }
            } else {
              items(filteredAttendance, key = { it.id }) { rec ->
                AttendanceRecordCard(
                  record = rec,
                  user = usersById[rec.userId],
                  canDelete = AuthorizationPolicy.canDeleteAttendance(currentUser),
                  onViewPhotos = { photosRecord = rec },
                  onDelete = { pendingDeleteRecord = rec }
                )
              }
            }
          }
        }
      }
    }
  }

  pendingRemoveUser?.let { target ->
    ConfirmActionDialog(
      title = strings.confirmRemoveTitle,
      message = "${target.fullName} (${target.userId})\n${strings.confirmRemoveMsg}",
      confirmLabel = strings.remove,
      onConfirm = {
        onRemoveUser(target)
        pendingRemoveUser = null
      },
      onDismiss = { pendingRemoveUser = null }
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

  photosRecord?.let { rec ->
    AttendancePhotosDialog(
      record = rec,
      staffName = usersById[rec.userId]?.fullName ?: rec.userId,
      onDismiss = { photosRecord = null }
    )
  }
}

@Composable
private fun StaffDashboardScreen(
  currentUser: UserProfile,
  attendance: List<AttendanceRecord>,
  language: AppLanguage,
  isSupabaseConnected: Boolean,
  isInternetAvailable: Boolean,
  onToggleLanguage: () -> Unit,
  onRefresh: () -> Unit,
  onOpenProfile: () -> Unit,
  onOpenCapture: (isCheckOut: Boolean) -> Unit,
  onLogout: () -> Unit
) {
  val strings = LocalAppStrings.current
  val todayIso = DateUtils.todayIso()
  val myRecords = remember(attendance, currentUser.userId) {
    attendance.filter { it.userId == currentUser.userId }.sortedByDescending { it.attendanceDate }
  }
  val todayRecord = remember(myRecords, todayIso) {
    myRecords.firstOrNull { it.attendanceDate == todayIso }
  }
  var photosRecord by remember { mutableStateOf<AttendanceRecord?>(null) }

  Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          BackendStatusBadge(isSupabase = isSupabaseConnected, isOnline = isInternetAvailable)
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onRefresh) {
              Icon(Icons.Outlined.Refresh, contentDescription = strings.refresh)
            }
            LanguageToggleChip(language = language, onToggle = onToggleLanguage)
          }
        }
      }

      item { ShowroomLogoBanner(maxLogoHeight = 64.dp) }

      item {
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
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                UserAvatar(fullName = currentUser.fullName, photoPath = currentUser.profilePhotoPath, size = 56.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                  Text(currentUser.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                  Spacer(Modifier.height(2.dp))
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(currentUser.userId, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RoleBadge(currentUser.role)
                  }
                }
              }
              IconButton(onClick = onLogout, modifier = Modifier.testTag("staff_logout_button")) {
                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = strings.logout, tint = AbsentRed)
              }
            }
            OutlinedButton(
              onClick = onOpenProfile,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("staff_my_profile_button")
            ) {
              Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings.myProfile, fontWeight = FontWeight.SemiBold)
            }
            ApkDownloadButton(
              modifier = Modifier.fillMaxWidth().testTag("staff_download_apk_button")
            )
          }
        }
      }

      item {
        SelfCheckInOutCard(
          todayRecord = todayRecord,
          onOpenCapture = onOpenCapture
        )
      }

      item {
        Text(
          text = strings.attendance,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold
        )
      }

      if (myRecords.isEmpty()) {
        item { EmptyStateCard(strings.noAttendanceYet) }
      } else {
        items(myRecords, key = { it.id }) { rec ->
          AttendanceRecordCard(
            record = rec,
            user = currentUser,
            canDelete = false, // Staff can NEVER delete attendance
            onViewPhotos = { photosRecord = rec },
            onDelete = {}
          )
        }
      }

      item {
        OutlinedButton(
          onClick = onLogout,
          colors = ButtonDefaults.outlinedButtonColors(contentColor = AbsentRed),
          border = BorderStroke(1.dp, AbsentRed.copy(alpha = 0.45f)),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
          Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(strings.logout, fontWeight = FontWeight.Bold)
        }
      }
    }
  }

  photosRecord?.let { rec ->
    AttendancePhotosDialog(
      record = rec,
      staffName = currentUser.fullName,
      onDismiss = { photosRecord = null }
    )
  }
}

@Composable
private fun SelfCheckInOutCard(
  todayRecord: AttendanceRecord?,
  onOpenCapture: (isCheckOut: Boolean) -> Unit
) {
  val strings = LocalAppStrings.current
  val checkedIn = todayRecord?.isCheckedIn == true
  val checkedOut = todayRecord?.isCheckedOut == true

  Card(
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
          Text(strings.myCheckIn, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(
            text = DateUtils.formatTime(todayRecord?.checkInTimeMillis),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (checkedIn) PresentGreen else MaterialTheme.colorScheme.onSurface
          )
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(strings.myCheckOut, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(
            text = DateUtils.formatTime(todayRecord?.checkOutTimeMillis),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (checkedOut) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
          )
        }
      }

      if (checkedOut) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = PresentGreenBg,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "${strings.workingHours}: ${DateUtils.formatDuration(todayRecord.totalDurationMinutes)}",
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = PresentGreen
          )
        }
      } else {
        Button(
          onClick = { onOpenCapture(checkedIn) },
          colors = ButtonDefaults.buttonColors(
            containerColor = if (checkedIn) PendingAmber else MaterialTheme.colorScheme.primary,
            contentColor = Color.White
          ),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag(if (checkedIn) "check_out_action_button" else "check_in_action_button")
        ) {
          Icon(Icons.Outlined.CameraAlt, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (checkedIn) strings.checkOut else strings.checkIn,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}

@Composable
private fun ManagedUserCard(
  actor: UserProfile,
  target: UserProfile,
  onOpenProfile: () -> Unit,
  onToggleStatus: () -> Unit,
  onRemove: () -> Unit
) {
  val strings = LocalAppStrings.current
  val canStatus = AuthorizationPolicy.canChangeStatus(actor, target)
  val canRemove = AuthorizationPolicy.canRemoveUser(actor, target)

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        UserAvatar(fullName = target.fullName, photoPath = target.profilePhotoPath, size = 48.dp)
        Column(modifier = Modifier.weight(1f)) {
          Text(target.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          Text("${target.userId} • ${target.mobileNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.height(4.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RoleBadge(target.role)
            StatusBadge(target.status)
          }
        }
      }

      OutlinedButton(
        onClick = onOpenProfile,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("user_profile_${target.userId}")
      ) {
        Text(strings.profileAndAttendance)
      }

      if (target.role == UserRole.OWNER) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
          Text(strings.protectedOwner, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
      } else if (canStatus || canRemove) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (canStatus) {
            OutlinedButton(
              onClick = onToggleStatus,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).testTag("toggle_status_${target.userId}")
            ) {
              Text(if (target.status == AccountStatus.ACTIVE) strings.deactivate else strings.activate)
            }
          }
          if (canRemove) {
            Button(
              onClick = onRemove,
              colors = ButtonDefaults.buttonColors(containerColor = AbsentRed, contentColor = Color.White),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).testTag("remove_user_${target.userId}")
            ) {
              Text(strings.remove)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ApkDownloadButton(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val strings = LocalAppStrings.current
  OutlinedButton(
    onClick = {
      val url = "https://raw.githubusercontent.com/alonesamir786/Koushik-Mobile-showroom-/main/apk-download/Koushik-Mobile-APK/app-debug.apk"
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    },
    shape = RoundedCornerShape(12.dp),
    modifier = modifier
  ) {
    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(strings.downloadApk, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
private fun KpiCard(
  label: String,
  value: String,
  accent: Color,
  background: Color,
  modifier: Modifier = Modifier
) {
  Card(
    modifier = modifier,
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = background)
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = accent)
      Spacer(Modifier.height(2.dp))
      Text(label, style = MaterialTheme.typography.labelMedium, color = accent.copy(alpha = 0.85f), fontWeight = FontWeight.SemiBold)
    }
  }
}

@Composable
private fun EmptyStateCard(message: String) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
  ) {
    Text(
      text = message,
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}
