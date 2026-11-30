package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.SchoolAdmin
import com.example.data.model.SchoolPermissions
import com.example.data.model.StudentMember

@Composable
fun SuperAdminControlCenterDialog(
  permissions: SchoolPermissions,
  admins: List<SchoolAdmin>,
  students: List<StudentMember>,
  isSaving: Boolean,
  controlError: String? = null,
  onDismissError: () -> Unit = {},
  onUpdatePermissionsTransform: ((SchoolPermissions) -> SchoolPermissions) -> Unit,
  onManageAdmin: (SchoolAdmin) -> Unit,
  onUpdateStudentPermissions: (StudentMember, Boolean, Boolean) -> Unit,
  onLogout: () -> Unit,
  onDismiss: () -> Unit,
) {
  var showIndividualAdmins by remember { mutableStateOf(false) }
  var showIndividualStudents by remember { mutableStateOf(false) }
  var devContactDraft by remember(permissions.developerContact) {
    mutableStateOf(permissions.developerContact.ifBlank { SchoolPermissions.DEFAULT_DEVELOPER_CONTACT })
  }
  var disabledReasonDraft by remember(permissions.chatDisabledReason) {
    mutableStateOf(permissions.chatDisabledReason)
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      modifier =
        Modifier.fillMaxWidth(0.94f)
          .widthIn(max = 560.dp)
          .fillMaxHeight(0.88f)
          .testTag("super_admin_controls_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          SchoolChatBrandBadge(size = 42.dp)
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.super_admin_controls_title),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = stringResource(R.string.super_admin_controls_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("close_controls_dialog"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close controls")
          }
        }
        if (isSaving) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else {
          HorizontalDivider()
        }

        // Scrollable controls body
        Column(
          modifier =
            Modifier.weight(1f)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 18.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          if (!controlError.isNullOrBlank()) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("controls_error_banner"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.WarningAmber,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = controlError,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = onDismissError,
                  modifier = Modifier.size(32.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss error",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
          }

          // Section 1: Master Global Chat Lock
          ControlSectionCard(
            title = "Master Chat Control",
            icon = Icons.Filled.Lock,
            containerColor =
              if (permissions.chatEnabled) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
              } else {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
              },
          ) {
            PermissionToggleRow(
              title = "Enable Class Chat",
              subtitle =
                if (permissions.chatEnabled) {
                  "Chat is ON. Permissions below govern who can send messages."
                } else {
                  "Chat is OFF for Admin, Super Admin & Students."
                },
              checked = permissions.chatEnabled,
              enabled = true,
              testTag = "toggle_global_chat",
              onCheckedChange = { enabled ->
                onUpdatePermissionsTransform { it.copy(chatEnabled = enabled) }
              },
            )
            if (!permissions.chatEnabled) {
              Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "Chat locked: Neither Admins nor Super Admin can message. Users see Contact Developer to reset.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                  )
                }
              }
            }
            OutlinedTextField(
              value = devContactDraft,
              onValueChange = { devContactDraft = it },
              label = { Text("Developer Support Contact") },
              placeholder = { Text(SchoolPermissions.DEFAULT_DEVELOPER_CONTACT) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("developer_contact_input"),
            )
            OutlinedTextField(
              value = disabledReasonDraft,
              onValueChange = { disabledReasonDraft = it },
              label = { Text("Technical Issue / Notice Note (Optional)") },
              placeholder = { Text("e.g. Scheduled maintenance — contact developer to reset") },
              maxLines = 2,
              modifier = Modifier.fillMaxWidth().testTag("disabled_reason_input"),
            )
            val hasSupportChanges =
              devContactDraft.trim() != permissions.developerContact ||
                disabledReasonDraft.trim() != permissions.chatDisabledReason
            if (hasSupportChanges) {
              FilledTonalButton(
                onClick = {
                  val cleanContact =
                    devContactDraft.trim().ifBlank { SchoolPermissions.DEFAULT_DEVELOPER_CONTACT }
                  val cleanReason = disabledReasonDraft.trim()
                  onUpdatePermissionsTransform {
                    it.copy(
                      developerContact = cleanContact,
                      chatDisabledReason = cleanReason,
                    )
                  }
                },
                enabled = !isSaving,
                modifier = Modifier.align(Alignment.End).testTag("save_developer_contact_button"),
              ) {
                Text("Save Support Details")
              }
            }
          }

          // Section 2: Super Admin Mic
          ControlSectionCard(
            title = "Super Admin Permissions",
            icon = Icons.Filled.Mic,
          ) {
            PermissionToggleRow(
              title = "Super Admin Microphone (Voice)",
              subtitle = "Allow Super Admin to hold mic and send voice messages",
              checked = permissions.superAdminMicEnabled,
              enabled = true,
              testTag = "toggle_super_admin_mic",
              onCheckedChange = { enabled ->
                onUpdatePermissionsTransform { it.copy(superAdminMicEnabled = enabled) }
              },
            )
          }

          // Section 3: Admin Permissions
          ControlSectionCard(
            title = "Admin Permissions",
            icon = Icons.Filled.AdminPanelSettings,
          ) {
            PermissionToggleRow(
              title = "Admins Can Send Messages",
              subtitle =
                if (permissions.adminCanSendMessages) {
                  "Allow Admins to send messages in class chats"
                } else {
                  "Paused: Admins cannot send text, voice, or media"
                },
              checked = permissions.adminCanSendMessages,
              enabled = true,
              testTag = "toggle_admin_send_messages",
              onCheckedChange = { enabled ->
                onUpdatePermissionsTransform { it.copy(adminCanSendMessages = enabled) }
              },
            )
            PermissionToggleRow(
              title = "Admins Can Use Microphone",
              subtitle =
                if (permissions.adminCanSendMessages) {
                  "Allow Admins to record and send voice notes"
                } else {
                  "Turn ON 'Admins Can Send Messages' first"
                },
              checked = permissions.adminCanSendMessages && permissions.adminMicEnabled,
              enabled = permissions.adminCanSendMessages,
              testTag = "toggle_admin_mic",
              onCheckedChange = { enabled ->
                onUpdatePermissionsTransform { it.copy(adminMicEnabled = enabled) }
              },
            )
            PermissionToggleRow(
              title = "Admins Can Send Photos & Videos",
              subtitle =
                if (permissions.adminCanSendMessages) {
                  "Allow Admins to use camera and gallery attachments"
                } else {
                  "Turn ON 'Admins Can Send Messages' first"
                },
              checked = permissions.adminCanSendMessages && permissions.adminMediaEnabled,
              enabled = permissions.adminCanSendMessages,
              testTag = "toggle_admin_media",
              onCheckedChange = { enabled ->
                onUpdatePermissionsTransform { it.copy(adminMediaEnabled = enabled) }
              },
            )
            PermissionToggleRow(
              title = "Admins Can Manage Students",
              subtitle = "Allow Admins to add, edit, or remove students",
              checked = permissions.adminCanManageStudents,
              enabled = true,
              testTag = "toggle_admin_manage_students",
              onCheckedChange = { enabled ->
                onUpdatePermissionsTransform { it.copy(adminCanManageStudents = enabled) }
              },
            )
            if (admins.isNotEmpty()) {
              FilledTonalButton(
                onClick = { showIndividualAdmins = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_individual_admins_button"),
              ) {
                Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Per-Admin Controls (${admins.size})")
              }
            }
          }

          // Section 4: Student Chat & Individual Voice/Message Controls
          ControlSectionCard(
            title = "Student Messaging & Voice Controls",
            icon = Icons.Filled.Groups,
          ) {
            PermissionToggleRow(
              title = "Students Can Send Messages",
              subtitle =
                if (permissions.studentsCanChat) {
                  "ON: Permitted students can message Admins"
                } else {
                  "OFF: Students can only read class messages"
                },
              checked = permissions.studentsCanChat,
              enabled = true,
              testTag = "toggle_students_can_chat",
              onCheckedChange = { enabled ->
                onUpdatePermissionsTransform { it.copy(studentsCanChat = enabled) }
              },
            )
            PermissionToggleRow(
              title = "Students Can Use Microphone (Voice)",
              subtitle =
                if (permissions.studentsCanChat) {
                  "Allow students (who have voice ON) to send voice notes"
                } else {
                  "Turn ON 'Students Can Send Messages' first"
                },
              checked = permissions.studentsCanChat && permissions.studentsMicEnabled,
              enabled = permissions.studentsCanChat,
              testTag = "toggle_students_mic",
              onCheckedChange = { enabled ->
                onUpdatePermissionsTransform { it.copy(studentsMicEnabled = enabled) }
              },
            )
            PermissionToggleRow(
              title = "Students Can Send Photos & Videos",
              subtitle =
                if (permissions.studentsCanChat) {
                  "Allow permitted students to attach camera or gallery media"
                } else {
                  "Turn ON 'Students Can Send Messages' first"
                },
              checked = permissions.studentsCanChat && permissions.studentsMediaEnabled,
              enabled = permissions.studentsCanChat,
              testTag = "toggle_students_media",
              onCheckedChange = { enabled ->
                onUpdatePermissionsTransform { it.copy(studentsMediaEnabled = enabled) }
              },
            )
            FilledTonalButton(
              onClick = { showIndividualStudents = true },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_individual_students_button"),
            ) {
              Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Individual Student Controls (${students.size})")
            }
          }
        }

        HorizontalDivider()
        // Footer Actions: Logout + Done
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = {
              onDismiss()
              onLogout()
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.height(48.dp).testTag("super_admin_logout_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Logout,
              contentDescription = stringResource(R.string.logout_action),
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.logout_action))
          }

          Button(
            onClick = onDismiss,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.height(48.dp).testTag("controls_done_button"),
          ) {
            Text("Done")
          }
        }
      }
    }
  }

  if (showIndividualAdmins) {
    IndividualAdminsPickerDialog(
      admins = admins,
      onSelectAdmin = { admin ->
        showIndividualAdmins = false
        onManageAdmin(admin)
      },
      onDismiss = { showIndividualAdmins = false },
    )
  }

  if (showIndividualStudents) {
    IndividualStudentsPermissionsDialog(
      students = students,
      globalStudentsCanChat = permissions.studentsCanChat,
      controlError = controlError,
      onDismissError = onDismissError,
      onEnableGlobalStudentChat = {
        onUpdatePermissionsTransform { it.copy(studentsCanChat = true) }
      },
      onToggleStudentPermissions = onUpdateStudentPermissions,
      onDismiss = { showIndividualStudents = false },
    )
  }
}

