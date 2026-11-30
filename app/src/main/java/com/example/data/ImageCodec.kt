package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ImageCodec {
  private const val MAX_DIMENSION_PX = 800
  private const val MAX_BASE64_LENGTH = 340_000
  private val bitmapCache = LruCache<String, ImageBitmap>(28)

  suspend fun compressUriToBase64(context: Context, uri: Uri): Result<String> =
    withContext(Dispatchers.IO) {
      try {
        val resolver = context.contentResolver
        val rotationDegrees =
          runCatching {
            resolver.openInputStream(uri)?.use { exifStream ->
              when (
                ExifInterface(exifStream).getAttributeInt(
                  ExifInterface.TAG_ORIENTATION,
                  ExifInterface.ORIENTATION_NORMAL,
                )
              ) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
              }
            } ?: 0f
          }.getOrDefault(0f)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, bounds)
        }
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) {
          return@withContext Result.failure(IllegalArgumentException("Unable to read image."))
        }

        var sampleSize = 1
        while ((origW / sampleSize) > MAX_DIMENSION_PX * 2 || (origH / sampleSize) > MAX_DIMENSION_PX * 2) {
          sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded =
          resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
          } ?: return@withContext Result.failure(IllegalArgumentException("Unable to decode image."))

        val upright =
          if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
              if (it !== decoded) decoded.recycle()
            }
          } else {
            decoded
          }

        val longest = max(upright.width, upright.height)
        val scaled =
          if (longest > MAX_DIMENSION_PX) {
            val ratio = MAX_DIMENSION_PX.toFloat() / longest.toFloat()
            val targetW = (upright.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (upright.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(upright, targetW, targetH, true).also {
              if (it !== upright) upright.recycle()
            }
          } else {
            upright
          }

        var quality = 74
        var encoded = ""
        while (quality >= 36) {
          val out = ByteArrayOutputStream()
          scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
          val bytes = out.toByteArray()
          val candidate = Base64.encodeToString(bytes, Base64.NO_WRAP)
          if (candidate.length <= MAX_BASE64_LENGTH) {
            encoded = candidate
            break
          }
          quality -= 12
        }
        scaled.recycle()

        if (encoded.isBlank()) {
          Result.failure(IllegalArgumentException("Image is too large to send."))
        } else {
          Result.success(encoded)
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun decodeToImageBitmap(cacheKey: String, base64: String): ImageBitmap? {
    if (base64.isBlank()) return null
    bitmapCache.get(cacheKey)?.let { return it }
    return withContext(Dispatchers.Default) {
      try {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
        val imageBitmap = bmp.asImageBitmap()
        bitmapCache.put(cacheKey, imageBitmap)
        imageBitmap
      } catch (_: Exception) {
        null
      }
    }
  }
}
