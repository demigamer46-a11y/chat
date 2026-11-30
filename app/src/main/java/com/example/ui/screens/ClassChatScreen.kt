package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ExternalShareTarget
import com.example.data.ImageCodec
import com.example.data.MediaShareAndSaveHelper
import com.example.data.VideoMediaCodec
import com.example.data.VoiceAudioCodec
import com.example.data.VoicePlaybackController
import com.example.data.VoicePlaybackState
import com.example.data.VoiceRecorderController
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRestrictionReason
import com.example.data.model.PermissionEvaluator
import com.example.data.model.SchoolClass
import com.example.data.model.StudentMember
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.notifications.SchoolNotificationHelper
import com.example.ui.components.ContactDeveloperDialog
import com.example.ui.components.DraftMediaSelection
import com.example.ui.components.ForwardMessageBottomSheet
import com.example.ui.components.FullScreenVideoPlayerDialog
import com.example.ui.components.InitialsAvatar
import com.example.ui.components.MediaSendPreviewDialog
import com.example.ui.components.MessageActionsBottomSheet
import com.example.ui.components.RoleBadge
import com.example.ui.components.ShareMediaBottomSheet
import com.example.ui.components.WhatsAppCameraDialog
import com.example.ui.components.formatShortTime
import com.example.ui.theme.ChatWallpaperDark
import com.example.ui.theme.ChatWallpaperLight
import com.example.ui.theme.IncomingBubbleDark
import com.example.ui.theme.IncomingBubbleLight
import com.example.ui.theme.OutgoingBubbleDark
import com.example.ui.theme.OutgoingBubbleLight
import com.example.ui.theme.WhatsAppGreen
import com.example.viewmodel.SchoolChatViewModel
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassChatScreen(
  classId: String,
  viewModel: SchoolChatViewModel,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val haptic = LocalHapticFeedback.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val scope = rememberCoroutineScope()

  val voiceRecorder = remember(context) { VoiceRecorderController(context) }
  val voicePlayback = remember(context) { VoicePlaybackController(context) }
  val playbackState by voicePlayback.state.collectAsStateWithLifecycle()

  DisposableEffect(classId) {
    viewModel.setActiveClass(classId)
    viewModel.setVisibleChatClass(classId)
    SchoolNotificationHelper.cancelClassNotifications(context, classId)
    onDispose {
      viewModel.setVisibleChatClass(null)
      viewModel.setActiveClass(null)
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      voiceRecorder.cancelRecording()
      voicePlayback.release()
    }
  }

  val session by viewModel.portalSession.collectAsStateWithLifecycle()
  val classesState by viewModel.classesState.collectAsStateWithLifecycle()
  val messagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
  val studentsState by viewModel.activeStudentsState.collectAsStateWithLifecycle()
  val allStudentsState by viewModel.allStudentsState.collectAsStateWithLifecycle()
  val adminsState by viewModel.adminsState.collectAsStateWithLifecycle()
  val permissions by viewModel.permissionsState.collectAsStateWithLifecycle()
  val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
  val uploadProgressMap by viewModel.videoUploadProgressMap.collectAsStateWithLifecycle()
  val videoUploadProgress = uploadProgressMap[classId]
  val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
  val classesData = (classesState as? UiState.Success)?.data.orEmpty()

  val schoolClass: SchoolClass? =
    classesData.firstOrNull { it.id == classId }
  val classStudents: List<StudentMember> =
    (studentsState as? UiState.Success)?.data.orEmpty()
  val adminsList = (adminsState as? UiState.Success)?.data.orEmpty()
  val allStudentsList = (allStudentsState as? UiState.Success)?.data.orEmpty()
  val capabilities =
    remember(session, classId, permissions, adminsList, allStudentsList, allStudentsState) {
      PermissionEvaluator.evaluateChat(
        session = session,
        classId = classId,
        permissions = permissions,
        admins = adminsList,
        students = allStudentsList,
        isStudentRosterReady = allStudentsState is UiState.Success,
      )
    }

  val isStudent = session?.role == UserRole.STUDENT
  val isCircular = classId == SchoolClass.ALL_CLASSES_ID
  val snackbarHostState = remember { SnackbarHostState() }
  val listState = rememberLazyListState()

  var messageDraft by remember { mutableStateOf("") }
  var showCameraDialog by remember { mutableStateOf(false) }
  var pendingDraftMedia by remember { mutableStateOf<DraftMediaSelection?>(null) }
  var showGroupInfo by remember { mutableStateOf(false) }
  var showContactDeveloperDialog by remember { mutableStateOf(false) }
  var receiptMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var messageToDelete by remember { mutableStateOf<ChatMessage?>(null) }
  var fullScreenImage by remember { mutableStateOf<Pair<ChatMessage, ImageBitmap>?>(null) }
  var fullScreenVideoMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var shareTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var forwardTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var actionSheetMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var isSavingToGallery by remember { mutableStateOf(false) }

  fun triggerSaveToGallery(msg: ChatMessage) {
    if (isSavingToGallery) return
    isSavingToGallery = true
    scope.launch {
      val resolvedFile =
        if (msg.hasVideoMedia()) {
          val fileRes = viewModel.resolveVideoFileForMessage(msg)
          val file = fileRes.getOrNull()
          if (file == null) {
            isSavingToGallery = false
            val errMsg = fileRes.exceptionOrNull()?.localizedMessage ?: "Failed to load video"
            if (fullScreenVideoMessage != null || shareTargetMessage != null) {
              Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
            } else {
              snackbarHostState.showSnackbar(errMsg)
            }
            return@launch
          }
          file
        } else {
          null
        }
      val result = MediaShareAndSaveHelper.saveMessageMediaToGallery(context, msg, resolvedFile)
      isSavingToGallery = false
      result.fold(
        onSuccess = { savedMsg ->
          if (fullScreenVideoMessage != null || shareTargetMessage != null) {
            Toast.makeText(context, savedMsg, Toast.LENGTH_SHORT).show()
            shareTargetMessage = null
          } else {
            snackbarHostState.showSnackbar(savedMsg)
          }
        },
        onFailure = { err ->
          val msg = err.localizedMessage ?: "Failed to save to Gallery"
          if (fullScreenVideoMessage != null || shareTargetMessage != null) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
          } else {
            snackbarHostState.showSnackbar(msg)
          }
        },
      )
    }
  }

  fun triggerExternalShare(msg: ChatMessage, target: ExternalShareTarget) {
    scope.launch {
      val resolvedFile =
        if (msg.hasVideoMedia()) {
          val alreadyCached =
            msg.videoBase64.isBlank() &&
              VideoMediaCodec.playbackCacheFile(context, msg.id).let { !it.exists() || it.length() == 0L }
          if (alreadyCached) {
            Toast.makeText(context, "Preparing video for sharing…", Toast.LENGTH_SHORT).show()
          }
          val fileRes = viewModel.resolveVideoFileForMessage(msg)
          val file = fileRes.getOrNull()
          if (file == null) {
            val errMsg =
              fileRes.exceptionOrNull()?.localizedMessage ?: "Failed to prepare video for sharing"
            if (fullScreenVideoMessage != null || shareTargetMessage != null) {
              Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
            } else {
              snackbarHostState.showSnackbar(errMsg)
            }
            return@launch
          }
          file
        } else {
          null
        }
      val result = MediaShareAndSaveHelper.shareMessageToTarget(context, msg, target, resolvedFile)
      result.fold(
        onSuccess = { notice ->
          if (!notice.isNullOrBlank()) {
            if (fullScreenVideoMessage != null || shareTargetMessage != null) {
              Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
            } else {
              snackbarHostState.showSnackbar(notice)
            }
          }
        },
        onFailure = { err ->
          val errMsg = err.localizedMessage ?: "Unable to share this item"
          if (fullScreenVideoMessage != null || shareTargetMessage != null) {
            Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
          } else {
            snackbarHostState.showSnackbar(errMsg)
          }
        },
      )
    }
  }

  var isRecordingVoice by remember { mutableStateOf(false) }
  var isVoiceLocked by remember { mutableStateOf(false) }
  var isSendingVoice by remember { mutableStateOf(false) }
  var recordingStartedRealtimeMs by remember { mutableLongStateOf(0L) }
  var recordingElapsedMs by remember { mutableLongStateOf(0L) }
  var recordingDragX by remember { mutableFloatStateOf(0f) }
  var recordingDragY by remember { mutableFloatStateOf(0f) }
  val liveWaveLevels = remember { mutableStateListOf<Float>() }

  fun cancelVoiceRecording(showCancelledHint: Boolean = false) {
    isRecordingVoice = false
    isVoiceLocked = false
    recordingStartedRealtimeMs = 0L
    recordingElapsedMs = 0L
    recordingDragX = 0f
    recordingDragY = 0f
    liveWaveLevels.clear()
    voiceRecorder.cancelRecording()
    if (showCancelledHint) {
      scope.launch { snackbarHostState.showSnackbar("Voice message cancelled") }
    }
  }

  fun finishAndSendVoiceRecording() {
    val recordedMs =
      if (recordingStartedRealtimeMs > 0L) {
        (SystemClock.elapsedRealtime() - recordingStartedRealtimeMs).coerceAtLeast(recordingElapsedMs)
      } else {
        recordingElapsedMs
      }
    isRecordingVoice = false
    isVoiceLocked = false
    recordingStartedRealtimeMs = 0L
    recordingElapsedMs = 0L
    recordingDragX = 0f
    recordingDragY = 0f
    liveWaveLevels.clear()

    if (recordedMs < 350L) {
      voiceRecorder.cancelRecording()
      scope.launch {
        snackbarHostState.showSnackbar(
          "Hold to record, release to send. Slide left to cancel or slide up to lock."
        )
      }
      return
    }

    isSendingVoice = true
    scope.launch {
      val result = voiceRecorder.stopAndEncode()
      isSendingVoice = false
      result.fold(
        onSuccess = { note ->
          viewModel.sendMessage(
            classId = classId,
            text = "",
            audioBase64 = note.audioBase64,
            audioDurationMs = note.durationMs,
            onSent = {},
          )
        },
        onFailure = { err ->
          snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to record voice message")
        },
      )
    }
  }

  LaunchedEffect(isRecordingVoice, recordingStartedRealtimeMs) {
    if (!isRecordingVoice || recordingStartedRealtimeMs <= 0L) return@LaunchedEffect
    while (isActive && isRecordingVoice) {
      val elapsed = (SystemClock.elapsedRealtime() - recordingStartedRealtimeMs).coerceAtLeast(0L)
      recordingElapsedMs = elapsed
      liveWaveLevels.add(voiceRecorder.sampleNormalizedAmplitude())
      if (liveWaveLevels.size > 28) {
        liveWaveLevels.removeAt(0)
      }
      if (elapsed >= VoiceAudioCodec.MAX_RECORDING_DURATION_MS) {
        finishAndSendVoiceRecording()
        break
      }
      delay(80L)
    }
  }

  val mediaPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
      if (uri != null) {
        scope.launch {
          val isVideo = VideoMediaCodec.isVideoUri(context, uri)
          showCameraDialog = false
          pendingDraftMedia =
            if (isVideo) {
              DraftMediaSelection.Video(uri = uri)
            } else {
              DraftMediaSelection.Photo(uri = uri)
            }
        }
      }
    }

  val cameraPermissionsLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
      val cameraGranted =
        results[Manifest.permission.CAMERA] == true ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
      if (cameraGranted) {
        showCameraDialog = true
      } else {
        scope.launch {
          snackbarHostState.showSnackbar(context.getString(R.string.camera_permission_denied))
        }
      }
    }

  fun openWhatsAppCamera() {
    if (!capabilities.canSendMessages || !capabilities.canSendMedia) {
      scope.launch {
        snackbarHostState.showSnackbar("Camera & media uploads are disabled by the Super Admin.")
      }
      return
    }
    focusManager.clearFocus()
    keyboardController?.hide()
    val hasCamera =
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    val hasMic =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (hasCamera && hasMic) {
      showCameraDialog = true
    } else if (hasCamera) {
      cameraPermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
      showCameraDialog = true
    } else {
      cameraPermissionsLauncher.launch(
        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
      )
    }
  }

  val recordAudioPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      if (granted) {
        scope.launch {
          snackbarHostState.showSnackbar("Microphone enabled. Hold the mic button to record a voice message.")
        }
      } else {
        scope.launch {
          snackbarHostState.showSnackbar("Microphone permission is required to record voice messages.")
        }
      }
    }

  fun startHoldVoiceRecording(): Boolean {
    if (isSendingVoice || isRecordingVoice) return false
    if (!capabilities.canSendMessages || !capabilities.canUseMic) {
      scope.launch {
        snackbarHostState.showSnackbar(context.getString(R.string.mic_disabled_notice))
      }
      return false
    }
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (!granted) {
      recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
      return false
    }
    voicePlayback.stopCurrent()
    val started = voiceRecorder.startRecording()
    return started.fold(
      onSuccess = {
        liveWaveLevels.clear()
        recordingStartedRealtimeMs = SystemClock.elapsedRealtime()
        recordingElapsedMs = 0L
        recordingDragX = 0f
        recordingDragY = 0f
        isVoiceLocked = false
        isRecordingVoice = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        true
      },
      onFailure = { err ->
        scope.launch {
          snackbarHostState.showSnackbar(err.localizedMessage ?: "Unable to access microphone")
        }
        false
      },
    )
  }

  val darkTheme = isSystemInDarkTheme()
  val wallpaperBg = if (darkTheme) ChatWallpaperDark else ChatWallpaperLight

  LaunchedEffect(capabilities.canUseMic) {
    if (!capabilities.canUseMic && isRecordingVoice) {
      cancelVoiceRecording(showCancelledHint = false)
    }
  }

  LaunchedEffect(capabilities.canSendMedia, capabilities.canSendMessages) {
    if (!capabilities.canSendMedia || !capabilities.canSendMessages) {
      showCameraDialog = false
      pendingDraftMedia = null
    }
  }

  LaunchedEffect(actionMessage) {
    val msg = actionMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearActionMessage()
    }
  }

  val allMessages = (messagesState as? UiState.Success)?.data.orEmpty()
  val messages = remember(allMessages, classId) {
    allMessages.filter { it.classId == classId }
  }
  var initialScrollDone by remember(classId) { mutableStateOf(false) }
  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      if (!initialScrollDone) {
        listState.scrollToItem(messages.lastIndex)
        initialScrollDone = true
      } else {
        listState.animateScrollToItem(messages.lastIndex)
      }
    }
  }

  // Automatically record read state (and Student read receipts) when viewing messages in this class
  LaunchedEffect(messages, session?.actorId, session?.role, classId) {
    if (session != null && messages.isNotEmpty()) {
      viewModel.markClassMessagesSeen(classId, messages)
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
      snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.back_desc),
              tint = MaterialTheme.colorScheme.onPrimary,
            )
          }
        },
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier.fillMaxWidth()
                .clickable { showGroupInfo = true }
                .testTag("chat_header_info_trigger"),
          ) {
            InitialsAvatar(name = schoolClass?.name ?: "Class", size = 38.dp, isGroup = true)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = schoolClass?.name ?: "Class Chat",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  if (isCircular) {
                    "Managed by School Admin"
                  } else {
                    "${classStudents.size} students • Tap for group info"
                  },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        },
        actions = {
          IconButton(
            onClick = { showGroupInfo = true },
            modifier = Modifier.testTag("chat_group_info_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Info,
              contentDescription = stringResource(R.string.group_info),
              tint = MaterialTheme.colorScheme.onPrimary,
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      )
    },
    bottomBar = {
      Column(modifier = Modifier.fillMaxWidth()) {
        val uploadProg = videoUploadProgress
        if (uploadProg != null) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth().testTag("video_upload_progress_banner"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Sending video… ${(uploadProg * 100f).toInt().coerceIn(0, 100)}%",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              LinearProgressIndicator(
                progress = { uploadProg.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
        if (!capabilities.canSendMessages) {
          when (capabilities.restrictionReason) {
            ChatRestrictionReason.GLOBAL_CHAT_DISABLED ->
              ChatDisabledNoticeBar(
                wallpaperBg = wallpaperBg,
                customReason = capabilities.disabledReason,
                onContactDeveloper = { showContactDeveloperDialog = true },
              )
            ChatRestrictionReason.ADMIN_MESSAGING_DISABLED ->
              RestrictedChatNoticeFooter(
                wallpaperBg = wallpaperBg,
                text = stringResource(R.string.admin_messaging_paused_notice),
                testTag = "admin_messaging_paused_notice",
              )
            ChatRestrictionReason.STUDENT_INDIVIDUALLY_MUTED ->
              RestrictedChatNoticeFooter(
                wallpaperBg = wallpaperBg,
                text = stringResource(R.string.student_individually_muted_notice),
                testTag = "student_individually_muted_notice",
              )
            ChatRestrictionReason.STUDENT_CHAT_DISABLED,
            ChatRestrictionReason.NONE ->
              StudentReadOnlyFooter(wallpaperBg = wallpaperBg)
          }
        } else {
        ChatComposerBar(
          text = messageDraft,
          onTextChange = { messageDraft = it },
          canUseMic = capabilities.canUseMic,
          canSendMedia = capabilities.canSendMedia,
          onMicDisabledClick = {
            scope.launch {
              snackbarHostState.showSnackbar(context.getString(R.string.mic_disabled_notice))
            }
          },
          isRecordingVoice = isRecordingVoice,
          isVoiceLocked = isVoiceLocked,
          isSendingVoice = isSendingVoice,
          recordingElapsedMs = recordingElapsedMs,
          recordingDragX = recordingDragX,
          recordingDragY = recordingDragY,
          liveWaveLevels = liveWaveLevels,
          onStartHoldVoiceRecording = ::startHoldVoiceRecording,
          onRecordingDrag = { dx, dy ->
            recordingDragX = dx.coerceAtMost(0f)
            recordingDragY = dy.coerceAtMost(0f)
          },
          onLockVoiceRecording = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            isVoiceLocked = true
            recordingDragX = 0f
            recordingDragY = 0f
          },
          onReleaseHoldVoiceRecording = { finishAndSendVoiceRecording() },
          onCancelVoiceRecording = { showHint ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            cancelVoiceRecording(showHint)
          },
          onSendLockedVoiceRecording = { finishAndSendVoiceRecording() },
          onAttachMedia = {
            if (capabilities.canSendMedia) {
              mediaPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
              )
            }
          },
          onOpenCamera = { openWhatsAppCamera() },
          onSend = {
            val toSendText = messageDraft
            if (toSendText.isNotBlank()) {
              messageDraft = ""
              viewModel.sendMessage(
                classId = classId,
                text = toSendText,
              ) {}
            }
          },
          wallpaperBg = wallpaperBg,
        )
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(wallpaperBg)
          .drawWithCache {
            val step = 48.dp.toPx()
            val radius = 2.dp.toPx()
            val dotColor =
              if (darkTheme) Color.White.copy(alpha = 0.03f) else Color.Black.copy(alpha = 0.035f)
            onDrawBehind {
              var y = step / 2f
              while (y < size.height) {
                var x = step / 2f
                while (x < size.width) {
                  drawCircle(color = dotColor, radius = radius, center = Offset(x, y))
                  x += step
                }
                y += step
              }
            }
          }
          .padding(innerPadding),
    ) {
      when (val state = messagesState) {
        UiState.Loading ->
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        is UiState.Error ->
          Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(14.dp),
            ) {
              Text(
                text = state.message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(16.dp),
              )
            }
          }
        is UiState.Success -> {
          val msgs = state.data
          if (msgs.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
              Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 2.dp,
              ) {
                Column(
                  modifier = Modifier.padding(20.dp).widthIn(max = 320.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Image(
                    painter = painterResource(id = R.drawable.img_empty_chat),
                    contentDescription = "Empty class chat",
                    modifier = Modifier.height(140.dp).clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Crop,
                  )
                  Text(
                    text = stringResource(R.string.empty_chat_title),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                  )
                  Text(
                    text =
                      if (isStudent) {
                        "Announcements, photos, videos, and voice notes from your class Admin will appear here."
                      } else {
                        stringResource(R.string.empty_chat_subtitle)
                      },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            }
          } else {
            val ownStudentIds =
              remember(session) {
                session?.enrolledStudentIdsByClass?.values?.flatten()?.toSet().orEmpty()
              }
            LazyColumn(
              state = listState,
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(msgs, key = { it.id }) { msg ->
                val isMine =
                  (msg.senderId == session?.actorId || (isStudent && msg.senderId in ownStudentIds)) &&
                    msg.senderRole == session?.role?.name
                val canDelete = viewModel.canDeleteMessage(msg)
                WhatsAppMessageBubble(
                  message = msg,
                  isMine = isMine,
                  canInspectReceipts = !isStudent && !isCircular,
                  canDelete = canDelete,
                  totalStudents =
                    when {
                      isCircular -> 0
                      isStudent -> (schoolClass?.studentCount?.toInt() ?: classStudents.size)
                      else -> classStudents.size
                    },
                  darkTheme = darkTheme,
                  playbackState = playbackState,
                  onTogglePlayVoice = {
                    voicePlayback.togglePlayPause(
                      scope = scope,
                      messageId = msg.id,
                      audioBase64 = msg.audioBase64,
                      fallbackDurationMs = msg.audioDurationMs,
                      onError = { err ->
                        scope.launch { snackbarHostState.showSnackbar(err) }
                      },
                    )
                  },
                  onSeekVoice = { fraction ->
                    voicePlayback.seekToFraction(msg.id, fraction)
                  },
                  onInspectReceipts = { receiptMessage = msg },
                  onRequestDelete = { messageToDelete = msg },
                  onOpenImage = { bmp ->
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    fullScreenImage = msg to bmp
                  },
                  onOpenVideo = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    fullScreenVideoMessage = msg
                  },
                  onDownloadMedia = { triggerSaveToGallery(msg) },
                  onShareMedia = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    shareTargetMessage = msg
                  },
                  onOpenMessageActions = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    actionSheetMessage = msg
                  },
                )
              }
            }
          }
        }
      }
    }
  }

  // Group Info Sheet
  if (showGroupInfo) {
    ModalBottomSheet(onDismissRequest = { showGroupInfo = false }) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          InitialsAvatar(name = schoolClass?.name ?: "Class", size = 54.dp, isGroup = true)
          Spacer(modifier = Modifier.width(14.dp))
          Column {
            Text(
              text = schoolClass?.name ?: "Class Group",
              style = MaterialTheme.typography.titleLarge,
            )
            Text(
              text = if (isCircular) "Managed by School Admin" else "Managed by ${schoolClass?.adminName ?: "Admin"}",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (isCircular) {
          Text(
            text = "Managed by School Admin. School-wide circular announcements appear here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Text(
            text = "Class Students (${classStudents.size})",
            style = MaterialTheme.typography.titleMedium,
          )
          if (classStudents.isEmpty()) {
            Text(
              text = "No students enrolled yet.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            classStudents.forEach { stu ->
              val contactInfo =
                if (!isStudent) {
                  listOf(stu.email, stu.phone).filter { it.isNotBlank() }.joinToString(" • ")
                } else {
                  ""
                }
              val classLabel =
                if (classId == SchoolClass.ALL_CLASSES_ID && stu.className.isNotBlank()) stu.className
                else ""
              val subtitleText =
                listOf(classLabel, contactInfo).filter { it.isNotBlank() }.joinToString(" • ")
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .testTag("group_info_student_row_${stu.id}"),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                InitialsAvatar(name = stu.name, size = 36.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(text = stu.name, style = MaterialTheme.typography.bodyLarge)
                  if (subtitleText.isNotBlank()) {
                    Text(
                      text = subtitleText,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier =
                        if (!isStudent && contactInfo.isNotBlank()) {
                          Modifier.testTag("group_info_student_contact_${stu.id}")
                        } else {
                          Modifier
                        },
                    )
                  }
                }
                RoleBadge(role = UserRole.STUDENT)
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(20.dp))
      }
    }
  }

  // Read Receipts Sheet ("Seen by" & "Not seen yet") for Admins / Super Admins (individual classes)
  val activeReceiptMsg = receiptMessage
  if (activeReceiptMsg != null && !isStudent && !isCircular) {
    val latestMsg = messages.firstOrNull { it.id == activeReceiptMsg.id } ?: activeReceiptMsg
    val seenIds = latestMsg.seenByStudentIds.toSet()
    val seenStudents = classStudents.filter { it.id in seenIds }
    val unseenStudents = classStudents.filter { it.id !in seenIds }

    ModalBottomSheet(onDismissRequest = { receiptMessage = null }) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(R.string.read_receipts_title),
          style = MaterialTheme.typography.titleLarge,
        )
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text =
              latestMsg.text.ifBlank {
                when {
                  latestMsg.hasVideoMedia() ->
                    "Video (${VideoMediaCodec.formatDuration(latestMsg.videoDurationMs)})"
                  latestMsg.audioBase64.isNotBlank() ->
                    "Voice message (${VoiceAudioCodec.formatDuration(latestMsg.audioDurationMs)})"
                  latestMsg.imageBase64.isNotBlank() -> "Photo attachment"
                  else -> ""
                }
              },
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(12.dp),
          )
        }

        // Seen By Section
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.DoneAll,
            contentDescription = null,
            tint = Color(0xFF34B7F1),
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "${stringResource(R.string.seen_by_header)} (${seenStudents.size})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        if (seenStudents.isEmpty()) {
          Text(
            text = "No students have viewed this message yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          seenStudents.forEach { stu ->
            ReceiptStudentRow(student = stu, seen = true, showContact = !isStudent)
          }
        }

        HorizontalDivider()

        // Not Seen Yet Section
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Done,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "${stringResource(R.string.not_seen_yet_header)} (${unseenStudents.size})",
            style = MaterialTheme.typography.titleMedium,
          )
        }
        if (unseenStudents.isEmpty()) {
          Text(
            text =
              if (classStudents.isEmpty()) {
                "No students enrolled in this class yet."
              } else {
                "Every student in this class has seen this message."
              },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          unseenStudents.forEach { stu ->
            ReceiptStudentRow(student = stu, seen = false, showContact = !isStudent)
          }
        }

        if (viewModel.canDeleteMessage(latestMsg)) {
          HorizontalDivider()
          OutlinedButton(
            onClick = {
              receiptMessage = null
              messageToDelete = latestMsg
            },
            colors =
              ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sheet_delete_message_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.delete_message_button))
          }
        }

        Spacer(modifier = Modifier.height(22.dp))
      }
    }
  }

  // Delete Message Confirmation Dialog
  val pendingDeleteMsg = messageToDelete
  if (pendingDeleteMsg != null) {
    val preview =
      pendingDeleteMsg.text.ifBlank {
        when {
          pendingDeleteMsg.hasVideoMedia() ->
            "Video (${VideoMediaCodec.formatDuration(pendingDeleteMsg.videoDurationMs)})"
          pendingDeleteMsg.audioBase64.isNotBlank() ->
            "Voice message (${VoiceAudioCodec.formatDuration(pendingDeleteMsg.audioDurationMs)})"
          pendingDeleteMsg.imageBase64.isNotBlank() -> "Photo attachment"
          else -> "this message"
        }
      }
    AlertDialog(
      onDismissRequest = { messageToDelete = null },
      icon = {
        Icon(
          imageVector = Icons.Filled.DeleteOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
        )
      },
      title = { Text(stringResource(R.string.delete_message_title)) },
      text = {
        Text(
          text = "Delete \"$preview\" for everyone in this class?",
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (playbackState.activeMessageId == pendingDeleteMsg.id) {
              voicePlayback.stopCurrent()
            }
            viewModel.deleteMessage(classId, pendingDeleteMsg)
            messageToDelete = null
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("confirm_delete_message_button"),
        ) {
          Text(stringResource(R.string.delete_message_action))
        }
      },
      dismissButton = {
        TextButton(onClick = { messageToDelete = null }) {
          Text(stringResource(R.string.cancel_button))
        }
      },
    )
  }

  // Full-Screen Photo Preview Overlay (in-window so WindowInsets stay intact)
  val previewPair = fullScreenImage
  if (previewPair != null) {
    val (previewMsg, previewImg) = previewPair
    val canForwardPreview =
      remember(previewMsg.id, classesData, permissions, session) {
        viewModel.forwardableClassesFor(previewMsg).isNotEmpty()
      }
    BackHandler { fullScreenImage = null }
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color.Black.copy(alpha = 0.96f))
          .statusBarsPadding()
          .navigationBarsPadding()
          .clickable { fullScreenImage = null },
      contentAlignment = Alignment.Center,
    ) {
      Image(
        bitmap = previewImg,
        contentDescription = "Full screen class photo",
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize().padding(top = 64.dp, bottom = 16.dp, start = 16.dp, end = 16.dp),
      )
      Row(
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
          Text(
            text = previewMsg.senderName.ifBlank { "School Chat" },
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = formatShortTime(previewMsg.createdAt),
            color = Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.labelSmall,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = { triggerSaveToGallery(previewMsg) },
            modifier = Modifier.size(48.dp).testTag("fullscreen_photo_download_button"),
          ) {
            if (isSavingToGallery) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = Color.White,
                strokeWidth = 2.dp,
              )
            } else {
              Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = stringResource(R.string.download_media_desc),
                tint = Color.White,
                modifier = Modifier.size(24.dp),
              )
            }
          }
          if (canForwardPreview) {
            IconButton(
              onClick = {
                fullScreenImage = null
                forwardTargetMessage = previewMsg
              },
              modifier = Modifier.size(48.dp).testTag("fullscreen_photo_forward_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Forward,
                contentDescription = stringResource(R.string.forward_media_desc),
                tint = Color.White,
                modifier = Modifier.size(24.dp),
              )
            }
          }
          IconButton(
            onClick = {
              fullScreenImage = null
              shareTargetMessage = previewMsg
            },
            modifier = Modifier.size(48.dp).testTag("fullscreen_photo_share_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Share,
              contentDescription = stringResource(R.string.share_media_desc),
              tint = Color.White,
              modifier = Modifier.size(23.dp),
            )
          }
          if (viewModel.canDeleteMessage(previewMsg)) {
            IconButton(
              onClick = {
                fullScreenImage = null
                messageToDelete = previewMsg
              },
              modifier = Modifier.size(48.dp).testTag("fullscreen_delete_message_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = stringResource(R.string.delete_message_button),
                tint = Color.White,
                modifier = Modifier.size(24.dp),
              )
            }
          }
          IconButton(
            onClick = { fullScreenImage = null },
            modifier = Modifier.size(48.dp).testTag("fullscreen_photo_close_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close photo",
              tint = Color.White,
              modifier = Modifier.size(26.dp),
            )
          }
        }
      }
      if (previewMsg.text.isNotBlank()) {
        Surface(
          color = Color.Black.copy(alpha = 0.65f),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
        ) {
          Text(
            text = previewMsg.text,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          )
        }
      }
    }
  }

  // Full-Screen Video Player Dialog
  val activeVideoMsg = fullScreenVideoMessage
  if (activeVideoMsg != null) {
    val canForwardVideo =
      remember(activeVideoMsg.id, classesData, permissions, session) {
        viewModel.forwardableClassesFor(activeVideoMsg).isNotEmpty()
      }
    FullScreenVideoPlayerDialog(
      message = activeVideoMsg,
      loadVideoFile = { onProg -> viewModel.resolveVideoFileForMessage(activeVideoMsg, onProg) },
      canDelete = viewModel.canDeleteMessage(activeVideoMsg),
      canForwardInApp = canForwardVideo,
      isSavingToGallery = isSavingToGallery,
      onDownload = { triggerSaveToGallery(activeVideoMsg) },
      onForward = {
        fullScreenVideoMessage = null
        forwardTargetMessage = activeVideoMsg
      },
      onShare = {
        fullScreenVideoMessage = null
        shareTargetMessage = activeVideoMsg
      },
      onDismiss = { fullScreenVideoMessage = null },
      onRequestDelete = { messageToDelete = activeVideoMsg },
    )
  }

  // Built-in WhatsApp-style Camera & Gallery Dialog
  if (showCameraDialog && capabilities.canSendMessages && capabilities.canSendMedia) {
    WhatsAppCameraDialog(
      onDismiss = { showCameraDialog = false },
      onOpenGallery = {
        mediaPickerLauncher.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        )
      },
      onMediaCaptured = { selection ->
        showCameraDialog = false
        pendingDraftMedia = selection
      },
      onError = { err ->
        scope.launch { snackbarHostState.showSnackbar(err) }
      },
    )
  }

  // WhatsApp-style Media Preview & Caption Dialog before sending Photo/Video
  val draftMedia = pendingDraftMedia
  if (draftMedia != null && capabilities.canSendMessages && capabilities.canSendMedia) {
    MediaSendPreviewDialog(
      draft = draftMedia,
      initialCaption = messageDraft,
      onDismiss = {
        val path =
          when (draftMedia) {
            is DraftMediaSelection.Photo -> draftMedia.sourceFilePath
            is DraftMediaSelection.Video -> draftMedia.sourceFilePath
          }
        if (!path.isNullOrBlank()) {
          runCatching { File(path).delete() }
        }
        pendingDraftMedia = null
      },
      onSendPhoto = { encodedImage, caption ->
        val path = (draftMedia as? DraftMediaSelection.Photo)?.sourceFilePath
        if (!path.isNullOrBlank()) {
          runCatching { File(path).delete() }
        }
        pendingDraftMedia = null
        messageDraft = ""
        viewModel.sendMessage(
          classId = classId,
          text = caption,
          imageBase64 = encodedImage,
        ) {}
      },
      onSendVideo = { encoded, caption ->
        val cleanupList =
          buildList {
            val rawSourcePath = (draftMedia as? DraftMediaSelection.Video)?.sourceFilePath
            if (!rawSourcePath.isNullOrBlank()) add(rawSourcePath)
            add(encoded.compressedFile.absolutePath)
          }
        pendingDraftMedia = null
        messageDraft = ""
        viewModel.sendMessage(
          classId = classId,
          text = caption,
          videoThumbnailBase64 = encoded.thumbnailBase64,
          videoDurationMs = encoded.durationMs,
          videoFilePath = encoded.compressedFile.absolutePath,
          videoSizeBytes = encoded.finalSizeBytes,
          cleanupPaths = cleanupList,
        ) {}
      },
    )
  }

  if (showContactDeveloperDialog) {
    ContactDeveloperDialog(
      developerContact = capabilities.developerContact,
      disabledReason = capabilities.disabledReason,
      isSuperAdmin = session?.role == UserRole.SUPER_ADMIN,
      onCopied = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
      onDismiss = { showContactDeveloperDialog = false },
    )
  }

  val pendingActionMsg = actionSheetMessage
  if (pendingActionMsg != null) {
    val canForwardAction =
      remember(pendingActionMsg.id, classesData, permissions, session) {
        viewModel.forwardableClassesFor(pendingActionMsg).isNotEmpty()
      }
    MessageActionsBottomSheet(
      message = pendingActionMsg,
      canForwardInApp = canForwardAction,
      canInspectReceipts = !isStudent && !isCircular,
      canDelete = viewModel.canDeleteMessage(pendingActionMsg),
      onDismiss = { actionSheetMessage = null },
      onForward = { forwardTargetMessage = pendingActionMsg },
      onShare = { shareTargetMessage = pendingActionMsg },
      onSaveToGallery = { triggerSaveToGallery(pendingActionMsg) },
      onInspectReceipts = { receiptMessage = pendingActionMsg },
      onRequestDelete = { messageToDelete = pendingActionMsg },
    )
  }

  val pendingShareMsg = shareTargetMessage
  if (pendingShareMsg != null) {
    val canForwardShare =
      remember(pendingShareMsg.id, classesData, permissions, session) {
        viewModel.forwardableClassesFor(pendingShareMsg).isNotEmpty()
      }
    ShareMediaBottomSheet(
      message = pendingShareMsg,
      canForwardInApp = canForwardShare,
      isSavingToGallery = isSavingToGallery,
      onDismiss = { shareTargetMessage = null },
      onForwardInApp = { forwardTargetMessage = pendingShareMsg },
      onShareExternal = { target -> triggerExternalShare(pendingShareMsg, target) },
      onSaveToGallery = { triggerSaveToGallery(pendingShareMsg) },
    )
  }

  val pendingForwardMsg = forwardTargetMessage
  if (pendingForwardMsg != null) {
    val forwardableClasses =
      remember(pendingForwardMsg.id, classesData, permissions, session) {
        viewModel.forwardableClassesFor(pendingForwardMsg)
      }
    ForwardMessageBottomSheet(
      message = pendingForwardMsg,
      forwardableClasses = forwardableClasses,
      isForwarding = isMutating,
      onDismiss = { if (!isMutating) forwardTargetMessage = null },
      onForwardToClasses = { targetIds ->
        viewModel.forwardMessage(targetIds, pendingForwardMsg) { success ->
          if (success) forwardTargetMessage = null
        }
      },
      onShareExternalFallback = { shareTargetMessage = pendingForwardMsg },
    )
  }
  }
}

