package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.EncodedVideo
import com.example.data.ImageCodec
import com.example.data.VideoMediaCodec
import com.example.data.model.ChatMessage
import com.example.ui.theme.WhatsAppGreen
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

sealed interface DraftMediaSelection {
  val uri: Uri

  data class Photo(
    override val uri: Uri,
    val sourceFilePath: String? = null,
  ) : DraftMediaSelection

  data class Video(
    override val uri: Uri,
    val sourceFilePath: String? = null,
  ) : DraftMediaSelection
}

private enum class CameraMode {
  PHOTO,
  VIDEO,
}

@Composable
fun WhatsAppCameraDialog(
  onDismiss: () -> Unit,
  onOpenGallery: () -> Unit,
  onMediaCaptured: (DraftMediaSelection) -> Unit,
  onError: (String) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val haptic = LocalHapticFeedback.current

  var cameraMode by remember { mutableStateOf(CameraMode.PHOTO) }
  var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
  var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
  var isTorchOn by remember { mutableStateOf(false) }

  var boundCamera by remember { mutableStateOf<Camera?>(null) }
  var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
  var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
  var activeRecording by remember { mutableStateOf<Recording?>(null) }
  var isRecordingVideo by remember { mutableStateOf(false) }
  var recordingStartMs by remember { mutableLongStateOf(0L) }
  var recordingElapsedMs by remember { mutableLongStateOf(0L) }
  var recordingBytes by remember { mutableLongStateOf(0L) }
  var isTakingPhoto by remember { mutableStateOf(false) }
  var cameraInitError by remember { mutableStateOf<String?>(null) }
  var dualBindFailedFallbackMode by remember { mutableStateOf(false) }

  val previewView = remember {
    PreviewView(context).apply {
      layoutParams =
        ViewGroup.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        )
      scaleType = PreviewView.ScaleType.FILL_CENTER
      implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    }
  }

  LaunchedEffect(isRecordingVideo, recordingStartMs) {
    if (!isRecordingVideo || recordingStartMs <= 0L) return@LaunchedEffect
    while (isActive && isRecordingVideo) {
      recordingElapsedMs =
        (SystemClock.elapsedRealtime() - recordingStartMs).coerceAtLeast(0L)
      delay(100L)
    }
  }

  DisposableEffect(lensFacing, flashMode, cameraMode, dualBindFailedFallbackMode, lifecycleOwner) {
    var provider: ProcessCameraProvider? = null
    val providerFuture = ProcessCameraProvider.getInstance(context)
    val mainExecutor = ContextCompat.getMainExecutor(context)

    val bindRunnable = Runnable {
      try {
        val camProvider = providerFuture.get()
        provider = camProvider
        val desiredSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        val selector =
          if (camProvider.hasCamera(desiredSelector)) {
            desiredSelector
          } else {
            CameraSelector.DEFAULT_BACK_CAMERA
          }

        val preview =
          Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        val imgCap =
          ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(flashMode)
            .build()
        val recorder =
          Recorder.Builder()
            .setQualitySelector(
              QualitySelector.from(
                Quality.SD,
                FallbackStrategy.higherQualityOrLowerThan(Quality.SD),
              )
            )
            .setTargetVideoEncodingBitRate(VideoMediaCodec.CAMERA_VIDEO_TARGET_BITRATE)
            .build()
        val vidCap = VideoCapture.withOutput(recorder)

        camProvider.unbindAll()
        val camera =
          if (!dualBindFailedFallbackMode) {
            try {
              camProvider.bindToLifecycle(lifecycleOwner, selector, preview, imgCap, vidCap)
            } catch (_: Exception) {
              dualBindFailedFallbackMode = true
              camProvider.unbindAll()
              if (cameraMode == CameraMode.PHOTO) {
                camProvider.bindToLifecycle(lifecycleOwner, selector, preview, imgCap)
              } else {
                camProvider.bindToLifecycle(lifecycleOwner, selector, preview, vidCap)
              }
            }
          } else {
            if (cameraMode == CameraMode.PHOTO) {
              camProvider.bindToLifecycle(lifecycleOwner, selector, preview, imgCap)
            } else {
              camProvider.bindToLifecycle(lifecycleOwner, selector, preview, vidCap)
            }
          }

        boundCamera = camera
        imageCapture = imgCap
        videoCapture = vidCap
        cameraInitError = null
        if (camera.cameraInfo.hasFlashUnit()) {
          camera.cameraControl.enableTorch(isTorchOn && cameraMode == CameraMode.VIDEO)
        }
      } catch (e: Exception) {
        cameraInitError = e.localizedMessage ?: "Unable to start camera preview."
      }
    }

    providerFuture.addListener(bindRunnable, mainExecutor)

    onDispose {
      runCatching { activeRecording?.stop() }
      activeRecording = null
      isRecordingVideo = false
      runCatching { provider?.unbindAll() }
    }
  }

  fun takePhoto() {
    val imgCap = imageCapture ?: return
    if (isTakingPhoto || isRecordingVideo) return
    isTakingPhoto = true
    try {
      val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
      val file = File.createTempFile("cam_photo_", ".jpg", dir)
      val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()
      imgCap.flashMode = flashMode
      imgCap.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
          override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
            isTakingPhoto = false
            onMediaCaptured(
              DraftMediaSelection.Photo(
                uri = Uri.fromFile(file),
                sourceFilePath = file.absolutePath,
              )
            )
          }

          override fun onError(exception: ImageCaptureException) {
            isTakingPhoto = false
            runCatching { file.delete() }
            onError(exception.localizedMessage ?: "Failed to take photo")
          }
        },
      )
    } catch (e: Exception) {
      isTakingPhoto = false
      onError(e.localizedMessage ?: "Failed to take photo")
    }
  }

  fun startVideoRecording() {
    val vidCap = videoCapture ?: return
    if (isRecordingVideo || isTakingPhoto) return
    try {
      val dir = File(context.cacheDir, "camera_videos").apply { mkdirs() }
      val videoFile = File.createTempFile("cam_video_", ".mp4", dir)
      val fileOptions =
        FileOutputOptions.Builder(videoFile)
          .setFileSizeLimit(VideoMediaCodec.CAMERA_RECORDING_SAFETY_LIMIT_BYTES)
          .build()

      var pending = vidCap.output.prepareRecording(context, fileOptions)
      val hasAudioPerm =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
          PackageManager.PERMISSION_GRANTED
      if (hasAudioPerm) {
        pending = pending.withAudioEnabled()
      }

      if (boundCamera?.cameraInfo?.hasFlashUnit() == true && isTorchOn) {
        boundCamera?.cameraControl?.enableTorch(true)
      }

      recordingElapsedMs = 0L
      recordingBytes = 0L
      recordingStartMs = SystemClock.elapsedRealtime()
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)

      activeRecording =
        pending.start(ContextCompat.getMainExecutor(context)) { event ->
          when (event) {
            is VideoRecordEvent.Start -> {
              isRecordingVideo = true
              recordingStartMs = SystemClock.elapsedRealtime()
              recordingBytes = 0L
            }
            is VideoRecordEvent.Status -> {
              recordingBytes = event.recordingStats.numBytesRecorded
              val statsDurationMs = event.recordingStats.recordedDurationNanos / 1_000_000L
              if (statsDurationMs > recordingElapsedMs) {
                recordingElapsedMs = statsDurationMs
              }
            }
            is VideoRecordEvent.Finalize -> {
              isRecordingVideo = false
              activeRecording = null
              recordingStartMs = 0L
              recordingBytes = 0L
              if (boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                boundCamera?.cameraControl?.enableTorch(false)
              }
              val acceptableLimitStop =
                event.error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED ||
                  event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED
              if (!event.hasError() || acceptableLimitStop) {
                if (videoFile.exists() && videoFile.length() > 0L) {
                  onMediaCaptured(
                    DraftMediaSelection.Video(
                      uri = Uri.fromFile(videoFile),
                      sourceFilePath = videoFile.absolutePath,
                    )
                  )
                } else {
                  runCatching { videoFile.delete() }
                  onError("Recorded video was empty. Please hold longer.")
                }
              } else {
                runCatching { videoFile.delete() }
                if (event.error != VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE &&
                  event.error != VideoRecordEvent.Finalize.ERROR_NONE
                ) {
                  onError("Video recording stopped (${event.error}). Hold slightly longer to record.")
                }
              }
            }
          }
        }
    } catch (e: Exception) {
      isRecordingVideo = false
      activeRecording = null
      onError(e.localizedMessage ?: "Unable to record video")
    }
  }

  fun stopVideoRecording() {
    val rec = activeRecording ?: return
    runCatching { rec.stop() }
  }

  BackHandler {
    if (isRecordingVideo) stopVideoRecording() else onDismiss()
  }

  val pulseTransition = rememberInfiniteTransition(label = "cam_rec_pulse")
  val recDotAlpha by
    pulseTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse),
      label = "cam_rec_dot",
    )

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Color.Black)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {},
        )
  ) {
    AndroidView(
      factory = { previewView },
      modifier = Modifier.fillMaxSize(),
    )

    if (cameraInitError != null) {
      Surface(
        color = Color.Black.copy(alpha = 0.78f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.align(Alignment.Center).padding(24.dp),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = cameraInitError ?: "",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
          )
          Surface(
            onClick = onOpenGallery,
            color = WhatsAppGreen,
            shape = RoundedCornerShape(12.dp),
          ) {
            Text(
              text = stringResource(R.string.open_gallery_button),
              color = Color.White,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
          }
        }
      }
    }

    // Top bar: Close | Recording Timer | Flash toggle
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .align(Alignment.TopCenter)
          .background(
            Brush.verticalGradient(
              listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
            )
          )
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      IconButton(
        onClick = {
          if (isRecordingVideo) stopVideoRecording() else onDismiss()
        },
        modifier = Modifier.size(48.dp).testTag("camera_close_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Close,
          contentDescription = stringResource(R.string.close_camera_desc),
          tint = Color.White,
          modifier = Modifier.size(28.dp),
        )
      }

      if (isRecordingVideo) {
        Surface(
          color = Color(0xFFD32F2F).copy(alpha = 0.92f),
          shape = RoundedCornerShape(999.dp),
          modifier = Modifier.testTag("camera_recording_timer"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(
              modifier =
                Modifier.size(8.dp)
                  .clip(CircleShape)
                  .background(Color.White.copy(alpha = recDotAlpha))
            )
            Text(
              text =
                if (recordingBytes > 0L) {
                  "${VideoMediaCodec.formatDuration(recordingElapsedMs)} • ${VideoMediaCodec.formatFileSize(recordingBytes)}"
                } else {
                  VideoMediaCodec.formatDuration(recordingElapsedMs)
                },
              color = Color.White,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      } else {
        Surface(
          color = Color.Black.copy(alpha = 0.45f),
          shape = RoundedCornerShape(999.dp),
        ) {
          Text(
            text =
              if (cameraMode == CameraMode.PHOTO) {
                stringResource(R.string.camera_hint_photo)
              } else {
                stringResource(R.string.camera_hint_video)
              },
            color = Color.White.copy(alpha = 0.92f),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }

      val hasFlash = boundCamera?.cameraInfo?.hasFlashUnit() == true
      IconButton(
        enabled = hasFlash,
        onClick = {
          if (cameraMode == CameraMode.VIDEO) {
            isTorchOn = !isTorchOn
            boundCamera?.cameraControl?.enableTorch(isTorchOn)
          } else {
            flashMode =
              when (flashMode) {
                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                else -> ImageCapture.FLASH_MODE_AUTO
              }
          }
        },
        modifier = Modifier.size(48.dp).testTag("camera_flash_button"),
      ) {
        val flashIcon =
          if (cameraMode == CameraMode.VIDEO) {
            if (isTorchOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff
          } else {
            when (flashMode) {
              ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
              ImageCapture.FLASH_MODE_OFF -> Icons.Filled.FlashOff
              else -> Icons.Filled.FlashAuto
            }
          }
        Icon(
          imageVector = flashIcon,
          contentDescription = stringResource(R.string.toggle_flash_desc),
          tint = if (hasFlash) Color.White else Color.White.copy(alpha = 0.35f),
          modifier = Modifier.size(26.dp),
        )
      }
    }

    // Bottom WhatsApp-style controls: Gallery | Shutter | Flip Camera ABOVE Mode tabs, well clear of nav bar
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .align(Alignment.BottomCenter)
          .background(
            Brush.verticalGradient(
              listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
            )
          )
          .navigationBarsPadding()
          .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        // Left: Integrated Gallery Picker (Photos & Videos) aligned high & centered next to shutter
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Surface(
            onClick = {
              if (!isRecordingVideo) onOpenGallery()
            },
            color = Color.White.copy(alpha = 0.20f),
            shape = RoundedCornerShape(14.dp),
            modifier =
              Modifier.size(50.dp)
                .border(1.5.dp, Color.White.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
                .testTag("camera_gallery_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Filled.PhotoLibrary,
                contentDescription = stringResource(R.string.open_gallery_button),
                tint = Color.White,
                modifier = Modifier.size(25.dp),
              )
            }
          }
          Text(
            text = stringResource(R.string.gallery_short_label),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.92f),
          )
        }

        // Center: Shutter / Video Record Button
        val latestMode = rememberUpdatedState(cameraMode)
        val latestIsRecording = rememberUpdatedState(isRecordingVideo)
        val takePhotoAction = rememberUpdatedState(::takePhoto)
        val startVideoAction = rememberUpdatedState(::startVideoRecording)
        val stopVideoAction = rememberUpdatedState(::stopVideoRecording)

        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.size(80.dp)
              .pointerInput(Unit) {
                awaitEachGesture {
                  val down = awaitFirstDown(requireUnconsumed = false)
                  down.consume()
                  if (latestMode.value == CameraMode.VIDEO) {
                    while (true) {
                      val ev = awaitPointerEvent()
                      if (ev.changes.none { it.pressed }) {
                        if (latestIsRecording.value) {
                          stopVideoAction.value.invoke()
                        } else {
                          startVideoAction.value.invoke()
                        }
                        break
                      }
                    }
                  } else {
                    val downTime = SystemClock.elapsedRealtime()
                    var startedHoldVideo = false
                    while (true) {
                      val event = withTimeoutOrNull(60L) { awaitPointerEvent() }
                      val elapsed = SystemClock.elapsedRealtime() - downTime
                      if (event == null) {
                        if (!startedHoldVideo && elapsed >= 340L) {
                          startedHoldVideo = true
                          startVideoAction.value.invoke()
                        }
                      } else if (event.changes.none { it.pressed }) {
                        if (startedHoldVideo) {
                          stopVideoAction.value.invoke()
                        } else {
                          takePhotoAction.value.invoke()
                        }
                        break
                      }
                    }
                  }
                }
              }
              .testTag("camera_shutter_button"),
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 4.dp.toPx()
            drawCircle(
              color =
                if (isRecordingVideo) Color(0xFFE53935).copy(alpha = recDotAlpha)
                else Color.White.copy(alpha = 0.9f),
              style = Stroke(width = if (isRecordingVideo) strokePx + 2.dp.toPx() else strokePx),
            )
          }

          if (isTakingPhoto) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 3.dp,
              modifier = Modifier.size(32.dp),
            )
          } else if (isRecordingVideo) {
            Box(
              modifier =
                Modifier.size(30.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(Color(0xFFE53935))
            )
          } else {
            Box(
              modifier =
                Modifier.size(62.dp)
                  .clip(CircleShape)
                  .background(
                    if (cameraMode == CameraMode.VIDEO) Color(0xFFE53935) else Color.White
                  )
            )
          }
        }

        // Right: Flip Front / Back Camera
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Surface(
            onClick = {
              if (!isRecordingVideo) {
                isTorchOn = false
                lensFacing =
                  if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                    CameraSelector.LENS_FACING_FRONT
                  } else {
                    CameraSelector.LENS_FACING_BACK
                  }
              }
            },
            color = Color.White.copy(alpha = 0.20f),
            shape = CircleShape,
            modifier = Modifier.size(50.dp).testTag("camera_flip_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Filled.Cameraswitch,
                contentDescription = stringResource(R.string.switch_camera_desc),
                tint = Color.White,
                modifier = Modifier.size(25.dp),
              )
            }
          }
          Text(
            text = stringResource(R.string.flip_camera_label),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.92f),
          )
        }
      }

      if (!isRecordingVideo) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CameraModeChip(
            label = stringResource(R.string.camera_mode_video),
            icon = Icons.Filled.Videocam,
            selected = cameraMode == CameraMode.VIDEO,
            testTag = "camera_mode_video_tab",
            onClick = { cameraMode = CameraMode.VIDEO },
          )
          CameraModeChip(
            label = stringResource(R.string.camera_mode_photo),
            icon = Icons.Filled.PhotoCamera,
            selected = cameraMode == CameraMode.PHOTO,
            testTag = "camera_mode_photo_tab",
            onClick = { cameraMode = CameraMode.PHOTO },
          )
        }
      }
    }
  }
}

