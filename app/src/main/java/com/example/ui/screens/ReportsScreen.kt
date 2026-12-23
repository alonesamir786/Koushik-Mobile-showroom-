package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppResult
import com.example.core.AttendanceRecord
import com.example.core.DateUtils
import com.example.core.LocalAppStrings
import com.example.core.ReportPeriod
import com.example.core.UserProfile
import com.example.core.UserRole
import com.example.ui.components.CenteredFormContainer
import com.example.ui.components.DatePickerField
import com.example.ui.components.ShowroomLogoBanner
import com.example.util.ReportExporter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
  users: List<UserProfile>,
  attendance: List<AttendanceRecord>,
  onNotify: (message: String, isError: Boolean) -> Unit,
  onBack: () -> Unit
) {
  BackHandler(onBack = onBack)
  val strings = LocalAppStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val reportStaffList = remember(users) {
    users.filter { it.role != UserRole.OWNER }.ifEmpty { users }
  }
  val usersById = remember(users) { users.associateBy { it.userId } }

  var selectedStaff by remember(reportStaffList) {
    mutableStateOf(reportStaffList.firstOrNull())
  }
  var dropdownExpanded by remember { mutableStateOf(false) }
  var selectedDateIso by remember { mutableStateOf(DateUtils.todayIso()) }
  val (curMonth, curYear) = remember { DateUtils.currentMonthYear() }
  var selectedMonth by remember { mutableIntStateOf(curMonth) }
  var selectedYear by remember { mutableIntStateOf(curYear) }
  var selectedPeriod by remember { mutableStateOf(ReportPeriod.DAILY) }
  var isExporting by remember { mutableStateOf(false) }

  val periodRecords = remember(attendance, selectedPeriod, selectedDateIso) {
    attendance.filter { DateUtils.isDateInPeriod(it.attendanceDate, selectedPeriod, selectedDateIso) }
  }
  val totalMinutes = remember(periodRecords) {
    periodRecords.sumOf { it.totalDurationMinutes ?: 0 }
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
        IconButton(onClick = onBack, modifier = Modifier.testTag("reports_back_button")) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.back)
        }
        Text(
          text = strings.pdfReports,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary
        )
      }

      Spacer(Modifier.height(8.dp))
      ShowroomLogoBanner(maxLogoHeight = 56.dp)
      Spacer(Modifier.height(14.dp))

      // Period Summary Card
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = selectedPeriod == ReportPeriod.DAILY,
              onClick = { selectedPeriod = ReportPeriod.DAILY },
              label = { Text(strings.daily) },
              modifier = Modifier.testTag("report_filter_daily")
            )
            FilterChip(
              selected = selectedPeriod == ReportPeriod.WEEKLY,
              onClick = { selectedPeriod = ReportPeriod.WEEKLY },
              label = { Text(strings.weekly) },
              modifier = Modifier.testTag("report_filter_weekly")
            )
            FilterChip(
              selected = selectedPeriod == ReportPeriod.MONTHLY,
              onClick = { selectedPeriod = ReportPeriod.MONTHLY },
              label = { Text(strings.monthly) },
              modifier = Modifier.testTag("report_filter_monthly")
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column {
              Text(strings.attendance, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text("${periodRecords.size}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            Column(horizontalAlignment = Alignment.End) {
              Text(strings.workingHours, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(DateUtils.formatDuration(totalMinutes), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
          }

          OutlinedButton(
            onClick = {
              scope.launch {
                isExporting = true
                when (val res = ReportExporter.exportCsv(context, usersById, periodRecords)) {
                  is AppResult.Success -> {
                    ReportExporter.shareReportFile(context, res.data, "text/csv")
                    onNotify("CSV exported (${periodRecords.size} rows)", false)
                  }
                  is AppResult.Error -> onNotify(res.message, true)
                }
                isExporting = false
              }
            },
            enabled = !isExporting,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("export_csv_button")
          ) {
            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(strings.downloadCsv, fontWeight = FontWeight.SemiBold)
          }
        }
      }

      Spacer(Modifier.height(14.dp))

      // PDF Generator Card (matching koushik-report-sample_195185e8.pdf)
      Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
              text = strings.pdfReports,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold
            )
          }

          ExposedDropdownMenuBox(
            expanded = dropdownExpanded,
            onExpandedChange = { dropdownExpanded = it }
          ) {
            OutlinedTextField(
              value = selectedStaff?.let { "${it.fullName} (${it.userId})" } ?: "",
              onValueChange = {},
              readOnly = true,
              label = { Text(strings.selectStaff) },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .testTag("report_staff_dropdown")
            )
            ExposedDropdownMenu(
              expanded = dropdownExpanded,
              onDismissRequest = { dropdownExpanded = false }
            ) {
              reportStaffList.forEach { user ->
                DropdownMenuItem(
                  text = { Text("${user.fullName} (${user.userId})") },
                  onClick = {
                    selectedStaff = user
                    dropdownExpanded = false
                  }
                )
              }
            }
          }

          DatePickerField(
            label = strings.selectDate,
            selectedIsoDate = selectedDateIso,
            onDateSelected = { selectedDateIso = it },
            testTag = "report_date_input"
          )

          Button(
            onClick = {
              val staff = selectedStaff ?: return@Button
              scope.launch {
                isExporting = true
                val dayRecords = attendance.filter {
                  it.userId == staff.userId && it.attendanceDate == selectedDateIso
                }
                val summary = if (dayRecords.isNotEmpty()) "Present" else "Absent"
                when (
                  val res = ReportExporter.generateStaffPdfReport(
                    context = context,
                    staff = staff,
                    records = dayRecords,
                    periodTitle = "Date $selectedDateIso",
                    summaryLine = summary,
                    fileName = "${staff.userId}_day_${selectedDateIso}.pdf"
                  )
                ) {
                  is AppResult.Success -> {
                    ReportExporter.shareReportFile(context, res.data, "application/pdf")
                    onNotify("Day PDF ready for ${staff.fullName}", false)
                  }
                  is AppResult.Error -> onNotify(res.message, true)
                }
                isExporting = false
              }
            },
            enabled = !isExporting && selectedStaff != null,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("download_day_pdf_button")
          ) {
            if (isExporting) {
              CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
              Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(strings.downloadDayPdf, fontWeight = FontWeight.Bold)
            }
          }

          // Month selector row
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedButton(
              onClick = {
                if (selectedMonth == 0) {
                  selectedMonth = 11
                  selectedYear -= 1
                } else selectedMonth -= 1
              }
            ) { Text("‹") }
            Text(
              text = DateUtils.monthYearLabel(selectedMonth, selectedYear),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold
            )
            OutlinedButton(
              onClick = {
                if (selectedMonth == 11) {
                  selectedMonth = 0
                  selectedYear += 1
                } else selectedMonth += 1
              }
            ) { Text("›") }
          }

          Button(
            onClick = {
              val staff = selectedStaff ?: return@Button
              scope.launch {
                isExporting = true
                val monthPrefix = "%04d-%02d".format(selectedYear, selectedMonth + 1)
                val monthRecords = attendance
                  .filter { it.userId == staff.userId && it.attendanceDate.startsWith(monthPrefix) }
                  .sortedBy { it.attendanceDate }
                val summary = DateUtils.computeMonthSummary(
                  selectedYear,
                  selectedMonth,
                  staff.joiningDate,
                  monthRecords
                )
                when (
                  val res = ReportExporter.generateStaffPdfReport(
                    context = context,
                    staff = staff,
                    records = monthRecords,
                    periodTitle = "Month $monthPrefix",
                    summaryLine = "present ${summary.presentDays}, absent ${summary.absentDays}",
                    fileName = "${staff.userId}_month_${monthPrefix}.pdf"
                  )
                ) {
                  is AppResult.Success -> {
                    ReportExporter.shareReportFile(context, res.data, "application/pdf")
                    onNotify("Month PDF ready for ${staff.fullName}", false)
                  }
                  is AppResult.Error -> onNotify(res.message, true)
                }
                isExporting = false
              }
            },
            enabled = !isExporting && selectedStaff != null,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("download_month_pdf_button")
          ) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(strings.downloadMonthPdf, fontWeight = FontWeight.Bold)
          }
        }
      }

      Spacer(Modifier.height(14.dp))
      OutlinedButton(
        onClick = onBack,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp)
      ) { Text(strings.back) }
    }
  }
}
