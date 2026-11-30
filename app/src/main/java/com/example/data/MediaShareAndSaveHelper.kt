package com.example.data

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Telephony
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.model.ChatMessage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ExternalShareTarget {
  WHATSAPP,
  MESSAGES,
  EMAIL,
  SYSTEM_CHOOSER,
}

object MediaShareAndSaveHelper {

  private fun sanitizeId(raw: String): String =
    raw.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { System.currentTimeMillis().toString() }

  suspend fun savePhotoToGallery(
    context: Context,
    messageId: String,
    imageBase64: String,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      if (imageBase64.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("No photo data to save."))
      }
      runCatching {
        val bytes = Base64.decode(imageBase64, Base64.DEFAULT)
        val fileName = "SchoolChat_${sanitizeId(messageId)}_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val resolver = context.contentResolver
          val values =
            ContentValues().apply {
              put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
              put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
              put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/School Chat",
              )
              put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
          val uri =
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
              ?: throw IllegalStateException("Could not create Gallery photo entry.")
          try {
            resolver.openOutputStream(uri)?.use { out ->
              out.write(bytes)
              out.flush()
            } ?: throw IllegalStateException("Could not open Gallery output stream.")
            val publishValues = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, publishValues, null, null)
          } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
          }
        } else {
          val targetDir =
            File(
              context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
              "School Chat",
            ).apply { mkdirs() }
          val outFile = File(targetDir, fileName)
          outFile.writeBytes(bytes)
          MediaScannerConnection.scanFile(
            context.applicationContext,
            arrayOf(outFile.absolutePath),
            arrayOf("image/jpeg"),
            null,
          )
        }
        "Saved photo to Gallery"
      }
    }

  suspend fun saveVideoToGallery(
    context: Context,
    messageId: String,
    videoBase64: String,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      if (videoBase64.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("No video data to save."))
      }
      runCatching {
        val bytes = Base64.decode(videoBase64, Base64.DEFAULT)
        val fileName = "SchoolChat_${sanitizeId(messageId)}_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val resolver = context.contentResolver
          val values =
            ContentValues().apply {
              put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
              put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
              put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_MOVIES}/School Chat",
              )
              put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
          val uri =
            resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
              ?: throw IllegalStateException("Could not create Gallery video entry.")
          try {
            resolver.openOutputStream(uri)?.use { out ->
              out.write(bytes)
              out.flush()
            } ?: throw IllegalStateException("Could not open Gallery video stream.")
            val publishValues = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, publishValues, null, null)
          } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
          }
        } else {
          val targetDir =
            File(
              context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
              "School Chat",
            ).apply { mkdirs() }
          val outFile = File(targetDir, fileName)
          outFile.writeBytes(bytes)
          MediaScannerConnection.scanFile(
            context.applicationContext,
            arrayOf(outFile.absolutePath),
            arrayOf("video/mp4"),
            null,
          )
        }
        "Saved video to Gallery"
      }
    }

  suspend fun saveVideoFileToGallery(
    context: Context,
    messageId: String,
    sourceFile: File,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      if (!sourceFile.exists() || sourceFile.length() == 0L) {
        return@withContext Result.failure(IllegalArgumentException("No video file to save."))
      }
      runCatching {
        val fileName = "SchoolChat_${sanitizeId(messageId)}_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val resolver = context.contentResolver
          val values =
            ContentValues().apply {
              put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
              put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
              put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_MOVIES}/School Chat",
              )
              put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
          val uri =
            resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
              ?: throw IllegalStateException("Could not create Gallery video entry.")
          try {
            resolver.openOutputStream(uri)?.use { out ->
              sourceFile.inputStream().use { input ->
                input.copyTo(out, bufferSize = 64 * 1024)
              }
              out.flush()
            } ?: throw IllegalStateException("Could not open Gallery video stream.")
            val publishValues = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, publishValues, null, null)
          } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
          }
        } else {
          val targetDir =
            File(
              context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
              "School Chat",
            ).apply { mkdirs() }
          val outFile = File(targetDir, fileName)
          sourceFile.inputStream().use { input ->
            outFile.outputStream().use { out ->
              input.copyTo(out, bufferSize = 64 * 1024)
            }
          }
          MediaScannerConnection.scanFile(
            context.applicationContext,
            arrayOf(outFile.absolutePath),
            arrayOf("video/mp4"),
            null,
          )
        }
        "Saved video to Gallery"
      }
    }

  suspend fun saveMessageMediaToGallery(
    context: Context,
    message: ChatMessage,
    resolvedVideoFile: File? = null,
  ): Result<String> =
    when {
      resolvedVideoFile != null && resolvedVideoFile.exists() && resolvedVideoFile.length() > 0L ->
        saveVideoFileToGallery(context, message.id, resolvedVideoFile)
      message.videoBase64.isNotBlank() ->
        saveVideoToGallery(context, message.id, message.videoBase64)
      message.imageBase64.isNotBlank() ->
        savePhotoToGallery(context, message.id, message.imageBase64)
      else -> Result.failure(IllegalArgumentException("No photo or video in this message."))
    }

  private suspend fun prepareSharePayload(
    context: Context,
    message: ChatMessage,
    resolvedVideoFile: File? = null,
  ): Result<Triple<Uri?, String, String>> =
    withContext(Dispatchers.IO) {
      val appContext = context.applicationContext
      val authority = "${appContext.packageName}.fileprovider"
      val caption = message.text.trim()
      runCatching {
        when {
          resolvedVideoFile != null && resolvedVideoFile.exists() && resolvedVideoFile.length() > 0L -> {
            val uri = FileProvider.getUriForFile(appContext, authority, resolvedVideoFile)
            Triple(uri, "video/mp4", caption)
          }
          message.videoBase64.isNotBlank() -> {
            val file =
              VideoMediaCodec.writeVideoTempFile(appContext, message.id, message.videoBase64)
                ?: throw IllegalStateException("Unable to prepare video for sharing.")
            val uri = FileProvider.getUriForFile(appContext, authority, file)
            Triple(uri, "video/mp4", caption)
          }
          message.imageBase64.isNotBlank() -> {
            val dir = File(appContext.cacheDir, "shared_media").apply { mkdirs() }
            val file = File(dir, "photo_${sanitizeId(message.id)}.jpg")
            if (!file.exists() || file.length() == 0L) {
              file.writeBytes(Base64.decode(message.imageBase64, Base64.DEFAULT))
            }
            val uri = FileProvider.getUriForFile(appContext, authority, file)
            Triple(uri, "image/jpeg", caption)
          }
          message.audioBase64.isNotBlank() -> {
            val dir = File(appContext.cacheDir, "shared_media").apply { mkdirs() }
            val file = File(dir, "voice_${sanitizeId(message.id)}.m4a")
            if (!file.exists() || file.length() == 0L) {
              file.writeBytes(Base64.decode(message.audioBase64, Base64.DEFAULT))
            }
            val uri = FileProvider.getUriForFile(appContext, authority, file)
            Triple(uri, "audio/mp4", caption)
          }
          caption.isNotBlank() -> Triple(null, "text/plain", caption)
          else -> throw IllegalArgumentException("Nothing to share in this message.")
        }
      }
    }

  suspend fun shareMessageToTarget(
    context: Context,
    message: ChatMessage,
    target: ExternalShareTarget,
    resolvedVideoFile: File? = null,
  ): Result<String?> {
    val payloadResult = prepareSharePayload(context, message, resolvedVideoFile)
    val (uri, mimeType, captionText) =
      payloadResult.getOrElse { return Result.failure(it) }

    return withContext(Dispatchers.Main) {
      val baseIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = mimeType
          if (uri != null) {
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("School Chat Media", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
          if (captionText.isNotBlank()) {
            putExtra(Intent.EXTRA_TEXT, captionText)
          }
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

      fun openSystemChooser(fallbackNotice: String? = null): Result<String?> {
        return runCatching {
          val chooser =
            Intent.createChooser(baseIntent, "Share via").apply {
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              if (uri != null) {
                clipData = ClipData.newRawUri("School Chat Media", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
              }
            }
          context.startActivity(chooser)
          fallbackNotice
        }
      }

      when (target) {
        ExternalShareTarget.SYSTEM_CHOOSER -> openSystemChooser(null)
        ExternalShareTarget.WHATSAPP -> {
          val launched =
            listOf("com.whatsapp", "com.whatsapp.w4b").any { pkg ->
              runCatching {
                val targeted = Intent(baseIntent).apply { setPackage(pkg) }
                context.startActivity(targeted)
                true
              }.getOrDefault(false)
            }
          if (launched) {
            Result.success(null)
          } else {
            openSystemChooser("WhatsApp is not installed — showing available share apps")
          }
        }
        ExternalShareTarget.MESSAGES -> {
          val defaultSmsPkg = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
          val candidatePackages =
            listOfNotNull(
              defaultSmsPkg,
              "com.google.android.apps.messaging",
              "com.android.mms",
              "com.samsung.android.messaging",
            ).distinct()
          val launched =
            candidatePackages.any { pkg ->
              runCatching {
                val targeted = Intent(baseIntent).apply { setPackage(pkg) }
                context.startActivity(targeted)
                true
              }.getOrDefault(false)
            }
          if (launched) {
            Result.success(null)
          } else {
            openSystemChooser(null)
          }
        }
        ExternalShareTarget.EMAIL -> {
          val candidatePackages =
            listOf(
              "com.google.android.gm",
              "com.microsoft.office.outlook",
            )
          val launched =
            candidatePackages.any { pkg ->
              runCatching {
                val targeted =
                  Intent(baseIntent).apply {
                    setPackage(pkg)
                    putExtra(Intent.EXTRA_SUBJECT, "Shared from School Chat")
                  }
                context.startActivity(targeted)
                true
              }.getOrDefault(false)
            }
          if (launched) {
            Result.success(null)
          } else {
            openSystemChooser(null)
          }
        }
      }
    }
  }
}
