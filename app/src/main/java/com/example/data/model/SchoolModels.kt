package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val displayName: String) {
  SUPER_ADMIN("Super Admin"),
  ADMIN("Admin"),
  TEACHER("Teacher"),
  STUDENT("Student");

  companion object {
    fun fromRaw(raw: String?): UserRole =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STUDENT
  }
}

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>

  data class Success<T>(val data: T) : UiState<T>

  data class Error(val message: String) : UiState<Nothing>
}

data class SchoolSession(
  val role: UserRole,
  val actorId: String,
  val displayName: String,
  val identifier: String,
  val enrolledClassIds: Set<String> = emptySet(),
  val enrolledStudentIdsByClass: Map<String, List<String>> = emptyMap(),
  val enrolledStudentNamesByClass: Map<String, List<String>> = emptyMap(),
  val schoolId: String = "",
) {
  fun studentIdsForClass(classId: String): List<String> =
    enrolledStudentIdsByClass[classId].orEmpty()

  fun studentNamesForClass(classId: String): List<String> =
    enrolledStudentNamesByClass[classId].orEmpty()

  companion object {
    fun fromStudentMatches(matches: List<StudentMember>, schoolId: String = ""): SchoolSession {
      require(matches.isNotEmpty()) { "Student matches must not be empty" }
      val distinctNames =
        matches.map { it.name.trim() }.filter { it.isNotBlank() }.distinct()
      val combinedDisplayName =
        when {
          distinctNames.isEmpty() -> "Student"
          distinctNames.size <= 3 -> distinctNames.joinToString(", ")
          else -> "${distinctNames.take(2).joinToString(", ")} +${distinctNames.size - 2}"
        }
      val idsByClass =
        matches.groupBy({ it.classId }, { it.id }) +
          (SchoolClass.ALL_CLASSES_ID to matches.map { it.id }.distinct())
      val namesByClass =
        matches
          .groupBy({ it.classId }, { it.name.trim() })
          .mapValues { (_, names) -> names.filter { it.isNotBlank() }.distinct() } +
          (SchoolClass.ALL_CLASSES_ID to distinctNames)
      return SchoolSession(
        role = UserRole.STUDENT,
        actorId = matches.first().id,
        displayName = combinedDisplayName,
        identifier = matches.first().email.ifBlank { matches.first().phone.ifBlank { matches.first().name } }.lowercase(),
        enrolledClassIds = matches.map { it.classId }.toSet() + SchoolClass.ALL_CLASSES_ID,
        enrolledStudentIdsByClass = idsByClass,
        enrolledStudentNamesByClass = namesByClass,
        schoolId = schoolId.ifBlank { matches.first().userId },
      )
    }
  }
}

@Keep
@IgnoreExtraProperties
data class SchoolAdmin(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "",
  val email: String = "",
  val phone: String = "",
  val passwordSalt: String = "",
  val passwordHash: String = "",
  val active: Boolean = true,
  val canSendMessages: Boolean = true,
  val canUseMic: Boolean = true,
  val canSendMedia: Boolean = true,
  val canManageStudents: Boolean = true,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SchoolClass(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "",
  val section: String = "",
  val description: String = "",
  val adminId: String = "",
  val adminName: String = "",
  val lastMessageText: String = "",
  val lastMessageSender: String = "",
  val studentCount: Long = 0L,
  val sortOrder: Long = 0L,
  @ServerTimestamp val lastMessageAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun normalizeDisplay(): SchoolClass {
    if (id != ALL_CLASSES_ID) return this
    val normalizedName =
      if (name.isBlank() || name.equals("All Classes", ignoreCase = true)) {
        ALL_CLASSES_DEFAULT_NAME
      } else {
        name
      }
    val normalizedSection =
      if (section.equals("School-wide", ignoreCase = true) ||
        section.equals("School Wide", ignoreCase = true)
      ) {
        ""
      } else {
        section
      }
    return if (normalizedName == name && normalizedSection == section) {
      this
    } else {
      copy(name = normalizedName, section = normalizedSection)
    }
  }

  companion object {
    const val ALL_CLASSES_ID = "all_classes"
    const val ALL_CLASSES_DEFAULT_NAME = "Circular"

    val CREATION_PRIORITY_COMPARATOR: Comparator<SchoolClass> =
      Comparator { a, b ->
        val aIsAll = a.id == ALL_CLASSES_ID
        val bIsAll = b.id == ALL_CLASSES_ID
        if (aIsAll != bIsAll) {
          return@Comparator if (aIsAll) -1 else 1
        }
        val orderCmp = a.sortOrder.compareTo(b.sortOrder)
        if (orderCmp != 0) return@Comparator orderCmp
        val tsA = a.createdAt
        val tsB = b.createdAt
        when {
          tsA != null && tsB != null -> {
            val cmp = tsA.compareTo(tsB)
            if (cmp != 0) return@Comparator cmp
          }
          tsA == null && tsB != null -> return@Comparator 1
          tsA != null && tsB == null -> return@Comparator -1
        }
        val nameCmp = naturalCompare(a.name, b.name)
        if (nameCmp != 0) nameCmp else a.id.compareTo(b.id)
      }

    fun naturalCompare(a: String, b: String): Int {
      var i = 0
      var j = 0
      while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
          val startI = i
          val startJ = j
          while (i < a.length && a[i].isDigit()) i++
          while (j < b.length && b[j].isDigit()) j++
          val numA = a.substring(startI, i).trimStart('0')
          val numB = b.substring(startJ, j).trimStart('0')
          if (numA.length != numB.length) {
            return numA.length.compareTo(numB.length)
          }
          val digitCmp = numA.compareTo(numB)
          if (digitCmp != 0) return digitCmp
          val rawLenCmp = (i - startI).compareTo(j - startJ)
          if (rawLenCmp != 0) return rawLenCmp
        } else {
          val charCmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
          if (charCmp != 0) return charCmp
          i++
          j++
        }
      }
      return (a.length - i).compareTo(b.length - j)
    }
  }
}

