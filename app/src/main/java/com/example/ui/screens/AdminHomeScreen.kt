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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.SchoolClass
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.notifications.SchoolNotificationHelper
import com.example.ui.components.InitialsAvatar
import com.example.ui.components.NotificationPermissionBanner
import com.example.ui.components.RoleBadge
import com.example.ui.components.SchoolChatBrandBadge
import com.example.ui.components.WhatsAppUnreadBadge
import com.example.ui.components.formatShortTime
import com.example.ui.components.resolveClassLatestDisplay
import com.example.ui.theme.WhatsAppGreen
import com.example.viewmodel.SchoolChatViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminHomeScreen(
  viewModel: SchoolChatViewModel,
  onOpenClassDetail: (String) -> Unit,
  onOpenClassChat: (String) -> Unit,
  onLogoutPortal: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val session by viewModel.portalSession.collectAsStateWithLifecycle()
  val classesState by viewModel.classesState.collectAsStateWithLifecycle()
  val unreadCounts by viewModel.unreadCountsByClass.collectAsStateWithLifecycle()
  val latestMessages by viewModel.latestMessagesByClass.collectAsStateWithLifecycle()
  val totalUnread by viewModel.totalUnreadCount.collectAsStateWithLifecycle()
  val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
  val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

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
  // Tab 0 = Classes (Admin lands on Classes first), Tab 1 = Chats (right next to Classes)
  var selectedTab by remember { mutableIntStateOf(0) }
  var showLogoMenu by remember { mutableStateOf(false) }
  var showAddClassDialog by remember { mutableStateOf(false) }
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
          Box {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier =
                Modifier.clip(RoundedCornerShape(12.dp))
                  .clickable { showLogoMenu = true }
                  .padding(horizontal = 4.dp, vertical = 4.dp)
                  .testTag("admin_logo_menu_trigger"),
            ) {
              SchoolChatBrandBadge(size = 38.dp)
              Column {
                Text(
                  text = stringResource(R.string.app_name),
                  style = MaterialTheme.typography.titleLarge,
                )
                Text(
                  text = session?.displayName ?: "Admin",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                )
              }
            }

            DropdownMenu(
              expanded = showLogoMenu,
              onDismissRequest = { showLogoMenu = false },
            ) {
              Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                  text = session?.displayName ?: "Admin",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                val idText = session?.identifier.orEmpty()
                if (idText.isNotBlank()) {
                  Text(
                    text = idText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              HorizontalDivider()
              DropdownMenuItem(
                text = {
                  Text(
                    text = stringResource(R.string.logout_action),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium,
                  )
                },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = stringResource(R.string.logout_action),
                    tint = MaterialTheme.colorScheme.error,
                  )
                },
                onClick = {
                  showLogoMenu = false
                  viewModel.logoutPortal()
                  onLogoutPortal()
                },
                modifier = Modifier.testTag("admin_logout_button"),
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
                  .clickable { selectedTab = 1 }
                  .testTag("admin_unread_summary_chip"),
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
          RoleBadge(role = UserRole.ADMIN, modifier = Modifier.padding(end = 12.dp))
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
          icon = { Icon(Icons.Filled.School, contentDescription = null) },
          label = { Text(stringResource(R.string.tab_classes)) },
          modifier = Modifier.testTag("admin_tab_classes"),
        )
        NavigationBarItem(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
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
          modifier = Modifier.testTag("admin_tab_chats"),
        )
      }
    },
    floatingActionButton = {
      if (selectedTab == 0) {
        ExtendedFloatingActionButton(
          onClick = { showAddClassDialog = true },
          icon = { Icon(Icons.Filled.Add, contentDescription = null) },
          text = { Text(stringResource(R.string.add_class)) },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.testTag("admin_fab_add_class"),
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
        if (selectedTab == 0) {
          ClassesManagementList(
            classesState = classesState,
            unreadCounts = unreadCounts,
            latestMessages = latestMessages,
            onOpenClassDetail = onOpenClassDetail,
            onOpenClassChat = onOpenClassChat,
            onDeleteClass = { classToDelete = it },
          )
        } else {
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
          modifier = Modifier.testTag("admin_confirm_delete_class_button"),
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
}

@Composable
fun ClassesManagementList(
  classesState: UiState<List<SchoolClass>>,
  unreadCounts: Map<String, Int> = emptyMap(),
  latestMessages: Map<String, ChatMessage> = emptyMap(),
  onOpenClassDetail: (String) -> Unit,
  onOpenClassChat: (String) -> Unit,
  onDeleteClass: ((SchoolClass) -> Unit)? = null,
  onMoveClassUp: ((SchoolClass) -> Unit)? = null,
  onMoveClassDown: ((SchoolClass) -> Unit)? = null,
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
      val regularClasses = classes.filter { it.id != SchoolClass.ALL_CLASSES_ID }
      if (classes.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.School,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(56.dp),
            )
            Text(text = "No classes yet", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "Classes added by the Super Admin will appear here.",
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
          itemsIndexed(classes, key = { _, item -> item.id }) { _, schoolClass ->
            val isAllClasses = schoolClass.id == SchoolClass.ALL_CLASSES_ID
            val regularIndex = regularClasses.indexOfFirst { it.id == schoolClass.id }
            val canDelete = onDeleteClass != null && !isAllClasses
            val canReorder = onMoveClassUp != null && onMoveClassDown != null && !isAllClasses
            val canMoveUp = canReorder && regularIndex > 0
            val canMoveDown = canReorder && regularIndex in 0 until regularClasses.lastIndex
            val unreadCount = unreadCounts[schoolClass.id] ?: 0
            val hasUnread = unreadCount > 0
            val (latestPreview, latestTimestamp) =
              resolveClassLatestDisplay(
                schoolClass = schoolClass,
                latestMessage = latestMessages[schoolClass.id],
                emptyPlaceholder = "No messages yet",
              )
            val latestTime = formatShortTime(latestTimestamp)
            Card(
              colors =
                CardDefaults.cardColors(
                  containerColor =
                    if (isAllClasses) {
                      MaterialTheme.colorScheme.secondaryContainer
                    } else {
                      MaterialTheme.colorScheme.surfaceVariant
                    },
                ),
              shape = RoundedCornerShape(18.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    if (isAllClasses) {
                      onOpenClassChat(schoolClass.id)
                    } else {
                      onOpenClassDetail(schoolClass.id)
                    }
                  }
                  .testTag("class_card_${schoolClass.id}"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  InitialsAvatar(name = schoolClass.name, size = 48.dp, isGroup = true)
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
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
                      if (latestTime.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                          text = latestTime,
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Normal,
                          color =
                            if (hasUnread) {
                              WhatsAppGreen
                            } else {
                              MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                      }
                    }
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Icon(
                        imageVector = if (isAllClasses) Icons.Filled.Campaign else Icons.Filled.People,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                      )
                      Text(
                        text =
                          if (isAllClasses) {
                            "Managed by School Admin"
                          } else {
                            "${schoolClass.studentCount} students"
                          },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  if (hasUnread) {
                    Spacer(modifier = Modifier.width(8.dp))
                    WhatsAppUnreadBadge(
                      count = unreadCount,
                      modifier = Modifier.testTag("class_card_unread_badge_${schoolClass.id}"),
                    )
                  }
                  if (canDelete && !canReorder) {
                    IconButton(
                      onClick = { onDeleteClass(schoolClass) },
                      modifier = Modifier.testTag("delete_class_button_${schoolClass.id}"),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete ${schoolClass.name}",
                        tint = MaterialTheme.colorScheme.error,
                      )
                    }
                  }
                }
                Surface(
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                  shape = RoundedCornerShape(12.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(12.dp))
                      .clickable { onOpenClassChat(schoolClass.id) }
                      .testTag("class_card_latest_msg_${schoolClass.id}"),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.Chat,
                      contentDescription = null,
                      tint =
                        if (hasUnread) {
                          WhatsAppGreen
                        } else {
                          MaterialTheme.colorScheme.primary
                        },
                      modifier = Modifier.size(16.dp),
                    )
                    Text(
                      text = latestPreview,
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
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  if (!isAllClasses) {
                    OutlinedButton(
                      onClick = { onOpenClassDetail(schoolClass.id) },
                      shape = RoundedCornerShape(12.dp),
                      modifier =
                        Modifier.weight(1f)
                          .height(44.dp)
                          .testTag("add_student_shortcut_${schoolClass.id}"),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.GroupAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(stringResource(R.string.manage_students))
                    }
                  }
                  FilledTonalButton(
                    onClick = { onOpenClassChat(schoolClass.id) },
                    shape = RoundedCornerShape(12.dp),
                    modifier =
                      Modifier.weight(1f)
                        .height(44.dp)
                        .testTag("class_chat_button_${schoolClass.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.Chat,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.open_chat))
                    if (hasUnread) {
                      Spacer(modifier = Modifier.width(6.dp))
                      WhatsAppUnreadBadge(count = unreadCount)
                    }
                  }
                }
                if (canReorder) {
                  HorizontalDivider(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f),
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = if (regularIndex >= 0) "Priority #${regularIndex + 1}" else "",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primary,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.weight(1f),
                    )
                    if (canReorder) {
                      IconButton(
                        onClick = { onMoveClassUp(schoolClass) },
                        enabled = canMoveUp,
                        modifier = Modifier.testTag("move_up_class_${schoolClass.id}"),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.ArrowUpward,
                          contentDescription = "Move ${schoolClass.name} up",
                        )
                      }
                      IconButton(
                        onClick = { onMoveClassDown(schoolClass) },
                        enabled = canMoveDown,
                        modifier = Modifier.testTag("move_down_class_${schoolClass.id}"),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.ArrowDownward,
                          contentDescription = "Move ${schoolClass.name} down",
                        )
                      }
                    }
                    if (canDelete) {
                      IconButton(
                        onClick = { onDeleteClass(schoolClass) },
                        modifier = Modifier.testTag("delete_class_button_${schoolClass.id}"),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.DeleteOutline,
                          contentDescription = "Delete ${schoolClass.name}",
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
    }
  }
}