@Composable
private fun ReceiptStudentRow(
  student: StudentMember,
  seen: Boolean,
  showContact: Boolean = true,
) {
  val contactText =
    if (showContact) {
      listOf(student.email, student.phone).filter { it.isNotBlank() }.joinToString(" • ")
    } else {
      ""
    }
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    InitialsAvatar(name = student.name, size = 36.dp)
    Spacer(modifier = Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = student.name,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
      )
      if (contactText.isNotBlank()) {
        Text(
          text = contactText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Icon(
      imageVector = if (seen) Icons.Filled.DoneAll else Icons.Filled.Done,
      contentDescription = if (seen) "Seen" else "Not seen yet",
      tint = if (seen) Color(0xFF34B7F1) else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WhatsAppMessageBubble(
  message: ChatMessage,
  isMine: Boolean,
  canInspectReceipts: Boolean,
  canDelete: Boolean,
  totalStudents: Int,
  darkTheme: Boolean,
  playbackState: VoicePlaybackState,
  onTogglePlayVoice: () -> Unit,
  onSeekVoice: (Float) -> Unit,
  onInspectReceipts: () -> Unit,
  onRequestDelete: () -> Unit,
  onOpenImage: (ImageBitmap) -> Unit,
  onOpenVideo: () -> Unit,
  onDownloadMedia: () -> Unit,
  onShareMedia: () -> Unit,
  onOpenMessageActions: () -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  val bubbleBg =
    if (isMine) {
      if (darkTheme) OutgoingBubbleDark else OutgoingBubbleLight
    } else {
      if (darkTheme) IncomingBubbleDark else IncomingBubbleLight
    }
  val bubbleShape =
    if (isMine) {
      RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    } else {
      RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    }

  val hasVideo = message.hasVideoMedia()
  val hasImage = message.imageBase64.isNotBlank() && !hasVideo
  val posterBase64 =
    if (hasVideo) {
      message.videoThumbnailBase64.ifBlank { message.imageBase64 }
    } else {
      message.imageBase64
    }

  val decodedBitmap by
    produceState<ImageBitmap?>(initialValue = null, key1 = message.id, key2 = posterBase64) {
      value =
        if (posterBase64.isNotBlank()) {
          ImageCodec.decodeToImageBitmap("${message.id}_poster", posterBase64)
        } else {
          null
        }
    }

  val seenCount = message.seenByStudentIds.size
  val allSeen = totalStudents > 0 && seenCount >= totalStudents

  BoxWithConstraints(
    modifier = Modifier.fillMaxWidth(),
    contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart,
  ) {
    val hasVisualMedia = hasImage || hasVideo
    val hasAudio = message.audioBase64.isNotBlank()
    val maxBubbleWidth =
      if (hasVisualMedia) (maxWidth * 0.74f).coerceIn(200.dp, 304.dp)
      else (maxWidth * 0.82f).coerceIn(220.dp, 340.dp)
    val horizontalInset = if (hasVisualMedia) 6.dp else 10.dp
    val maxImageWidth = maxBubbleWidth - (horizontalInset * 2)
    val maxImageHeight = 440.dp

    @Composable
    fun MediaQuickActionsColumn() {
      val actionBg =
        if (darkTheme) Color.Black.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.30f)
      Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        IconButton(
          onClick = onDownloadMedia,
          modifier = Modifier.size(48.dp).testTag("bubble_download_${message.id}"),
        ) {
          Surface(
            color = actionBg,
            shape = CircleShape,
            modifier = Modifier.size(36.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = stringResource(R.string.download_media_desc),
                tint = Color.White,
                modifier = Modifier.size(19.dp),
              )
            }
          }
        }
        IconButton(
          onClick = onShareMedia,
          modifier = Modifier.size(48.dp).testTag("bubble_share_${message.id}"),
        ) {
          Surface(
            color = actionBg,
            shape = CircleShape,
            modifier = Modifier.size(36.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Filled.Share,
                contentDescription = stringResource(R.string.share_media_desc),
                tint = Color.White,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (hasVisualMedia && isMine) {
        MediaQuickActionsColumn()
      }

      Surface(
        color = bubbleBg,
        shape = bubbleShape,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        modifier =
          Modifier.widthIn(min = if (hasAudio) 236.dp else 120.dp, max = maxBubbleWidth)
            .combinedClickable(
              onClick = {
                if (canInspectReceipts) onInspectReceipts()
                else onOpenMessageActions()
              },
              onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onOpenMessageActions()
              },
            )
            .testTag("message_bubble_${message.id}"),
      ) {
      Column(
        modifier = Modifier.padding(horizontal = horizontalInset, vertical = if (hasVisualMedia) 6.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        if (!isMine) {
          Row(
            modifier = if (hasVisualMedia) Modifier.padding(horizontal = 4.dp) else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = message.senderName,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.SemiBold,
            )
            RoleBadge(role = message.resolvedRole())
          }
        }

        if (hasVideo) {
          val bmp = decodedBitmap
          val naturalAspect =
            if (bmp != null && bmp.width > 0 && bmp.height > 0) {
              bmp.width.toFloat() / bmp.height.toFloat()
            } else {
              16f / 9f
            }
          val (fittedWidth, fittedHeight) =
            if (maxImageWidth / naturalAspect <= maxImageHeight) {
              maxImageWidth to (maxImageWidth / naturalAspect).coerceAtLeast(120.dp)
            } else {
              (maxImageHeight * naturalAspect).coerceIn(140.dp, maxImageWidth) to maxImageHeight
            }

          Box(
            modifier =
              Modifier.width(fittedWidth)
                .height(fittedHeight)
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF121B22))
                .combinedClickable(
                  onClick = onOpenVideo,
                  onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenMessageActions()
                  },
                )
                .testTag("video_bubble_${message.id}"),
            contentAlignment = Alignment.Center,
          ) {
            if (bmp != null) {
              Image(
                bitmap = bmp,
                contentDescription = "Shared class video",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
              )
            }
            Surface(
              color = Color.Black.copy(alpha = 0.56f),
              shape = CircleShape,
              modifier = Modifier.size(54.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.PlayArrow,
                  contentDescription = stringResource(R.string.play_video_desc),
                  tint = Color.White,
                  modifier = Modifier.size(32.dp),
                )
              }
            }
            Surface(
              color = Color.Black.copy(alpha = 0.65f),
              shape = RoundedCornerShape(999.dp),
              modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Videocam,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(13.dp),
                )
                val durationLabel = VideoMediaCodec.formatDuration(message.videoDurationMs)
                val badgeText =
                  if (message.videoSizeBytes > 0L) {
                    "$durationLabel • ${VideoMediaCodec.formatFileSize(message.videoSizeBytes)}"
                  } else {
                    durationLabel
                  }
                Text(
                  text = badgeText,
                  color = Color.White,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Medium,
                )
              }
            }
          }
        } else if (hasImage) {
          val bmp = decodedBitmap
          if (bmp != null) {
            val naturalAspect =
              if (bmp.width > 0 && bmp.height > 0) {
                bmp.width.toFloat() / bmp.height.toFloat()
              } else {
                1f
              }
            val (fittedWidth, fittedHeight) =
              if (maxImageWidth / naturalAspect <= maxImageHeight) {
                maxImageWidth to (maxImageWidth / naturalAspect).coerceAtLeast(64.dp)
              } else {
                (maxImageHeight * naturalAspect).coerceIn(120.dp, maxImageWidth) to maxImageHeight
              }
            Image(
              bitmap = bmp,
              contentDescription = "Shared class photo",
              contentScale = ContentScale.Fit,
              modifier =
                Modifier.width(fittedWidth)
                  .height(fittedHeight)
                  .align(Alignment.CenterHorizontally)
                  .clip(RoundedCornerShape(12.dp))
                  .combinedClickable(
                    onClick = { onOpenImage(bmp) },
                    onLongClick = {
                      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                      onOpenMessageActions()
                    },
                  ),
            )
          } else {
            Box(
              modifier =
                Modifier.width(maxImageWidth)
                  .height(200.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.surfaceVariant),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
          }
        }

        if (hasAudio) {
          val isThisActive = playbackState.activeMessageId == message.id
          val isThisPlaying = isThisActive && playbackState.isPlaying
          val totalMs =
            if (isThisActive && playbackState.durationMs > 0L) {
              playbackState.durationMs
            } else {
              message.audioDurationMs.coerceAtLeast(1000L)
            }
          val posMs = if (isThisActive) playbackState.positionMs else 0L
          val progress = (posMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
          val bars = remember(message.id) { VoiceAudioCodec.waveformBars(message.id, barCount = 26) }

          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              onClick = onTogglePlayVoice,
              shape = CircleShape,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(48.dp).testTag("voice_play_button_${message.id}"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isThisPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                  contentDescription = if (isThisPlaying) "Pause voice message" else "Play voice message",
                  tint = MaterialTheme.colorScheme.onPrimary,
                  modifier = Modifier.size(24.dp),
                )
              }
            }

            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(message.id, isThisActive) {
                      detectTapGestures { offset ->
                        if (size.width > 0) {
                          val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                          if (!isThisActive) {
                            onTogglePlayVoice()
                          } else {
                            onSeekVoice(fraction)
                          }
                        }
                      }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                bars.forEachIndexed { idx, amp ->
                  val barProgress = (idx + 0.5f) / bars.size.toFloat()
                  val isPlayed = isThisActive && barProgress <= progress
                  Box(
                    modifier =
                      Modifier.weight(1f)
                        .height((8f + amp * 18f).dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                          if (isPlayed) {
                            MaterialTheme.colorScheme.primary
                          } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                          }
                        ),
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text =
                    if (isThisActive && (isThisPlaying || posMs > 0L)) {
                      VoiceAudioCodec.formatDuration(posMs)
                    } else {
                      VoiceAudioCodec.formatDuration(totalMs)
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                  imageVector = Icons.Filled.Mic,
                  contentDescription = null,
                  tint =
                    if (isThisPlaying) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    },
                  modifier = Modifier.size(13.dp),
                )
              }
            }
          }
        }

        if (message.text.isNotBlank()) {
          Text(
            text = message.text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = if (hasVisualMedia) Modifier.padding(horizontal = 4.dp) else Modifier,
          )
        }

        Row(
          modifier =
            Modifier.align(Alignment.End)
              .padding(horizontal = if (hasVisualMedia) 4.dp else 0.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          if (canInspectReceipts && totalStudents > 0) {
            Icon(
              imageVector = Icons.Filled.Visibility,
              contentDescription = "View read receipts",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(12.dp),
            )
            Text(
              text = "$seenCount/$totalStudents",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Text(
            text = formatShortTime(message.createdAt),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          // Single tick when unseen by students; double tick ONLY after students see it!
          if (canInspectReceipts || isMine) {
            when {
              seenCount == 0 ->
                Icon(
                  imageVector = Icons.Filled.Done,
                  contentDescription = "Sent, not seen by students yet",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(15.dp),
                )
              allSeen ->
                Icon(
                  imageVector = Icons.Filled.DoneAll,
                  contentDescription = "Seen by all students",
                  tint = Color(0xFF34B7F1),
                  modifier = Modifier.size(16.dp),
                )
              else ->
                Icon(
                  imageVector = Icons.Filled.DoneAll,
                  contentDescription = "Seen by $seenCount students",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
            }
          }
        }
      }
    }

      if (hasVisualMedia && !isMine) {
        MediaQuickActionsColumn()
      }
    }
  }
}

@Composable
private fun StudentReadOnlyFooter(wallpaperBg: Color) {
  RestrictedChatNoticeFooter(
    wallpaperBg = wallpaperBg,
    text = stringResource(R.string.student_read_only_notice),
    testTag = "student_read_only_notice",
  )
}

@Composable
private fun RestrictedChatNoticeFooter(
  wallpaperBg: Color,
  text: String,
  testTag: String,
) {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .background(wallpaperBg)
        .navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
      shape = RoundedCornerShape(999.dp),
      tonalElevation = 2.dp,
      modifier = Modifier.testTag(testTag),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = text,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun ChatDisabledNoticeBar(
  wallpaperBg: Color,
  customReason: String,
  onContactDeveloper: () -> Unit,
) {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .background(wallpaperBg)
        .navigationBarsPadding()
        .padding(horizontal = 14.dp, vertical = 10.dp),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.errorContainer,
      shape = RoundedCornerShape(16.dp),
      tonalElevation = 3.dp,
      modifier = Modifier.fillMaxWidth().testTag("global_chat_disabled_banner"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.WarningAmber,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(R.string.chat_disabled_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
          Text(
            text = customReason.ifBlank { stringResource(R.string.chat_disabled_body) },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Button(
          onClick = onContactDeveloper,
          shape = RoundedCornerShape(10.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.height(48.dp).testTag("contact_developer_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.SupportAgent,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.contact_developer_button),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }
  }
}

@Composable
private fun ChatComposerBar(
  text: String,
  onTextChange: (String) -> Unit,
  canUseMic: Boolean,
  canSendMedia: Boolean,
  onMicDisabledClick: () -> Unit,
  isRecordingVoice: Boolean,
  isVoiceLocked: Boolean,
  isSendingVoice: Boolean,
  recordingElapsedMs: Long,
  recordingDragX: Float,
  recordingDragY: Float,
  liveWaveLevels: List<Float>,
  onStartHoldVoiceRecording: () -> Boolean,
  onRecordingDrag: (Float, Float) -> Unit,
  onLockVoiceRecording: () -> Unit,
  onReleaseHoldVoiceRecording: () -> Unit,
  onCancelVoiceRecording: (Boolean) -> Unit,
  onSendLockedVoiceRecording: () -> Unit,
  onAttachMedia: () -> Unit,
  onOpenCamera: () -> Unit,
  onSend: () -> Unit,
  wallpaperBg: Color,
) {
  val canSendText = text.isNotBlank()
  val density = LocalDensity.current
  val cancelThresholdPx = with(density) { 105.dp.toPx() }
  val lockThresholdPx = with(density) { 80.dp.toPx() }

  val pulseTransition = rememberInfiniteTransition(label = "voice_pulse")
  val pulseAlpha by
    pulseTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 550),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "voice_dot_alpha",
    )

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .background(wallpaperBg)
        .navigationBarsPadding()
        .imePadding(),
  ) {

    if (isRecordingVoice && isVoiceLocked) {
      // WhatsApp Locked Hands-Free Voice Recording Panel
      Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().testTag("voice_locked_panel"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier.size(10.dp)
                  .clip(CircleShape)
                  .background(Color(0xFFE53935).copy(alpha = pulseAlpha)),
            )
            Text(
              text = VoiceAudioCodec.formatDuration(recordingElapsedMs),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Row(
              modifier = Modifier.weight(1f).height(26.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              val bars =
                if (liveWaveLevels.isEmpty()) List(20) { 0.25f }
                else liveWaveLevels.takeLast(24)
              bars.forEach { level ->
                Box(
                  modifier =
                    Modifier.weight(1f)
                      .height((6f + level * 18f).dp)
                      .clip(RoundedCornerShape(999.dp))
                      .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)),
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            IconButton(
              onClick = { onCancelVoiceRecording(false) },
              modifier = Modifier.size(48.dp).testTag("voice_lock_delete_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = "Delete voice recording",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(26.dp),
              )
            }
            Text(
              text = "Recording locked • Tap send",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
              onClick = onSendLockedVoiceRecording,
              shape = CircleShape,
              color = WhatsAppGreen,
              modifier = Modifier.size(50.dp).testTag("voice_lock_send_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Send,
                  contentDescription = "Send voice message",
                  tint = Color.White,
                  modifier = Modifier.size(22.dp),
                )
              }
            }
          }
        }
      }
    } else {
      Column(modifier = Modifier.fillMaxWidth()) {
        // Floating slide-up lock badge while holding mic
        if (isRecordingVoice && !isVoiceLocked) {
          val lockProgress = ((-recordingDragY) / lockThresholdPx).coerceIn(0f, 1f)
          Box(
            modifier = Modifier.fillMaxWidth().padding(end = 14.dp, bottom = 6.dp),
            contentAlignment = Alignment.CenterEnd,
          ) {
            Surface(
              color = MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(999.dp),
              tonalElevation = 4.dp,
              shadowElevation = 4.dp,
              modifier =
                Modifier.offset { IntOffset(0, (recordingDragY * 0.35f).roundToInt()) },
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Lock,
                  contentDescription = "Slide up to lock recording",
                  tint =
                    if (lockProgress > 0.65f) WhatsAppGreen
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
                Icon(
                  imageVector = Icons.Filled.KeyboardArrowUp,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (isRecordingVoice) {
            val cancelFraction = ((-recordingDragX) / cancelThresholdPx).coerceIn(0f, 1f)
            Surface(
              color = MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(26.dp),
              tonalElevation = 2.dp,
              modifier = Modifier.weight(1f).height(50.dp).testTag("voice_recording_bar"),
            ) {
              Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Mic,
                  contentDescription = null,
                  tint = Color(0xFFE53935).copy(alpha = pulseAlpha),
                  modifier = Modifier.size(22.dp),
                )
                Text(
                  text = VoiceAudioCodec.formatDuration(recordingElapsedMs),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "< Slide to cancel",
                  style = MaterialTheme.typography.bodyMedium,
                  color =
                    if (cancelFraction > 0.65f) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier =
                    Modifier.weight(1f)
                      .alpha((1f - cancelFraction * 0.5f).coerceIn(0.4f, 1f))
                      .offset { IntOffset((recordingDragX * 0.2f).roundToInt(), 0) },
                )
              }
            }
          } else {
            Surface(
              color = MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(26.dp),
              tonalElevation = 2.dp,
              modifier = Modifier.weight(1f),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (canSendMedia) {
                  IconButton(
                    onClick = onAttachMedia,
                    enabled = !isSendingVoice,
                    modifier = Modifier.padding(start = 4.dp).testTag("chat_attach_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.AttachFile,
                      contentDescription = "Attachment",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                } else {
                  Spacer(modifier = Modifier.width(12.dp))
                }
                TextField(
                  value = text,
                  onValueChange = onTextChange,
                  enabled = !isSendingVoice,
                  placeholder = {
                    Text(
                      if (isSendingVoice) "Sending voice message..."
                      else stringResource(R.string.type_message_hint)
                    )
                  },
                  maxLines = 4,
                  colors =
                    TextFieldDefaults.colors(
                      focusedContainerColor = Color.Transparent,
                      unfocusedContainerColor = Color.Transparent,
                      disabledContainerColor = Color.Transparent,
                      focusedIndicatorColor = Color.Transparent,
                      unfocusedIndicatorColor = Color.Transparent,
                      disabledIndicatorColor = Color.Transparent,
                    ),
                  modifier = Modifier.weight(1f).testTag("chat_message_input"),
                )
                if (canSendMedia) {
                  IconButton(
                    onClick = onOpenCamera,
                    enabled = !isSendingVoice,
                    modifier = Modifier.padding(end = 4.dp).testTag("chat_camera_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.CameraAlt,
                      contentDescription = stringResource(R.string.take_photo_desc),
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }

          if (canSendText && !isRecordingVoice) {
            Surface(
              onClick = onSend,
              shape = CircleShape,
              color = WhatsAppGreen,
              modifier = Modifier.size(50.dp).testTag("chat_send_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Send,
                  contentDescription = stringResource(R.string.send_message_desc),
                  tint = Color.White,
                  modifier = Modifier.size(22.dp),
                )
              }
            }
          } else if (!canUseMic) {
            Surface(
              onClick = onMicDisabledClick,
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surfaceVariant,
              shadowElevation = 1.dp,
              modifier = Modifier.size(50.dp).testTag("chat_mic_disabled_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.MicOff,
                  contentDescription = stringResource(R.string.mic_disabled_notice),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(22.dp),
                )
              }
            }
          } else {
            val startHoldState = rememberUpdatedState(onStartHoldVoiceRecording)
            val dragState = rememberUpdatedState(onRecordingDrag)
            val lockState = rememberUpdatedState(onLockVoiceRecording)
            val releaseState = rememberUpdatedState(onReleaseHoldVoiceRecording)
            val cancelState = rememberUpdatedState(onCancelVoiceRecording)

            val buttonOffsetX =
              if (isRecordingVoice) recordingDragX.coerceIn(-cancelThresholdPx, 0f) else 0f
            val buttonOffsetY =
              if (isRecordingVoice) recordingDragY.coerceIn(-lockThresholdPx, 0f) else 0f
            val micSize = if (isRecordingVoice) 56.dp else 50.dp
            Box(
              contentAlignment = Alignment.Center,
              modifier =
                Modifier.size(56.dp)
                  .pointerInput(isSendingVoice) {
                    if (isSendingVoice) return@pointerInput
                    awaitEachGesture {
                      val down = awaitFirstDown(requireUnconsumed = false)
                      down.consume()
                      val started = startHoldState.value.invoke()
                      if (!started) {
                        while (true) {
                          val ev = awaitPointerEvent()
                          if (ev.changes.none { it.pressed }) break
                        }
                        return@awaitEachGesture
                      }
                      var locked = false
                      var cancelled = false
                      while (true) {
                        val event = awaitPointerEvent()
                        val change =
                          event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                          if (!locked && !cancelled) {
                            releaseState.value.invoke()
                          }
                          break
                        }
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (kotlin.math.abs(dx) > 4f || kotlin.math.abs(dy) > 4f) {
                          change.consume()
                        }
                        dragState.value.invoke(dx, dy)
                        if (dx <= -cancelThresholdPx) {
                          cancelled = true
                          cancelState.value.invoke(true)
                          break
                        }
                        if (dy <= -lockThresholdPx) {
                          locked = true
                          lockState.value.invoke()
                          break
                        }
                      }
                    }
                  }
                  .testTag("chat_mic_button"),
            ) {
              Surface(
                shape = CircleShape,
                color = if (isRecordingVoice) Color(0xFFE53935) else WhatsAppGreen,
                shadowElevation = if (isRecordingVoice) 6.dp else 2.dp,
                modifier =
                  Modifier.size(micSize)
                    .offset { IntOffset(buttonOffsetX.roundToInt(), buttonOffsetY.roundToInt()) },
              ) {
                Box(contentAlignment = Alignment.Center) {
                  if (isSendingVoice) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(22.dp),
                      color = Color.White,
                      strokeWidth = 2.5.dp,
                    )
                  } else {
                    Icon(
                      imageVector = Icons.Filled.Mic,
                      contentDescription = "Hold to record voice message",
                      tint = Color.White,
                      modifier = Modifier.size(if (isRecordingVoice) 28.dp else 24.dp),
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