@Keep
@IgnoreExtraProperties
data class StudentMember(
  @DocumentId val id: String = "",
  val userId: String = "",
  val classId: String = "",
  val className: String = "",
  val name: String = "",
  val email: String = "",
  val phone: String = "",
  val passwordSalt: String = "",
  val passwordHash: String = "",
  val addedByAdminName: String = "",
  val canSendMessages: Boolean = true,
  val canSendVoice: Boolean = true,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
  @DocumentId val id: String = "",
  val userId: String = "",
  val classId: String = "",
  val senderId: String = "",
  val senderName: String = "",
  val senderRole: String = UserRole.ADMIN.name,
  val text: String = "",
  val imageBase64: String = "",
  val audioBase64: String = "",
  val audioDurationMs: Long = 0L,
  val videoBase64: String = "",
  val videoThumbnailBase64: String = "",
  val videoDurationMs: Long = 0L,
  val videoSizeBytes: Long = 0L,
  val videoChunkCount: Int = 0,
  val videoStorageMode: String = "",
  val seenByStudentIds: List<String> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun resolvedRole(): UserRole = UserRole.fromRaw(senderRole)

  fun hasVideoMedia(): Boolean =
    videoBase64.isNotBlank() || videoChunkCount > 0

  fun hasVisualMedia(): Boolean = imageBase64.isNotBlank() || hasVideoMedia()
}

@Keep
@IgnoreExtraProperties
data class SchoolPermissions(
  @DocumentId val id: String = PERMISSIONS_DOC_ID,
  val userId: String = "",
  val chatEnabled: Boolean = true,
  val superAdminMicEnabled: Boolean = true,
  val adminCanSendMessages: Boolean = true,
  val adminMicEnabled: Boolean = true,
  val adminMediaEnabled: Boolean = true,
  val adminCanManageStudents: Boolean = true,
  val studentsCanChat: Boolean = false,
  val studentsMicEnabled: Boolean = true,
  val studentsMediaEnabled: Boolean = true,
  val developerContact: String = DEFAULT_DEVELOPER_CONTACT,
  val chatDisabledReason: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  companion object {
    const val PERMISSIONS_DOC_ID = "permissions"
    const val DEFAULT_DEVELOPER_CONTACT = "support@schoolchat.app"
  }
}

enum class ChatRestrictionReason {
  NONE,
  GLOBAL_CHAT_DISABLED,
  ADMIN_MESSAGING_DISABLED,
  STUDENT_CHAT_DISABLED,
  STUDENT_INDIVIDUALLY_MUTED,
}

data class ChatCapabilities(
  val canSendMessages: Boolean,
  val canUseMic: Boolean,
  val canSendMedia: Boolean,
  val canManageStudents: Boolean,
  val restrictionReason: ChatRestrictionReason = ChatRestrictionReason.NONE,
  val developerContact: String = SchoolPermissions.DEFAULT_DEVELOPER_CONTACT,
  val disabledReason: String = "",
)