@Composable
private fun ControlSectionCard(
  title: String,
  icon: ImageVector,
  containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
  content: @Composable () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = containerColor),
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }
      content()
    }
  }
}

@Composable
private fun PermissionToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  enabled: Boolean = true,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(enabled = enabled) { onCheckedChange(!checked) }
        .padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      enabled = enabled,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun IndividualAdminsPickerDialog(
  admins: List<SchoolAdmin>,
  onSelectAdmin: (SchoolAdmin) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Per-Admin Permissions") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().height(280.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Select an Admin to customize their chat, mic, media, and student management permissions.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          items(admins, key = { it.id }) { admin ->
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(12.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { onSelectAdmin(admin) }
                  .testTag("pick_admin_perm_${admin.id}"),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                InitialsAvatar(name = admin.name, size = 38.dp)
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = admin.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = buildAdminPermissionSummary(admin),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.cancel_button))
      }
    },
  )
}

@Composable
fun AdminPermissionsDialog(
  admin: SchoolAdmin,
  isSaving: Boolean,
  onDismiss: () -> Unit,
  onSave: (
    canSendMessages: Boolean,
    canUseMic: Boolean,
    canSendMedia: Boolean,
    canManageStudents: Boolean,
  ) -> Unit,
) {
  var canSendMessages by remember(admin.id, admin.canSendMessages) {
    mutableStateOf(admin.canSendMessages)
  }
  var canUseMic by remember(admin.id, admin.canUseMic) {
    mutableStateOf(admin.canUseMic)
  }
  var canSendMedia by remember(admin.id, admin.canSendMedia) {
    mutableStateOf(admin.canSendMedia)
  }
  var canManageStudents by remember(admin.id, admin.canManageStudents) {
    mutableStateOf(admin.canManageStudents)
  }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    icon = {
      Icon(
        imageVector = Icons.Filled.AdminPanelSettings,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Column {
        Text(stringResource(R.string.admin_permissions_title))
        Text(
          text = admin.name,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PermissionToggleRow(
          title = "Send Messages",
          subtitle = "Allow this Admin to post messages in classes",
          checked = canSendMessages,
          enabled = !isSaving,
          testTag = "admin_perm_send_messages",
          onCheckedChange = { canSendMessages = it },
        )
        PermissionToggleRow(
          title = "Use Microphone (Voice)",
          subtitle = "Allow recording & sending voice messages",
          checked = canSendMessages && canUseMic,
          enabled = !isSaving && canSendMessages,
          testTag = "admin_perm_use_mic",
          onCheckedChange = { canUseMic = it },
        )
        PermissionToggleRow(
          title = "Send Photos & Videos",
          subtitle = "Allow camera & gallery uploads",
          checked = canSendMessages && canSendMedia,
          enabled = !isSaving && canSendMessages,
          testTag = "admin_perm_send_media",
          onCheckedChange = { canSendMedia = it },
        )
        PermissionToggleRow(
          title = "Manage Students",
          subtitle = "Allow adding, editing, and removing students",
          checked = canManageStudents,
          enabled = !isSaving,
          testTag = "admin_perm_manage_students",
          onCheckedChange = { canManageStudents = it },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(canSendMessages, canUseMic, canSendMedia, canManageStudents) },
        enabled = !isSaving,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag("save_admin_permissions_button"),
      ) {
        Text(stringResource(R.string.save_button))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isSaving) {
        Text(stringResource(R.string.cancel_button))
      }
    },
  )
}

@Composable
fun StudentPermissionsDialog(
  student: StudentMember,
  globalStudentsCanChat: Boolean,
  isSaving: Boolean,
  onEnableGlobalStudentChat: () -> Unit,
  onDismiss: () -> Unit,
  onSave: (canSendMessages: Boolean, canSendVoice: Boolean) -> Unit,
) {
  var canSendMessages by remember(student.id, student.canSendMessages) {
    mutableStateOf(student.canSendMessages)
  }
  var canSendVoice by remember(student.id, student.canSendVoice) {
    mutableStateOf(student.canSendVoice)
  }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    icon = {
      Icon(
        imageVector = Icons.Filled.ChatBubbleOutline,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Column {
        Text(stringResource(R.string.student_permissions_title))
        Text(
          text = listOf(student.name, student.className).filter { it.isNotBlank() }.joinToString(" • "),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!globalStudentsCanChat) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "Global Student Chat is currently OFF. Turn it ON so students with message access can reply.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
              TextButton(
                onClick = onEnableGlobalStudentChat,
                modifier = Modifier.align(Alignment.End),
              ) {
                Text("Enable Student Chat Now")
              }
            }
          }
        }
        PermissionToggleRow(
          title = "Allow Sending Messages",
          subtitle = "Permit ${student.name} to message Admins in class chat",
          checked = canSendMessages,
          enabled = !isSaving,
          testTag = "student_perm_send_messages",
          onCheckedChange = { canSendMessages = it },
        )
        PermissionToggleRow(
          title = "Allow Voice Messages (Mic)",
          subtitle = "Permit ${student.name} to send recorded voice notes",
          checked = canSendMessages && canSendVoice,
          enabled = !isSaving && canSendMessages,
          testTag = "student_perm_send_voice",
          onCheckedChange = { canSendVoice = it },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(canSendMessages, canSendVoice) },
        enabled = !isSaving,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag("save_student_permissions_button"),
      ) {
        Text(stringResource(R.string.save_button))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isSaving) {
        Text(stringResource(R.string.cancel_button))
      }
    },
  )
}

