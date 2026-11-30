package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ExternalShareTarget
import com.example.data.ImageCodec
import com.example.data.VideoMediaCodec
import com.example.data.VoiceAudioCodec
import com.example.data.model.ChatMessage
import com.example.data.model.SchoolClass
import com.example.ui.theme.WhatsAppGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareMediaBottomSheet(
  message: ChatMessage,
  canForwardInApp: Boolean,
  isSavingToGallery: Boolean,
  onDismiss: () -> Unit,
  onForwardInApp: () -> Unit,
  onShareExternal: (ExternalShareTarget) -> Unit,
  onSaveToGallery: () -> Unit,
) {
  val hasMedia = message.hasVisualMedia()
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = stringResource(R.string.share_sheet_title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )

      MessagePreviewBanner(message = message)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top,
      ) {
        if (canForwardInApp) {
          ShareTargetCircleButton(
            label = stringResource(R.string.forward_to_class_action),
            icon = Icons.AutoMirrored.Filled.Forward,
            containerColor = WhatsAppGreen,
            contentColor = Color.White,
            testTag = "share_option_forward",
            onClick = {
              onDismiss()
              onForwardInApp()
            },
          )
        }
        ShareTargetCircleButton(
          label = stringResource(R.string.share_to_whatsapp),
          icon = Icons.AutoMirrored.Filled.Chat,
          containerColor = Color(0xFF25D366),
          contentColor = Color.White,
          testTag = "share_option_whatsapp",
          onClick = {
            onDismiss()
            onShareExternal(ExternalShareTarget.WHATSAPP)
          },
        )
        ShareTargetCircleButton(
          label = stringResource(R.string.share_to_messages),
          icon = Icons.Filled.Sms,
          containerColor = Color(0xFF1E88E5),
          contentColor = Color.White,
          testTag = "share_option_messages",
          onClick = {
            onDismiss()
            onShareExternal(ExternalShareTarget.MESSAGES)
          },
        )
        ShareTargetCircleButton(
          label = stringResource(R.string.share_to_email),
          icon = Icons.Filled.Email,
          containerColor = Color(0xFFEA4335),
          contentColor = Color.White,
          testTag = "share_option_email",
          onClick = {
            onDismiss()
            onShareExternal(ExternalShareTarget.EMAIL)
          },
        )
        ShareTargetCircleButton(
          label = stringResource(R.string.share_more_apps),
          icon = Icons.Filled.MoreHoriz,
          containerColor = MaterialTheme.colorScheme.surfaceVariant,
          contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          testTag = "share_option_more",
          onClick = {
            onDismiss()
            onShareExternal(ExternalShareTarget.SYSTEM_CHOOSER)
          },
        )
      }

      if (hasMedia) {
        HorizontalDivider()
        Surface(
          onClick = {
            if (!isSavingToGallery) {
              onSaveToGallery()
            }
          },
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("share_option_save_gallery"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            if (isSavingToGallery) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
              )
            } else {
              Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = stringResource(R.string.save_to_gallery_label),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))
    }
  }
}

