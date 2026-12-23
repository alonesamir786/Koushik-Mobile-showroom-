package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.R
import com.example.core.AppResult
import com.example.core.AttendanceRecord
import com.example.core.DateUtils
import com.example.core.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.Locale

/**
 * Generates real CSV exports and multi-page PDF attendance reports featuring the
 * original KOUSHIK MOBILE SHOWROOM logo, present/absent summary, check-in/out
 * selfies, timestamps, working hours, and GPS locations.
 */
object ReportExporter {

  private fun reportsDir(context: Context): File =
    File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }

  suspend fun exportCsv(
    context: Context,
    usersById: Map<String, UserProfile>,
    records: List<AttendanceRecord>,
    fileName: String = "koushik_attendance_${DateUtils.todayIso()}.csv"
  ): AppResult<File> = withContext(Dispatchers.IO) {
    runCatching {
      val file = File(reportsDir(context), fileName)
      val sb = StringBuilder()
      sb.appendLine(
        "Date,Staff ID,Staff Name,Role,Check In Time,Check Out Time,Working Hours," +
          "Check In Lat,Check In Lng,Check In Accuracy (m),Check In Location," +
          "Check Out Lat,Check Out Lng,Check Out Accuracy (m),Check Out Location"
      )
      records.forEach { rec ->
        val user = usersById[rec.userId]
        val row = listOf(
          rec.attendanceDate,
          rec.userId,
          user?.fullName ?: "",
          user?.role?.dbValue ?: "",
          DateUtils.formatTime(rec.checkInTimeMillis),
          DateUtils.formatTime(rec.checkOutTimeMillis),
          DateUtils.formatDuration(rec.totalDurationMinutes),
          rec.checkInLat?.toString() ?: "",
          rec.checkInLng?.toString() ?: "",
          rec.checkInAccuracyMeters?.let { "%.1f".format(Locale.US, it) } ?: "",
          rec.checkInAddress ?: "",
          rec.checkOutLat?.toString() ?: "",
          rec.checkOutLng?.toString() ?: "",
          rec.checkOutAccuracyMeters?.let { "%.1f".format(Locale.US, it) } ?: "",
          rec.checkOutAddress ?: ""
        ).joinToString(",") { csvEscape(it) }
        sb.appendLine(row)
      }
      file.writeText(sb.toString(), Charsets.UTF_8)
      AppResult.Success(file)
    }.getOrElse { AppResult.Error(it.message ?: "Failed to export CSV") }
  }

  suspend fun generateStaffPdfReport(
    context: Context,
    staff: UserProfile,
    records: List<AttendanceRecord>,
    periodTitle: String,
    summaryLine: String,
    fileName: String
  ): AppResult<File> = withContext(Dispatchers.IO) {
    runCatching {
      val pageWidth = 595 // A4 points at 72 dpi
      val pageHeight = 842
      val margin = 32f
      val doc = PdfDocument()
      val logoBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.koushik_logo)

      val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B57D0")
        textSize = 18f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        textSize = 11.5f
      }
      val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        textSize = 12.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#475569")
        textSize = 9.5f
      }
      val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B57D0")
        strokeWidth = 2f
      }
      val thinDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        strokeWidth = 1f
      }
      val placeholderBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E8F1FF")
        style = Paint.Style.FILL
      }
      val placeholderTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = 9.5f
        textAlign = Paint.Align.CENTER
      }

      val recordsPerPage = 3
      val chunks = if (records.isEmpty()) listOf(emptyList()) else records.chunked(recordsPerPage)

      chunks.forEachIndexed { pageIndex, pageRecords ->
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        // Header with original logo (never distorted)
        if (logoBitmap != null) {
          val targetHeight = 52f
          val scale = targetHeight / logoBitmap.height.toFloat()
          val targetWidth = logoBitmap.width * scale
          val dst = RectF(margin, margin, margin + targetWidth, margin + targetHeight)
          canvas.drawBitmap(logoBitmap, null, dst, null)
        }
        val textStartX = margin + 130f
        canvas.drawText("${staff.fullName} (${staff.userId})", textStartX, margin + 22f, titlePaint)
        canvas.drawText("$periodTitle • $summaryLine", textStartX, margin + 40f, subtitlePaint)

        val headerBottom = margin + 64f
        canvas.drawLine(margin, headerBottom, pageWidth - margin, headerBottom, dividerPaint)

        if (pageRecords.isEmpty()) {
          canvas.drawText("No attendance records for this period.", margin, headerBottom + 44f, subtitlePaint)
        } else {
          var y = headerBottom + 24f
          val colWidth = (pageWidth - margin * 2 - 24f) / 2f
          val photoHeight = 148f

          pageRecords.forEachIndexed { idx, rec ->
            canvas.drawText(
              "${rec.attendanceDate}  (${DateUtils.formatDisplayDate(rec.attendanceDate)})  •  Hours: ${DateUtils.formatDuration(rec.totalDurationMinutes)}",
              margin,
              y,
              datePaint
            )
            y += 10f

            // Check-In Selfie Card
            val leftRect = RectF(margin, y, margin + colWidth, y + photoHeight)
            drawPhotoSlot(
              canvas,
              rec.checkInPhotoPath,
              leftRect,
              "No Check-In Selfie",
              placeholderBgPaint,
              placeholderTextPaint
            )

            // Check-Out Selfie Card
            val rightLeft = margin + colWidth + 24f
            val rightRect = RectF(rightLeft, y, rightLeft + colWidth, y + photoHeight)
            drawPhotoSlot(
              canvas,
              rec.checkOutPhotoPath,
              rightRect,
              if (rec.isCheckedOut) "No Check-Out Selfie" else "Pending Check-Out",
              placeholderBgPaint,
              placeholderTextPaint
            )

            val infoY = y + photoHeight + 16f
            canvas.drawText("Check in: ${DateUtils.formatTime(rec.checkInTimeMillis)}", margin, infoY, bodyBoldPaint)
            canvas.drawText(
              trimText(rec.checkInAddress ?: "Location unavailable", 44),
              margin,
              infoY + 13f,
              bodyPaint
            )
            rec.checkInAccuracyMeters?.let {
              canvas.drawText("GPS accuracy: ${"%.1f".format(Locale.US, it)} m", margin, infoY + 25f, bodyPaint)
            }

            canvas.drawText("Check out: ${DateUtils.formatTime(rec.checkOutTimeMillis)}", rightLeft, infoY, bodyBoldPaint)
            canvas.drawText(
              trimText(rec.checkOutAddress ?: if (rec.isCheckedOut) "Location unavailable" else "Pending check-out", 44),
              rightLeft,
              infoY + 13f,
              bodyPaint
            )
            rec.checkOutAccuracyMeters?.let {
              canvas.drawText("GPS accuracy: ${"%.1f".format(Locale.US, it)} m", rightLeft, infoY + 25f, bodyPaint)
            }

            y = infoY + 42f
            if (idx < pageRecords.lastIndex) {
              canvas.drawLine(margin, y - 8f, pageWidth - margin, y - 8f, thinDividerPaint)
              y += 12f
            }
          }
        }

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.parseColor("#94A3B8")
          textSize = 8.5f
        }
        canvas.drawText(
          "KOUSHIK MOBILE SHOWROOM • Generated ${DateUtils.formatDateTime(System.currentTimeMillis())} • Page ${pageIndex + 1}/${chunks.size}",
          margin,
          pageHeight - 16f,
          footerPaint
        )

        doc.finishPage(page)
      }

      logoBitmap?.recycle()
      val outFile = File(reportsDir(context), fileName)
      FileOutputStream(outFile).use { doc.writeTo(it) }
      doc.close()
      AppResult.Success(outFile)
    }.getOrElse { AppResult.Error(it.message ?: "Failed to generate PDF report") }
  }

  private fun drawPhotoSlot(
    canvas: Canvas,
    pathOrUrl: String?,
    dst: RectF,
    fallbackText: String,
    bgPaint: Paint,
    textPaint: Paint
  ) {
    canvas.drawRoundRect(dst, 8f, 8f, bgPaint)
    val bmp = loadBitmapSafely(pathOrUrl)
    if (bmp != null) {
      // Center-crop inside dst without distorting aspect ratio
      val srcRatio = bmp.width.toFloat() / bmp.height.toFloat()
      val dstRatio = dst.width() / dst.height()
      val srcRect = if (srcRatio > dstRatio) {
        val newWidth = (bmp.height * dstRatio).toInt()
        val left = (bmp.width - newWidth) / 2
        Rect(left, 0, left + newWidth, bmp.height)
      } else {
        val newHeight = (bmp.width / dstRatio).toInt()
        val top = (bmp.height - newHeight) / 2
        Rect(0, top, bmp.width, top + newHeight)
      }
      canvas.drawBitmap(bmp, srcRect, dst, null)
      bmp.recycle()
    } else {
      canvas.drawText(fallbackText, dst.centerX(), dst.centerY() + 3f, textPaint)
    }
  }

  private fun loadBitmapSafely(pathOrUrl: String?): Bitmap? {
    if (pathOrUrl.isNullOrBlank()) return null
    return runCatching {
      if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
        URL(pathOrUrl).openStream().use { BitmapFactory.decodeStream(it) }
      } else {
        val file = File(pathOrUrl)
        if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
      }
    }.getOrNull()
  }

  fun shareReportFile(context: Context, file: File, mimeType: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, "Koushik Mobile Attendance Report")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share / Open Report"))
  }

  private fun csvEscape(raw: String): String {
    val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n')
    val escaped = raw.replace("\"", "\"\"")
    return if (needsQuotes) "\"$escaped\"" else escaped
  }

  private fun trimText(text: String, maxLen: Int): String =
    if (text.length <= maxLen) text else text.take(maxLen - 1) + "…"
}
