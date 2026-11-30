package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.SchoolClass
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.notifications.SchoolNotificationHelper
import com.example.ui.components.NotificationPermissionBanner
import com.example.ui.components.RoleBadge
import com.example.ui.components.SchoolChatBrandBadge
import com.example.ui.components.WhatsAppClassChatRow
import com.example.ui.theme.WhatsAppGreen
import com.example.viewmodel.SchoolChatViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentHomeScreen(
  viewModel: SchoolChatViewModel,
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

  var hasNotificationPermission by remember {
    mutableStateOf(SchoolNotificationHelper.hasNotificationPermission(context))
  }
  var hasRequestedPermissionOnce by rememberSaveable { mutableStateOf(false) }
  var showLogoMenu by remember { mutableStateOf(false) }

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

  Scaffold(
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
                  .testTag("student_logo_menu_trigger"),
            ) {
              SchoolChatBrandBadge(size = 38.dp)
              Column {
                Text(
                  text = stringResource(R.string.app_name),
                  style = MaterialTheme.typography.titleLarge,
                )
                Text(
                  text = session?.displayName ?: "Student",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            DropdownMenu(
              expanded = showLogoMenu,
              onDismissRequest = { showLogoMenu = false },
            ) {
              Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                  text = session?.displayName ?: "Student",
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
                modifier = Modifier.testTag("student_logout_button"),
              )
            }
          }
        },
        actions = {
          if (totalUnread > 0) {
            Surface(
              color = WhatsAppGreen,
              shape = RoundedCornerShape(999.dp),
              modifier = Modifier.padding(end = 6.dp).testTag("student_unread_summary_chip"),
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
          RoleBadge(role = UserRole.STUDENT, modifier = Modifier.padding(end = 12.dp))
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      )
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
        when (val state = classesState) {
          UiState.Loading ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator()
            }
          is UiState.Error ->
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
              Text(text = state.message, color = MaterialTheme.colorScheme.error)
            }
          is UiState.Success -> {
            val currentSession = session
            val enrolledIds = currentSession?.enrolledClassIds.orEmpty()
            val myClasses = state.data.filter { it.id in enrolledIds }
            if (myClasses.isEmpty()) {
              Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Image(
                    painter = painterResource(id = R.drawable.img_empty_chat),
                    contentDescription = "No class groups yet",
                    modifier = Modifier.height(170.dp).clip(RoundedCornerShape(18.dp)),
                    contentScale = ContentScale.Crop,
                  )
                  Text(
                    text = "No class groups assigned",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                  )
                  Text(
                    text = "Ask your class Admin to add your email address to a class.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            } else {
              LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(myClasses, key = { it.id }) { schoolClass ->
                  val names =
                    if (schoolClass.id == SchoolClass.ALL_CLASSES_ID) {
                      emptyList()
                    } else {
                      currentSession?.studentNamesForClass(schoolClass.id).orEmpty()
                    }
                  val namesLabel =
                    when {
                      names.isEmpty() -> null
                      names.size == 1 -> "Student: ${names.first()}"
                      else -> "Students: ${names.joinToString(", ")}"
                    }
                  WhatsAppClassChatRow(
                    schoolClass = schoolClass,
                    enrolledNamesLabel = namesLabel,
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
    }
  }
}