@Composable
private fun CameraModeChip(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    color = if (selected) Color.White else Color.Black.copy(alpha = 0.45f),
    shape = RoundedCornerShape(999.dp),
    modifier = Modifier.height(36.dp).testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) Color.Black else Color.White,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) Color.Black else Color.White,
      )
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
fun MediaSendPreviewDialog(
  draft: DraftMediaSelection,
  initialCaption: String,
  onDismiss: () -> Unit,
  onSendPhoto: (imageBase64: String, caption: String) -> Unit,
  onSendVideo: (encoded: EncodedVideo, caption: String) -> Unit,
) {
  val context = LocalContext.current
  var caption by remember(draft) { mutableStateOf(initialCaption) }
  var isPreparing by remember(draft) { mutableStateOf(true) }
  var prepProgress by remember(draft) { mutableFloatStateOf(0f) }
  var prepError by remember(draft) { mutableStateOf<String?>(null) }
  var preparedPhotoBase64 by remember(draft) { mutableStateOf("") }
  var preparedVideo by remember(draft) { mutableStateOf<EncodedVideo?>(null) }
  var playbackFile by remember(draft) { mutableStateOf<File?>(null) }

  BackHandler(onBack = onDismiss)

  LaunchedEffect(draft) {
    isPreparing = true
    prepProgress = 0f
    prepError = null
    when (draft) {
      is DraftMediaSelection.Photo -> {
        val result = ImageCodec.compressUriToBase64(context, draft.uri)
        result.fold(
          onSuccess = { b64 -> preparedPhotoBase64 = b64 },
          onFailure = { err -> prepError = err.localizedMessage ?: "Failed to prepare photo." },
        )
      }
      is DraftMediaSelection.Video -> {
        val result =
          VideoMediaCodec.prepareVideoForSend(
            context = context,
            uri = draft.uri,
            onProgress = { progress -> prepProgress = progress },
          )
        result.fold(
          onSuccess = { encoded ->
            preparedVideo = encoded
            playbackFile = encoded.compressedFile
          },
          onFailure = { err ->
            prepError =
              err.localizedMessage
                ?: "Unable to prepare this video for sending. Please try another video."
          },
        )
      }
    }
    isPreparing = false
  }

  val decodedPhotoBitmap by
    produceState<ImageBitmap?>(initialValue = null, key1 = preparedPhotoBase64) {
      value =
        if (preparedPhotoBase64.isNotBlank()) {
          ImageCodec.decodeToImageBitmap("send_preview_${preparedPhotoBase64.hashCode()}", preparedPhotoBase64)
        } else {
          null
        }
    }

  val canSend =
    !isPreparing &&
      prepError == null &&
      ((draft is DraftMediaSelection.Photo && preparedPhotoBase64.isNotBlank()) ||
        (draft is DraftMediaSelection.Video && preparedVideo != null))

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(Color(0xFF0B141A))
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding()
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {},
        ),
  ) {
    // Top Bar
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      IconButton(
        onClick = onDismiss,
        modifier =
          Modifier.size(48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .testTag("media_preview_close_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Close,
          contentDescription = stringResource(R.string.cancel_button),
          tint = Color.White,
        )
      }

      val readyVid = preparedVideo
      Column(horizontalAlignment = Alignment.End) {
        Surface(
          color =
            if (prepError != null) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f)
            else Color.White.copy(alpha = 0.14f),
          shape = RoundedCornerShape(999.dp),
        ) {
          Text(
            text =
              when {
                prepError != null && draft is DraftMediaSelection.Video -> "Unable to send video"
                readyVid != null ->
                  "Video • ${VideoMediaCodec.formatDuration(readyVid.durationMs)} • ${VideoMediaCodec.formatFileSize(readyVid.finalSizeBytes)}"
                draft is DraftMediaSelection.Video -> "Video"
                else -> "Photo"
              },
            color =
              if (prepError != null) MaterialTheme.colorScheme.onErrorContainer else Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          )
        }
      }
    }

    // Center Media Stage (always cleanly bounded between top bar and caption input)
    Box(
      modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp),
      contentAlignment = Alignment.Center,
    ) {
      when (draft) {
        is DraftMediaSelection.Photo -> {
          val bmp = decodedPhotoBitmap
          if (bmp != null) {
            Image(
              bitmap = bmp,
              contentDescription = stringResource(R.string.media_preview_photo_desc),
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
        is DraftMediaSelection.Video -> {
          val readyPlayback = playbackFile
          if (readyPlayback != null && prepError == null) {
            val previewUri = remember(readyPlayback.absolutePath) { Uri.fromFile(readyPlayback) }
            val player =
              remember(previewUri) {
                ExoPlayer.Builder(context).build().apply {
                  setMediaItem(MediaItem.fromUri(previewUri))
                  repeatMode = Player.REPEAT_MODE_ONE
                  prepare()
                  playWhenReady = true
                }
              }
            DisposableEffect(player) {
              onDispose { player.release() }
            }
            AndroidView(
              factory = { ctx ->
                PlayerView(ctx).apply {
                  useController = true
                  this.player = player
                }
              },
              update = { view ->
                if (view.player !== player) view.player = player
              },
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }

      if (isPreparing) {
        Surface(
          color = Color.Black.copy(alpha = 0.82f),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.padding(horizontal = 24.dp),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CircularProgressIndicator(color = WhatsAppGreen)
            if (draft is DraftMediaSelection.Video) {
              val pct = (prepProgress * 100f).toInt().coerceIn(0, 100)
              Text(
                text =
                  if (pct > 0) "Compressing video… $pct%"
                  else stringResource(R.string.preparing_video_label),
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
              if (pct > 0) {
                LinearProgressIndicator(
                  progress = { prepProgress.coerceIn(0f, 1f) },
                  color = WhatsAppGreen,
                  trackColor = Color.White.copy(alpha = 0.2f),
                  modifier = Modifier.fillMaxWidth(0.7f),
                )
              }
              Text(
                text = "Optimizing video for sharing…",
                color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelSmall,
              )
            } else {
              Text(
                text = stringResource(R.string.preparing_photo_label),
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
        }
      }

      val errMsg = prepError
      if (errMsg != null) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.padding(24.dp).testTag("media_preview_error_banner"),
        ) {
          Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.WarningAmber,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(24.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text =
                  if (draft is DraftMediaSelection.Video) "Video Cannot Be Sent"
                  else "Photo Cannot Be Sent",
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = errMsg,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
        }
      }
    }

    // Bottom Caption & WhatsApp Send Bar (guaranteed above navigation bar & keyboard)
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(Color(0xFF0E1A22))
          .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        color = Color(0xFF1F2C34),
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.weight(1f),
      ) {
        TextField(
          value = caption,
          onValueChange = { caption = it },
          enabled = prepError == null,
          placeholder = {
            Text(
              text = stringResource(R.string.add_caption_hint),
              color = Color.White.copy(alpha = 0.68f),
            )
          },
          maxLines = 4,
          colors =
            TextFieldDefaults.colors(
              focusedContainerColor = Color.Transparent,
              unfocusedContainerColor = Color.Transparent,
              disabledContainerColor = Color.Transparent,
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              disabledTextColor = Color.White.copy(alpha = 0.45f),
              cursorColor = WhatsAppGreen,
              focusedIndicatorColor = Color.Transparent,
              unfocusedIndicatorColor = Color.Transparent,
              disabledIndicatorColor = Color.Transparent,
            ),
          modifier = Modifier.fillMaxWidth().testTag("media_preview_caption_input"),
        )
      }

      Surface(
        onClick = {
          if (!canSend) return@Surface
          when (draft) {
            is DraftMediaSelection.Photo -> onSendPhoto(preparedPhotoBase64, caption)
            is DraftMediaSelection.Video -> {
              val vid = preparedVideo ?: return@Surface
              onSendVideo(vid, caption)
            }
          }
        },
        enabled = canSend,
        shape = CircleShape,
        color = if (canSend) WhatsAppGreen else Color.Gray.copy(alpha = 0.5f),
        modifier = Modifier.size(52.dp).testTag("media_preview_send_button"),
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
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
fun FullScreenVideoPlayerDialog(
  message: ChatMessage,
  loadVideoFile: suspend ((Float) -> Unit) -> Result<File>,
  canDelete: Boolean,
  canForwardInApp: Boolean = false,
  isSavingToGallery: Boolean = false,
  onDownload: () -> Unit = {},
  onForward: () -> Unit = {},
  onShare: () -> Unit = {},
  onDismiss: () -> Unit,
  onRequestDelete: () -> Unit,
) {
  val context = LocalContext.current
  var videoFile by remember(message.id) { mutableStateOf<File?>(null) }
  var loadProgress by remember(message.id) { mutableFloatStateOf(0f) }
  var loadError by remember(message.id) { mutableStateOf<String?>(null) }

  LaunchedEffect(message.id, message.videoChunkCount, message.videoBase64) {
    videoFile = null
    loadProgress = 0f
    loadError = null
    val result = loadVideoFile { p -> loadProgress = p }
    result.fold(
      onSuccess = { file -> videoFile = file },
      onFailure = { err -> loadError = err.localizedMessage ?: "Failed to load video." },
    )
  }

  BackHandler(onBack = onDismiss)

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(Color.Black)
        .statusBarsPadding()
        .navigationBarsPadding()
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {},
        ),
  ) {
    // Top bar: Sender info + Download + Forward + Share + Delete + Close
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
        Text(
          text = message.senderName.ifBlank { "Admin" },
          color = Color.White,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val sizeSuffix =
          if (message.videoSizeBytes > 0L) " • ${VideoMediaCodec.formatFileSize(message.videoSizeBytes)}"
          else ""
        Text(
          text =
            "${formatShortTime(message.createdAt)} • ${VideoMediaCodec.formatDuration(message.videoDurationMs)}$sizeSuffix",
          color = Color.White.copy(alpha = 0.78f),
          style = MaterialTheme.typography.labelSmall,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = { if (!isSavingToGallery) onDownload() },
          modifier = Modifier.size(48.dp).testTag("fullscreen_video_download_button"),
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
        if (canForwardInApp) {
          IconButton(
            onClick = onForward,
            modifier = Modifier.size(48.dp).testTag("fullscreen_video_forward_button"),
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
          onClick = onShare,
          modifier = Modifier.size(48.dp).testTag("fullscreen_video_share_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Share,
            contentDescription = stringResource(R.string.share_media_desc),
            tint = Color.White,
            modifier = Modifier.size(23.dp),
          )
        }
        if (canDelete) {
          IconButton(
            onClick = {
              onDismiss()
              onRequestDelete()
            },
            modifier = Modifier.size(48.dp).testTag("fullscreen_video_delete_button"),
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
          onClick = onDismiss,
          modifier = Modifier.size(48.dp).testTag("fullscreen_video_close_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = stringResource(R.string.close_video_desc),
            tint = Color.White,
            modifier = Modifier.size(26.dp),
          )
        }
      }
    }

    // Center ExoPlayer stage
    Box(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentAlignment = Alignment.Center,
    ) {
      val errText = loadError
      val readyFile = videoFile
      if (errText != null) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.padding(24.dp),
        ) {
          Text(
            text = errText,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(18.dp),
          )
        }
      } else if (readyFile == null) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.padding(horizontal = 32.dp),
        ) {
          CircularProgressIndicator(color = WhatsAppGreen)
          val pct = (loadProgress * 100f).toInt().coerceIn(0, 100)
          if (pct > 0) {
            LinearProgressIndicator(
              progress = { loadProgress.coerceIn(0f, 1f) },
              color = WhatsAppGreen,
              trackColor = Color.White.copy(alpha = 0.2f),
              modifier = Modifier.fillMaxWidth(0.65f),
            )
            Text(
              text = "Loading video… $pct%",
              color = Color.White.copy(alpha = 0.85f),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      } else {
        val player =
          remember(readyFile.absolutePath) {
            ExoPlayer.Builder(context).build().apply {
              setMediaItem(MediaItem.fromUri(Uri.fromFile(readyFile)))
              prepare()
              playWhenReady = true
            }
          }
        DisposableEffect(player) {
          onDispose { player.release() }
        }
        AndroidView(
          factory = { ctx ->
            PlayerView(ctx).apply {
              useController = true
              this.player = player
            }
          },
          update = { view ->
            if (view.player !== player) view.player = player
          },
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    if (message.text.isNotBlank()) {
      Surface(
        color = Color(0xFF141D24),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(12.dp),
      ) {
        Text(
          text = message.text,
          color = Color.White,
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
      }
    }
  }
}
