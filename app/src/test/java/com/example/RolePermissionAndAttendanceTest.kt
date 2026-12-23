package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.AccountStatus
import com.example.core.AppResult
import com.example.core.AuthorizationPolicy
import com.example.core.DateUtils
import com.example.core.LocationSnapshot
import com.example.core.SecurityUtils
import com.example.core.UserProfile
import com.example.core.UserRole
import com.example.data.AttendanceRepository
import com.example.data.NetworkStatus
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesManager
import com.example.data.remote.SupabaseRemoteDataSource
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RolePermissionAndAttendanceTest {
  private lateinit var db: AppDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `owner manager and staff permissions are strictly enforced`() {
    val owner = user("OWN001", UserRole.OWNER)
    val manager = user("MGR001", UserRole.MANAGER)
    val staff = user("KMS001", UserRole.STAFF)

    assertFalse(AuthorizationPolicy.canPerformCheckInOut(owner))
    assertTrue(AuthorizationPolicy.canCreateRole(manager, UserRole.MANAGER))
    assertTrue(AuthorizationPolicy.canCreateRole(manager, UserRole.STAFF))
    assertFalse(AuthorizationPolicy.canCreateRole(manager, UserRole.OWNER))
    assertTrue(AuthorizationPolicy.canChangeStatus(manager, staff))
    assertTrue(AuthorizationPolicy.canRemoveUser(manager, staff))
    assertFalse(AuthorizationPolicy.canRemoveUser(manager, owner))
    assertTrue(AuthorizationPolicy.canUpdateProfilePhoto(manager, owner))
    assertFalse(AuthorizationPolicy.canViewAllUsers(staff))
    assertFalse(AuthorizationPolicy.canViewAllAttendance(staff))
    assertFalse(AuthorizationPolicy.canDeleteAttendance(staff))
  }

  @Test
  fun `online-only operations fail offline without writing local data`() = runTest {
    val offlineNetwork = object : NetworkStatus {
      override fun isOnline() = false
      override val status = flowOf(false)
    }
    val context = ApplicationProvider.getApplicationContext<Context>()
    val offlineRepo = AttendanceRepository(
      database = db,
      preferences = PreferencesManager(context),
      remote = SupabaseRemoteDataSource(
        baseUrl = "https://example.supabase.co",
        anonKey = "public-test-anon-key"
      ),
      connectivity = offlineNetwork
    )
    val manager = user("MGR001", UserRole.MANAGER)
    val target = user("KMS001", UserRole.STAFF)
    val location = LocationSnapshot(22.4, 87.86, 10.0, "Mecheda")

    assertTrue(offlineRepo.hasAnyUser() is AppResult.Error)
    assertTrue(offlineRepo.restoreSession() == null)
    assertTrue(offlineRepo.bootstrapFirstAccount(
      "OWN001", "Owner", UserRole.OWNER, "9000000001", "1990-01-01", "",
      "2026-01-01", "OwnerPassword1", null
    ) is AppResult.Error)
    assertTrue(offlineRepo.login("MGR001", "ManagerPassword1", false) is AppResult.Error)
    assertTrue(offlineRepo.resetPasswordWithVerification(
      "MGR001", "1992-05-10", "9000000001", "NewPassword1"
    ) is AppResult.Error)
    assertTrue(offlineRepo.changeOwnPassword(manager, "OldPassword1", "NewPassword1") is AppResult.Error)
    assertTrue(offlineRepo.createUser(
      manager, "KMS002", "Staff", UserRole.STAFF, "9000000002", "2000-01-01", "",
      "2026-02-01", "StaffPassword1", AccountStatus.ACTIVE, null
    ) is AppResult.Error)
    assertTrue(offlineRepo.setUserStatus(manager, target, AccountStatus.INACTIVE) is AppResult.Error)
    assertTrue(offlineRepo.removeUser(manager, target) is AppResult.Error)
    assertTrue(offlineRepo.recordCheckIn(manager, null, location) is AppResult.Error)
    assertTrue(offlineRepo.recordCheckOut(manager, null, location) is AppResult.Error)
    assertTrue(offlineRepo.deleteAttendance(manager, "attendance-id") is AppResult.Error)
    assertTrue(db.userDao().countUsers() == 0)
    assertTrue(db.attendanceDao().getPendingSync().isEmpty())
    assertTrue(db.attendanceDao().getForUserAndDate(manager.userId, DateUtils.todayIso()) == null)
  }

  @Test
  fun `password hashing never exposes plaintext`() {
    val hash = SecurityUtils.hashPassword("SecretPass123")
    assertNotEquals("SecretPass123", hash)
    assertTrue(SecurityUtils.verifyPassword("SecretPass123", hash))
    assertFalse(SecurityUtils.verifyPassword("WrongPass", hash))
  }

  @Test
  fun `auto id generation increments cleanly per role`() {
    assertEquals("KMS001", DateUtils.nextUserId(UserRole.STAFF, emptyList()))
    assertEquals("KMS003", DateUtils.nextUserId(UserRole.STAFF, listOf("OWN001", "MGR001", "KMS001", "KMS002")))
    assertEquals("MGR002", DateUtils.nextUserId(UserRole.MANAGER, listOf("OWN001", "MGR001")))
  }

  private fun user(userId: String, role: UserRole) = UserProfile(
    userId = userId,
    fullName = userId,
    role = role,
    mobileNumber = "9000000001",
    dateOfBirth = "1992-05-10",
    address = "",
    joiningDate = "2026-02-01",
    profilePhotoPath = null,
    status = AccountStatus.ACTIVE
  )
}
