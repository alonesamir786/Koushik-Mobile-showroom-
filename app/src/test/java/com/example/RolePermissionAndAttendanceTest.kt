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
import com.example.data.local.UserEntity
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
  private lateinit var repo: AttendanceRepository

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repo = AttendanceRepository(
      database = db,
      preferences = PreferencesManager(context),
      remote = SupabaseRemoteDataSource(baseUrl = "", anonKey = "")
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `owner manager and staff permissions are strictly enforced`() = runTest {
    val owner = (repo.bootstrapFirstAccount(
      userId = "OWN001",
      fullName = "Koushik Owner",
      role = UserRole.OWNER,
      mobile = "9000000001",
      dob = "1990-01-01",
      address = "Mecheda",
      joiningDate = "2026-01-01",
      password = "OwnerPassword1",
      localPhotoPath = null
    ) as AppResult.Success).data

    // Owner cannot check in
    assertFalse(AuthorizationPolicy.canPerformCheckInOut(owner))
    val ownerCheckIn = repo.recordCheckIn(
      owner, null, LocationSnapshot(22.4, 87.86, 10.0, "Mecheda")
    )
    assertTrue(ownerCheckIn is AppResult.Error)

    // Owner creates Manager and Staff
    val manager = (repo.createUser(
      actor = owner,
      userId = "MGR001",
      fullName = "Showroom Manager",
      role = UserRole.MANAGER,
      mobile = "9000000002",
      dob = "1992-05-10",
      address = "Mecheda",
      joiningDate = "2026-02-01",
      password = "ManagerPassword1",
      status = AccountStatus.ACTIVE,
      localPhotoPath = null
    ) as AppResult.Success).data

    val staff = (repo.createUser(
      actor = manager,
      userId = "KMS001",
      fullName = "Rahul Staff",
      role = UserRole.STAFF,
      mobile = "9000000003",
      dob = "2000-08-15",
      address = "Tamluk",
      joiningDate = "2026-03-01",
      password = "StaffPassword1",
      status = AccountStatus.ACTIVE,
      localPhotoPath = null
    ) as AppResult.Success).data

    // Managers have the same account-management access as Owners, except they cannot create Owners.
    assertTrue(
      repo.createUser(manager, "OWN002", "Fake Owner", UserRole.OWNER, "9111111111", "1990-01-01", "", "2026-03-01", "Password123", AccountStatus.ACTIVE, null)
        is AppResult.Error
    )
    val otherManager = (repo.createUser(
      manager, "MGR002", "Another Mgr", UserRole.MANAGER, "9111111112", "1990-01-01", "", "2026-03-01", "Password123", AccountStatus.ACTIVE, null
    ) as AppResult.Success).data
    assertTrue(AuthorizationPolicy.canCreateRole(manager, UserRole.MANAGER))
    assertTrue(AuthorizationPolicy.canCreateRole(manager, UserRole.STAFF))
    assertTrue(AuthorizationPolicy.canChangeStatus(manager, otherManager))
    assertTrue(repo.setUserStatus(manager, otherManager, AccountStatus.INACTIVE) is AppResult.Success)
    assertTrue(AuthorizationPolicy.canRemoveUser(manager, otherManager))
    assertTrue(repo.removeUser(manager, otherManager) is AppResult.Success)
    assertTrue(AuthorizationPolicy.canUpdateProfilePhoto(manager, owner))

    // Owners remain protected for both elevated roles.
    assertTrue(repo.removeUser(manager, owner) is AppResult.Error)
    assertTrue(repo.setUserStatus(manager, owner, AccountStatus.INACTIVE) is AppResult.Error)

    // Staff CANNOT create users, view all, or delete attendance
    assertFalse(AuthorizationPolicy.canViewAllUsers(staff))
    assertFalse(AuthorizationPolicy.canViewAllAttendance(staff))
    assertFalse(AuthorizationPolicy.canDeleteAttendance(staff))
    assertTrue(
      repo.createUser(staff, "KMS002", "Unauthorized", UserRole.STAFF, "9222222222", "2001-01-01", "", "2026-03-01", "Password123", AccountStatus.ACTIVE, null)
        is AppResult.Error
    )

    // Prevent invalid check-out before check-in
    val loc = LocationSnapshot(22.4, 87.86, 12.0, "Mecheda, West Bengal")
    assertTrue(repo.recordCheckOut(staff, null, loc, dateIso = "2026-12-23") is AppResult.Error)

    // Valid check-in, prevent duplicate check-in, valid check-out calculates duration
    val checkInRes = repo.recordCheckIn(staff, null, loc, dateIso = "2026-12-23", timestampMillis = 1_000_000L)
    assertTrue(checkInRes is AppResult.Success)
    assertTrue(repo.recordCheckIn(staff, null, loc, dateIso = "2026-12-23", timestampMillis = 1_200_000L) is AppResult.Error)

    val checkOutRes = repo.recordCheckOut(staff, null, loc, dateIso = "2026-12-23", timestampMillis = 1_000_000L + 540 * 60_000L)
    assertTrue(checkOutRes is AppResult.Success)
    assertEquals(540, (checkOutRes as AppResult.Success).data.totalDurationMinutes)

    // Staff CANNOT delete attendance; Manager CAN
    assertTrue(repo.deleteAttendance(staff, checkOutRes.data.id) is AppResult.Error)
    assertTrue(repo.deleteAttendance(manager, checkOutRes.data.id) is AppResult.Success)
  }

  @Test
  fun `password hashing and forgot password reset never expose plaintext`() = runTest {
    val hash = SecurityUtils.hashPassword("SecretPass123")
    assertNotEquals("SecretPass123", hash)
    assertTrue(SecurityUtils.verifyPassword("SecretPass123", hash))
    assertFalse(SecurityUtils.verifyPassword("WrongPass", hash))

    repo.bootstrapFirstAccount("OWN001", "Owner", UserRole.OWNER, "9000000001", "1990-01-01", "", "2026-01-01", "OldPass123", null)
    // Wrong DOB fails reset
    assertTrue(repo.resetPasswordWithVerification("OWN001", "1999-09-09", "9000000001", "NewPass1234") is AppResult.Error)
    // Matching ID + DOB + mobile resets password
    assertTrue(repo.resetPasswordWithVerification("OWN001", "1990-01-01", "9000000001", "NewPass1234") is AppResult.Success)
    assertTrue(repo.login("OWN001", "NewPass1234", false) is AppResult.Success)
  }

  @Test
  fun `auto id generation increments cleanly per role`() {
    assertEquals("KMS001", DateUtils.nextUserId(UserRole.STAFF, emptyList()))
    assertEquals("KMS003", DateUtils.nextUserId(UserRole.STAFF, listOf("OWN001", "MGR001", "KMS001", "KMS002")))
    assertEquals("MGR002", DateUtils.nextUserId(UserRole.MANAGER, listOf("OWN001", "MGR001")))
  }

  @Test
  fun `offline attendance is saved for sync and account management is blocked`() = runTest {
    val offlineNetwork = object : NetworkStatus {
      override fun isOnline() = false
      override val status = flowOf(false)
    }
    val offlinePreferences = PreferencesManager(ApplicationProvider.getApplicationContext())
    val offlineRepo = AttendanceRepository(
      database = db,
      preferences = offlinePreferences,
      remote = SupabaseRemoteDataSource(
        baseUrl = "https://example.supabase.co",
        anonKey = "public-test-anon-key"
      ),
      connectivity = offlineNetwork
    )
    val manager = UserProfile(
      userId = "MGR001",
      fullName = "Showroom Manager",
      role = UserRole.MANAGER,
      mobileNumber = "9000000001",
      dateOfBirth = "1992-05-10",
      address = "",
      joiningDate = "2026-02-01",
      profilePhotoPath = null,
      status = AccountStatus.ACTIVE
    )
    db.userDao().insertUser(
      UserEntity(
        userId = manager.userId,
        fullName = manager.fullName,
        role = manager.role.dbValue,
        mobileNumber = manager.mobileNumber,
        dateOfBirth = manager.dateOfBirth,
        address = manager.address,
        joiningDate = manager.joiningDate,
        profilePhotoPath = null,
        passwordHash = "",
        status = manager.status.dbValue,
        createdBy = null,
        createdAtMillis = 0L
      )
    )
    offlinePreferences.saveSession(manager.userId, "offline-session-token", true)
    offlineRepo.restoreSession()

    val target = manager.copy(
      userId = "KMS001",
      fullName = "Staff Member",
      role = UserRole.STAFF
    )
    assertTrue(
      offlineRepo.createUser(
        actor = manager,
        userId = "MGR002",
        fullName = "Another Manager",
        role = UserRole.MANAGER,
        mobile = "9000000002",
        dob = "1995-01-01",
        address = "",
        joiningDate = "2026-02-01",
        password = "ManagerPassword1",
        status = AccountStatus.ACTIVE,
        localPhotoPath = null
      ) is AppResult.Error
    )
    assertTrue(offlineRepo.removeUser(manager, target) is AppResult.Error)
    assertTrue(offlineRepo.setUserStatus(manager, target, AccountStatus.INACTIVE) is AppResult.Error)

    val location = LocationSnapshot(22.4, 87.86, 10.0, "Mecheda")
    val checkIn = offlineRepo.recordCheckIn(
      manager, null, location, dateIso = "2026-12-23", timestampMillis = 1_000_000L
    )
    assertTrue(checkIn is AppResult.Success)
    val checkOut = offlineRepo.recordCheckOut(
      manager, null, location, dateIso = "2026-12-23", timestampMillis = 1_540_000L
    )
    assertTrue(checkOut is AppResult.Success)

    val pending = db.attendanceDao().getPendingSync().single()
    assertFalse(pending.checkInSynced)
    assertFalse(pending.checkOutSynced)
    assertEquals(1_000_000L, pending.checkInTimeMillis ?: -1L)
    assertEquals(1_540_000L, pending.checkOutTimeMillis ?: -1L)
  }
}