object PermissionEvaluator {
  fun evaluateChat(
    session: SchoolSession?,
    classId: String?,
    permissions: SchoolPermissions,
    admins: List<SchoolAdmin>,
    students: List<StudentMember>,
    isStudentRosterReady: Boolean = true,
  ): ChatCapabilities {
    val devContact =
      permissions.developerContact.ifBlank { SchoolPermissions.DEFAULT_DEVELOPER_CONTACT }
    val disabledReason = permissions.chatDisabledReason.trim()

    if (session == null) {
      return ChatCapabilities(
        canSendMessages = false,
        canUseMic = false,
        canSendMedia = false,
        canManageStudents = false,
        restrictionReason = ChatRestrictionReason.NONE,
        developerContact = devContact,
        disabledReason = disabledReason,
      )
    }

    if (!permissions.chatEnabled) {
      return ChatCapabilities(
        canSendMessages = false,
        canUseMic = false,
        canSendMedia = false,
        canManageStudents = session.role == UserRole.SUPER_ADMIN,
        restrictionReason = ChatRestrictionReason.GLOBAL_CHAT_DISABLED,
        developerContact = devContact,
        disabledReason = disabledReason,
      )
    }

    return when (session.role) {
      UserRole.SUPER_ADMIN ->
        ChatCapabilities(
          canSendMessages = true,
          canUseMic = permissions.superAdminMicEnabled,
          canSendMedia = true,
          canManageStudents = true,
          restrictionReason = ChatRestrictionReason.NONE,
          developerContact = devContact,
          disabledReason = disabledReason,
        )

      UserRole.ADMIN,
      UserRole.TEACHER -> {
        val admin = admins.firstOrNull { it.id == session.actorId }
        val active = admin?.active ?: true
        val allowedSend =
          active && permissions.adminCanSendMessages && (admin?.canSendMessages ?: true)
        val allowedMic = allowedSend && permissions.adminMicEnabled && (admin?.canUseMic ?: true)
        val allowedMedia =
          allowedSend && permissions.adminMediaEnabled && (admin?.canSendMedia ?: true)
        val allowedManage =
          active && permissions.adminCanManageStudents && (admin?.canManageStudents ?: true)
        ChatCapabilities(
          canSendMessages = allowedSend,
          canUseMic = allowedMic,
          canSendMedia = allowedMedia,
          canManageStudents = allowedManage,
          restrictionReason =
            if (allowedSend) ChatRestrictionReason.NONE
            else ChatRestrictionReason.ADMIN_MESSAGING_DISABLED,
          developerContact = devContact,
          disabledReason = disabledReason,
        )
      }

      UserRole.STUDENT -> {
        val matchingStudents = resolveMatchingStudents(session, classId, students)
        val individualCanSend =
          if (!isStudentRosterReady) {
            false
          } else {
            matchingStudents.isEmpty() || matchingStudents.any { it.canSendMessages }
          }
        val individualCanVoice =
          if (!isStudentRosterReady) {
            false
          } else {
            matchingStudents.isEmpty() || matchingStudents.any { it.canSendMessages && it.canSendVoice }
          }
        val allowedSend = permissions.studentsCanChat && individualCanSend
        val allowedMic = allowedSend && permissions.studentsMicEnabled && individualCanVoice
        val allowedMedia = allowedSend && permissions.studentsMediaEnabled
        val reason =
          when {
            allowedSend -> ChatRestrictionReason.NONE
            !permissions.studentsCanChat -> ChatRestrictionReason.STUDENT_CHAT_DISABLED
            else -> ChatRestrictionReason.STUDENT_INDIVIDUALLY_MUTED
          }
        ChatCapabilities(
          canSendMessages = allowedSend,
          canUseMic = allowedMic,
          canSendMedia = allowedMedia,
          canManageStudents = false,
          restrictionReason = reason,
          developerContact = devContact,
          disabledReason = disabledReason,
        )
      }
    }
  }

  fun resolveStudentSenderId(
    session: SchoolSession,
    classId: String,
    students: List<StudentMember>,
    requiresVoice: Boolean,
  ): String {
    val matching = resolveMatchingStudents(session, classId, students)
    val preferred =
      if (requiresVoice) {
        matching.firstOrNull { it.canSendMessages && it.canSendVoice }
      } else {
        matching.firstOrNull { it.canSendMessages }
      }
    return preferred?.id ?: session.studentIdsForClass(classId).firstOrNull() ?: session.actorId
  }

  private fun resolveMatchingStudents(
    session: SchoolSession,
    classId: String?,
    students: List<StudentMember>,
  ): List<StudentMember> {
    if (classId.isNullOrBlank() || classId == SchoolClass.ALL_CLASSES_ID) {
      val allIds = session.studentIdsForClass(SchoolClass.ALL_CLASSES_ID).toSet()
      return students.filter { it.id in allIds }
    }
    val classIds = session.studentIdsForClass(classId).toSet()
    return students.filter { it.classId == classId && it.id in classIds }
  }
}
