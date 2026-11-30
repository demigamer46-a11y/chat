package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.SchoolAdmin
import com.example.data.model.SchoolClass
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.notifications.SchoolNotificationHelper
import com.example.ui.components.AdminPermissionsDialog
import com.example.ui.components.InitialsAvatar
import com.example.ui.components.NotificationPermissionBanner
import com.example.ui.components.RoleBadge
import com.example.ui.components.SchoolChatBrandBadge
import com.example.ui.components.SuperAdminControlCenterDialog
import com.example.ui.components.WhatsAppClassChatRow
import com.example.ui.components.WhatsAppUnreadBadge
import com.example.ui.components.buildAdminPermissionSummary
import com.example.ui.components.formatShortTime
import com.example.ui.components.resolveClassLatestDisplay
import com.example.ui.theme.WhatsAppGreen
import com.example.viewmodel.SchoolChatViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminHomeScreen(
  viewModel: SchoolChatViewModel,
  onOpenClassDetail: (String) -> Unit,
  onOpenClassChat: (String) -> Unit,
  onLogoutPortal: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val adminsState by viewModel.adminsState.collectAsStateWithLifecycle()
  val allStudentsState by viewModel.allStudentsState.collectAsStateWithLifecycle()
  val classesState by viewModel.classesState.collectAsStateWithLifecycle()
  val unreadCounts by viewModel.unreadCountsByClass.collectAsStateWithLifecycle()
  val latestMessages by viewModel.latestMessagesByClass.collectAsStateWithLifecycle()
  val totalUnread by viewModel.totalUnreadCount.collectAsStateWithLifecycle()
  val permissions by viewModel.permissionsState.collectAsStateWithLifecycle()
  val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
  val controlCenterError by viewModel.controlCenterError.collectAsStateWithLifecycle()
  val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()

  var hasNotificationPermission by remember {
    mutableStateOf(SchoolNotificationHelper.hasNotificationPermission(context))
  }
  var hasRequestedPermissionOnce by rememberSaveable { mutableStateOf(false) }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      hasNotificationPermission = granted
      hasRequestedPermissionOnce = true
      if (granted) {
        viewModel.onNotificationPermissionGranted()
      }
    }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        val grantedNow = SchoolNotificationHelper.hasNotificationPermission(context)
        if (grantedNow && !hasNotificationPermission) {
          viewModel.onNotificationPermissionGranted()
        }
        hasNotificationPermission = grantedNow
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      !SchoolNotificationHelper.hasNotificationPermission(context) &&
      !hasRequestedPermissionOnce
    ) {
      hasRequestedPermissionOnce = true
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  val snackbarHostState = remember { SnackbarHostState() }
  var selectedTab by remember { mutableIntStateOf(0) } // 0: Admins, 1: Classes, 2: Chats
  var showAddAdminDialog by remember { mutableStateOf(false) }
  var showAddClassDialog by remember { mutableStateOf(false) }
  var showControlCenterDialog by remember { mutableStateOf(false) }
  var adminForPermissions by remember { mutableStateOf<SchoolAdmin?>(null) }
  var classToDelete by remember { mutableStateOf<SchoolClass?>(null) }

  LaunchedEffect(actionMessage) {
    val msg = actionMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearActionMessage()
    }
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
              Modifier.clip(RoundedCornerShape(12.dp))
                .clickable { showControlCenterDialog = true }
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .testTag("super_admin_logo_menu_trigger"),
          ) {
            SchoolChatBrandBadge(size = 38.dp)
            Column {
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
              )
              Text(
                text = stringResource(R.string.tap_logo_for_controls),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
              )
            }
          }
        },
        actions = {
          if (totalUnread > 0) {
            Surface(
              color = WhatsAppGreen,
              shape = RoundedCornerShape(999.dp),
              modifier =
                Modifier.padding(end = 6.dp)
                  .clip(RoundedCornerShape(999.dp))
                  .clickable { selectedTab = 2 }
                  .testTag("super_admin_unread_summary_chip"),
            ) {
              Text(
                text = if (totalUnread == 1) "1 new" else "$totalUnread new",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          if (!permissions.chatEnabled) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(999.dp),
              modifier =
                Modifier.padding(end = 6.dp)
                  .clip(RoundedCornerShape(999.dp))
                  .clickable { showControlCenterDialog = true }
                  .testTag("super_admin_chat_off_chip"),
            ) {
              Text(
                text = "Chat Off",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          RoleBadge(role = UserRole.SUPER_ADMIN, modifier = Modifier.padding(end = 12.dp))
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      )
    },
    bottomBar = {
      NavigationBar {
        NavigationBarItem(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          icon = { Icon(Icons.Filled.AdminPanelSettings, contentDescription = null) },
          label = { Text(stringResource(R.string.tab_admins)) },
          modifier = Modifier.testTag("tab_admins"),
        )
        NavigationBarItem(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          icon = { Icon(Icons.Filled.School, contentDescription = null) },
          label = { Text(stringResource(R.string.tab_classes)) },
          modifier = Modifier.testTag("tab_classes"),
        )
        NavigationBarItem(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          icon = {
            BadgedBox(
              badge = {
                if (totalUnread > 0) {
                  Badge(
                    containerColor = WhatsAppGreen,
                    contentColor = Color.White,
                  ) {
                    Text(if (totalUnread > 99) "99+" else "$totalUnread")
                  }
                }
              },
            ) {
              Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null)
            }
          },
          label = { Text(stringResource(R.string.tab_chats)) },
          modifier = Modifier.testTag("tab_chats"),
        )
      }
    },
    floatingActionButton = {
      if (selectedTab == 0) {
        ExtendedFloatingActionButton(
          onClick = { showAddAdminDialog = true },
          icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
          text = { Text(stringResource(R.string.add_admin)) },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.testTag("fab_add_admin"),
        )
      } else if (selectedTab == 1) {
        ExtendedFloatingActionButton(
          onClick = { showAddClassDialog = true },
          icon = { Icon(Icons.Filled.Add, contentDescription = null) },
          text = { Text(stringResource(R.string.add_class)) },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.testTag("fab_add_class"),
        )
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
        NotificationPermissionBanner(
          onEnableClick = {
            if (hasRequestedPermissionOnce) {
              val settingsIntent =
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                  putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
              runCatching { context.startActivity(settingsIntent) }
                .onFailure {
                  notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
              notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          },
        )
      }
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when (selectedTab) {
          0 ->
            AdminsTabContent(
              adminsState = adminsState,
              classesState = classesState,
              unreadCounts = unreadCounts,
              latestMessages = latestMessages,
              onOpenClassChat = onOpenClassChat,
              onOpenChatsTab = { selectedTab = 2 },
              onToggle = viewModel::toggleAdminActive,
              onOpenPermissions = { adminForPermissions = it },
              onDelete = viewModel::deleteAdmin,
            )
          1 ->
            ClassesManagementList(
              classesState = classesState,
              unreadCounts = unreadCounts,
              latestMessages = latestMessages,
              onOpenClassDetail = onOpenClassDetail,
              onOpenClassChat = onOpenClassChat,
              onDeleteClass = { classToDelete = it },
              onMoveClassUp = { viewModel.moveClassOrder(it, moveUp = true) },
              onMoveClassDown = { viewModel.moveClassOrder(it, moveUp = false) },
            )
          else ->
            ClassesChatList(
              classesState = classesState,
              unreadCounts = unreadCounts,
              latestMessages = latestMessages,
              onOpenClassChat = onOpenClassChat,
            )
        }
      }
    }
  }

  if (showAddAdminDialog) {
    AddAdminDialog(
      isSaving = isMutating,
      onDismiss = { showAddAdminDialog = false },
      onSave = { name, email, phone, password ->
        viewModel.addAdmin(name, email, phone, password) { success ->
          if (success) showAddAdminDialog = false
        }
      },
    )
  }

  if (showAddClassDialog) {
    CreateClassDialog(
      isSaving = isMutating,
      onDismiss = { showAddClassDialog = false },
      onSave = { name, section, description, keepOpen, onSavedReset ->
        viewModel.createClass(name, section, description) { success ->
          if (success) {
            if (keepOpen) {
              onSavedReset()
            } else {
              showAddClassDialog = false
            }
          }
        }
      },
    )
  }

  val pendingDeleteClass = classToDelete
  if (pendingDeleteClass != null) {
    AlertDialog(
      onDismissRequest = { if (!isMutating) classToDelete = null },
      icon = {
        Icon(
          imageVector = Icons.Filled.DeleteOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
        )
      },
      title = { Text(stringResource(R.string.delete_class_title)) },
      text = {
        val countNote =
          if (pendingDeleteClass.studentCount > 0) {
            "Its ${pendingDeleteClass.studentCount} enrolled student(s) and all chat messages in this class will also be permanently deleted."
          } else {
            "All chat messages in this class will also be permanently deleted."
          }
        Text(
          text = "Delete \"${pendingDeleteClass.name}\"? $countNote",
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteClass(pendingDeleteClass) { success ->
              if (success) classToDelete = null
            }
          },
          enabled = !isMutating,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("confirm_delete_class_button"),
        ) {
          Text(stringResource(R.string.delete_class_action))
        }
      },
      dismissButton = {
        TextButton(onClick = { classToDelete = null }, enabled = !isMutating) {
          Text(stringResource(R.string.cancel_button))
        }
      },
    )
  }
  if (showControlCenterDialog) {
    val adminsList = (adminsState as? UiState.Success)?.data.orEmpty()
    val studentsList = (allStudentsState as? UiState.Success)?.data.orEmpty()
    SuperAdminControlCenterDialog(
      permissions = permissions,
      admins = adminsList,
      students = studentsList,
      isSaving = isMutating,
      controlError = controlCenterError,
      onDismissError = viewModel::clearControlCenterError,
      onUpdatePermissionsTransform = { transform ->
        viewModel.updateSchoolPermissionsTransform(transform = transform)
      },
      onManageAdmin = { admin ->
        showControlCenterDialog = false
        adminForPermissions = admin
      },
      onUpdateStudentPermissions = { stu, canMsg, canVoice ->
        viewModel.updateStudentPermissions(stu, canMsg, canVoice)
      },
      onLogout = {
        viewModel.logoutPortal()
        onLogoutPortal()
      },
      onDismiss = {
        viewModel.clearControlCenterError()
        showControlCenterDialog = false
      },
    )
  }

  val targetAdminPerm = adminForPermissions
  if (targetAdminPerm != null) {
    AdminPermissionsDialog(
      admin = targetAdminPerm,
      isSaving = isMutating,
      onDismiss = { if (!isMutating) adminForPermissions = null },
      onSave = { canSendMsg, canUseMic, canSendMedia, canManageStu ->
        viewModel.updateAdminPermissions(
          admin = targetAdminPerm,
          canSendMessages = canSendMsg,
          canUseMic = canUseMic,
          canSendMedia = canSendMedia,
          canManageStudents = canManageStu,
        ) { success ->
          if (success) adminForPermissions = null
        }
      },
    )
  }
}

