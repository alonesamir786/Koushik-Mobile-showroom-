package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object PhotoStorageHelper {
  private fun photosDir(context: Context): File =
    File(context.filesDir, "photos").apply { if (!exists()) mkdirs() }

  fun createSelfieFile(context: Context, prefix: String): File =
    File(photosDir(context), "${prefix}_${System.currentTimeMillis()}.jpg")

  suspend fun copyUriToInternalStorage(context: Context, uri: Uri, prefix: String): String? =
    withContext(Dispatchers.IO) {
      runCatching {
        val target = File(photosDir(context), "${prefix}_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
          val original = BitmapFactory.decodeStream(input) ?: return@withContext null
          val scaled = scaleDownBitmap(original, maxDimension = 900)
          FileOutputStream(target).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
          }
          if (scaled !== original) scaled.recycle()
          original.recycle()
        } ?: return@withContext null
        target.absolutePath
      }.getOrNull()
    }

  suspend fun mirrorAndCompressSelfie(file: File): String = withContext(Dispatchers.IO) {
    runCatching {
      val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return@withContext file.absolutePath
      val scaled = scaleDownBitmap(bitmap, maxDimension = 900)
      val matrix = Matrix().apply { postScale(-1f, 1f) }
      val mirrored = Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, matrix, true)
      FileOutputStream(file).use { out ->
        mirrored.compress(Bitmap.CompressFormat.JPEG, 85, out)
      }
      if (mirrored !== scaled) mirrored.recycle()
      if (scaled !== bitmap) scaled.recycle()
      bitmap.recycle()
      file.absolutePath
    }.getOrDefault(file.absolutePath)
  }

  private fun scaleDownBitmap(src: Bitmap, maxDimension: Int): Bitmap {
    val maxSide = max(src.width, src.height)
    if (maxSide <= maxDimension) return src
    val ratio = maxDimension.toFloat() / maxSide.toFloat()
    val w = (src.width * ratio).toInt().coerceAtLeast(1)
    val h = (src.height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(src, w, h, true)
  }
}
