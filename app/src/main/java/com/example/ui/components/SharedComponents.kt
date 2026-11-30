package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.VideoMediaCodec
import com.example.data.VoiceAudioCodec
import com.example.data.model.ChatMessage
import com.example.data.model.SchoolClass
import com.example.data.model.UserRole
import com.example.ui.theme.RoleAdminBg
import com.example.ui.theme.RoleAdminFg
import com.example.ui.theme.RoleStudentBg
import com.example.ui.theme.RoleStudentFg
import com.example.ui.theme.RoleSuperAdminBg
import com.example.ui.theme.RoleSuperAdminFg
import com.example.ui.theme.WhatsAppGreen
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun SchoolChatBrandBadge(
  size: Dp = 36.dp,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = CircleShape,
    color = Color.White,
    shadowElevation = 2.dp,
    modifier = modifier.size(size),
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_school_chat_logo),
      contentDescription = "School Chat logo",
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxSize().padding(3.dp),
    )
  }
}

private val AvatarPalette =
  listOf(
    Color(0xFF008069),
    Color(0xFF1D4ED8),
    Color(0xFF7C3AED),
    Color(0xFFB45309),
    Color(0xFF0F766E),
    Color(0xFFBE185D),
  )

@Composable
fun InitialsAvatar(
  name: String,
  size: Dp = 48.dp,
  isGroup: Boolean = false,
) {
  val bg = AvatarPalette[kotlin.math.abs(name.hashCode()) % AvatarPalette.size]
  Box(
    modifier = Modifier.size(size).clip(CircleShape).background(bg),
    contentAlignment = Alignment.Center,
  ) {
    val initials =
      name
        .trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
    if (initials.isBlank()) {
      Icon(
        imageVector = if (isGroup) Icons.Filled.Groups else Icons.Filled.Person,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(size * 0.52f),
      )
    } else {
      Text(
        text = initials,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
fun RoleBadge(role: UserRole, modifier: Modifier = Modifier) {
  val (bg, fg) =
    when (role) {
      UserRole.SUPER_ADMIN -> RoleSuperAdminBg to RoleSuperAdminFg
      UserRole.ADMIN -> RoleAdminBg to RoleAdminFg
      UserRole.TEACHER -> Color(0xFFE0E7FF) to Color(0xFF3730A3)
      UserRole.STUDENT -> RoleStudentBg to RoleStudentFg
    }
  Surface(
    color = bg,
    shape = RoundedCornerShape(999.dp),
    modifier = modifier,
  ) {
    Text(
      text = role.displayName,
      style = MaterialTheme.typography.labelSmall,
      color = fg,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}

@Composable
fun WhatsAppUnreadBadge(
  count: Int,
  modifier: Modifier = Modifier,
) {
  if (count <= 0) return
  val label = if (count > 99) "99+" else "$count"
  Surface(
    color = WhatsAppGreen,
    shape = CircleShape,
    modifier = modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
fun NotificationPermissionBanner(
  onEnableClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
      ),
    shape = RoundedCornerShape(14.dp),
    modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.NotificationsActive,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(26.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.notifications_banner_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
          text = stringResource(R.string.notifications_banner_body),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
        )
      }
      Spacer(modifier = Modifier.width(4.dp))
      Button(
        onClick = onEnableClick,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.height(48.dp).testTag("enable_notifications_button"),
      ) {
        Text(text = stringResource(R.string.enable_notifications_button))
      }
    }
  }
}

@Composable
fun WhatsAppClassChatRow(
  schoolClass: SchoolClass,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enrolledNamesLabel: String? = null,
  unreadCount: Int = 0,
  latestMessage: ChatMessage? = null,
) {
  val hasUnread = unreadCount > 0
  val (preview, displayTimestamp) =
    resolveClassLatestDisplay(
      schoolClass = schoolClass,
      latestMessage = latestMessage,
      emptyPlaceholder = "Tap to start chatting",
    )
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag("chat_row_${schoolClass.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      InitialsAvatar(name = schoolClass.name, size = 52.dp, isGroup = true)
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text =
              if (schoolClass.section.isNotBlank()) {
                "${schoolClass.name} • ${schoolClass.section}"
              } else {
                schoolClass.name
              },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = formatShortTime(displayTimestamp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Normal,
            color = if (hasUnread) WhatsAppGreen else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (!enrolledNamesLabel.isNullOrBlank()) {
          Text(
            text = enrolledNamesLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = preview,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Normal,
            color =
              if (hasUnread) {
                MaterialTheme.colorScheme.onSurface
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (hasUnread) {
            Spacer(modifier = Modifier.width(8.dp))
            WhatsAppUnreadBadge(
              count = unreadCount,
              modifier = Modifier.testTag("unread_badge_${schoolClass.id}"),
            )
          } else if (schoolClass.id != SchoolClass.ALL_CLASSES_ID) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(999.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Chat,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(12.dp),
                )
                Text(
                  text = "${schoolClass.studentCount}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
            }
          }
        }
      }
    }
    HorizontalDivider(
      modifier = Modifier.padding(start = 82.dp, end = 16.dp),
      color = MaterialTheme.colorScheme.surfaceVariant,
    )
  }
}

fun chatMessagePreviewText(message: ChatMessage): String {
  val cleanText = message.text.trim()
  val hasVideo = message.hasVideoMedia()
  val sizeLabel =
    if (message.videoSizeBytes > 0L) " • ${VideoMediaCodec.formatFileSize(message.videoSizeBytes)}" else ""
  return when {
    hasVideo && cleanText.isNotBlank() ->
      "🎥 Video (${VideoMediaCodec.formatDuration(message.videoDurationMs)}$sizeLabel): $cleanText"
    hasVideo ->
      "🎥 Video (${VideoMediaCodec.formatDuration(message.videoDurationMs)}$sizeLabel)"
    message.audioBase64.isNotBlank() ->
      "🎤 Voice message (${VoiceAudioCodec.formatDuration(message.audioDurationMs)})"
    message.imageBase64.isNotBlank() && cleanText.isNotBlank() ->
      "Photo: $cleanText"
    message.imageBase64.isNotBlank() -> "Photo"
    else -> cleanText
  }
}

fun resolveClassLatestDisplay(
  schoolClass: SchoolClass,
  latestMessage: ChatMessage?,
  emptyPlaceholder: String,
): Pair<String, Timestamp?> {
  val classTimeMs = schoolClass.lastMessageAt?.toDate()?.time ?: 0L
  val msgTimeMs = latestMessage?.createdAt?.toDate()?.time ?: 0L
  val msgBody = latestMessage?.let(::chatMessagePreviewText).orEmpty()
  val useLiveMessage =
    latestMessage != null &&
      msgBody.isNotBlank() &&
      (schoolClass.lastMessageText.isBlank() || latestMessage.createdAt == null || msgTimeMs >= classTimeMs)
  return if (useLiveMessage) {
    val sender = latestMessage.senderName.trim()
    val preview = if (sender.isNotBlank()) "$sender: $msgBody" else msgBody
    preview to (latestMessage.createdAt ?: schoolClass.lastMessageAt ?: schoolClass.createdAt)
  } else {
    val preview =
      if (schoolClass.lastMessageSender.isNotBlank() && schoolClass.lastMessageText.isNotBlank()) {
        "${schoolClass.lastMessageSender}: ${schoolClass.lastMessageText}"
      } else {
        schoolClass.lastMessageText.ifBlank { emptyPlaceholder }
      }
    preview to (schoolClass.lastMessageAt ?: schoolClass.createdAt)
  }
}

fun formatShortTime(timestamp: Timestamp?): String {
  if (timestamp == null) return ""
  val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
  return sdf.format(timestamp.toDate())
}
