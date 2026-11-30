package com.example.notifications

import com.example.data.model.ChatMessage
import com.example.data.model.SchoolSession
import com.example.data.model.UserRole

enum class NotificationDecision {
  NOTIFY,
  MARK_HANDLED_SILENTLY,
  SKIP,
}

object NotificationFilter {
  const val LOGIN_GRACE_WINDOW_MS = 10 * 60_000L

  fun isOwnMessage(session: SchoolSession?, message: ChatMessage): Boolean {
    if (session == null) return false
    val msgRole = message.resolvedRole()
    return when (session.role) {
      UserRole.STUDENT -> {
        val ownIds = session.enrolledStudentIdsByClass.values.flatten().toSet()
        msgRole == UserRole.STUDENT &&
          (message.senderId == session.actorId || message.senderId in ownIds)
      }
      UserRole.ADMIN,
      UserRole.TEACHER ->
        (msgRole == UserRole.ADMIN || msgRole == UserRole.TEACHER) &&
          message.senderId == session.actorId
      UserRole.SUPER_ADMIN ->
        msgRole == UserRole.SUPER_ADMIN && message.senderId == session.actorId
    }
  }

  fun isMessageUnread(
    session: SchoolSession?,
    classId: String,
    message: ChatMessage,
    lastReadServerMs: Long = 0L,
    readMessageIds: Set<String> = emptySet(),
  ): Boolean {
    if (session == null || classId.isBlank() || message.id.isBlank()) return false
    if (session.role == UserRole.STUDENT && classId !in session.enrolledClassIds) return false
    if (isOwnMessage(session, message)) return false
    if (message.id in readMessageIds) return false

    if (session.role == UserRole.STUDENT) {
      val matchingStudentIds = session.studentIdsForClass(classId)
      val alreadySeenByAll =
        matchingStudentIds.isNotEmpty() &&
          matchingStudentIds.all { sid -> sid in message.seenByStudentIds }
      if (alreadySeenByAll) return false
    }

    val msgServerMs = message.createdAt?.toDate()?.time ?: 0L
    if (lastReadServerMs > 0L && msgServerMs in 1L until lastReadServerMs) {
      return false
    }
    return true
  }

  fun countUnreadMessages(
    session: SchoolSession?,
    classId: String,
    messages: List<ChatMessage>,
    lastReadServerMs: Long = 0L,
    readMessageIds: Set<String> = emptySet(),
  ): Int =
    messages.count { msg ->
      isMessageUnread(
        session = session,
        classId = classId,
        message = msg,
        lastReadServerMs = lastReadServerMs,
        readMessageIds = readMessageIds,
      )
    }

  fun evaluate(
    session: SchoolSession?,
    classId: String,
    message: ChatMessage,
    baselineMs: Long,
    notifiedMessageIds: Set<String>,
    isAppInForeground: Boolean,
    visibleClassIds: Set<String> = emptySet(),
    nowMs: Long = System.currentTimeMillis(),
    lastReadServerMs: Long = 0L,
    readMessageIds: Set<String> = emptySet(),
  ): NotificationDecision {
    if (session == null || classId.isBlank() || message.id.isBlank()) {
      return NotificationDecision.SKIP
    }
    if (session.role == UserRole.STUDENT && classId !in session.enrolledClassIds) {
      return NotificationDecision.SKIP
    }
    if (isOwnMessage(session, message)) {
      return NotificationDecision.SKIP
    }
    if (message.id in notifiedMessageIds) {
      return NotificationDecision.SKIP
    }

    if (message.id in readMessageIds) {
      return NotificationDecision.MARK_HANDLED_SILENTLY
    }

    if (session.role == UserRole.STUDENT) {
      val matchingStudentIds = session.studentIdsForClass(classId)
      val alreadySeenByAll =
        matchingStudentIds.isNotEmpty() &&
          matchingStudentIds.all { sid -> sid in message.seenByStudentIds }
      if (alreadySeenByAll) {
        return NotificationDecision.MARK_HANDLED_SILENTLY
      }
    }

    val msgTimeMs = message.createdAt?.toDate()?.time ?: nowMs
    if (lastReadServerMs > 0L && msgTimeMs in 1L until lastReadServerMs) {
      return NotificationDecision.MARK_HANDLED_SILENTLY
    }
    if (msgTimeMs < baselineMs) {
      return NotificationDecision.SKIP
    }

    if (isAppInForeground && classId in visibleClassIds) {
      return NotificationDecision.MARK_HANDLED_SILENTLY
    }

    return NotificationDecision.NOTIFY
  }
}
