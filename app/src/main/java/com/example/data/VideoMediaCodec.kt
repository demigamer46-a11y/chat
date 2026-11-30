package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class EncodedVideo(
  val compressedFile: File,
  val thumbnailBase64: String,
  val durationMs: Long,
  val originalSizeBytes: Long,
  val finalSizeBytes: Long,
  val wasCompressed: Boolean = false,
)

object VideoMediaCodec {
  const val MAX_VIDEO_SIZE_MB = 106L
  const val MAX_VIDEO_FILE_BYTES = 106L * 1024L * 1024L // 111,149,056 bytes (106 MB)
  const val INLINE_VIDEO_MAX_BYTES = 400_000L
  const val MAX_THUMBNAIL_BASE64_LENGTH = 110_000
  const val VIDEO_CHUNK_RAW_BYTES = 520 * 1024 // ~520 KB raw -> ~710 KB Base64 (< 750 KB rule limit)
  const val MAX_VIDEO_CHUNKS = 500
  const val MAX_VIDEO_DURATION_MS = 24L * 60L * 60L * 1000L
  const val CAMERA_VIDEO_TARGET_BITRATE = 1_250_000
  const val CAMERA_RECORDING_SAFETY_LIMIT_BYTES = 250L * 1024L * 1024L

  private const val FAST_PATH_MAX_BYTES = 14L * 1024L * 1024L
  private const val EFFICIENT_BITRATE_THRESHOLD_BPS = 1_650_000.0
  private const val COMPRESS_TARGET_RATIO = 0.86
  private const val MIN_VIDEO_BITRATE_BPS = 95_000L
  private const val MAX_VIDEO_BITRATE_BPS = 1_450_000L

  fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) + 499L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
  }

  fun formatFileSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
      safe < 1024L -> "$safe B"
      safe < 1024L * 1024L -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
      else -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
    }
  }

  fun queryUriSizeBytes(context: Context, uri: Uri): Long {
    if ("file".equals(uri.scheme, ignoreCase = true)) {
      val path = uri.path
      if (!path.isNullOrBlank()) {
        val len = runCatching { File(path).length() }.getOrDefault(0L)
        if (len > 0L) return len
      }
    }
    val fdSize =
      runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
      }.getOrDefault(-1L)
    if (fdSize > 0L) return fdSize

    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
        } else {
          -1L
        }
      } ?: -1L
    }.getOrDefault(-1L)
  }

  suspend fun isVideoUri(context: Context, uri: Uri): Boolean =
    withContext(Dispatchers.IO) {
      val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
      if (mime.startsWith("video/", ignoreCase = true)) return@withContext true
      if (mime.startsWith("image/", ignoreCase = true)) return@withContext false

      val retriever = MediaMetadataRetriever()
      try {
        retriever.setDataSource(context, uri)
        val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
        hasVideo.equals("yes", ignoreCase = true)
      } catch (_: Exception) {
        false
      } finally {
        runCatching { retriever.release() }
      }
    }

  suspend fun extractThumbnailAndDuration(context: Context, uri: Uri): Pair<String, Long> =
    withContext(Dispatchers.IO) {
      val retriever = MediaMetadataRetriever()
      try {
        retriever.setDataSource(context, uri)
        val durationMs =
          retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?.coerceIn(0L, MAX_VIDEO_DURATION_MS) ?: 0L
        val frame =
          retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: retriever.frameAtTime
        val thumbBase64 = if (frame != null) compressThumbnailBitmap(frame) else ""
        thumbBase64 to durationMs
      } catch (_: Exception) {
        "" to 0L
      } finally {
        runCatching { retriever.release() }
      }
    }

  private fun compressThumbnailBitmap(source: Bitmap): String {
    val maxDim = 480
    val longest = max(source.width, source.height).coerceAtLeast(1)
    val scaled =
      if (longest > maxDim) {
        val ratio = maxDim.toFloat() / longest.toFloat()
        val w = (source.width * ratio).toInt().coerceAtLeast(1)
        val h = (source.height * ratio).toInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(source, w, h, true)
      } else {
        source
      }

    var quality = 72
    var encoded = ""
    while (quality >= 32) {
      val out = ByteArrayOutputStream()
      scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
      val candidate = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
      if (candidate.length <= MAX_THUMBNAIL_BASE64_LENGTH) {
        encoded = candidate
        break
      }
      quality -= 12
    }
    if (scaled !== source) scaled.recycle()
    source.recycle()
    return encoded
  }

  private fun copyUriToDraftFile(context: Context, uri: Uri, destFile: File): Boolean {
    return runCatching {
      context.contentResolver.openInputStream(uri)?.use { input ->
        destFile.outputStream().use { output ->
          input.copyTo(output, bufferSize = 64 * 1024)
        }
      }
      destFile.exists() && destFile.length() > 0L
    }.getOrDefault(false)
  }

  suspend fun prepareVideoForSend(
    context: Context,
    uri: Uri,
    onProgress: (Float) -> Unit = {},
  ): Result<EncodedVideo> {
    val appContext = context.applicationContext
    val (initialThumb, origDurationMs) = extractThumbnailAndDuration(appContext, uri)
    val origSizeBytes =
      withContext(Dispatchers.IO) { queryUriSizeBytes(appContext, uri).coerceAtLeast(0L) }
    val mime =
      withContext(Dispatchers.IO) {
        runCatching { appContext.contentResolver.getType(uri) }.getOrNull().orEmpty()
      }
    val isMp4 =
      mime.equals("video/mp4", ignoreCase = true) ||
        uri.toString().endsWith(".mp4", ignoreCase = true)
    val durationSec = (origDurationMs / 1000.0).coerceAtLeast(1.0)
    val origBitrateBps =
      if (origSizeBytes > 0L && origDurationMs > 0L) (origSizeBytes * 8.0) / durationSec else Double.MAX_VALUE

    val draftDir = File(appContext.cacheDir, "video_drafts").apply { mkdirs() }
    val directCandidateFile =
      withContext(Dispatchers.IO) { File.createTempFile("vid_draft_", ".mp4", draftDir) }

    // Fast path: If video is already within the 106 MB limit (111,149,056 bytes), send directly without slow transcoding!
    val copied = withContext(Dispatchers.IO) { copyUriToDraftFile(appContext, uri, directCandidateFile) }
    if (copied && directCandidateFile.exists() && directCandidateFile.length() in 1L..MAX_VIDEO_FILE_BYTES) {
      val actualSize = directCandidateFile.length()
      val (thumb, finalDur) = extractThumbnailAndDuration(appContext, Uri.fromFile(directCandidateFile))
      onProgress(1f)
      return Result.success(
        EncodedVideo(
          compressedFile = directCandidateFile,
          thumbnailBase64 = thumb.ifBlank { initialThumb },
          durationMs = if (finalDur > 0L) finalDur else origDurationMs.coerceAtLeast(500L),
          originalSizeBytes = if (origSizeBytes > 0L) origSizeBytes else actualSize,
          finalSizeBytes = actualSize,
          wasCompressed = false,
        )
      )
    }
    withContext(Dispatchers.IO) { runCatching { directCandidateFile.delete() } }

    // Calculate adaptive target bitrate to preserve FULL duration while compressing within 106 MB
    val targetBudgetBytes = (MAX_VIDEO_FILE_BYTES * COMPRESS_TARGET_RATIO).toLong()
    val audioReserveBps =
      when {
        durationSec > 1800.0 -> 32_000L
        durationSec > 420.0 -> 64_000L
        else -> 96_000L
      }
    val budgetVideoBitrate = ((targetBudgetBytes * 8.0) / durationSec).toLong() - audioReserveBps
    if (budgetVideoBitrate < MIN_VIDEO_BITRATE_BPS) {
      return Result.failure(
        IllegalArgumentException(
          "Unable to compress this video for sending. Please try a shorter or smaller video."
        )
      )
    }

    val pass1Bitrate =
      budgetVideoBitrate
        .coerceIn(MIN_VIDEO_BITRATE_BPS, MAX_VIDEO_BITRATE_BPS)
        .toInt()
    val pass1ShortSide =
      when {
        pass1Bitrate >= 1_000_000 -> 720
        pass1Bitrate >= 460_000 -> 480
        else -> 360
      }

    val outFile1 = withContext(Dispatchers.IO) { File.createTempFile("vid_tx1_", ".mp4", draftDir) }
    val outFile2 = withContext(Dispatchers.IO) { File.createTempFile("vid_tx2_", ".mp4", draftDir) }

    try {
      transcodeWithMedia3(
        context = appContext,
        inputUri = uri,
        outputPath = outFile1.absolutePath,
        targetBitrate = pass1Bitrate,
        shortSidePx = pass1ShortSide,
        onProgress = { p -> onProgress((p * 0.85f).coerceIn(0f, 0.85f)) },
      )

      var finalFile = outFile1
      if (outFile1.exists() && outFile1.length() > MAX_VIDEO_FILE_BYTES) {
        val ratio =
          (MAX_VIDEO_FILE_BYTES * 0.78 / outFile1.length().toDouble()).coerceIn(0.25, 0.75)
        val tighterBitrate =
          (pass1Bitrate * ratio).toLong().coerceAtLeast(110_000L).toInt()
        transcodeWithMedia3(
          context = appContext,
          inputUri = uri,
          outputPath = outFile2.absolutePath,
          targetBitrate = tighterBitrate,
          shortSidePx = 320,
          onProgress = { p -> onProgress((0.85f + p * 0.14f).coerceIn(0.85f, 0.99f)) },
        )
        if (outFile2.exists() && outFile2.length() in 1L..outFile1.length()) {
          runCatching { outFile1.delete() }
          finalFile = outFile2
        } else {
          runCatching { outFile2.delete() }
        }
      } else {
        runCatching { outFile2.delete() }
      }

      // If original MP4 was already <= 106 MB and somehow smaller than transcoded output, keep smaller
      if (isMp4 &&
        origSizeBytes in 1L..MAX_VIDEO_FILE_BYTES &&
        (!finalFile.exists() || finalFile.length() == 0L || finalFile.length() > origSizeBytes)
      ) {
        val fallbackCopy =
          withContext(Dispatchers.IO) { File.createTempFile("vid_orig_", ".mp4", draftDir) }
        val copied = withContext(Dispatchers.IO) { copyUriToDraftFile(appContext, uri, fallbackCopy) }
        if (copied && fallbackCopy.length() in 1L..MAX_VIDEO_FILE_BYTES) {
          runCatching { finalFile.delete() }
          onProgress(1f)
          val (thumb, finalDur) =
            extractThumbnailAndDuration(appContext, Uri.fromFile(fallbackCopy))
          return Result.success(
            EncodedVideo(
              compressedFile = fallbackCopy,
              thumbnailBase64 = thumb.ifBlank { initialThumb },
              durationMs = finalDur.takeIf { it > 0L } ?: origDurationMs.coerceAtLeast(500L),
              originalSizeBytes = origSizeBytes,
              finalSizeBytes = fallbackCopy.length(),
              wasCompressed = false,
            )
          )
        } else {
          runCatching { fallbackCopy.delete() }
        }
      }

      return withContext(Dispatchers.IO) {
        if (!finalFile.exists() || finalFile.length() == 0L) {
          runCatching { finalFile.delete() }
          return@withContext Result.failure(
            IllegalStateException("Video compression failed. Please try another video.")
          )
        }
        val finalSize = finalFile.length()
        if (finalSize > MAX_VIDEO_FILE_BYTES) {
          runCatching { finalFile.delete() }
          return@withContext Result.failure(
            IllegalArgumentException(
              "Unable to compress this video for sending. Please try a shorter or smaller video."
            )
          )
        }
        val (thumb, finalDur) = extractThumbnailAndDuration(appContext, Uri.fromFile(finalFile))
        onProgress(1f)
        Result.success(
          EncodedVideo(
            compressedFile = finalFile,
            thumbnailBase64 = thumb.ifBlank { initialThumb },
            durationMs = finalDur.takeIf { it > 0L } ?: origDurationMs.coerceAtLeast(500L),
            originalSizeBytes = if (origSizeBytes > 0L) origSizeBytes else finalSize,
            finalSizeBytes = finalSize,
            wasCompressed = true,
          )
        )
      }
    } catch (e: Exception) {
      withContext(Dispatchers.IO) {
        runCatching { outFile1.delete() }
        runCatching { outFile2.delete() }
      }
      // Last-chance fallback if original MP4 was already <= 106 MB
      if (isMp4 && origSizeBytes in 1L..MAX_VIDEO_FILE_BYTES) {
        val fallbackCopy =
          withContext(Dispatchers.IO) { File.createTempFile("vid_fallback_", ".mp4", draftDir) }
        val copied = withContext(Dispatchers.IO) { copyUriToDraftFile(appContext, uri, fallbackCopy) }
        if (copied && fallbackCopy.length() in 1L..MAX_VIDEO_FILE_BYTES) {
          onProgress(1f)
          return Result.success(
            EncodedVideo(
              compressedFile = fallbackCopy,
              thumbnailBase64 = initialThumb,
              durationMs = origDurationMs.coerceAtLeast(500L),
              originalSizeBytes = origSizeBytes,
              finalSizeBytes = fallbackCopy.length(),
              wasCompressed = false,
            )
          )
        }
        runCatching { fallbackCopy.delete() }
      }
      return Result.failure(
        IllegalArgumentException(
          e.localizedMessage ?: "Unable to prepare this video for sending.",
          e,
        )
      )
    }
  }

  @OptIn(UnstableApi::class)
  private suspend fun transcodeWithMedia3(
    context: Context,
    inputUri: Uri,
    outputPath: String,
    targetBitrate: Int,
    shortSidePx: Int,
    onProgress: (Float) -> Unit,
  ) {
    val mainHandler = Handler(Looper.getMainLooper())
    withContext(Dispatchers.Main) {
      suspendCancellableCoroutine<Unit> { cont ->
        val mediaItem = MediaItem.Builder().setUri(inputUri).build()
        val editedMediaItem =
          EditedMediaItem.Builder(mediaItem)
            .setEffects(
              Effects(
                emptyList(),
                listOf(Presentation.createForShortSide(shortSidePx)),
              )
            )
            .build()

        val encoderFactory =
          DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
              VideoEncoderSettings.Builder().setBitrate(targetBitrate).build()
            )
            .build()

        val progressHolder = ProgressHolder()
        var progressRunnable: Runnable? = null

        val transformer =
          Transformer.Builder(context)
            .setLooper(Looper.getMainLooper())
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
            .addListener(
              object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                  progressRunnable?.let { mainHandler.removeCallbacks(it) }
                  onProgress(1f)
                  if (cont.isActive) cont.resume(Unit)
                }

                override fun onError(
                  composition: Composition,
                  exportResult: ExportResult,
                  exportException: ExportException,
                ) {
                  progressRunnable?.let { mainHandler.removeCallbacks(it) }
                  if (cont.isActive) cont.resumeWithException(exportException)
                }
              }
            )
            .build()

        progressRunnable =
          object : Runnable {
            override fun run() {
              if (!cont.isActive) return
              val state = transformer.getProgress(progressHolder)
              if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
              }
              mainHandler.postDelayed(this, 250L)
            }
          }

        cont.invokeOnCancellation {
          mainHandler.post {
            progressRunnable?.let { mainHandler.removeCallbacks(it) }
            runCatching { transformer.cancel() }
          }
        }
        transformer.start(editedMediaItem, outputPath)
        mainHandler.postDelayed(progressRunnable, 250L)
      }
    }
  }

  fun playbackCacheFile(context: Context, messageId: String): File {
    val dir = File(context.applicationContext.cacheDir, "video_playback").apply { mkdirs() }
    val safeId = messageId.replace(Regex("[^A-Za-z0-9_-]"), "_")
    return File(dir, "vid_$safeId.mp4")
  }

  suspend fun cacheFileForPlayback(
    context: Context,
    messageId: String,
    sourceFile: File,
  ): File? =
    withContext(Dispatchers.IO) {
      if (!sourceFile.exists() || sourceFile.length() == 0L) return@withContext null
      runCatching {
        val target = playbackCacheFile(context, messageId)
        if (target.absolutePath != sourceFile.absolutePath) {
          sourceFile.copyTo(target, overwrite = true)
        }
        target
      }.getOrNull()
    }

  suspend fun writeVideoTempFile(context: Context, messageId: String, videoBase64: String): File? {
    if (videoBase64.isBlank()) return null
    val appContext = context.applicationContext
    return withContext(Dispatchers.IO) {
      runCatching {
        val file = playbackCacheFile(appContext, messageId)
        if (!file.exists() || file.length() == 0L) {
          val bytes = Base64.decode(videoBase64, Base64.DEFAULT)
          file.writeBytes(bytes)
        }
        file
      }.getOrNull()
    }
  }
}
