package com.example.notifications

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.PortalSessionStore
import com.example.data.model.ChatMessage
import com.example.data.model.SchoolClass
import com.example.data.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class StudentMessageCheckJobService : JobService() {
  private var activeJob: Job? = null

  override fun onStartJob(params: JobParameters?): Boolean {
    if (params == null) return false
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    activeJob =
      scope.launch {
        try {
          checkForNewMessages()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "Background message check failed", e)
        } finally {
          jobFinished(params, false)
        }
      }
    return true
  }

  override fun onStopJob(params: JobParameters?): Boolean {
    activeJob?.cancel()
    activeJob = null
    return false
  }

  private suspend fun checkForNewMessages() {
    val uid = Firebase.auth.currentUser?.uid ?: return
    val store = PortalSessionStore(applicationContext)
    val session = store.loadSession(uid) ?: return
    if (!SchoolNotificationHelper.hasNotificationPermission(applicationContext)) {
      return
    }

    val baselineMs =
      store.getOrInitNotificationBaseline(
        uid = uid,
        defaultBaselineMs = System.currentTimeMillis() - NotificationFilter.LOGIN_GRACE_WINDOW_MS,
      )
    val notifiedIds = store.loadNotifiedMessageIds(uid).toMutableSet()
    val readCursors = store.loadReadCursors(uid)
    val readMessageIds = store.loadReadMessageIds(uid)

    val db = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
    val schoolId =
      session.schoolId.ifBlank {
        runCatching {
          db.collection("school_registry").document("default").get().await().getString("schoolId")
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: uid
      }
    val schoolDoc = db.collection("schools").document(schoolId)

    val classesList =
      runCatching {
        schoolDoc
          .collection("classes")
          .get()
          .await()
          .toObjects(SchoolClass::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .map { it.normalizeDisplay() }
      }.getOrDefault(emptyList())
    val classesMap = classesList.associateBy { it.id }

    val targetClassIds =
      if (session.role == UserRole.STUDENT) {
        session.enrolledClassIds.toList()
      } else {
        classesList.map { it.id }.ifEmpty { listOf(SchoolClass.ALL_CLASSES_ID) }
      }

    val messagesByClass = mutableMapOf<String, List<ChatMessage>>()
    var totalUnread = 0
    for (classId in targetClassIds) {
      val messagesRef = schoolDoc.collection("classes").document(classId).collection("messages")
      val recentMessages =
        runCatching {
          messagesRef
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(20)
            .get()
            .await()
            .toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrElse {
          runCatching {
            messagesRef
              .get()
              .await()
              .toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
              .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
              .take(20)
          }.getOrDefault(emptyList())
        }
      messagesByClass[classId] = recentMessages
      totalUnread +=
        NotificationFilter.countUnreadMessages(
          session = session,
          classId = classId,
          messages = recentMessages,
          lastReadServerMs = readCursors[classId] ?: 0L,
          readMessageIds = readMessageIds,
        )
    }

    val newlyHandledIds = mutableListOf<String>()
    val nowMs = System.currentTimeMillis()

    for (classId in targetClassIds) {
      val recentMessages = messagesByClass[classId].orEmpty()
      val unreadInClass =
        NotificationFilter.countUnreadMessages(
          session = session,
          classId = classId,
          messages = recentMessages,
          lastReadServerMs = readCursors[classId] ?: 0L,
          readMessageIds = readMessageIds,
        )
      val schoolClass =
        classesMap[classId]
          ?: SchoolClass(
            id = classId,
            name = if (classId == SchoolClass.ALL_CLASSES_ID) SchoolClass.ALL_CLASSES_DEFAULT_NAME else "Class Chat",
          )

      val notifyCandidates = mutableListOf<ChatMessage>()
      recentMessages
        .sortedBy { it.createdAt?.toDate()?.time ?: nowMs }
        .forEach { msg ->
          val decision =
            NotificationFilter.evaluate(
              session = session,
              classId = classId,
              message = msg,
              baselineMs = baselineMs,
              notifiedMessageIds = notifiedIds,
              isAppInForeground = false,
              visibleClassIds = emptySet(),
              nowMs = nowMs,
              lastReadServerMs = readCursors[classId] ?: 0L,
              readMessageIds = readMessageIds,
            )
          when (decision) {
            NotificationDecision.NOTIFY -> notifyCandidates.add(msg)
            NotificationDecision.MARK_HANDLED_SILENTLY -> {
              notifiedIds.add(msg.id)
              newlyHandledIds.add(msg.id)
            }
            NotificationDecision.SKIP -> Unit
          }
        }

      val latestCandidate = notifyCandidates.lastOrNull()
      if (latestCandidate != null) {
        val posted =
          SchoolNotificationHelper.showMessageNotification(
            context = applicationContext,
            schoolClass = schoolClass,
            message = latestCandidate,
            unreadCountInClass = unreadInClass.coerceAtLeast(notifyCandidates.size),
            totalUnreadCount = totalUnread.coerceAtLeast(notifyCandidates.size),
          )
        if (posted) {
          notifyCandidates.forEach { msg ->
            if (notifiedIds.add(msg.id)) {
              newlyHandledIds.add(msg.id)
            }
          }
        }
      }
    }

    if (newlyHandledIds.isNotEmpty()) {
      store.recordNotifiedMessageIds(uid, newlyHandledIds)
    }
  }

  companion object {
    private const val TAG = "StudentMsgJobService"
    private const val JOB_ID = 4102
    private const val ONE_SHOT_JOB_ID = 4103
    private const val PERIODIC_INTERVAL_MS = 15 * 60 * 1000L

    fun schedule(context: Context) {
      val appCtx = context.applicationContext
      val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
        ?: return
      if (scheduler.getPendingJob(JOB_ID) != null) return
      val component = ComponentName(appCtx, StudentMessageCheckJobService::class.java)
      val jobInfo =
        JobInfo.Builder(JOB_ID, component)
          .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
          .setPeriodic(PERIODIC_INTERVAL_MS)
          .setPersisted(false)
          .build()
      scheduler.schedule(jobInfo)
    }

    fun scheduleBackgroundCheckSoon(context: Context) {
      val appCtx = context.applicationContext
      val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
        ?: return
      val component = ComponentName(appCtx, StudentMessageCheckJobService::class.java)
      val jobInfo =
        JobInfo.Builder(ONE_SHOT_JOB_ID, component)
          .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
          .setMinimumLatency(15_000L)
          .setOverrideDeadline(45_000L)
          .build()
      scheduler.schedule(jobInfo)
    }

    fun cancel(context: Context) {
      val appCtx = context.applicationContext
      val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
        ?: return
      scheduler.cancel(JOB_ID)
      scheduler.cancel(ONE_SHOT_JOB_ID)
    }
  }
}
