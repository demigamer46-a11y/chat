package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.SchoolClass

object SchoolNotificationHelper {
  const val CHANNEL_ID = "school_chat_messages"
  const val EXTRA_OPEN_CLASS_ID = "extra_open_class_id"
  private const val EXTRA_TAG_CLASS_ID = "school_chat_class_id"
  private const val GROUP_KEY = "school_chat_messages_group"
  private const val SUMMARY_NOTIFICATION_ID = 900_001
  private const val ACCENT_COLOR = 0xFF008069.toInt()

  fun hasNotificationPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        ?: return
      val existing = manager.getNotificationChannel(CHANNEL_ID)
      if (existing == null) {
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
          ).apply {
            description = context.getString(R.string.notification_channel_desc)
            enableVibration(true)
            setShowBadge(true)
          }
        manager.createNotificationChannel(channel)
      }
    }
  }

  fun showMessageNotification(
    context: Context,
    schoolClass: SchoolClass,
    message: ChatMessage,
    unreadCountInClass: Int = 1,
    totalUnreadCount: Int = 1,
  ): Boolean {
    if (!hasNotificationPermission(context)) return false
    ensureChannel(context)

    val classTitle =
      if (schoolClass.id == SchoolClass.ALL_CLASSES_ID) {
        SchoolClass.ALL_CLASSES_DEFAULT_NAME
      } else {
        schoolClass.name.ifBlank { "Class Chat" }
      }
    val senderName = message.senderName.ifBlank { message.resolvedRole().displayName }
    val roleLabel = message.resolvedRole().displayName
    val senderHeader = "$senderName ($roleLabel)"

    val bodyText =
      when {
        message.hasVideoMedia() && message.text.isNotBlank() ->
          "$senderHeader sent a video: ${message.text}"
        message.hasVideoMedia() -> "$senderHeader sent a video"
        message.audioBase64.isNotBlank() -> "$senderHeader sent a voice message"
        message.imageBase64.isNotBlank() && message.text.isNotBlank() ->
          "$senderHeader sent a photo: ${message.text}"
        message.imageBase64.isNotBlank() -> "$senderHeader sent a photo"
        else -> "$senderHeader: ${message.text}"
      }

    val safeClassCount = unreadCountInClass.coerceAtLeast(1)
    val safeTotalCount = totalUnreadCount.coerceAtLeast(safeClassCount)
    val displayTitle =
      if (safeClassCount > 1) {
        "$classTitle ($safeClassCount messages)"
      } else {
        classTitle
      }

    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        action = "com.example.OPEN_CLASS_${schoolClass.id}"
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_OPEN_CLASS_ID, schoolClass.id)
      }

    val notificationId = "class_notif_${schoolClass.id}".hashCode()
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val summaryIntent =
      Intent(context, MainActivity::class.java).apply {
        action = "com.example.OPEN_SUMMARY_${schoolClass.id}"
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_OPEN_CLASS_ID, schoolClass.id)
      }
    val summaryPendingIntent =
      PendingIntent.getActivity(
        context,
        SUMMARY_NOTIFICATION_ID,
        summaryIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val largeIconBitmap = decodeResourceBitmap(context, R.drawable.img_school_chat_logo)
    val attachedBitmap =
      when {
        message.videoThumbnailBase64.isNotBlank() -> decodeBase64Bitmap(message.videoThumbnailBase64)
        message.imageBase64.isNotBlank() -> decodeBase64Bitmap(message.imageBase64)
        else -> null
      }

    val builder =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification_school_chat)
        .setColor(ACCENT_COLOR)
        .setContentTitle(displayTitle)
        .setContentText(bodyText)
        .setSubText(
          if (safeClassCount > 1) {
            "$safeClassCount new • ${context.getString(R.string.app_name)}"
          } else {
            context.getString(R.string.app_name)
          }
        )
        .setNumber(safeClassCount)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setDefaults(NotificationCompat.DEFAULT_ALL)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .setGroup(GROUP_KEY)
        .addExtras(Bundle().apply { putString(EXTRA_TAG_CLASS_ID, schoolClass.id) })

    if (largeIconBitmap != null) {
      builder.setLargeIcon(largeIconBitmap)
    }

    if (attachedBitmap != null) {
      builder.setStyle(
        NotificationCompat.BigPictureStyle()
          .bigPicture(attachedBitmap)
          .bigLargeIcon(null as Bitmap?)
          .setBigContentTitle(displayTitle)
          .setSummaryText(bodyText)
      )
    } else {
      builder.setStyle(
        NotificationCompat.BigTextStyle()
          .bigText(bodyText)
          .setBigContentTitle(displayTitle)
      )
    }

    val summaryBuilder =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification_school_chat)
        .setColor(ACCENT_COLOR)
        .setContentTitle(context.getString(R.string.app_name))
        .setContentText(
          if (safeTotalCount == 1) {
            "1 unread message"
          } else {
            "$safeTotalCount unread messages"
          }
        )
        .setNumber(safeTotalCount)
        .setGroup(GROUP_KEY)
        .setGroupSummary(true)
        .setAutoCancel(true)
        .setContentIntent(summaryPendingIntent)
        .setStyle(
          NotificationCompat.InboxStyle()
            .setBigContentTitle(context.getString(R.string.app_name))
            .setSummaryText(
              if (safeTotalCount == 1) "1 unread message" else "$safeTotalCount unread messages"
            )
        )

    return try {
      val compat = NotificationManagerCompat.from(context)
      compat.notify(notificationId, builder.build())
      compat.notify(SUMMARY_NOTIFICATION_ID, summaryBuilder.build())
      true
    } catch (_: SecurityException) {
      false
    }
  }

  fun cancelClassNotifications(context: Context, classId: String) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return
    manager.activeNotifications
      .filter { sbn -> sbn.notification.extras?.getString(EXTRA_TAG_CLASS_ID) == classId }
      .forEach { sbn -> manager.cancel(sbn.tag, sbn.id) }
    val remainingClassNotifications =
      manager.activeNotifications.count { sbn ->
        sbn.id != SUMMARY_NOTIFICATION_ID &&
          sbn.notification.extras?.getString(EXTRA_TAG_CLASS_ID) != null
      }
    if (remainingClassNotifications == 0) {
      manager.cancel(SUMMARY_NOTIFICATION_ID)
    }
  }

  fun cancelAllNotifications(context: Context) {
    NotificationManagerCompat.from(context).cancelAll()
  }

  private fun decodeBase64Bitmap(base64: String): Bitmap? =
    runCatching {
      val bytes = Base64.decode(base64, Base64.DEFAULT)
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()

  private fun decodeResourceBitmap(context: Context, resId: Int): Bitmap? =
    runCatching {
      BitmapFactory.decodeResource(context.resources, resId)
    }.getOrNull()
}
