package com.example.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RecordedVoiceNote(
  val audioBase64: String,
  val durationMs: Long,
)

data class VoicePlaybackState(
  val activeMessageId: String? = null,
  val isPlaying: Boolean = false,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
)

object VoiceAudioCodec {
  const val MAX_AUDIO_BASE64_LENGTH = 450_000
  const val MAX_RECORDING_DURATION_MS = 90_000L

  fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) + 499L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
  }

  fun waveformBars(seedKey: String, barCount: Int = 26): List<Float> {
    val seed = seedKey.hashCode().toLong()
    return List(barCount) { idx ->
      val mixed = ((seed xor (idx.toLong() * 2654435761L)) ushr 8) and 0xFFL
      0.24f + (mixed.toFloat() / 255f) * 0.76f
    }
  }
}

class VoiceRecorderController(context: Context) {
  private val appContext = context.applicationContext
  private var recorder: MediaRecorder? = null
  private var currentFile: File? = null
  private var startedAtMs: Long = 0L

  fun startRecording(): Result<Unit> {
    cancelRecording()
    return try {
      val audioDir = File(appContext.cacheDir, "voice_notes").apply { mkdirs() }
      val audioFile = File.createTempFile("voice_", ".m4a", audioDir)
      val instance =
        try {
          createRecorder().apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(44_100)
            setAudioEncodingBitRate(32_000)
            setAudioChannels(1)
            setOutputFile(audioFile.absolutePath)
            prepare()
            start()
          }
        } catch (_: Exception) {
          runCatching { audioFile.delete() }
          val fallbackFile = File.createTempFile("voice_", ".3gp", audioDir)
          return try {
            val fallbackRecorder =
              createRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
                setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
                setOutputFile(fallbackFile.absolutePath)
                prepare()
                start()
              }
            recorder = fallbackRecorder
            currentFile = fallbackFile
            startedAtMs = System.currentTimeMillis()
            Result.success(Unit)
          } catch (fallbackErr: Exception) {
            runCatching { fallbackFile.delete() }
            cancelRecording()
            Result.failure(fallbackErr)
          }
        }
      recorder = instance
      currentFile = audioFile
      startedAtMs = System.currentTimeMillis()
      Result.success(Unit)
    } catch (e: Exception) {
      cancelRecording()
      Result.failure(e)
    }
  }

  private fun createRecorder(): MediaRecorder =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      MediaRecorder(appContext)
    } else {
      @Suppress("DEPRECATION") MediaRecorder()
    }

  fun sampleNormalizedAmplitude(): Float {
    val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
    return (amp / 28_000f).coerceIn(0.12f, 1.0f)
  }

  suspend fun stopAndEncode(): Result<RecordedVoiceNote> =
    withContext(Dispatchers.IO) {
      val activeRecorder = recorder
      val file = currentFile
      val fallbackElapsed = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
      recorder = null
      currentFile = null
      startedAtMs = 0L

      try {
        if (activeRecorder == null || file == null) {
          return@withContext Result.failure(IllegalStateException("No active voice recording."))
        }
        try {
          activeRecorder.stop()
        } catch (stopErr: RuntimeException) {
          runCatching { activeRecorder.release() }
          runCatching { file.delete() }
          return@withContext Result.failure(
            IllegalStateException("Voice message was too short. Hold the mic longer to record.", stopErr)
          )
        }
        runCatching { activeRecorder.release() }

        if (!file.exists() || file.length() == 0L) {
          runCatching { file.delete() }
          return@withContext Result.failure(IllegalStateException("Recorded audio was empty."))
        }

        val measuredDuration =
          runCatching {
            val retriever = MediaMetadataRetriever()
            try {
              retriever.setDataSource(file.absolutePath)
              retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
            } finally {
              runCatching { retriever.release() }
            }
          }.getOrNull()
        val durationMs = (measuredDuration ?: fallbackElapsed).coerceIn(500L, 300_000L)

        val bytes = file.readBytes()
        runCatching { file.delete() }
        if (bytes.isEmpty()) {
          return@withContext Result.failure(IllegalStateException("Recorded audio was empty."))
        }

        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        if (encoded.length > VoiceAudioCodec.MAX_AUDIO_BASE64_LENGTH) {
          return@withContext Result.failure(
            IllegalArgumentException("Voice message is too long. Keep voice notes under 90 seconds.")
          )
        }
        Result.success(RecordedVoiceNote(audioBase64 = encoded, durationMs = durationMs))
      } catch (e: Exception) {
        runCatching { activeRecorder?.release() }
        runCatching { file?.delete() }
        Result.failure(e)
      }
    }

  fun cancelRecording() {
    val activeRecorder = recorder
    val file = currentFile
    recorder = null
    currentFile = null
    startedAtMs = 0L
    if (activeRecorder != null) {
      runCatching { activeRecorder.stop() }
      runCatching { activeRecorder.release() }
    }
    if (file != null) {
      runCatching { file.delete() }
    }
  }
}