@Composable
private fun ShareTargetCircleButton(
  label: String,
  icon: ImageVector,
  containerColor: Color,
  contentColor: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier =
      Modifier.clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 4.dp, vertical = 6.dp)
        .testTag(testTag),
  ) {
    Surface(
      shape = CircleShape,
      color = containerColor,
      shadowElevation = 2.dp,
      modifier = Modifier.size(52.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = contentColor,
          modifier = Modifier.size(24.dp),
        )
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardMessageBottomSheet(
  message: ChatMessage,
  forwardableClasses: List<SchoolClass>,
  isForwarding: Boolean,
  onDismiss: () -> Unit,
  onForwardToClasses: (List<String>) -> Unit,
  onShareExternalFallback: () -> Unit,
) {
  val selectedClassIds = remember(message.id) { mutableStateListOf<String>() }
  var searchQuery by remember { mutableStateOf("") }
  val filteredClasses =
    remember(forwardableClasses, searchQuery) {
      val q = searchQuery.trim()
      if (q.isBlank()) {
        forwardableClasses
      } else {
        forwardableClasses.filter { it.name.contains(q, ignoreCase = true) }
      }
    }

  ModalBottomSheet(onDismissRequest = { if (!isForwarding) onDismiss() }) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.forward_sheet_title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )

      MessagePreviewBanner(message = message)

      if (forwardableClasses.isEmpty()) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "Sending inside School Chat is currently paused for your account. You can still share this via WhatsApp, Messages, or other apps.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
              onClick = {
                onDismiss()
                onShareExternalFallback()
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("forward_external_fallback_button"),
            ) {
              Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Share to Other Apps")
            }
          }
        }
      } else {
        if (forwardableClasses.size > 5) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search classes…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          )
        }

        Column(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(max = 300.dp)
              .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          filteredClasses.forEach { cls ->
            val selected = cls.id in selectedClassIds
            Surface(
              color =
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                else Color.Transparent,
              shape = RoundedCornerShape(12.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    if (selected) selectedClassIds.remove(cls.id)
                    else selectedClassIds.add(cls.id)
                  }
                  .testTag("forward_class_row_${cls.id}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                InitialsAvatar(name = cls.name, size = 40.dp, isGroup = true)
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = cls.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val subtitle =
                    if (cls.id == SchoolClass.ALL_CLASSES_ID) {
                      "Managed by School Admin"
                    } else if (cls.section.isNotBlank()) {
                      "${cls.section} • ${cls.studentCount} students"
                    } else {
                      "${cls.studentCount} students"
                    }
                  Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Box(
                  modifier =
                    Modifier.size(26.dp)
                      .clip(CircleShape)
                      .background(if (selected) WhatsAppGreen else Color.Transparent)
                      .border(
                        width = 2.dp,
                        color = if (selected) WhatsAppGreen else MaterialTheme.colorScheme.outline,
                        shape = CircleShape,
                      ),
                  contentAlignment = Alignment.Center,
                ) {
                  if (selected) {
                    Icon(
                      imageVector = Icons.Filled.Check,
                      contentDescription = "Selected",
                      tint = Color.White,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
          }
        }

        val selectedNames =
          forwardableClasses
            .filter { it.id in selectedClassIds }
            .joinToString(", ") { it.name }
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text =
              if (selectedClassIds.isEmpty()) "Select one or more classes"
              else selectedNames,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = { onForwardToClasses(selectedClassIds.toList()) },
            enabled = selectedClassIds.isNotEmpty() && !isForwarding,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = WhatsAppGreen,
                contentColor = Color.White,
              ),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.height(48.dp).testTag("confirm_forward_button"),
          ) {
            if (isForwarding) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = Color.White,
              )
            } else {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text =
                  if (selectedClassIds.isEmpty()) "Forward"
                  else "Forward (${selectedClassIds.size})",
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsBottomSheet(
  message: ChatMessage,
  canForwardInApp: Boolean,
  canInspectReceipts: Boolean,
  canDelete: Boolean,
  onDismiss: () -> Unit,
  onForward: () -> Unit,
  onShare: () -> Unit,
  onSaveToGallery: () -> Unit,
  onInspectReceipts: () -> Unit,
  onRequestDelete: () -> Unit,
) {
  val hasMedia = message.hasVisualMedia()
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = stringResource(R.string.message_actions_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 4.dp),
      )

      MessagePreviewBanner(message = message)
      Spacer(modifier = Modifier.height(4.dp))

      if (canForwardInApp) {
        ActionSheetRow(
          icon = Icons.AutoMirrored.Filled.Forward,
          label = "Forward to Class",
          testTag = "action_sheet_forward",
          onClick = {
            onDismiss()
            onForward()
          },
        )
      }
      ActionSheetRow(
        icon = Icons.Filled.Share,
        label = "Share to WhatsApp, Messages & Apps",
        testTag = "action_sheet_share",
        onClick = {
          onDismiss()
          onShare()
        },
      )
      if (hasMedia) {
        ActionSheetRow(
          icon = Icons.Filled.Download,
          label = stringResource(R.string.save_to_gallery_label),
          testTag = "action_sheet_download",
          onClick = {
            onDismiss()
            onSaveToGallery()
          },
        )
      }
      if (canInspectReceipts) {
        ActionSheetRow(
          icon = Icons.Filled.Visibility,
          label = stringResource(R.string.read_receipts_title),
          testTag = "action_sheet_receipts",
          onClick = {
            onDismiss()
            onInspectReceipts()
          },
        )
      }
      if (canDelete) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        ActionSheetRow(
          icon = Icons.Filled.DeleteOutline,
          label = stringResource(R.string.delete_message_button),
          tint = MaterialTheme.colorScheme.error,
          testTag = "action_sheet_delete",
          onClick = {
            onDismiss()
            onRequestDelete()
          },
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun ActionSheetRow(
  icon: ImageVector,
  label: String,
  tint: Color = MaterialTheme.colorScheme.onSurface,
  testTag: String,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 14.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.size(22.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
      color = tint,
      fontWeight = FontWeight.Medium,
    )
  }
}

@Composable
private fun MessagePreviewBanner(message: ChatMessage) {
  val hasVideo = message.hasVideoMedia()
  val hasImage = message.imageBase64.isNotBlank() && !hasVideo
  val hasAudio = message.audioBase64.isNotBlank()
  val thumbBase64 =
    if (hasVideo) message.videoThumbnailBase64.ifBlank { message.imageBase64 }
    else message.imageBase64

  val thumbBitmap by
    produceState<ImageBitmap?>(initialValue = null, key1 = message.id, key2 = thumbBase64) {
      value =
        if (thumbBase64.isNotBlank()) {
          ImageCodec.decodeToImageBitmap("${message.id}_sheet_thumb", thumbBase64)
        } else {
          null
        }
    }

  val videoMeta =
    if (message.videoSizeBytes > 0L) {
      "${VideoMediaCodec.formatDuration(message.videoDurationMs)} • ${VideoMediaCodec.formatFileSize(message.videoSizeBytes)}"
    } else {
      VideoMediaCodec.formatDuration(message.videoDurationMs)
    }
  val summaryLabel =
    when {
      hasVideo ->
        message.text.ifBlank {
          "Video ($videoMeta)"
        }
      hasImage -> message.text.ifBlank { "Photo" }
      hasAudio -> "Voice message (${VoiceAudioCodec.formatDuration(message.audioDurationMs)})"
      else -> message.text
    }

  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (thumbBitmap != null) {
        Image(
          bitmap = thumbBitmap!!,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
        )
      } else if (hasVideo || hasImage || hasAudio) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector =
                when {
                  hasVideo -> Icons.Filled.Videocam
                  hasImage -> Icons.Filled.Photo
                  else -> Icons.Filled.Mic
                },
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = message.senderName.ifBlank { "School Chat" },
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = summaryLabel,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