@Composable
fun IndividualStudentsPermissionsDialog(
  students: List<StudentMember>,
  globalStudentsCanChat: Boolean,
  controlError: String? = null,
  onDismissError: () -> Unit = {},
  onEnableGlobalStudentChat: () -> Unit,
  onToggleStudentPermissions: (StudentMember, Boolean, Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  val filteredStudents =
    remember(students, searchQuery) {
      val q = searchQuery.trim().lowercase()
      if (q.isBlank()) students
      else {
        students.filter {
          it.name.lowercase().contains(q) ||
            it.className.lowercase().contains(q) ||
            it.email.lowercase().contains(q) ||
            it.phone.contains(q)
        }
      }
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      modifier =
        Modifier.fillMaxWidth(0.94f)
          .widthIn(max = 560.dp)
          .fillMaxHeight(0.84f)
          .testTag("individual_students_permissions_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.individual_student_permissions_title),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Control message & voice rights per student",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Close, contentDescription = "Close")
          }
        }
        HorizontalDivider()

        Column(
          modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (!controlError.isNullOrBlank()) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("individual_students_error_banner"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.WarningAmber,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = controlError,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismissError, modifier = Modifier.size(32.dp)) {
                  Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss error",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
          }
          if (!globalStudentsCanChat) {
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = "Student Chat master switch is OFF.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onEnableGlobalStudentChat) {
                  Text("Turn ON")
                }
              }
            }
          }

          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text("Search student by name or class") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("search_student_permissions_input"),
          )

          if (filteredStudents.isEmpty()) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(28.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = if (students.isEmpty()) "No students enrolled yet." else "No matching students.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            LazyColumn(
              modifier = Modifier.weight(1f).fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(filteredStudents, key = { it.id }) { stu ->
                Card(
                  colors =
                    CardDefaults.cardColors(
                      containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.fillMaxWidth().testTag("individual_student_perm_card_${stu.id}"),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      InitialsAvatar(name = stu.name, size = 38.dp)
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = stu.name,
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                          text =
                            listOf(stu.className, stu.email.ifBlank { stu.phone })
                              .filter { it.isNotBlank() }
                              .joinToString(" • "),
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(16.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                      ) {
                        Text("Messages", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Switch(
                          checked = stu.canSendMessages,
                          onCheckedChange = { enabled ->
                            onToggleStudentPermissions(stu, enabled, stu.canSendVoice)
                          },
                          modifier = Modifier.testTag("student_msg_switch_${stu.id}"),
                        )
                      }
                      Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                      ) {
                        Text("Voice", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Switch(
                          checked = stu.canSendMessages && stu.canSendVoice,
                          enabled = stu.canSendMessages,
                          onCheckedChange = { enabled ->
                            onToggleStudentPermissions(stu, stu.canSendMessages, enabled)
                          },
                          modifier = Modifier.testTag("student_voice_switch_${stu.id}"),
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        HorizontalDivider()
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.End,
        ) {
          Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
            Text("Done")
          }
        }
      }
    }
  }
}

@Composable
fun ContactDeveloperDialog(
  developerContact: String,
  disabledReason: String,
  isSuperAdmin: Boolean,
  onCopied: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val contact = developerContact.ifBlank { SchoolPermissions.DEFAULT_DEVELOPER_CONTACT }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Filled.Build,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text(stringResource(R.string.developer_support_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            disabledReason.ifBlank {
              "Messaging across School Chat is currently paused due to an administrative lock or technical issue reset."
            },
          style = MaterialTheme.typography.bodyMedium,
        )
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.SupportAgent,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Developer Contact",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = contact,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
            }
            IconButton(
              onClick = {
                clipboardManager.setText(AnnotatedString(contact))
                onCopied("Copied developer contact")
              },
              modifier = Modifier.size(48.dp).testTag("copy_developer_contact_button"),
            ) {
              Icon(Icons.Filled.ContentCopy, contentDescription = "Copy developer contact")
            }
          }
        }
        if (isSuperAdmin) {
          Text(
            text = "Super Admin Tip: Open Super Admin Controls from the top School Chat logo to re-enable chat anytime.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val intent =
            if ('@' in contact) {
              Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$contact")).apply {
                putExtra(Intent.EXTRA_SUBJECT, "School Chat Technical Issue / Chat Reset Request")
              }
            } else {
              Intent(Intent.ACTION_DIAL, Uri.parse("tel:$contact"))
            }
          runCatching { context.startActivity(intent) }
            .onFailure {
              clipboardManager.setText(AnnotatedString(contact))
              onCopied("Developer contact copied: $contact")
            }
          onDismiss()
        },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag("launch_contact_developer_button"),
      ) {
        Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Reach Developer")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.cancel_button))
      }
    },
  )
}

fun buildAdminPermissionSummary(admin: SchoolAdmin): String {
  val enabled = buildList {
    if (admin.canSendMessages) add("Msg")
    if (admin.canSendMessages && admin.canUseMic) add("Mic")
    if (admin.canSendMessages && admin.canSendMedia) add("Media")
    if (admin.canManageStudents) add("Students")
  }
  return if (enabled.isEmpty()) "All actions restricted" else enabled.joinToString(" • ")
}