class VoicePlaybackController(context: Context) {
  private val appContext = context.applicationContext
  private val _state = MutableStateFlow(VoicePlaybackState())
  val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

  private var mediaPlayer: MediaPlayer? = null
  private var tickerJob: Job? = null
  private val playRequestToken = AtomicInteger(0)

  fun togglePlayPause(
    scope: CoroutineScope,
    messageId: String,
    audioBase64: String,
    fallbackDurationMs: Long,
    onError: (String) -> Unit = {},
  ) {
    val current = _state.value
    val activePlayer = mediaPlayer
    if (current.activeMessageId == messageId && activePlayer != null) {
      if (current.isPlaying) {
        runCatching { activePlayer.pause() }
        tickerJob?.cancel()
        _state.value =
          current.copy(
            isPlaying = false,
            positionMs = runCatching { activePlayer.currentPosition.toLong() }.getOrDefault(current.positionMs),
          )
      } else {
        runCatching { activePlayer.start() }
          .onSuccess {
            _state.value = current.copy(isPlaying = true)
            startTicker(scope, messageId)
          }
          .onFailure { err ->
            onError(err.localizedMessage ?: "Unable to play voice message")
          }
      }
      return
    }

    stopCurrent()
    if (audioBase64.isBlank()) {
      onError("Audio data unavailable for this voice message.")
      return
    }
    val requestToken = playRequestToken.incrementAndGet()

    scope.launch {
      val fileResult =
        withContext(Dispatchers.IO) {
          runCatching {
            val cacheDir = File(appContext.cacheDir, "voice_playback").apply { mkdirs() }
            val safeId = messageId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val audioFile = File(cacheDir, "voice_$safeId.m4a")
            if (!audioFile.exists() || audioFile.length() == 0L) {
              val decoded = Base64.decode(audioBase64, Base64.DEFAULT)
              audioFile.writeBytes(decoded)
            }
            audioFile
          }
        }
      if (playRequestToken.get() != requestToken) return@launch

      fileResult.fold(
        onSuccess = { audioFile ->
          try {
            val player =
              MediaPlayer().apply {
                setAudioAttributes(
                  AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                )
                setDataSource(audioFile.absolutePath)
                prepare()
              }
            if (playRequestToken.get() != requestToken) {
              runCatching { player.release() }
              return@launch
            }
            val totalDuration =
              player.duration.toLong().takeIf { it > 0L } ?: fallbackDurationMs.coerceAtLeast(1000L)
            player.setOnCompletionListener {
              tickerJob?.cancel()
              runCatching { it.seekTo(0) }
              _state.value =
                VoicePlaybackState(
                  activeMessageId = messageId,
                  isPlaying = false,
                  positionMs = 0L,
                  durationMs = totalDuration,
                )
            }
            mediaPlayer = player
            player.start()
            _state.value =
              VoicePlaybackState(
                activeMessageId = messageId,
                isPlaying = true,
                positionMs = 0L,
                durationMs = totalDuration,
              )
            startTicker(scope, messageId)
          } catch (e: Exception) {
            stopCurrent()
            onError(e.localizedMessage ?: "Unable to play voice message")
          }
        },
        onFailure = { err ->
          onError(err.localizedMessage ?: "Unable to decode voice message")
        },
      )
    }
  }

  fun seekToFraction(messageId: String, fraction: Float) {
    val current = _state.value
    val player = mediaPlayer ?: return
    if (current.activeMessageId != messageId || current.durationMs <= 0L) return
    val targetMs = (current.durationMs * fraction.coerceIn(0f, 1f)).toLong()
    runCatching { player.seekTo(targetMs.toInt()) }
    _state.value = current.copy(positionMs = targetMs)
  }

  private fun startTicker(scope: CoroutineScope, messageId: String) {
    tickerJob?.cancel()
    tickerJob =
      scope.launch {
        while (isActive) {
          val player = mediaPlayer ?: break
          val stateSnapshot = _state.value
          if (stateSnapshot.activeMessageId != messageId || !stateSnapshot.isPlaying) break
          val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(stateSnapshot.positionMs)
          _state.value = stateSnapshot.copy(positionMs = pos.coerceIn(0L, stateSnapshot.durationMs))
          delay(75L)
        }
      }
  }

  fun stopCurrent() {
    playRequestToken.incrementAndGet()
    tickerJob?.cancel()
    tickerJob = null
    val player = mediaPlayer
    mediaPlayer = null
    if (player != null) {
      runCatching {
        if (player.isPlaying) player.stop()
      }
      runCatching { player.release() }
    }
    _state.value = VoicePlaybackState()
  }

  fun release() {
    stopCurrent()
  }
}