@Composable
private fun AdminsTabContent(
  adminsState: UiState<List<SchoolAdmin>>,
  classesState: UiState<List<SchoolClass>>,
  unreadCounts: Map<String, Int>,
  latestMessages: Map<String, ChatMessage>,
  onOpenClassChat: (String) -> Unit,
  onOpenChatsTab: () -> Unit,
  onToggle: (SchoolAdmin) -> Unit,
  onOpenPermissions: (SchoolAdmin) -> Unit,
  onDelete: (String) -> Unit,
) {
  when (adminsState) {
    UiState.Loading ->
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    is UiState.Error ->
      Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text = adminsState.message, color = MaterialTheme.colorScheme.error)
      }
    is UiState.Success -> {
      val admins = adminsState.data
      val classesList = (classesState as? UiState.Success)?.data.orEmpty()
      val hasMessageSummary =
        unreadCounts.any { it.value > 0 } ||
          classesList.any { cls ->
            latestMessages[cls.id] != null || cls.lastMessageText.isNotBlank()
          }
      if (admins.isEmpty() && !hasMessageSummary) {
        Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.AdminPanelSettings,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(56.dp),
            )
            Text(
              text = "No Admins added yet",
              style = MaterialTheme.typography.titleLarge,
            )
            Text(
              text = "Tap the + button below to add your first teacher/admin with their email address and password.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (hasMessageSummary) {
            item(key = "super_admin_home_messages_summary") {
              HomeIncomingMessagesCard(
                classesList = classesList,
                unreadCounts = unreadCounts,
                latestMessages = latestMessages,
                onOpenClassChat = onOpenClassChat,
                onOpenChatsTab = onOpenChatsTab,
              )
            }
          }
          if (admins.isEmpty()) {
            item(key = "empty_admins_notice") {
              Card(
                colors =
                  CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                  ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = "No Admins added yet",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "Tap + Add Admin below to add your first teacher or admin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
          items(admins, key = { it.id }) { admin ->
            Card(
              colors =
                CardDefaults.cardColors(
                  containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth().testTag("admin_card_${admin.id}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                InitialsAvatar(name = admin.name, size = 46.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = admin.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  if (admin.email.isNotBlank()) {
                    Text(
                      text = admin.email,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (admin.phone.isNotBlank()) {
                    Text(
                      text = admin.phone,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Text(
                    text = buildAdminPermissionSummary(admin),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                IconButton(
                  onClick = { onOpenPermissions(admin) },
                  modifier = Modifier.testTag("admin_permissions_button_${admin.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Permissions for ${admin.name}",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
                Switch(
                  checked = admin.active,
                  onCheckedChange = { onToggle(admin) },
                )
                IconButton(onClick = { onDelete(admin.id) }) {
                  Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete admin",
                    tint = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HomeIncomingMessagesCard(
  classesList: List<SchoolClass>,
  unreadCounts: Map<String, Int>,
  latestMessages: Map<String, ChatMessage>,
  onOpenClassChat: (String) -> Unit,
  onOpenChatsTab: () -> Unit,
) {
  val totalUnread = unreadCounts.values.sum()
  val highlightedClasses =
    classesList
      .filter { cls ->
        (unreadCounts[cls.id] ?: 0) > 0 ||
          latestMessages[cls.id] != null ||
          cls.lastMessageText.isNotBlank()
      }
      .sortedWith(
        compareByDescending<SchoolClass> { (unreadCounts[it.id] ?: 0) > 0 }
          .thenByDescending { cls ->
            val msgTs = latestMessages[cls.id]?.createdAt?.toDate()?.time ?: 0L
            val clsTs = cls.lastMessageAt?.toDate()?.time ?: 0L
            maxOf(msgTs, clsTs)
          }
      )
      .take(3)
  if (highlightedClasses.isEmpty()) return

  Card(
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (totalUnread > 0) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceVariant
          },
      ),
    shape = RoundedCornerShape(18.dp),
    modifier = Modifier.fillMaxWidth().testTag("super_admin_home_messages_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Chat,
            contentDescription = null,
            tint = if (totalUnread > 0) WhatsAppGreen else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = if (totalUnread > 0) "Unread Messages" else "Recent Messages",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          if (totalUnread > 0) {
            WhatsAppUnreadBadge(count = totalUnread)
          }
        }
        TextButton(onClick = onOpenChatsTab) {
          Text("All Chats")
        }
      }
      highlightedClasses.forEach { schoolClass ->
        val unreadCount = unreadCounts[schoolClass.id] ?: 0
        val hasUnread = unreadCount > 0
        val (preview, displayTimestamp) =
          resolveClassLatestDisplay(
            schoolClass = schoolClass,
            latestMessage = latestMessages[schoolClass.id],
            emptyPlaceholder = "Tap to open chat",
          )
        val timeLabel = formatShortTime(displayTimestamp)
        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable { onOpenClassChat(schoolClass.id) }
              .testTag("home_message_preview_${schoolClass.id}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            InitialsAvatar(name = schoolClass.name, size = 38.dp, isGroup = true)
            Spacer(modifier = Modifier.width(10.dp))
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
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
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                if (timeLabel.isNotBlank()) {
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (hasUnread) {
                        WhatsAppGreen
                      } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      },
                  )
                }
              }
              Text(
                text = preview,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Normal,
                color =
                  if (hasUnread) {
                    MaterialTheme.colorScheme.onSurface
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (hasUnread) {
              Spacer(modifier = Modifier.width(8.dp))
              WhatsAppUnreadBadge(count = unreadCount)
            }
          }
        }
      }
    }
  }
}

@Composable
fun ClassesChatList(
  classesState: UiState<List<SchoolClass>>,
  unreadCounts: Map<String, Int> = emptyMap(),
  latestMessages: Map<String, ChatMessage> = emptyMap(),
  onOpenClassChat: (String) -> Unit,
) {
  when (classesState) {
    UiState.Loading ->
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    is UiState.Error ->
      Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text = classesState.message, color = MaterialTheme.colorScheme.error)
      }
    is UiState.Success -> {
      val classes = classesState.data
      if (classes.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
          Text(
            text = "No classes available yet.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
          items(classes, key = { it.id }) { schoolClass ->
            WhatsAppClassChatRow(
              schoolClass = schoolClass,
              unreadCount = unreadCounts[schoolClass.id] ?: 0,
              latestMessage = latestMessages[schoolClass.id],
              onClick = { onOpenClassChat(schoolClass.id) },
            )
          }
        }
      }
    }
  }
}

@Composable
fun AddAdminDialog(
  isSaving: Boolean,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var inlineError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(stringResource(R.string.add_admin)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!inlineError.isNullOrBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = inlineError!!,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it
            inlineError = null
          },
          label = { Text(stringResource(R.string.admin_name_label)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("add_admin_name_input"),
        )
        OutlinedTextField(
          value = email,
          onValueChange = {
            email = it
            inlineError = null
          },
          label = { Text(stringResource(R.string.email_label)) },
          placeholder = { Text("admin@school.edu") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
          modifier = Modifier.fillMaxWidth().testTag("add_admin_email_input"),
        )
        OutlinedTextField(
          value = phone,
          onValueChange = { phone = it },
          label = { Text("Phone Number (Optional)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          modifier = Modifier.fillMaxWidth().testTag("add_admin_phone_input"),
        )
        OutlinedTextField(
          value = password,
          onValueChange = {
            password = it
            inlineError = null
          },
          label = { Text(stringResource(R.string.password_label)) },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth().testTag("add_admin_password_input"),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val cleanName = name.trim()
          val cleanEmail = email.trim().lowercase()
          val validationError =
            when {
              cleanName.isBlank() -> "Enter the admin's name."
              cleanEmail.length < 5 || '@' !in cleanEmail || '.' !in cleanEmail.substringAfter('@') ->
                "Enter a valid email address."
              password.length < 4 -> "Password must be at least 4 characters."
              else -> null
            }
          if (validationError != null) {
            inlineError = validationError
          } else {
            onSave(cleanName, cleanEmail, phone, password)
          }
        },
        enabled = !isSaving,
        modifier = Modifier.testTag("save_admin_button"),
      ) {
        if (isSaving) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
          Text(stringResource(R.string.save_button))
        }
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
fun CreateClassDialog(
  isSaving: Boolean,
  onDismiss: () -> Unit,
  onSave: (
    name: String,
    section: String,
    description: String,
    keepOpen: Boolean,
    onSavedReset: () -> Unit,
  ) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var section by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var inlineError by remember { mutableStateOf<String?>(null) }
  var savedBanner by remember { mutableStateOf<String?>(null) }

  val nameFocus = remember { FocusRequester() }
  val sectionFocus = remember { FocusRequester() }
  val descFocus = remember { FocusRequester() }

  LaunchedEffect(Unit) {
    nameFocus.requestFocus()
  }

  fun attemptSubmit(keepOpen: Boolean) {
    val cleanName = name.trim()
    if (cleanName.isBlank() || cleanName.length > 60) {
      inlineError = "Class name must be 1 to 60 characters."
      return
    }
    inlineError = null
    savedBanner = null
    onSave(cleanName, section.trim(), description.trim(), keepOpen) {
      savedBanner = "$cleanName added"
      name = ""
      section = ""
      description = ""
      nameFocus.requestFocus()
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(stringResource(R.string.add_class)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!savedBanner.isNullOrBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = savedBanner!!,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
        if (!inlineError.isNullOrBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = inlineError!!,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it
            inlineError = null
          },
          label = { Text(stringResource(R.string.class_name_label)) },
          placeholder = { Text("e.g., Class 4") },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(
              capitalization = KeyboardCapitalization.Words,
              imeAction = ImeAction.Next,
            ),
          keyboardActions = KeyboardActions(onNext = { sectionFocus.requestFocus() }),
          modifier = Modifier.fillMaxWidth().focusRequester(nameFocus).testTag("create_class_name_input"),
        )
        OutlinedTextField(
          value = section,
          onValueChange = { section = it },
          label = { Text(stringResource(R.string.class_section_label)) },
          placeholder = { Text("e.g., Section A") },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(
              capitalization = KeyboardCapitalization.Words,
              imeAction = ImeAction.Next,
            ),
          keyboardActions = KeyboardActions(onNext = { descFocus.requestFocus() }),
          modifier =
            Modifier.fillMaxWidth().focusRequester(sectionFocus).testTag("create_class_section_input"),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text(stringResource(R.string.class_description_label)) },
          maxLines = 2,
          keyboardOptions =
            KeyboardOptions(
              capitalization = KeyboardCapitalization.Sentences,
              imeAction = ImeAction.Done,
            ),
          keyboardActions = KeyboardActions(onDone = { if (!isSaving) attemptSubmit(keepOpen = false) }),
          modifier = Modifier.fillMaxWidth().focusRequester(descFocus).testTag("create_class_desc_input"),
        )
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(
          onClick = { attemptSubmit(keepOpen = true) },
          enabled = !isSaving,
          modifier = Modifier.testTag("save_and_next_class_button"),
        ) {
          Text("Save & Next")
        }
        Button(
          onClick = { attemptSubmit(keepOpen = false) },
          enabled = !isSaving,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("save_class_button"),
        ) {
          if (isSaving) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Text(stringResource(R.string.save_button))
          }
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isSaving) {
        Text(stringResource(R.string.cancel_button))
      }
    },
  )
}
