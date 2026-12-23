package com.example.core

/**
 * Centralized Role-Based Access Control (RBAC) policy mirroring the PostgreSQL
 * SECURITY DEFINER / RLS rules in supabase/migrations.
 * Enforced in both the UI visibility layer AND repository mutation guards.
 */
object AuthorizationPolicy {

  fun canViewAllUsers(actor: UserProfile): Boolean =
    actor.role == UserRole.OWNER || actor.role == UserRole.MANAGER

  fun canViewUserProfile(actor: UserProfile, target: UserProfile): Boolean =
    actor.userId == target.userId || actor.role == UserRole.OWNER || actor.role == UserRole.MANAGER

  fun canCreateRole(actor: UserProfile, targetRole: UserRole): Boolean =
    when (actor.role) {
      UserRole.OWNER -> targetRole == UserRole.MANAGER || targetRole == UserRole.STAFF
      UserRole.MANAGER -> targetRole == UserRole.MANAGER || targetRole == UserRole.STAFF
      UserRole.STAFF -> false
    }

  fun creatableRoles(actor: UserProfile): List<UserRole> =
    when (actor.role) {
      UserRole.OWNER -> listOf(UserRole.STAFF, UserRole.MANAGER)
      UserRole.MANAGER -> listOf(UserRole.STAFF, UserRole.MANAGER)
      UserRole.STAFF -> emptyList()
    }

  fun canChangeStatus(actor: UserProfile, target: UserProfile): Boolean {
    if (target.role == UserRole.OWNER) return false
    if (actor.userId == target.userId) return false
    return when (actor.role) {
      UserRole.OWNER -> target.role == UserRole.MANAGER || target.role == UserRole.STAFF
      UserRole.MANAGER -> target.role == UserRole.MANAGER || target.role == UserRole.STAFF
      UserRole.STAFF -> false
    }
  }

  fun canRemoveUser(actor: UserProfile, target: UserProfile): Boolean {
    if (target.role == UserRole.OWNER) return false
    if (actor.userId == target.userId) return false
    return when (actor.role) {
      UserRole.OWNER -> target.role == UserRole.MANAGER || target.role == UserRole.STAFF
      UserRole.MANAGER -> target.role == UserRole.MANAGER || target.role == UserRole.STAFF
      UserRole.STAFF -> false
    }
  }

  fun canUpdateProfilePhoto(actor: UserProfile, target: UserProfile): Boolean {
    if (actor.userId == target.userId) return true
    return when (actor.role) {
      UserRole.OWNER -> true
      UserRole.MANAGER -> true
      UserRole.STAFF -> false
    }
  }

  fun canViewAllAttendance(actor: UserProfile): Boolean =
    actor.role == UserRole.OWNER || actor.role == UserRole.MANAGER

  fun canViewAttendance(actor: UserProfile, record: AttendanceRecord): Boolean =
    actor.role == UserRole.OWNER ||
      actor.role == UserRole.MANAGER ||
      record.userId == actor.userId

  fun canPerformCheckInOut(actor: UserProfile): Boolean =
    actor.status == AccountStatus.ACTIVE &&
      (actor.role == UserRole.MANAGER || actor.role == UserRole.STAFF)

  fun canDeleteAttendance(actor: UserProfile): Boolean =
    actor.role == UserRole.OWNER || actor.role == UserRole.MANAGER

  fun canExportReports(actor: UserProfile): Boolean =
    actor.role == UserRole.OWNER || actor.role == UserRole.MANAGER

  fun canManageStaff(actor: UserProfile): Boolean =
    actor.role == UserRole.OWNER || actor.role == UserRole.MANAGER
}
