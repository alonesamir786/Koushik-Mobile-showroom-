package com.example.data.remote

import com.example.BuildConfig
import com.example.core.AccountStatus
import com.example.core.AppResult
import com.example.core.AttendanceRecord
import com.example.core.DateUtils
import com.example.core.UserProfile
import com.example.core.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class RemoteSession(
  val token: String,
  val user: UserProfile
)

/**
 * Production Supabase REST + RPC + Storage client.
 * Reads ONLY public SUPABASE_URL and SUPABASE_ANON_KEY from BuildConfig
 * (injected via AI Studio Secrets / .env). Never holds a service_role key.
 */
class SupabaseRemoteDataSource(
  private val baseUrl: String = BuildConfig.SUPABASE_URL.trim().trimEnd('/'),
  private val anonKey: String = BuildConfig.SUPABASE_ANON_KEY.trim()
) {
  val isConfigured: Boolean
    get() = baseUrl.startsWith("https://") &&
      !baseUrl.contains("MY_SUPABASE") &&
      anonKey.isNotBlank() &&
      !anonKey.contains("MY_SUPABASE") &&
      !anonKey.startsWith("sb_secret_")

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
  private val jpegMediaType = "image/jpeg".toMediaType()

  private val client: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .writeTimeout(25, TimeUnit.SECONDS)
    .build()

  suspend fun hasAnyUser(): AppResult<Boolean> = callRpcRaw("kms_has_any_user", JSONObject()) { body ->
    body.trim().equals("true", ignoreCase = true)
  }

  suspend fun bootstrapFirstUser(
    userId: String,
    fullName: String,
    role: UserRole,
    mobile: String,
    dob: String,
    address: String,
    joiningDate: String,
    password: String,
    photoUrl: String?
  ): AppResult<RemoteSession> {
    val payload = JSONObject()
      .put("p_user_id", userId)
      .put("p_full_name", fullName)
      .put("p_role", role.dbValue)
      .put("p_mobile", mobile)
      .put("p_dob", dob)
      .put("p_address", address)
      .put("p_joining_date", joiningDate)
      .put("p_password", password)
      .put("p_photo_url", photoUrl ?: JSONObject.NULL)
    return callRpcRaw("kms_bootstrap_first_user", payload) { body ->
      val obj = JSONObject(body)
      RemoteSession(obj.getString("token"), parseUser(obj.getJSONObject("user")))
    }
  }

  suspend fun login(userId: String, password: String): AppResult<RemoteSession> {
    val payload = JSONObject()
      .put("p_user_id", userId)
      .put("p_password", password)
    return callRpcRaw("kms_login", payload) { body ->
      val obj = JSONObject(body)
      RemoteSession(obj.getString("token"), parseUser(obj.getJSONObject("user")))
    }
  }

  suspend fun resetPassword(
    userId: String,
    dob: String,
    mobile: String,
    newPassword: String
  ): AppResult<Unit> {
    val payload = JSONObject()
      .put("p_user_id", userId)
      .put("p_dob", dob)
      .put("p_mobile", mobile)
      .put("p_new_password", newPassword)
    return callRpcRaw("kms_reset_password", payload) { Unit }
  }

  suspend fun changePassword(
    token: String,
    currentPassword: String,
    newPassword: String
  ): AppResult<Unit> {
    val payload = JSONObject()
      .put("p_token", token)
      .put("p_current_password", currentPassword)
      .put("p_new_password", newPassword)
    return callRpcRaw("kms_change_password", payload) { Unit }
  }

  suspend fun listUsers(token: String): AppResult<List<UserProfile>> =
    callRpcRaw("kms_list_users", JSONObject().put("p_token", token)) { body ->
      val arr = JSONArray(body)
      (0 until arr.length()).map { parseUser(arr.getJSONObject(it)) }
    }

  suspend fun createUser(
    token: String,
    userId: String,
    fullName: String,
    role: UserRole,
    mobile: String,
    dob: String,
    address: String,
    joiningDate: String,
    password: String,
    status: AccountStatus,
    photoUrl: String?
  ): AppResult<UserProfile> {
    val payload = JSONObject()
      .put("p_token", token)
      .put("p_user_id", userId)
      .put("p_full_name", fullName)
      .put("p_role", role.dbValue)
      .put("p_mobile", mobile)
      .put("p_dob", dob)
      .put("p_address", address)
      .put("p_joining_date", joiningDate)
      .put("p_password", password)
      .put("p_status", status.dbValue)
      .put("p_photo_url", photoUrl ?: JSONObject.NULL)
    return callRpcRaw("kms_create_user", payload) { body -> parseUser(JSONObject(body)) }
  }

  suspend fun setUserStatus(token: String, targetUserId: String, status: AccountStatus): AppResult<Unit> {
    val payload = JSONObject()
      .put("p_token", token)
      .put("p_target_user_id", targetUserId)
      .put("p_status", status.dbValue)
    return callRpcRaw("kms_set_user_status", payload) { Unit }
  }

  suspend fun removeUser(token: String, targetUserId: String): AppResult<Unit> {
    val payload = JSONObject()
      .put("p_token", token)
      .put("p_target_user_id", targetUserId)
    return callRpcRaw("kms_remove_user", payload) { Unit }
  }

  suspend fun updatePhoto(token: String, targetUserId: String, photoUrl: String): AppResult<Unit> {
    val payload = JSONObject()
      .put("p_token", token)
      .put("p_target_user_id", targetUserId)
      .put("p_photo_url", photoUrl)
    return callRpcRaw("kms_update_photo", payload) { Unit }
  }

  suspend fun listAttendance(token: String): AppResult<List<AttendanceRecord>> =
    callRpcRaw("kms_list_attendance", JSONObject().put("p_token", token)) { body ->
      val arr = JSONArray(body)
      (0 until arr.length()).map { parseAttendance(arr.getJSONObject(it)) }
    }

  suspend fun checkIn(
    token: String,
    dateIso: String,
    photoUrl: String?,
    lat: Double,
    lng: Double,
    accuracy: Double,
    address: String,
    attendanceId: String,
    eventTimeMillis: Long
  ): AppResult<AttendanceRecord> {
    val payload = JSONObject()
      .put("p_token", token)
      .put("p_date", dateIso)
      .put("p_photo_url", photoUrl ?: JSONObject.NULL)
      .put("p_lat", lat)
      .put("p_lng", lng)
      .put("p_accuracy", accuracy)
      .put("p_address", address)
      .put("p_attendance_id", attendanceId)
      .put("p_client_time", formatIsoTimestamp(eventTimeMillis))
    return callRpcRaw("kms_check_in", payload) { body -> parseAttendance(JSONObject(body)) }
  }

  suspend fun checkOut(
    token: String,
    dateIso: String,
    photoUrl: String?,
    lat: Double,
    lng: Double,
    accuracy: Double,
    address: String,
    attendanceId: String,
    eventTimeMillis: Long
  ): AppResult<AttendanceRecord> {
    val payload = JSONObject()
      .put("p_token", token)
      .put("p_date", dateIso)
      .put("p_photo_url", photoUrl ?: JSONObject.NULL)
      .put("p_lat", lat)
      .put("p_lng", lng)
      .put("p_accuracy", accuracy)
      .put("p_address", address)
      .put("p_attendance_id", attendanceId)
      .put("p_client_time", formatIsoTimestamp(eventTimeMillis))
    return callRpcRaw("kms_check_out", payload) { body -> parseAttendance(JSONObject(body)) }
  }

  suspend fun deleteAttendance(token: String, attendanceId: String): AppResult<Unit> {
    val payload = JSONObject()
      .put("p_token", token)
      .put("p_attendance_id", attendanceId)
    return callRpcRaw("kms_delete_attendance", payload) { Unit }
  }

  suspend fun logout(token: String): AppResult<Unit> =
    callRpcRaw("kms_logout", JSONObject().put("p_token", token)) { Unit }

  /** Uploads a JPEG photo to the public `attendance-photos` Supabase Storage bucket. */
  suspend fun uploadPhoto(localFile: File, objectPath: String): AppResult<String> =
    withContext(Dispatchers.IO) {
      if (!isConfigured) return@withContext AppResult.Error("Supabase not configured")
      runCatching {
        val url = "$baseUrl/storage/v1/object/attendance-photos/$objectPath"
        val request = Request.Builder()
          .url(url)
          .addHeader("apikey", anonKey)
          .apply {
            if (!anonKey.startsWith("sb_publishable_")) {
              addHeader("Authorization", "Bearer $anonKey")
            }
          }
          .addHeader("x-upsert", "true")
          .post(localFile.asRequestBody(jpegMediaType))
          .build()
        client.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            val err = response.body?.string().orEmpty()
            return@withContext AppResult.Error(extractErrorMessage(err, "Photo upload failed (${response.code})"))
          }
          AppResult.Success("$baseUrl/storage/v1/object/public/attendance-photos/$objectPath")
        }
      }.getOrElse { AppResult.Error(it.message ?: "Photo upload error") }
    }

  private suspend fun <T> callRpcRaw(
    functionName: String,
    payload: JSONObject,
    parser: (String) -> T
  ): AppResult<T> = withContext(Dispatchers.IO) {
    if (!isConfigured) return@withContext AppResult.Error("Supabase is not configured")
    runCatching {
      val request = Request.Builder()
        .url("$baseUrl/rest/v1/rpc/$functionName")
        .addHeader("apikey", anonKey)
        .apply {
          if (!anonKey.startsWith("sb_publishable_")) {
            addHeader("Authorization", "Bearer $anonKey")
          }
        }
        .addHeader("Content-Type", "application/json")
        .post(payload.toString().toRequestBody(jsonMediaType))
        .build()
      client.newCall(request).execute().use { response ->
        val bodyStr = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          return@withContext AppResult.Error(
            extractErrorMessage(bodyStr, "Request failed (${response.code})")
          )
        }
        AppResult.Success(parser(bodyStr))
      }
    }.getOrElse { AppResult.Error(it.message ?: "Network error while reaching Supabase") }
  }

  private fun parseUser(obj: JSONObject): UserProfile = UserProfile(
    userId = obj.getString("user_id"),
    fullName = obj.optString("full_name", ""),
    role = UserRole.fromDb(obj.optString("role", "staff")),
    mobileNumber = obj.optString("mobile_number", ""),
    dateOfBirth = obj.optString("date_of_birth", ""),
    address = obj.optString("address", ""),
    joiningDate = obj.optString("joining_date", DateUtils.todayIso()),
    profilePhotoPath = obj.optStringOrNull("profile_photo_url"),
    status = AccountStatus.fromDb(obj.optString("status", "active")),
    createdBy = obj.optStringOrNull("created_by"),
    createdAtMillis = parseIsoTimestamp(obj.optStringOrNull("created_at")) ?: System.currentTimeMillis()
  )

  private fun parseAttendance(obj: JSONObject): AttendanceRecord = AttendanceRecord(
    id = obj.getString("id"),
    userId = obj.getString("user_id"),
    attendanceDate = obj.optString("attendance_date", ""),
    checkInTimeMillis = parseIsoTimestamp(obj.optStringOrNull("check_in_time")),
    checkInPhotoPath = obj.optStringOrNull("check_in_photo_url"),
    checkInLat = obj.optDoubleOrNull("check_in_lat"),
    checkInLng = obj.optDoubleOrNull("check_in_lng"),
    checkInAccuracyMeters = obj.optDoubleOrNull("check_in_accuracy"),
    checkInAddress = obj.optStringOrNull("check_in_address"),
    checkOutTimeMillis = parseIsoTimestamp(obj.optStringOrNull("check_out_time")),
    checkOutPhotoPath = obj.optStringOrNull("check_out_photo_url"),
    checkOutLat = obj.optDoubleOrNull("check_out_lat"),
    checkOutLng = obj.optDoubleOrNull("check_out_lng"),
    checkOutAccuracyMeters = obj.optDoubleOrNull("check_out_accuracy"),
    checkOutAddress = obj.optStringOrNull("check_out_address"),
    totalDurationMinutes = if (obj.isNull("total_duration_minutes")) null else obj.optInt("total_duration_minutes")
  )

  private fun JSONObject.optStringOrNull(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() && it != "null" }

  private fun JSONObject.optDoubleOrNull(key: String): Double? =
    if (!has(key) || isNull(key)) null else optDouble(key).takeIf { !it.isNaN() }

  private fun parseIsoTimestamp(raw: String?): Long? {
    if (raw.isNullOrBlank()) return null
    val patterns = listOf(
      "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
      "yyyy-MM-dd'T'HH:mm:ssXXX",
      "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
      "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )
    val cleaned = raw.replace(Regex("\\.(\\d{3})\\d+"), ".$1")
    for (p in patterns) {
      val parsed = runCatching {
        SimpleDateFormat(p, Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }.parse(cleaned)?.time
      }.getOrNull()
      if (parsed != null) return parsed
    }
    return null
  }

  private fun formatIsoTimestamp(timestampMillis: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
      timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(timestampMillis))

  private fun extractErrorMessage(body: String, fallback: String): String {
    return runCatching {
      val json = JSONObject(body)
      json.optString("message").takeIf { it.isNotBlank() }
        ?: json.optString("error_description").takeIf { it.isNotBlank() }
        ?: fallback
    }.getOrDefault(fallback)
  }
}
