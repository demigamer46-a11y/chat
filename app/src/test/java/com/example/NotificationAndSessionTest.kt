package com.example

import com.example.data.PortalSessionCodec
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRestrictionReason
import com.example.data.model.PermissionEvaluator
import com.example.data.model.SchoolAdmin
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolPermissions
import com.example.data.model.SchoolSession
import com.example.data.model.StudentMember
import com.example.data.model.UserRole
import com.example.notifications.NotificationDecision
import com.example.notifications.NotificationFilter
import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAndSessionTest {

  @Test
  fun sessionCodec_roundTripsStudentSessionWithMultipleEnrollments() {
    val session =
      SchoolSession.fromStudentMatches(
        listOf(
          StudentMember(
            id = "stu_1",
            classId = "class_1",
            className = "Class 1",
            name = "Aarav",
            email = "family@school.edu",
          ),
          StudentMember(
            id = "stu_2",
            classId = "class_2",
            className = "Class 2",
            name = "Diya",
            email = "family@school.edu",
          ),
        )
      )

    val json = PortalSessionCodec.encodeSession(session)
    val decoded = PortalSessionCodec.decodeSession(json)

    assertNotNull(decoded)
    assertEquals("family@school.edu", decoded?.identifier)
    assertEquals(session, decoded)
  }

  @Test
  fun sessionCodec_roundTripsStudentSessionWithPhoneNumber() {
    val session =
      SchoolSession.fromStudentMatches(
        listOf(
          StudentMember(
            id = "stu_phone_1",
            classId = "class_1",
            className = "Class 1",
            name = "Rohan",
            phone = "9876543210",
          )
        )
      )
    val json = PortalSessionCodec.encodeSession(session)
    val decoded = PortalSessionCodec.decodeSession(json)
    assertNotNull(decoded)
    assertEquals("9876543210", decoded?.identifier)
    assertEquals(session, decoded)
  }

  @Test
  fun sessionCodec_roundTripsAdminAndSuperAdmin() {
    val adminSession =
      SchoolSession(
        role = UserRole.ADMIN,
        actorId = "admin_42",
        displayName = "Ms. Priya",
        identifier = "priya@school.edu",
        schoolId = "primary_school",
      )
    val superAdminSession =
      SchoolSession(
        role = UserRole.SUPER_ADMIN,
        actorId = "super_admin",
        displayName = "Super Admin",
        identifier = "nyasapavan6212@gmail.com",
        schoolId = "primary_school",
      )

    assertEquals(adminSession, PortalSessionCodec.decodeSession(PortalSessionCodec.encodeSession(adminSession)))
    assertEquals(
      superAdminSession,
      PortalSessionCodec.decodeSession(PortalSessionCodec.encodeSession(superAdminSession)),
    )
    assertNull(PortalSessionCodec.decodeSession("{invalid"))
  }

  @Test
  fun sessionCodec_decodesLegacyV1PayloadAndPasswordHasherGeneratesDeterministicDigests() {
    val legacyV1Payload =
      listOf(
        "v1",
        "STUDENT",
        "stu_1",
        "Aarav",
        "9876543210",
        "class_1",
        "class_1=stu_1",
        "class_1=Aarav",
      ).joinToString("\n")
    val decodedV1 = PortalSessionCodec.decodeSession(legacyV1Payload)
    assertNotNull(decodedV1)
    assertEquals(UserRole.STUDENT, decodedV1?.role)
    assertEquals("stu_1", decodedV1?.actorId)
    assertEquals("", decodedV1?.schoolId)

    val key1 = com.example.security.PasswordHasher.computeLookupKey("phone", "9876543210")
    val key2 = com.example.security.PasswordHasher.computeLookupKey("phone", " 9876543210 ")
    assertEquals(64, key1.length)
    assertEquals(key1, key2)
    assertEquals(64, com.example.security.PasswordHasher.computeMemberClaimDigest("Pass123").length)
    assertEquals(64, com.example.security.PasswordHasher.computeSuperAdminClaimDigest("Pass123").length)
  }

  @Test
  fun notificationFilter_notifiesOnlyEligibleUnseenAdminMessages() {
    val studentSession =
      SchoolSession.fromStudentMatches(
        listOf(
          StudentMember(id = "stu_1", classId = "class_1", name = "Aarav", phone = "9876543210"),
          StudentMember(id = "stu_2", classId = "class_2", name = "Diya", phone = "9876543210"),
        )
      )
    val baselineMs = 1_000_000L
    val freshTs = Timestamp(Date(baselineMs + 10_000L))
    val oldTs = Timestamp(Date(baselineMs - 10_000L))

    val adminMsg =
      ChatMessage(
        id = "msg_1",
        classId = "class_1",
        senderId = "admin_1",
        senderName = "Ms. Priya",
        senderRole = UserRole.ADMIN.name,
        text = "Homework updated",
        createdAt = freshTs,
      )
    val superAdminAllClassMsg =
      ChatMessage(
        id = "msg_2",
        classId = SchoolClass.ALL_CLASSES_ID,
        senderId = "super_admin",
        senderName = "Super Admin",
        senderRole = UserRole.SUPER_ADMIN.name,
        text = "School assembly tomorrow",
        createdAt = freshTs,
      )

    assertEquals(
      NotificationDecision.NOTIFY,
      NotificationFilter.evaluate(
        session = studentSession,
        classId = "class_1",
        message = adminMsg,
        baselineMs = baselineMs,
        notifiedMessageIds = emptySet(),
        isAppInForeground = false,
        visibleClassIds = emptySet(),
        nowMs = baselineMs + 15_000L,
      ),
    )

    assertEquals(
      NotificationDecision.NOTIFY,
      NotificationFilter.evaluate(
        session = studentSession,
        classId = SchoolClass.ALL_CLASSES_ID,
        message = superAdminAllClassMsg,
        baselineMs = baselineMs,
        notifiedMessageIds = emptySet(),
        isAppInForeground = true,
        visibleClassIds = setOf("class_1"),
        nowMs = baselineMs + 15_000L,
      ),
    )

    // Viewing that exact chat in foreground suppresses popup cleanly
    assertEquals(
      NotificationDecision.MARK_HANDLED_SILENTLY,
      NotificationFilter.evaluate(
        session = studentSession,
        classId = "class_1",
        message = adminMsg,
        baselineMs = baselineMs,
        notifiedMessageIds = emptySet(),
        isAppInForeground = true,
        visibleClassIds = setOf("class_1"),
        nowMs = baselineMs + 15_000L,
      ),
    )

    // Already seen by matching student in class -> silent
    assertEquals(
      NotificationDecision.MARK_HANDLED_SILENTLY,
      NotificationFilter.evaluate(
        session = studentSession,
        classId = "class_1",
        message = adminMsg.copy(seenByStudentIds = listOf("stu_1")),
        baselineMs = baselineMs,
        notifiedMessageIds = emptySet(),
        isAppInForeground = false,
        visibleClassIds = emptySet(),
        nowMs = baselineMs + 15_000L,
      ),
    )

    // Already notified -> skip
    assertEquals(
      NotificationDecision.SKIP,
      NotificationFilter.evaluate(
        session = studentSession,
        classId = "class_1",
        message = adminMsg,
        baselineMs = baselineMs,
        notifiedMessageIds = setOf("msg_1"),
        isAppInForeground = false,
        visibleClassIds = emptySet(),
        nowMs = baselineMs + 15_000L,
      ),
    )

    // Old message before baseline -> skip
    assertEquals(
      NotificationDecision.SKIP,
      NotificationFilter.evaluate(
        session = studentSession,
        classId = "class_1",
        message = adminMsg.copy(createdAt = oldTs),
        baselineMs = baselineMs,
        notifiedMessageIds = emptySet(),
        isAppInForeground = false,
        visibleClassIds = emptySet(),
        nowMs = baselineMs + 15_000L,
      ),
    )

    // Admin session ignores own messages, notifies incoming Super Admin / Student / other Admin messages
    val adminSession =
      SchoolSession(role = UserRole.ADMIN, actorId = "admin_1", displayName = "Priya", identifier = "p@s.com")
    assertEquals(
      NotificationDecision.SKIP,
      NotificationFilter.evaluate(
        session = adminSession,
        classId = "class_1",
        message = adminMsg,
        baselineMs = baselineMs,
        notifiedMessageIds = emptySet(),
        isAppInForeground = false,
        visibleClassIds = emptySet(),
        nowMs = baselineMs + 15_000L,
      ),
    )
    assertEquals(
      NotificationDecision.NOTIFY,
      NotificationFilter.evaluate(
        session = adminSession,
        classId = SchoolClass.ALL_CLASSES_ID,
        message = superAdminAllClassMsg,
        baselineMs = baselineMs,
        notifiedMessageIds = emptySet(),
        isAppInForeground = false,
        visibleClassIds = emptySet(),
        nowMs = baselineMs + 15_000L,
      ),
    )

    // Super Admin receives Admin/Student messages, skips own messages
    val superAdminSession =
      SchoolSession(role = UserRole.SUPER_ADMIN, actorId = "super_admin", displayName = "Super Admin", identifier = "sa@s.com")
    assertEquals(
      NotificationDecision.NOTIFY,
      NotificationFilter.evaluate(
        session = superAdminSession,
        classId = "class_1",
        message = adminMsg,
        baselineMs = baselineMs,
        notifiedMessageIds = emptySet(),
        isAppInForeground = false,
        visibleClassIds = emptySet(),
        nowMs = baselineMs + 15_000L,
      ),
    )
    assertEquals(
      NotificationDecision.SKIP,
      NotificationFilter.evaluate(
        session = superAdminSession,
        classId = SchoolClass.ALL_CLASSES_ID,
        message = superAdminAllClassMsg,
        baselineMs = baselineMs,
        notifiedMessageIds = emptySet(),
        isAppInForeground = false,
        visibleClassIds = emptySet(),
        nowMs = baselineMs + 15_000L,
      ),
    )
  }

  @Test
  fun notificationFilter_countsUnreadMessagesAndCodecRoundTripsReadCursors() {
    val adminSession =
      SchoolSession(role = UserRole.ADMIN, actorId = "admin_1", displayName = "Priya", identifier = "p@s.com")
    val t1 = Timestamp(Date(1_000_000L))
    val t2 = Timestamp(Date(1_005_000L))
    val t3 = Timestamp(Date(1_010_000L))
    val messages =
      listOf(
        ChatMessage(
          id = "m1",
          classId = "class_1",
          senderId = "super_admin",
          senderRole = UserRole.SUPER_ADMIN.name,
          text = "Morning notice",
          createdAt = t1,
        ),
        ChatMessage(
          id = "m2",
          classId = "class_1",
          senderId = "admin_1",
          senderRole = UserRole.ADMIN.name,
          text = "My own reply",
          createdAt = t2,
        ),
        ChatMessage(
          id = "m3",
          classId = "class_1",
          senderId = "stu_1",
          senderRole = UserRole.STUDENT.name,
          text = "Understood!",
          createdAt = t3,
        ),
      )

    // Before reading: m1 and m3 are unread (m2 is Admin's own message) -> count = 2
    assertEquals(
      2,
      NotificationFilter.countUnreadMessages(
        session = adminSession,
        classId = "class_1",
        messages = messages,
        lastReadServerMs = 0L,
        readMessageIds = emptySet(),
      ),
    )

    // After reading up to t1 (m1 in readMessageIds, cursor = 1_000_000L): only m3 is unread -> count = 1
    assertEquals(
      1,
      NotificationFilter.countUnreadMessages(
        session = adminSession,
        classId = "class_1",
        messages = messages,
        lastReadServerMs = 1_000_000L,
        readMessageIds = setOf("m1"),
      ),
    )

    // After reading m3 as well: count = 0
    assertEquals(
      0,
      NotificationFilter.countUnreadMessages(
        session = adminSession,
        classId = "class_1",
        messages = messages,
        lastReadServerMs = 1_010_000L,
        readMessageIds = setOf("m1", "m3"),
      ),
    )

    val cursors = mapOf("all_classes" to 1_700_000_000_000L, "class_1" to 1_700_000_123_456L)
    val encoded = PortalSessionCodec.encodeLongMap(cursors)
    val decoded = PortalSessionCodec.decodeLongMap(encoded)
    assertEquals(cursors, decoded)
  }

  @Test
  fun notificationFilter_liveUpdateWithZeroBaselineIgnoresDeviceClockSkew() {
    val studentSession =
      SchoolSession.fromStudentMatches(
        listOf(
          StudentMember(id = "stu_kilo", classId = "class_1", name = "Kilo", phone = "9876543210"),
        )
      )
    val serverMessageTime = Timestamp(Date(1_000_000L))
    val skewedLocalNowMs = 1_000_000L + (2 * 60 * 60_000L) // Device clock 2h ahead of server
    val liveAdminMsg =
      ChatMessage(
        id = "msg_nandyal_to_vizag",
        classId = "class_1",
        senderId = "admin_nandyal",
        senderName = "Admin",
        senderRole = UserRole.ADMIN.name,
        text = "Circular notice from Nandyal",
        createdAt = serverMessageTime,
      )

    // With baselineMs = 0L (used for subsequent live snapshots), device clock skew never blocks NOTIFY
    assertEquals(
      NotificationDecision.NOTIFY,
      NotificationFilter.evaluate(
        session = studentSession,
        classId = "class_1",
        message = liveAdminMsg,
        baselineMs = 0L,
        notifiedMessageIds = emptySet(),
        isAppInForeground = true,
        visibleClassIds = emptySet(),
        nowMs = skewedLocalNowMs,
      ),
    )

    val seenAdminMsg = liveAdminMsg.copy(id = "msg_already_seen", seenByStudentIds = listOf("stu_kilo"))
    assertEquals(
      1,
      NotificationFilter.countUnreadMessages(
        session = studentSession,
        classId = "class_1",
        messages = listOf(liveAdminMsg, seenAdminMsg),
        lastReadServerMs = 0L,
        readMessageIds = emptySet(),
      ),
    )
  }

  @Test
  fun voiceAudioCodec_formatsDurationsAndGeneratesDeterministicBars() {
    assertEquals("0:00", com.example.data.VoiceAudioCodec.formatDuration(0L))
    assertEquals("0:01", com.example.data.VoiceAudioCodec.formatDuration(600L))
    assertEquals("1:05", com.example.data.VoiceAudioCodec.formatDuration(65_000L))

    val barsA = com.example.data.VoiceAudioCodec.waveformBars("msg_voice_1", 26)
    val barsB = com.example.data.VoiceAudioCodec.waveformBars("msg_voice_1", 26)
    assertEquals(26, barsA.size)
    assertEquals(barsA, barsB)
    assertEquals(true, barsA.all { it in 0.24f..1.0f })
  }

  @Test
  fun videoMediaCodec_formatsDurationsAndRespects106MbLimit() {
    assertEquals("0:00", com.example.data.VideoMediaCodec.formatDuration(0L))
    assertEquals("0:09", com.example.data.VideoMediaCodec.formatDuration(8_600L))
    assertEquals("0:15", com.example.data.VideoMediaCodec.formatDuration(15_000L))
    assertEquals("1:02:03", com.example.data.VideoMediaCodec.formatDuration(3_723_000L))
    assertEquals(106L * 1024L * 1024L, com.example.data.VideoMediaCodec.MAX_VIDEO_FILE_BYTES)
    assertEquals("106.0 MB", com.example.data.VideoMediaCodec.formatFileSize(106L * 1024L * 1024L))
    assertEquals("512 KB", com.example.data.VideoMediaCodec.formatFileSize(512L * 1024L))
    assertEquals(true, com.example.data.VideoMediaCodec.MAX_THUMBNAIL_BASE64_LENGTH <= 120_000)

    val chunkedMsg =
      ChatMessage(
        id = "msg_vid_chunked",
        classId = "class_1",
        videoChunkCount = 180,
        videoStorageMode = "chunked",
        videoSizeBytes = 94_000_000L,
      )
    assertTrue(chunkedMsg.hasVideoMedia())
    assertTrue(chunkedMsg.hasVisualMedia())
    val emptyMsg = ChatMessage(id = "msg_text", classId = "class_1", text = "Hello")
    assertFalse(emptyMsg.hasVideoMedia())
    assertFalse(emptyMsg.hasVisualMedia())
  }

  @Test
  fun permissionEvaluator_globalChatOffBlocksAllRolesIncludingSuperAdmin() {
    val lockedPerms =
      SchoolPermissions(
        chatEnabled = false,
        superAdminMicEnabled = true,
        adminCanSendMessages = true,
        studentsCanChat = true,
        developerContact = "dev@schoolchat.app",
        chatDisabledReason = "Reset needed",
      )
    val superAdmin =
      SchoolSession(role = UserRole.SUPER_ADMIN, actorId = "super_admin", displayName = "Super Admin", identifier = "s@a.com")
    val admin =
      SchoolSession(role = UserRole.ADMIN, actorId = "admin_1", displayName = "Teacher", identifier = "t@a.com")
    val student =
      SchoolSession.fromStudentMatches(
        listOf(StudentMember(id = "stu_1", classId = "class_1", name = "Aarav", email = "a@s.com"))
      )

    listOf(superAdmin, admin, student).forEach { sess ->
      val caps =
        PermissionEvaluator.evaluateChat(
          session = sess,
          classId = "class_1",
          permissions = lockedPerms,
          admins = listOf(SchoolAdmin(id = "admin_1", active = true)),
          students = listOf(StudentMember(id = "stu_1", classId = "class_1")),
        )
      assertFalse(caps.canSendMessages)
      assertFalse(caps.canUseMic)
      assertFalse(caps.canSendMedia)
      assertEquals(ChatRestrictionReason.GLOBAL_CHAT_DISABLED, caps.restrictionReason)
      assertEquals("dev@schoolchat.app", caps.developerContact)
      assertEquals("Reset needed", caps.disabledReason)
    }
  }

  @Test
  fun permissionEvaluator_enforcesSuperAdminMicAndPerAdminAndIndividualStudentControls() {
    val superAdmin =
      SchoolSession(role = UserRole.SUPER_ADMIN, actorId = "super_admin", displayName = "Super Admin", identifier = "s@a.com")
    val superNoMic =
      PermissionEvaluator.evaluateChat(
        session = superAdmin,
        classId = "class_1",
        permissions = SchoolPermissions(chatEnabled = true, superAdminMicEnabled = false),
        admins = emptyList(),
        students = emptyList(),
      )
    assertTrue(superNoMic.canSendMessages)
    assertFalse(superNoMic.canUseMic)
    assertTrue(superNoMic.canSendMedia)

    val adminSess =
      SchoolSession(role = UserRole.ADMIN, actorId = "admin_1", displayName = "Teacher", identifier = "t@a.com")
    val adminRestricted =
      PermissionEvaluator.evaluateChat(
        session = adminSess,
        classId = "class_1",
        permissions = SchoolPermissions(chatEnabled = true),
        admins =
          listOf(
            SchoolAdmin(
              id = "admin_1",
              active = true,
              canSendMessages = true,
              canUseMic = false,
              canSendMedia = false,
              canManageStudents = false,
            )
          ),
        students = emptyList(),
      )
    assertTrue(adminRestricted.canSendMessages)
    assertFalse(adminRestricted.canUseMic)
    assertFalse(adminRestricted.canSendMedia)
    assertFalse(adminRestricted.canManageStudents)

    val stuVoiceAllowed =
      StudentMember(id = "stu_1", classId = "class_1", name = "Aarav", canSendMessages = true, canSendVoice = true)
    val stuNoVoice =
      StudentMember(id = "stu_2", classId = "class_1", name = "Diya", canSendMessages = true, canSendVoice = false)
    val stuMuted =
      StudentMember(id = "stu_3", classId = "class_1", name = "Rohan", canSendMessages = false, canSendVoice = false)

    val singleMutedSession = SchoolSession.fromStudentMatches(listOf(stuMuted))
    val mutedCaps =
      PermissionEvaluator.evaluateChat(
        session = singleMutedSession,
        classId = "class_1",
        permissions = SchoolPermissions(chatEnabled = true, studentsCanChat = true, studentsMicEnabled = true),
        admins = emptyList(),
        students = listOf(stuVoiceAllowed, stuNoVoice, stuMuted),
      )
    assertFalse(mutedCaps.canSendMessages)
    assertEquals(ChatRestrictionReason.STUDENT_INDIVIDUALLY_MUTED, mutedCaps.restrictionReason)

    val singleNoVoiceSession = SchoolSession.fromStudentMatches(listOf(stuNoVoice))
    val noVoiceCaps =
      PermissionEvaluator.evaluateChat(
        session = singleNoVoiceSession,
        classId = "class_1",
        permissions = SchoolPermissions(chatEnabled = true, studentsCanChat = true, studentsMicEnabled = true),
        admins = emptyList(),
        students = listOf(stuVoiceAllowed, stuNoVoice, stuMuted),
      )
    assertTrue(noVoiceCaps.canSendMessages)
    assertFalse(noVoiceCaps.canUseMic)

    val multiFamilySession = SchoolSession.fromStudentMatches(listOf(stuNoVoice, stuVoiceAllowed))
    val resolvedForVoice =
      PermissionEvaluator.resolveStudentSenderId(
        session = multiFamilySession,
        classId = "class_1",
        students = listOf(stuNoVoice, stuVoiceAllowed),
        requiresVoice = true,
      )
    assertEquals("stu_1", resolvedForVoice)
  }

  @Test
  fun permissionEvaluator_studentFailsClosedUntilRosterLoadsAndRespectsGlobalToggle() {
    val stuAllowed =
      StudentMember(id = "stu_1", classId = "class_1", name = "Aarav", phone = "9876543210", canSendMessages = true, canSendVoice = true)
    val studentSession = SchoolSession.fromStudentMatches(listOf(stuAllowed))
    val enabledPerms =
      SchoolPermissions(
        chatEnabled = true,
        studentsCanChat = true,
        studentsMicEnabled = true,
        studentsMediaEnabled = true,
      )

    // Before roster loads, student cannot send or use mic/media
    val loadingCaps =
      PermissionEvaluator.evaluateChat(
        session = studentSession,
        classId = "class_1",
        permissions = enabledPerms,
        admins = emptyList(),
        students = emptyList(),
        isStudentRosterReady = false,
      )
    assertFalse(loadingCaps.canSendMessages)
    assertFalse(loadingCaps.canUseMic)
    assertFalse(loadingCaps.canSendMedia)

    // Once roster loads and global toggle is ON, student can send
    val readyCaps =
      PermissionEvaluator.evaluateChat(
        session = studentSession,
        classId = "class_1",
        permissions = enabledPerms,
        admins = emptyList(),
        students = listOf(stuAllowed),
        isStudentRosterReady = true,
      )
    assertTrue(readyCaps.canSendMessages)
    assertTrue(readyCaps.canUseMic)
    assertTrue(readyCaps.canSendMedia)

    // Turning off studentsCanChat immediately disables messaging, mic, and media for students
    val offCaps =
      PermissionEvaluator.evaluateChat(
        session = studentSession,
        classId = "class_1",
        permissions = enabledPerms.copy(studentsCanChat = false),
        admins = emptyList(),
        students = listOf(stuAllowed),
        isStudentRosterReady = true,
      )
    assertFalse(offCaps.canSendMessages)
    assertFalse(offCaps.canUseMic)
    assertFalse(offCaps.canSendMedia)
    assertEquals(ChatRestrictionReason.STUDENT_CHAT_DISABLED, offCaps.restrictionReason)
  }

  @Test
  fun schoolClass_normalizesLegacyAllClassesToCircular() {
    val legacy =
      SchoolClass(
        id = SchoolClass.ALL_CLASSES_ID,
        name = "All Classes",
        section = "School-wide",
        studentCount = 42,
      )
    val normalized = legacy.normalizeDisplay()
    assertEquals("Circular", normalized.name)
    assertEquals("", normalized.section)
  }
}
