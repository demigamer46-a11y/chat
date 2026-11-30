package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PortalSessionStore
import com.example.data.SchoolChatRepository
import com.example.data.model.ChatCapabilities
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRestrictionReason
import com.example.data.model.PermissionEvaluator
import com.example.data.model.SchoolAdmin
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolPermissions
import com.example.data.model.SchoolSession
import com.example.data.model.StudentMember
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.notifications.NotificationDecision
import com.example.notifications.NotificationFilter
import com.example.notifications.SchoolNotificationHelper
import com.example.notifications.StudentMessageCheckJobService
import com.example.security.PasswordHasher
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class SchoolChatViewModel(
  private val appContext: Context,
  private val repository: SchoolChatRepository,
  private val sessionStore: PortalSessionStore,
  private val currentUserId: String,
) : ViewModel() {

  private val _portalSession = MutableStateFlow<SchoolSession?>(null)
  val portalSession: StateFlow<SchoolSession?> = _portalSession.asStateFlow()

  private val _activeSchoolId = MutableStateFlow<String?>(null)
  val activeSchoolId: StateFlow<String?> = _activeSchoolId.asStateFlow()

  private val _isRestoringSession = MutableStateFlow(true)
  val isRestoringSession: StateFlow<Boolean> = _isRestoringSession.asStateFlow()

  private val _isAuthenticating = MutableStateFlow(false)
  val isAuthenticating: StateFlow<Boolean> = _isAuthenticating.asStateFlow()

  private val _loginError = MutableStateFlow<String?>(null)
  val loginError: StateFlow<String?> = _loginError.asStateFlow()

  private val _isMutating = MutableStateFlow(false)
  val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

  private val _videoUploadProgressMap = MutableStateFlow<Map<String, Float>>(emptyMap())
  val videoUploadProgressMap: StateFlow<Map<String, Float>> = _videoUploadProgressMap.asStateFlow()

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  private val _controlCenterError = MutableStateFlow<String?>(null)
  val controlCenterError: StateFlow<String?> = _controlCenterError.asStateFlow()

  private val _optimisticPermissions = MutableStateFlow<SchoolPermissions?>(null)
  private val _optimisticStudentPerms = MutableStateFlow<Map<String, Pair<Boolean, Boolean>>>(emptyMap())
  private val _optimisticAdminPerms = MutableStateFlow<Map<String, SchoolAdmin>>(emptyMap())
  private val permissionsWriteMutex = Mutex()

  private val _activeClassId = MutableStateFlow<String?>(null)
  private var lastAssignedSortOrder = 0L

  @Volatile private var visibleChatClassId: String? = null
  @Volatile private var isAppInForeground: Boolean = true
  @Volatile private var notificationBaselineMs: Long = 0L
  private val notifiedIdsLock = Any()
  private val notifiedMessageIds = mutableSetOf<String>()
  private val initialSnapshotLoadedClasses = mutableSetOf<String>()
  private val lastReadServerMsByClass = mutableMapOf<String, Long>()
  private val readMessageIds = mutableSetOf<String>()
  private val classMessagesLock = Any()
  private val classMessagesCache = mutableMapOf<String, List<ChatMessage>>()
  private val inFlightSeenKeys = java.util.Collections.synchronizedSet(mutableSetOf<String>())
  private val permissionRefreshTrigger = MutableStateFlow(0)
  private var messageWatcherJob: Job? = null
  @Volatile private var lastStudentDirectoryRefreshMs: Long = 0L

  private val _unreadCountsByClass = MutableStateFlow<Map<String, Int>>(emptyMap())
  val unreadCountsByClass: StateFlow<Map<String, Int>> = _unreadCountsByClass.asStateFlow()

  private val _latestMessagesByClass = MutableStateFlow<Map<String, ChatMessage>>(emptyMap())
  val latestMessagesByClass: StateFlow<Map<String, ChatMessage>> = _latestMessagesByClass.asStateFlow()

  val totalUnreadCount: StateFlow<Int> =
    unreadCountsByClass
      .map { counts -> counts.values.sum() }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = 0,
      )

  private val serverAdminsState: StateFlow<UiState<List<SchoolAdmin>>> =
    combine(_activeSchoolId, _portalSession) { schoolId, session ->
        schoolId to session?.role
      }
      .distinctUntilChanged()
      .flatMapLatest { (schoolId, role) ->
        if (schoolId.isNullOrBlank() ||
          role == null ||
          role == UserRole.STUDENT
        ) {
          flowOf(UiState.Success(emptyList()))
        } else {
          repository
            .observeAdmins(schoolId)
            .retryWithBackoff()
            .asUiState("Failed to load admins")
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UiState.Loading,
      )

  val adminsState: StateFlow<UiState<List<SchoolAdmin>>> =
    combine(serverAdminsState, _optimisticAdminPerms) { uiState, overrides ->
        if (uiState is UiState.Success && overrides.isNotEmpty()) {
          UiState.Success(uiState.data.map { overrides[it.id] ?: it })
        } else {
          uiState
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UiState.Loading,
      )

  private val serverAllStudentsState: StateFlow<UiState<List<StudentMember>>> =
    combine(_activeSchoolId, _portalSession) { schoolId, session ->
        val ownIds =
          if (session?.role == UserRole.STUDENT) {
            (session.enrolledStudentIdsByClass.values.flatten() + session.actorId)
              .filter { it.isNotBlank() }
              .distinct()
              .sorted()
          } else {
            emptyList()
          }
        Triple(schoolId, session?.role, ownIds)
      }
      .distinctUntilChanged()
      .flatMapLatest { (schoolId, role, ownIds) ->
        when {
          schoolId.isNullOrBlank() || role == null -> flowOf(UiState.Success(emptyList()))
          role == UserRole.STUDENT -> {
            if (ownIds.isEmpty()) {
              flowOf(UiState.Success(emptyList()))
            } else {
              repository
                .observeStudentMembersByIds(schoolId, ownIds)
                .retryWithBackoff()
                .asUiState("Failed to load student profile")
            }
          }
          else ->
            repository
              .observeAllStudents(schoolId)
              .retryWithBackoff()
              .asUiState("Failed to load students")
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UiState.Loading,
      )

  val allStudentsState: StateFlow<UiState<List<StudentMember>>> =
    combine(serverAllStudentsState, _optimisticStudentPerms) { uiState, overrides ->
        if (uiState is UiState.Success && overrides.isNotEmpty()) {
          UiState.Success(
            uiState.data.map { stu ->
              val ov = overrides[stu.id]
              if (ov != null) stu.copy(canSendMessages = ov.first, canSendVoice = ov.second) else stu
            }
          )
        } else {
          uiState
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UiState.Loading,
      )

  private val serverPermissionsState: StateFlow<SchoolPermissions> =
    combine(_activeSchoolId, _portalSession) { schoolId, session ->
        if (session == null) null else schoolId
      }
      .distinctUntilChanged()
      .flatMapLatest { schoolId ->
        if (schoolId.isNullOrBlank()) {
          flowOf(SchoolPermissions(userId = currentUserId))
        } else {
          repository
            .observePermissions(schoolId)
            .retryWithBackoff()
            .catch { error ->
              if (error is CancellationException) throw error
              Log.w(TAG, "Failed to load permissions", error)
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SchoolPermissions(userId = currentUserId),
      )

  val permissionsState: StateFlow<SchoolPermissions> =
    combine(serverPermissionsState, _optimisticPermissions) { serverPerm, optimistic ->
        optimistic ?: serverPerm
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SchoolPermissions(userId = currentUserId),
      )

  private val serverClassesState: StateFlow<UiState<List<SchoolClass>>> =
    combine(_activeSchoolId, _portalSession) { schoolId, session ->
        if (session == null) null else schoolId
      }
      .distinctUntilChanged()
      .flatMapLatest { schoolId ->
        if (schoolId.isNullOrBlank()) {
          flowOf(UiState.Success(emptyList()))
        } else {
          repository
            .observeClasses(schoolId)
            .retryWithBackoff()
            .asUiState("Failed to load classes")
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UiState.Loading,
      )

  val classesState: StateFlow<UiState<List<SchoolClass>>> =
    combine(serverClassesState, allStudentsState, _portalSession) { classesUi, studentsUi, session ->
        when (classesUi) {
          UiState.Loading -> UiState.Loading
          is UiState.Error -> classesUi
          is UiState.Success -> {
            if (session?.role == UserRole.STUDENT) {
              classesUi
            } else {
              val students = (studentsUi as? UiState.Success)?.data
              if (students == null) {
                classesUi
              } else {
                val countsByClass = students.groupingBy { it.classId }.eachCount()
                val updated =
                  classesUi.data.map { cls ->
                    val liveCount =
                      if (cls.id == SchoolClass.ALL_CLASSES_ID) {
                        students.size.toLong()
                      } else {
                        (countsByClass[cls.id] ?: 0).toLong()
                      }
                    cls.copy(studentCount = liveCount)
                  }
                UiState.Success(updated)
              }
            }
          }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UiState.Loading,
      )

  val activeStudentsState: StateFlow<UiState<List<StudentMember>>> =
    combine(_activeClassId, allStudentsState) { classId, studentsUi ->
        if (classId.isNullOrBlank()) {
          UiState.Success(emptyList())
        } else {
          when (studentsUi) {
            UiState.Loading -> UiState.Loading
            is UiState.Error -> studentsUi
            is UiState.Success -> {
              val filtered =
                if (classId == SchoolClass.ALL_CLASSES_ID) {
                  studentsUi.data
                } else {
                  studentsUi.data.filter { it.classId == classId }
                }
              UiState.Success(filtered)
            }
          }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UiState.Loading,
      )

  val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> =
    combine(_activeSchoolId, _activeClassId) { schoolId, classId ->
        schoolId to classId
      }
      .distinctUntilChanged()
      .flatMapLatest { (schoolId, classId) ->
        if (schoolId.isNullOrBlank() || classId.isNullOrBlank()) {
          flowOf(UiState.Success(emptyList()))
        } else {
          flow {
            emit(UiState.Loading)
            repository
              .observeMessages(schoolId, classId)
              .asUiState("Failed to load messages")
              .collect { emit(it) }
          }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  init {
    viewModelScope.launch {
      repository.asyncWriteErrors.collect { err ->
        _actionMessage.value = err
        _controlCenterError.value = err
      }
    }
    viewModelScope.launch {
      serverPermissionsState.collect { serverPerm ->
        val pending = _optimisticPermissions.value
        if (pending != null && permissionsMatch(serverPerm, pending)) {
          _optimisticPermissions.value = null
        }
      }
    }
    viewModelScope.launch {
      serverAllStudentsState.collect { studentsUi ->
        if (studentsUi is UiState.Success && _optimisticStudentPerms.value.isNotEmpty()) {
          val byId = studentsUi.data.associateBy { it.id }
          val remaining =
            _optimisticStudentPerms.value.filter { (id, flags) ->
              val serverStu = byId[id]
              serverStu != null &&
                (serverStu.canSendMessages != flags.first || serverStu.canSendVoice != flags.second)
            }
          if (remaining.size != _optimisticStudentPerms.value.size) {
            _optimisticStudentPerms.value = remaining
          }
        }
      }
    }
    viewModelScope.launch {
      serverAdminsState.collect { adminsUi ->
        if (adminsUi is UiState.Success && _optimisticAdminPerms.value.isNotEmpty()) {
          val byId = adminsUi.data.associateBy { it.id }
          val remaining =
            _optimisticAdminPerms.value.filter { (id, pendingAdmin) ->
              val serverAdmin = byId[id]
              serverAdmin != null &&
                (serverAdmin.canSendMessages != pendingAdmin.canSendMessages ||
                  serverAdmin.canUseMic != pendingAdmin.canUseMic ||
                  serverAdmin.canSendMedia != pendingAdmin.canSendMedia ||
                  serverAdmin.canManageStudents != pendingAdmin.canManageStudents)
            }
          if (remaining.size != _optimisticAdminPerms.value.size) {
            _optimisticAdminPerms.value = remaining
          }
        }
      }
    }
    viewModelScope.launch {
      var restoredSession: SchoolSession? = null
      var needsDeferredSchoolResolve = false
      try {
        val defaultBaseline = System.currentTimeMillis() - NotificationFilter.LOGIN_GRACE_WINDOW_MS
        val localSnapshot =
          withContext(Dispatchers.IO) {
            sessionStore.loadSnapshot(currentUserId, defaultBaseline)
          }
        val savedSession = localSnapshot.session
        if (savedSession != null) {
          notificationBaselineMs = localSnapshot.baselineMs
          synchronized(notifiedIdsLock) {
            notifiedMessageIds.clear()
            notifiedMessageIds.addAll(localSnapshot.notifiedIds)
            lastReadServerMsByClass.clear()
            lastReadServerMsByClass.putAll(localSnapshot.readCursors)
            readMessageIds.clear()
            readMessageIds.addAll(localSnapshot.readMessageIds)
          }
          SchoolNotificationHelper.ensureChannel(appContext)
          StudentMessageCheckJobService.schedule(appContext)

          if (savedSession.schoolId.isNotBlank()) {
            restoredSession = savedSession
            _activeSchoolId.value = savedSession.schoolId
            _portalSession.value = savedSession
          } else {
            needsDeferredSchoolResolve = true
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(TAG, "Local session restore failed", e)
      } finally {
        _isRestoringSession.value = false
      }

      val activeRestored = restoredSession
      if (activeRestored != null) {
        if (activeRestored.role == UserRole.SUPER_ADMIN || activeRestored.role == UserRole.ADMIN) {
          initializeWorkspaceAndDirectory(activeRestored.schoolId)
        }
        syncRestoredSessionInBackground(activeRestored)
      } else if (needsDeferredSchoolResolve) {
        val legacySession =
          withContext(Dispatchers.IO) {
            val loaded = sessionStore.loadSession(currentUserId) ?: return@withContext null
            val resolvedSchoolId =
              when (loaded.role) {
                UserRole.SUPER_ADMIN ->
                  repository.ensureSuperAdminWorkspace(null).getOrNull() ?: currentUserId
                else -> repository.resolveExistingSchoolId(currentUserId).orEmpty()
              }
            if (resolvedSchoolId.isBlank()) {
              sessionStore.clearSession(currentUserId)
              null
            } else {
              loaded.copy(schoolId = resolvedSchoolId).also { updated ->
                sessionStore.saveSession(currentUserId, updated)
              }
            }
          }
        if (legacySession != null) {
          _activeSchoolId.value = legacySession.schoolId
          _portalSession.value = legacySession
          if (legacySession.role == UserRole.SUPER_ADMIN || legacySession.role == UserRole.ADMIN) {
            initializeWorkspaceAndDirectory(legacySession.schoolId)
          }
          syncRestoredSessionInBackground(legacySession)
        }
      }
    }
    observeAllClassMessagesAndNotifications()
    observeLiveSessionValidity()
  }

  private fun syncRestoredSessionInBackground(session: SchoolSession) {
    viewModelScope.launch(Dispatchers.IO) {
      val resolvedSchoolId =
        if (session.role == UserRole.SUPER_ADMIN) {
          repository.ensureSuperAdminWorkspace(session.schoolId).getOrNull() ?: session.schoolId
        } else {
          session.schoolId
        }
      var resolvedSession =
        if (resolvedSchoolId.isNotBlank()) session.copy(schoolId = resolvedSchoolId) else session
      if (resolvedSession.role == UserRole.STUDENT && resolvedSession.schoolId.isNotBlank()) {
        val refreshed = repository.refreshStudentSessionFromDirectory(resolvedSession.schoolId, resolvedSession)
        if (refreshed != null) {
          resolvedSession = refreshed
        }
      }
      if (resolvedSession.schoolId.isNotBlank()) {
        repository.ensureMemberAccess(resolvedSession.schoolId, resolvedSession)
      }
      if (resolvedSession != _portalSession.value && resolvedSession.schoolId.isNotBlank()) {
        sessionStore.saveSession(currentUserId, resolvedSession)
        _activeSchoolId.value = resolvedSession.schoolId
        _portalSession.value = resolvedSession
      }
      sessionStore.getOrInitNotificationBaseline(
        uid = currentUserId,
        defaultBaselineMs = notificationBaselineMs.takeIf { it > 0L }
          ?: (System.currentTimeMillis() - NotificationFilter.LOGIN_GRACE_WINDOW_MS),
      )
      if (serverClassesState.value is UiState.Error ||
        serverAdminsState.value is UiState.Error ||
        serverAllStudentsState.value is UiState.Error
      ) {
        permissionRefreshTrigger.value = permissionRefreshTrigger.value + 1
      }
    }
  }

  private fun initializeWorkspaceAndDirectory(schoolId: String) {
    if (schoolId.isBlank()) return
    viewModelScope.launch(Dispatchers.IO) {
      repository.ensureInitialClasses(schoolId)
      repository.ensureInitialPermissions(schoolId)
      repository.syncLoginDirectory(schoolId)
    }
  }

  private fun currentSchoolId(): String =
    _activeSchoolId.value
      ?: _portalSession.value?.schoolId?.takeIf { it.isNotBlank() }
      ?: ""

  private data class MessageWatchTarget(
    val schoolId: String?,
    val role: UserRole?,
    val actorId: String?,
    val classIds: List<String>,
    val refreshTick: Int,
  )

  private fun observeAllClassMessagesAndNotifications() {
    viewModelScope.launch {
      combine(
          _activeSchoolId,
          _portalSession,
          serverClassesState,
          permissionRefreshTrigger,
        ) { schoolId, session, classesUi, tick ->
          val targetClassIds =
            when {
              schoolId.isNullOrBlank() || session == null -> emptyList()
              session.role == UserRole.STUDENT -> session.enrolledClassIds.sorted()
              classesUi is UiState.Success -> classesUi.data.map { it.id }.sorted()
              else -> listOf(SchoolClass.ALL_CLASSES_ID)
            }
          MessageWatchTarget(
            schoolId = schoolId,
            role = session?.role,
            actorId = session?.actorId,
            classIds = targetClassIds,
            refreshTick = tick,
          )
        }
        .distinctUntilChanged()
        .collect { target ->
          messageWatcherJob?.cancel()
          messageWatcherJob = null
          synchronized(classMessagesLock) {
            classMessagesCache.keys.retainAll(target.classIds.toSet())
          }
          synchronized(notifiedIdsLock) {
            initialSnapshotLoadedClasses.retainAll(target.classIds.toSet())
          }
          recomputeUnreadCounts(target.classIds)
          if (!target.schoolId.isNullOrBlank() && target.role != null && target.classIds.isNotEmpty()) {
            val activeSchoolId = target.schoolId
            messageWatcherJob =
              viewModelScope.launch {
                target.classIds.forEach { classId ->
                  launch {
                    repository
                      .observeMessages(activeSchoolId, classId)
                      .retryWithBackoff()
                      .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Message notification listener error for $classId", err)
                      }
                      .collect { messages ->
                        handleIncomingClassMessages(classId, messages)
                      }
                  }
                }
              }
          }
        }
    }
  }

  private fun recomputeUnreadCounts(limitToClassIds: List<String>? = null) {
    val session = _portalSession.value ?: run {
      _unreadCountsByClass.value = emptyMap()
      _latestMessagesByClass.value = emptyMap()
      return
    }
    val cachedSnapshot =
      synchronized(classMessagesLock) {
        classMessagesCache.mapValues { it.value }
      }
    val (cursorsSnapshot, readIdsSnapshot) =
      synchronized(notifiedIdsLock) {
        lastReadServerMsByClass.toMap() to readMessageIds.toSet()
      }
    val visibleId = if (isAppInForeground) visibleChatClassId else null
    val allowedIds = limitToClassIds?.toSet()
    val updatedCounts = mutableMapOf<String, Int>()
    val updatedLatest = mutableMapOf<String, ChatMessage>()
    cachedSnapshot.forEach { (cid, msgs) ->
      if (allowedIds != null && cid !in allowedIds) return@forEach
      val latestMsg = msgs.lastOrNull()
      if (latestMsg != null) {
        updatedLatest[cid] = latestMsg
      }
      val unread =
        if (visibleId == cid) {
          0
        } else {
          NotificationFilter.countUnreadMessages(
            session = session,
            classId = cid,
            messages = msgs,
            lastReadServerMs = cursorsSnapshot[cid] ?: 0L,
            readMessageIds = readIdsSnapshot,
          )
        }
      if (unread > 0) {
        updatedCounts[cid] = unread
      }
    }
    _unreadCountsByClass.value = updatedCounts
    _latestMessagesByClass.value = updatedLatest
  }

  private fun handleIncomingClassMessages(classId: String, messages: List<ChatMessage>) {
    val currentSession = _portalSession.value ?: return
    synchronized(classMessagesLock) {
      classMessagesCache[classId] = messages
    }
    recomputeUnreadCounts()

    val classes = (classesState.value as? UiState.Success)?.data.orEmpty()
    val schoolClass =
      classes.firstOrNull { it.id == classId }
        ?: SchoolClass(
          id = classId,
          name = if (classId == SchoolClass.ALL_CLASSES_ID) SchoolClass.ALL_CLASSES_DEFAULT_NAME else "Class Chat",
        )
    val newlyHandled = mutableListOf<String>()
    val notifyCandidates = mutableListOf<ChatMessage>()
    val nowMs = System.currentTimeMillis()
    val visibleSet = setOfNotNull(visibleChatClassId)

    synchronized(notifiedIdsLock) {
      val wasLoaded = initialSnapshotLoadedClasses.contains(classId)
      if (messages.isNotEmpty()) {
        initialSnapshotLoadedClasses.add(classId)
      }
      // Once initial history is loaded for this class, ignore device clock skew on live arrivals.
      val effectiveBaselineMs = if (wasLoaded) 0L else notificationBaselineMs
      val classCursorMs = lastReadServerMsByClass[classId] ?: 0L
      messages.forEach { msg ->
        val eval =
          NotificationFilter.evaluate(
            session = currentSession,
            classId = classId,
            message = msg,
            baselineMs = effectiveBaselineMs,
            notifiedMessageIds = notifiedMessageIds,
            isAppInForeground = isAppInForeground,
            visibleClassIds = visibleSet,
            nowMs = nowMs,
            lastReadServerMs = classCursorMs,
            readMessageIds = readMessageIds,
          )
        when (eval) {
          NotificationDecision.NOTIFY -> notifyCandidates.add(msg)
          NotificationDecision.MARK_HANDLED_SILENTLY -> {
            if (notifiedMessageIds.add(msg.id)) {
              newlyHandled.add(msg.id)
            }
          }
          NotificationDecision.SKIP -> Unit
        }
      }
    }

    val latestCandidate = notifyCandidates.lastOrNull()
    if (latestCandidate != null) {
      val unreadSnapshot = _unreadCountsByClass.value
      val classUnread = (unreadSnapshot[classId] ?: 0).coerceAtLeast(notifyCandidates.size)
      val totalUnread = unreadSnapshot.values.sum().coerceAtLeast(classUnread)
      val posted =
        SchoolNotificationHelper.showMessageNotification(
          context = appContext,
          schoolClass = schoolClass,
          message = latestCandidate,
          unreadCountInClass = classUnread,
          totalUnreadCount = totalUnread,
        )
      if (posted) {
        synchronized(notifiedIdsLock) {
          notifyCandidates.forEach { candidate ->
            if (notifiedMessageIds.add(candidate.id)) {
              newlyHandled.add(candidate.id)
            }
          }
        }
      }
    }

    if (newlyHandled.isNotEmpty()) {
      viewModelScope.launch(Dispatchers.IO) {
        sessionStore.recordNotifiedMessageIds(currentUserId, newlyHandled)
      }
    }
  }

  private fun observeLiveSessionValidity() {
    viewModelScope.launch {
      adminsState.collect { adminsUi ->
        val session = _portalSession.value ?: return@collect
        if (session.role != UserRole.ADMIN || adminsUi !is UiState.Success) return@collect
        val admins = adminsUi.data
        val match = admins.firstOrNull { it.id == session.actorId }
        if ((match != null && !match.active) || (admins.isNotEmpty() && match == null)) {
          _actionMessage.value = "Your Admin account is inactive or removed."
          logoutPortal()
        } else if (match != null && match.name != session.displayName) {
          val updated = session.copy(displayName = match.name)
          _portalSession.value = updated
          viewModelScope.launch(Dispatchers.IO) {
            sessionStore.saveSession(currentUserId, updated)
          }
        }
      }
    }

    viewModelScope.launch {
      allStudentsState.collect { studentsUi ->
        val session = _portalSession.value ?: return@collect
        if (session.role != UserRole.STUDENT || studentsUi !is UiState.Success) return@collect
        val loadedStudents = studentsUi.data
        val normSessionPhone = PasswordHasher.normalizePhone(session.identifier)
        val matches =
          loadedStudents.filter { stu ->
            (stu.email.isNotBlank() && stu.email.equals(session.identifier, ignoreCase = true)) ||
              (stu.phone.isNotBlank() && normSessionPhone.length >= 5 && PasswordHasher.normalizePhone(stu.phone) == normSessionPhone) ||
              (stu.name.isNotBlank() && stu.name.equals(session.identifier, ignoreCase = true)) ||
              stu.id in session.enrolledStudentIdsByClass.values.flatten()
          }
        if (matches.isEmpty()) {
          _actionMessage.value = "Your student enrollment was removed."
          logoutPortal()
        } else {
          val refreshed = SchoolSession.fromStudentMatches(matches, schoolId = session.schoolId)
          if (refreshed != session) {
            _portalSession.value = refreshed
            viewModelScope.launch(Dispatchers.IO) {
              sessionStore.saveSession(currentUserId, refreshed)
              if (refreshed.schoolId.isNotBlank()) {
                repository.ensureMemberAccess(refreshed.schoolId, refreshed)
              }
            }
          }
        }
      }
    }

    viewModelScope.launch {
      serverClassesState.collect { classesUi ->
        val session = _portalSession.value ?: return@collect
        if (!isAppInForeground ||
          session.role != UserRole.STUDENT ||
          session.schoolId.isBlank() ||
          classesUi !is UiState.Success
        ) {
          return@collect
        }
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastStudentDirectoryRefreshMs < 5_000L) return@collect
        lastStudentDirectoryRefreshMs = nowMs
        withContext(Dispatchers.IO) {
          val refreshed = repository.refreshStudentSessionFromDirectory(session.schoolId, session)
          if (refreshed != null && refreshed != _portalSession.value) {
            sessionStore.saveSession(currentUserId, refreshed)
            repository.ensureMemberAccess(refreshed.schoolId, refreshed)
            _portalSession.value = refreshed
          }
        }
      }
    }
  }

  fun setActiveClass(classId: String?) {
    _activeClassId.value = classId
  }

  fun setVisibleChatClass(classId: String?) {
    visibleChatClassId = classId
    recomputeUnreadCounts()
  }

  fun setAppInForeground(inForeground: Boolean) {
    onAppForegroundChanged(inForeground)
  }

  fun onAppForegroundChanged(inForeground: Boolean) {
    isAppInForeground = inForeground
    val session = _portalSession.value ?: return
    if (!inForeground) {
      if (SchoolNotificationHelper.hasNotificationPermission(appContext)) {
        StudentMessageCheckJobService.scheduleBackgroundCheckSoon(appContext)
      }
    } else {
      if (session.role == UserRole.STUDENT && session.schoolId.isNotBlank()) {
        lastStudentDirectoryRefreshMs = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
          val refreshed = repository.refreshStudentSessionFromDirectory(session.schoolId, session)
          if (refreshed != null && refreshed != _portalSession.value) {
            sessionStore.saveSession(currentUserId, refreshed)
            repository.ensureMemberAccess(refreshed.schoolId, refreshed)
            _portalSession.value = refreshed
          }
        }
      }
      recomputeUnreadCounts()
    }
  }

  fun onNotificationPermissionGranted() {
    if (_portalSession.value != null) {
      SchoolNotificationHelper.ensureChannel(appContext)
      StudentMessageCheckJobService.schedule(appContext)
      permissionRefreshTrigger.value = permissionRefreshTrigger.value + 1
    }
  }

  fun clearActionMessage() {
    _actionMessage.value = null
  }

  fun clearControlCenterError() {
    _controlCenterError.value = null
  }

  fun clearLoginError() {
    _loginError.value = null
  }

  fun loginPortal(
    identifier: String,
    password: String,
    onSuccess: (UserRole) -> Unit,
  ) {
    if (_isAuthenticating.value) return
    _loginError.value = null
    _isAuthenticating.value = true
    val cachedAdmins = (adminsState.value as? UiState.Success)?.data.orEmpty()
    val cachedStudents = (allStudentsState.value as? UiState.Success)?.data.orEmpty()
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          repository.authenticatePortal(
            identifier = identifier,
            password = password,
            preferredSchoolId = _activeSchoolId.value,
            cachedAdmins = cachedAdmins,
            cachedStudents = cachedStudents,
          )
        }
      _isAuthenticating.value = false
      result.fold(
        onSuccess = { session ->
          withContext(Dispatchers.IO) {
            sessionStore.saveSession(currentUserId, session)
            val baseline = System.currentTimeMillis() - NotificationFilter.LOGIN_GRACE_WINDOW_MS
            notificationBaselineMs = baseline
            synchronized(notifiedIdsLock) {
              initialSnapshotLoadedClasses.clear()
              notifiedMessageIds.clear()
              lastReadServerMsByClass.clear()
              readMessageIds.clear()
            }
            synchronized(classMessagesLock) {
              classMessagesCache.clear()
            }
            inFlightSeenKeys.clear()
            _unreadCountsByClass.value = emptyMap()
            _latestMessagesByClass.value = emptyMap()
            sessionStore.setNotificationBaseline(currentUserId, baseline)
            sessionStore.saveReadProgress(currentUserId, emptyMap(), emptyList())
            SchoolNotificationHelper.ensureChannel(appContext)
            StudentMessageCheckJobService.schedule(appContext)
          }
          _activeSchoolId.value = session.schoolId
          _portalSession.value = session
          if (session.role == UserRole.SUPER_ADMIN || session.role == UserRole.ADMIN) {
            initializeWorkspaceAndDirectory(session.schoolId)
          }
          onSuccess(session.role)
        },
        onFailure = { error ->
          _loginError.value = error.message ?: "Authentication failed"
        },
      )
    }
  }

  fun logoutPortal() {
    messageWatcherJob?.cancel()
    messageWatcherJob = null
    _portalSession.value = null
    _activeSchoolId.value = null
    _activeClassId.value = null
    visibleChatClassId = null
    _loginError.value = null
    _unreadCountsByClass.value = emptyMap()
    _latestMessagesByClass.value = emptyMap()
    synchronized(notifiedIdsLock) {
      initialSnapshotLoadedClasses.clear()
      notifiedMessageIds.clear()
      lastReadServerMsByClass.clear()
      readMessageIds.clear()
    }
    synchronized(classMessagesLock) {
      classMessagesCache.clear()
    }
    inFlightSeenKeys.clear()
    notificationBaselineMs = 0L
    StudentMessageCheckJobService.cancel(appContext)
    SchoolNotificationHelper.cancelAllNotifications(appContext)
    viewModelScope.launch(Dispatchers.IO) {
      sessionStore.clearSession(currentUserId)
    }
  }

  fun addAdmin(
    name: String,
    email: String,
    phone: String,
    password: String,
    onComplete: (Boolean) -> Unit,
  ) {
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) {
      _actionMessage.value = "School workspace is not ready yet."
      onComplete(false)
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      val result =
        withContext(Dispatchers.IO) {
          repository.addAdmin(schoolId, name, email, phone, password)
        }
      _isMutating.value = false
      result.fold(
        onSuccess = {
          _actionMessage.value = "Admin saved successfully"
          onComplete(true)
        },
        onFailure = { error ->
          _actionMessage.value = error.message ?: "Failed to save admin"
          onComplete(false)
        },
      )
    }
  }

  fun toggleAdminActive(admin: SchoolAdmin) {
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) return
    viewModelScope.launch(Dispatchers.IO) {
      val result = repository.toggleAdminActive(schoolId, admin.id, !admin.active)
      result.onFailure { error ->
        _actionMessage.value = error.message ?: "Unable to update admin status"
      }
    }
  }

  fun evaluateCapabilities(classId: String? = _activeClassId.value): ChatCapabilities {
    val admins = (adminsState.value as? UiState.Success)?.data.orEmpty()
    val studentsUi = allStudentsState.value
    val students = (studentsUi as? UiState.Success)?.data.orEmpty()
    return PermissionEvaluator.evaluateChat(
      session = _portalSession.value,
      classId = classId,
      permissions = permissionsState.value,
      admins = admins,
      students = students,
      isStudentRosterReady = studentsUi is UiState.Success,
    )
  }

  fun updateSchoolPermissionsTransform(
    transform: (SchoolPermissions) -> SchoolPermissions,
    onComplete: (Boolean) -> Unit = {},
  ) {
    val session = _portalSession.value ?: return
    if (session.role != UserRole.SUPER_ADMIN) {
      val msg = "Only Super Admin can change school permissions."
      _controlCenterError.value = msg
      _actionMessage.value = msg
      onComplete(false)
      return
    }
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) {
      onComplete(false)
      return
    }
    _controlCenterError.value = null
    val base = _optimisticPermissions.value ?: serverPermissionsState.value
    val next = transform(base).copy(userId = schoolId)
    _optimisticPermissions.value = next

    viewModelScope.launch {
      permissionsWriteMutex.withLock {
        val targetToPersist = _optimisticPermissions.value ?: next
        _isMutating.value = true
        val result =
          withContext(Dispatchers.IO) {
            repository.updatePermissions(schoolId, targetToPersist)
          }
        _isMutating.value = false
        result.fold(
          onSuccess = {
            if (permissionsMatch(serverPermissionsState.value, targetToPersist) &&
              _optimisticPermissions.value == targetToPersist
            ) {
              _optimisticPermissions.value = null
            }
            onComplete(true)
          },
          onFailure = { error ->
            if (_optimisticPermissions.value == targetToPersist) {
              _optimisticPermissions.value = null
            }
            val msg = error.message ?: "Failed to update permissions"
            _controlCenterError.value = msg
            _actionMessage.value = msg
            onComplete(false)
          },
        )
      }
    }
  }

  fun updateSchoolPermissions(
    updated: SchoolPermissions,
    onComplete: (Boolean) -> Unit = {},
  ) {
    updateSchoolPermissionsTransform(transform = { updated }, onComplete = onComplete)
  }

  fun updateAdminPermissions(
    admin: SchoolAdmin,
    canSendMessages: Boolean,
    canUseMic: Boolean,
    canSendMedia: Boolean,
    canManageStudents: Boolean,
    onComplete: (Boolean) -> Unit = {},
  ) {
    val session = _portalSession.value ?: return
    if (session.role != UserRole.SUPER_ADMIN) {
      val msg = "Only Super Admin can change admin permissions."
      _controlCenterError.value = msg
      _actionMessage.value = msg
      onComplete(false)
      return
    }
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) {
      onComplete(false)
      return
    }
    _controlCenterError.value = null
    val optimisticAdmin =
      admin.copy(
        canSendMessages = canSendMessages,
        canUseMic = canUseMic,
        canSendMedia = canSendMedia,
        canManageStudents = canManageStudents,
      )
    _optimisticAdminPerms.value = _optimisticAdminPerms.value + (admin.id to optimisticAdmin)

    viewModelScope.launch {
      _isMutating.value = true
      val result =
        withContext(Dispatchers.IO) {
          repository.updateAdminPermissions(
            schoolId = schoolId,
            adminId = admin.id,
            canSendMessages = canSendMessages,
            canUseMic = canUseMic,
            canSendMedia = canSendMedia,
            canManageStudents = canManageStudents,
          )
        }
      _isMutating.value = false
      result.fold(
        onSuccess = {
          _actionMessage.value = "Updated permissions for ${admin.name}"
          onComplete(true)
        },
        onFailure = { error ->
          _optimisticAdminPerms.value = _optimisticAdminPerms.value - admin.id
          val msg = error.message ?: "Failed to update admin permissions"
          _controlCenterError.value = msg
          _actionMessage.value = msg
          onComplete(false)
        },
      )
    }
  }

  fun updateStudentPermissions(
    student: StudentMember,
    canSendMessages: Boolean,
    canSendVoice: Boolean,
    onComplete: (Boolean) -> Unit = {},
  ) {
    val session = _portalSession.value ?: return
    if (session.role != UserRole.SUPER_ADMIN) {
      val msg = "Only Super Admin can change student permissions."
      _controlCenterError.value = msg
      _actionMessage.value = msg
      onComplete(false)
      return
    }
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) {
      onComplete(false)
      return
    }
    _controlCenterError.value = null
    _optimisticStudentPerms.value =
      _optimisticStudentPerms.value + (student.id to (canSendMessages to canSendVoice))

    viewModelScope.launch {
      _isMutating.value = true
      val result =
        withContext(Dispatchers.IO) {
          repository.updateStudentPermissions(
            schoolId = schoolId,
            studentId = student.id,
            canSendMessages = canSendMessages,
            canSendVoice = canSendVoice,
          )
        }
      _isMutating.value = false
      result.fold(
        onSuccess = {
          onComplete(true)
        },
        onFailure = { error ->
          _optimisticStudentPerms.value = _optimisticStudentPerms.value - student.id
          val msg = error.message ?: "Failed to update student permissions"
          _controlCenterError.value = msg
          _actionMessage.value = msg
          onComplete(false)
        },
      )
    }
  }

  fun deleteAdmin(adminId: String) {
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) return
    viewModelScope.launch(Dispatchers.IO) {
      val result = repository.deleteAdmin(schoolId, adminId)
      result.fold(
        onSuccess = { _actionMessage.value = "Admin removed" },
        onFailure = { error -> _actionMessage.value = error.message ?: "Failed to remove admin" },
      )
    }
  }

  fun createClass(
    name: String,
    section: String,
    description: String,
    onComplete: (Boolean) -> Unit,
  ) {
    val session = _portalSession.value ?: return
    if (session.role != UserRole.SUPER_ADMIN && session.role != UserRole.ADMIN) {
      _actionMessage.value = "Only Admins or Super Admin can create new classes."
      onComplete(false)
      return
    }
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) {
      onComplete(false)
      return
    }
    val regularClasses =
      (classesState.value as? UiState.Success)?.data.orEmpty().filter {
        it.id != SchoolClass.ALL_CLASSES_ID
      }
    val nextSortOrder =
      maxOf(
        (regularClasses.maxOfOrNull { it.sortOrder } ?: 0L) + 1L,
        regularClasses.size.toLong() + 1L,
        lastAssignedSortOrder + 1L,
      ).coerceAtMost(1_000_000L)
    lastAssignedSortOrder = nextSortOrder

    viewModelScope.launch {
      _isMutating.value = true
      val result =
        withContext(Dispatchers.IO) {
          repository.createClass(
            schoolId = schoolId,
            name = name,
            section = section,
            description = description,
            adminId = session.actorId,
            adminName = session.displayName,
            sortOrder = nextSortOrder,
          )
        }
      _isMutating.value = false
      result.fold(
        onSuccess = {
          _actionMessage.value = "Class created"
          onComplete(true)
        },
        onFailure = { error ->
          _actionMessage.value = error.message ?: "Failed to create class"
          onComplete(false)
        },
      )
    }
  }

  fun moveClassOrder(schoolClass: SchoolClass, moveUp: Boolean) {
    val session = _portalSession.value ?: return
    if (session.role != UserRole.SUPER_ADMIN) return
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) return
    val regularClasses =
      (classesState.value as? UiState.Success)?.data.orEmpty().filter {
        it.id != SchoolClass.ALL_CLASSES_ID
      }.toMutableList()
    val index = regularClasses.indexOfFirst { it.id == schoolClass.id }
    if (index < 0) return
    val targetIndex = if (moveUp) index - 1 else index + 1
    if (targetIndex !in regularClasses.indices) return
    regularClasses[index] = regularClasses[targetIndex].also {
      regularClasses[targetIndex] = regularClasses[index]
    }
    lastAssignedSortOrder = regularClasses.size.toLong()
    viewModelScope.launch(Dispatchers.IO) {
      val result = repository.updateClassesOrder(schoolId, regularClasses)
      result.onFailure { error ->
        _actionMessage.value = error.message ?: "Failed to update class order"
      }
    }
  }

  fun deleteClass(
    schoolClass: SchoolClass,
    onComplete: (Boolean) -> Unit = {},
  ) {
    val session = _portalSession.value ?: return
    if (session.role != UserRole.SUPER_ADMIN && session.role != UserRole.ADMIN) {
      _actionMessage.value = "Only Admins or Super Admin can delete classes."
      onComplete(false)
      return
    }
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) {
      onComplete(false)
      return
    }
    if (schoolClass.id == SchoolClass.ALL_CLASSES_ID) {
      _actionMessage.value = "The default Circular group cannot be deleted."
      onComplete(false)
      return
    }
    val knownStudents = (allStudentsState.value as? UiState.Success)?.data.orEmpty()
    viewModelScope.launch {
      _isMutating.value = true
      val result =
        withContext(Dispatchers.IO) {
          repository.deleteClass(schoolId, schoolClass.id, knownStudents)
        }
      _isMutating.value = false
      result.fold(
        onSuccess = {
          if (_activeClassId.value == schoolClass.id) {
            _activeClassId.value = null
          }
          _actionMessage.value = "${schoolClass.name} deleted"
          onComplete(true)
          viewModelScope.launch(Dispatchers.IO) {
            repository.cleanupOrphanedClassData(schoolId, schoolClass.id)
          }
        },
        onFailure = { error ->
          _actionMessage.value = error.message ?: "Failed to delete class"
          onComplete(false)
        },
      )
    }
  }

  fun addStudentToClass(
    schoolClass: SchoolClass,
    studentName: String,
    studentEmail: String,
    studentPassword: String,
    studentPhone: String = "",
    onError: (String) -> Unit = {},
    onComplete: (Boolean) -> Unit,
  ) {
    val session = _portalSession.value ?: return
    if (!evaluateCapabilities(schoolClass.id).canManageStudents) {
      val msg = "Adding students is disabled by Super Admin."
      onError(msg)
      _actionMessage.value = msg
      onComplete(false)
      return
    }
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) {
      onError("School workspace is not ready.")
      onComplete(false)
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      val result =
        withContext(Dispatchers.IO) {
          repository.addStudentToClass(
            schoolId = schoolId,
            classId = schoolClass.id,
            className = schoolClass.name,
            studentName = studentName,
            studentEmail = studentEmail,
            studentPassword = studentPassword,
            addedByAdminName = session.displayName,
            studentPhone = studentPhone,
          )
        }
      _isMutating.value = false
      result.fold(
        onSuccess = {
          _actionMessage.value = "${studentName.trim()} saved to ${schoolClass.name}"
          onComplete(true)
        },
        onFailure = { error ->
          val msg = error.message ?: "Failed to save student"
          onError(msg)
          _actionMessage.value = msg
          onComplete(false)
        },
      )
    }
  }

  fun updateStudent(
    student: StudentMember,
    studentName: String,
    studentEmail: String,
    studentPhone: String,
    newPassword: String = "",
    onError: (String) -> Unit = {},
    onComplete: (Boolean) -> Unit,
  ) {
    if (!evaluateCapabilities(student.classId).canManageStudents) {
      val msg = "Editing students is disabled by Super Admin."
      onError(msg)
      _actionMessage.value = msg
      onComplete(false)
      return
    }
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) {
      onError("School workspace is not ready.")
      onComplete(false)
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      val result =
        withContext(Dispatchers.IO) {
          repository.updateStudent(
            schoolId = schoolId,
            previousStudent = student,
            studentName = studentName,
            studentEmail = studentEmail,
            studentPhone = studentPhone,
            newPassword = newPassword,
          )
        }
      _isMutating.value = false
      result.fold(
        onSuccess = {
          _actionMessage.value = "${studentName.trim()} updated"
          onComplete(true)
        },
        onFailure = { error ->
          val msg = error.message ?: "Failed to update student"
          onError(msg)
          _actionMessage.value = msg
          onComplete(false)
        },
      )
    }
  }

  fun removeStudentFromClass(student: StudentMember) {
    if (!evaluateCapabilities(student.classId).canManageStudents) {
      _actionMessage.value = "Removing students is disabled by Super Admin."
      return
    }
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) return
    val knownCount =
      (classesState.value as? UiState.Success)?.data?.firstOrNull { it.id == student.classId }?.studentCount
    viewModelScope.launch(Dispatchers.IO) {
      val result = repository.removeStudentFromClass(schoolId, student, knownCount)
      result.fold(
        onSuccess = { _actionMessage.value = "${student.name} removed from ${student.className}" },
        onFailure = { error -> _actionMessage.value = error.message ?: "Failed to remove student" },
      )
    }
  }

  suspend fun resolveVideoFileForMessage(
    message: ChatMessage,
    onProgress: (Float) -> Unit = {},
  ): Result<File> =
    repository.ensureVideoFile(appContext, currentSchoolId(), message, onProgress)

  fun sendMessage(
    classId: String,
    text: String,
    imageBase64: String = "",
    audioBase64: String = "",
    audioDurationMs: Long = 0L,
    videoBase64: String = "",
    videoThumbnailBase64: String = "",
    videoDurationMs: Long = 0L,
    videoFilePath: String = "",
    videoSizeBytes: Long = 0L,
    cleanupPaths: List<String> = emptyList(),
    onSent: () -> Unit,
  ) {
    val session = _portalSession.value ?: return
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) return
    val capabilities = evaluateCapabilities(classId)
    val hasVideoInput = videoBase64.isNotBlank() || videoFilePath.isNotBlank()
    if (!capabilities.canSendMessages) {
      _actionMessage.value =
        when (capabilities.restrictionReason) {
          ChatRestrictionReason.GLOBAL_CHAT_DISABLED ->
            "Chat is temporarily disabled. Contact Developer to reset this issue."
          ChatRestrictionReason.ADMIN_MESSAGING_DISABLED ->
            "Messaging is paused for Admins by the Super Admin."
          ChatRestrictionReason.STUDENT_INDIVIDUALLY_MUTED ->
            "Your chat permission is disabled by the Super Admin."
          ChatRestrictionReason.STUDENT_CHAT_DISABLED ->
            "Only Admins and Super Admins can send messages."
          ChatRestrictionReason.NONE -> "You do not have permission to send messages."
        }
      return
    }
    if (audioBase64.isNotBlank() && !capabilities.canUseMic) {
      _actionMessage.value = "Microphone voice messages are disabled by the Super Admin."
      return
    }
    if ((imageBase64.isNotBlank() || hasVideoInput) && !capabilities.canSendMedia) {
      _actionMessage.value = "Sending photos and videos is disabled by the Super Admin."
      return
    }
    if (text.isBlank() && imageBase64.isBlank() && audioBase64.isBlank() && !hasVideoInput) return

    val students = (allStudentsState.value as? UiState.Success)?.data.orEmpty()
    val resolvedSenderId =
      if (session.role == UserRole.STUDENT) {
        PermissionEvaluator.resolveStudentSenderId(
          session = session,
          classId = classId,
          students = students,
          requiresVoice = audioBase64.isNotBlank(),
        )
      } else {
        session.actorId
      }
    val resolvedSenderName =
      if (session.role == UserRole.STUDENT) {
        students.firstOrNull { it.id == resolvedSenderId }?.name?.ifBlank { session.displayName }
          ?: session.displayName
      } else {
        session.displayName
      }

    viewModelScope.launch {
      if (videoFilePath.isNotBlank()) {
        _videoUploadProgressMap.value = _videoUploadProgressMap.value + (classId to 0f)
      }
      try {
        val result =
          repository.sendMessage(
            schoolId = schoolId,
            classId = classId,
            senderId = resolvedSenderId,
            senderName = resolvedSenderName,
            senderRole = session.role,
            text = text,
            imageBase64 = imageBase64,
            audioBase64 = audioBase64,
            audioDurationMs = audioDurationMs,
            videoBase64 = videoBase64,
            videoThumbnailBase64 = videoThumbnailBase64,
            videoDurationMs = videoDurationMs,
            videoFilePath = videoFilePath,
            videoSizeBytes = videoSizeBytes,
            appContext = appContext,
            onVideoUploadProgress = { progress ->
              _videoUploadProgressMap.value = _videoUploadProgressMap.value + (classId to progress)
            },
          )
        result.fold(
          onSuccess = { onSent() },
          onFailure = { error ->
            _actionMessage.value = error.message ?: "Failed to send message"
          },
        )
      } finally {
        if (videoFilePath.isNotBlank()) {
          _videoUploadProgressMap.value = _videoUploadProgressMap.value - classId
        }
        cleanupPaths.forEach { path ->
          if (path.isNotBlank()) {
            runCatching { File(path).delete() }
          }
        }
      }
    }
  }

  fun forwardableClassesFor(message: ChatMessage): List<SchoolClass> {
    val session = _portalSession.value ?: return emptyList()
    val classes = (classesState.value as? UiState.Success)?.data.orEmpty()
    val hasMedia = message.hasVisualMedia()
    val hasVoice = message.audioBase64.isNotBlank()
    return classes.filter { cls ->
      if (session.role == UserRole.STUDENT && cls.id !in session.enrolledClassIds) {
        return@filter false
      }
      val caps = evaluateCapabilities(cls.id)
      caps.canSendMessages &&
        (!hasMedia || caps.canSendMedia) &&
        (!hasVoice || caps.canUseMic)
    }
  }

  fun forwardMessage(
    targetClassIds: List<String>,
    message: ChatMessage,
    onComplete: (Boolean) -> Unit = {},
  ) {
    val session = _portalSession.value ?: return
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) {
      onComplete(false)
      return
    }
    val uniqueTargets = targetClassIds.distinct().filter { it.isNotBlank() }
    if (uniqueTargets.isEmpty()) {
      onComplete(false)
      return
    }
    if (message.text.isBlank() &&
      message.imageBase64.isBlank() &&
      message.audioBase64.isBlank() &&
      !message.hasVideoMedia()
    ) {
      onComplete(false)
      return
    }

    val hasMedia = message.hasVisualMedia()
    val hasVoice = message.audioBase64.isNotBlank()
    val students = (allStudentsState.value as? UiState.Success)?.data.orEmpty()
    val allClasses = (classesState.value as? UiState.Success)?.data.orEmpty()

    val validTargets =
      uniqueTargets.filter { cid ->
        if (session.role == UserRole.STUDENT && cid !in session.enrolledClassIds) return@filter false
        val caps = evaluateCapabilities(cid)
        caps.canSendMessages && (!hasMedia || caps.canSendMedia) && (!hasVoice || caps.canUseMic)
      }
    if (validTargets.isEmpty()) {
      _actionMessage.value = "You do not have permission to forward to the selected class."
      onComplete(false)
      return
    }

    viewModelScope.launch {
      _isMutating.value = true
      try {
        var resolvedVideoFile: File? = null
        if (message.hasVideoMedia() && message.videoBase64.isBlank()) {
          val fileResult = repository.ensureVideoFile(appContext, schoolId, message)
          resolvedVideoFile = fileResult.getOrNull()
          if (resolvedVideoFile == null) {
            _actionMessage.value =
              fileResult.exceptionOrNull()?.localizedMessage ?: "Failed to load video for forwarding."
            onComplete(false)
            return@launch
          }
        }

        if (resolvedVideoFile != null) {
          validTargets.forEach { targetCid ->
            _videoUploadProgressMap.value = _videoUploadProgressMap.value + (targetCid to 0f)
          }
        }

        var successCount = 0
        var lastError: String? = null
        validTargets.forEachIndexed { idx, targetClassId ->
          val resolvedSenderId =
            if (session.role == UserRole.STUDENT) {
              PermissionEvaluator.resolveStudentSenderId(
                session = session,
                classId = targetClassId,
                students = students,
                requiresVoice = hasVoice,
              )
            } else {
              session.actorId
            }
          val resolvedSenderName =
            if (session.role == UserRole.STUDENT) {
              students.firstOrNull { it.id == resolvedSenderId }?.name?.ifBlank { session.displayName }
                ?: session.displayName
            } else {
              session.displayName
            }
          val result =
            repository.sendMessage(
              schoolId = schoolId,
              classId = targetClassId,
              senderId = resolvedSenderId,
              senderName = resolvedSenderName,
              senderRole = session.role,
              text = message.text,
              imageBase64 = message.imageBase64,
              audioBase64 = message.audioBase64,
              audioDurationMs = message.audioDurationMs,
              videoBase64 = message.videoBase64,
              videoThumbnailBase64 = message.videoThumbnailBase64,
              videoDurationMs = message.videoDurationMs,
              videoFilePath = resolvedVideoFile?.absolutePath ?: "",
              videoSizeBytes = resolvedVideoFile?.length() ?: message.videoSizeBytes,
              appContext = appContext,
              onVideoUploadProgress = { progress ->
                if (resolvedVideoFile != null) {
                  val overall = (idx + progress.coerceIn(0f, 1f)) / validTargets.size.toFloat()
                  _videoUploadProgressMap.value = _videoUploadProgressMap.value + (targetClassId to overall.coerceIn(0f, 1f))
                }
              },
            )
          result.fold(
            onSuccess = { successCount++ },
            onFailure = { err -> lastError = err.message },
          )
        }
        if (successCount > 0) {
          val targetLabel =
            if (successCount == 1) {
              allClasses.firstOrNull { it.id == validTargets.first() }?.name ?: "class"
            } else {
              "$successCount classes"
            }
          _actionMessage.value = "Forwarded to $targetLabel"
          onComplete(true)
        } else {
          _actionMessage.value = lastError ?: "Failed to forward message"
          onComplete(false)
        }
      } finally {
        _isMutating.value = false
        validTargets.forEach { targetCid ->
          _videoUploadProgressMap.value = _videoUploadProgressMap.value - targetCid
        }
      }
    }
  }

  fun canDeleteMessage(message: ChatMessage): Boolean {
    val session = _portalSession.value ?: return false
    return when (session.role) {
      UserRole.SUPER_ADMIN -> true
      UserRole.ADMIN ->
        message.senderId == session.actorId && message.senderRole == UserRole.ADMIN.name
      UserRole.TEACHER ->
        message.senderId == session.actorId && message.senderRole == UserRole.TEACHER.name
      UserRole.STUDENT -> {
        val ownIds = session.enrolledStudentIdsByClass.values.flatten().toSet()
        message.senderRole == UserRole.STUDENT.name && message.senderId in ownIds
      }
    }
  }

  fun deleteMessage(classId: String, message: ChatMessage) {
    if (!canDeleteMessage(message)) {
      _actionMessage.value = "You can only delete messages you have posted."
      return
    }
    val schoolId = currentSchoolId()
    if (schoolId.isBlank()) return
    val currentMessages = (activeMessagesState.value as? UiState.Success)?.data.orEmpty()
    val deletedWasLatest = currentMessages.lastOrNull()?.id == message.id
    val newLatest = currentMessages.filter { it.id != message.id }.lastOrNull()
    viewModelScope.launch(Dispatchers.IO) {
      val result =
        repository.deleteMessage(
          schoolId = schoolId,
          classId = classId,
          messageId = message.id,
          deletedWasLatest = deletedWasLatest,
          newLatestMessage = newLatest,
        )
      result.fold(
        onSuccess = { _actionMessage.value = "Message deleted" },
        onFailure = { error -> _actionMessage.value = error.message ?: "Failed to delete message" },
      )
    }
  }

  fun markClassMessagesSeen(classId: String, messages: List<ChatMessage>) {
    val session = _portalSession.value ?: return
    val schoolId = currentSchoolId()
    if (schoolId.isBlank() || classId.isBlank()) return

    val maxServerMs = messages.mapNotNull { it.createdAt?.toDate()?.time }.maxOrNull() ?: 0L
    val messageIds = messages.map { it.id }.filter { it.isNotBlank() }

    val (cursorsSnapshot, readIdsSnapshot, shouldPersist) =
      synchronized(notifiedIdsLock) {
        val prevCursor = lastReadServerMsByClass[classId] ?: 0L
        val nextCursor = maxOf(prevCursor, maxServerMs)
        var changed = nextCursor > prevCursor
        if (nextCursor > 0L) {
          lastReadServerMsByClass[classId] = nextCursor
        }
        messageIds.forEach { msgId ->
          if (readMessageIds.add(msgId)) {
            changed = true
          }
          notifiedMessageIds.add(msgId)
        }
        Triple(lastReadServerMsByClass.toMap(), readMessageIds.toList(), changed)
      }

    SchoolNotificationHelper.cancelClassNotifications(appContext, classId)
    recomputeUnreadCounts()

    if (shouldPersist) {
      viewModelScope.launch(Dispatchers.IO) {
        sessionStore.saveReadProgress(currentUserId, cursorsSnapshot, readIdsSnapshot)
      }
    }

    if (session.role != UserRole.STUDENT) return
    val studentIds =
      session.studentIdsForClass(classId).ifEmpty { listOf(session.actorId) }
    val ownStudentIds = session.enrolledStudentIdsByClass.values.flatten().toSet()
    val unseenIds =
      messages
        .filter { msg ->
          val isOwnStudentMsg =
            msg.senderRole == UserRole.STUDENT.name && msg.senderId in ownStudentIds
          !isOwnStudentMsg &&
            msg.id.isNotBlank() &&
            studentIds.any { sid -> sid !in msg.seenByStudentIds } &&
            inFlightSeenKeys.add("${classId}_${msg.id}")
        }
        .map { it.id }
    if (unseenIds.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
      val result =
        repository.markMessagesSeen(
          schoolId = schoolId,
          classId = classId,
          messageIds = unseenIds,
          studentIds = studentIds,
        )
      if (result.isFailure) {
        unseenIds.forEach { inFlightSeenKeys.remove("${classId}_$it") }
      }
    }
  }

  private fun permissionsMatch(a: SchoolPermissions, b: SchoolPermissions): Boolean =
    a.chatEnabled == b.chatEnabled &&
      a.superAdminMicEnabled == b.superAdminMicEnabled &&
      a.adminCanSendMessages == b.adminCanSendMessages &&
      a.adminMicEnabled == b.adminMicEnabled &&
      a.adminMediaEnabled == b.adminMediaEnabled &&
      a.adminCanManageStudents == b.adminCanManageStudents &&
      a.studentsCanChat == b.studentsCanChat &&
      a.studentsMicEnabled == b.studentsMicEnabled &&
      a.studentsMediaEnabled == b.studentsMediaEnabled &&
      a.developerContact == b.developerContact &&
      a.chatDisabledReason == b.chatDisabledReason

  private fun <T> Flow<T>.retryWithBackoff(): Flow<T> =
    retryWhen { cause, attempt ->
      if (cause is CancellationException || attempt >= 4) {
        false
      } else {
        Log.w(TAG, "Stream error (retry #$attempt), retrying...", cause)
        delay((600L * (attempt + 1)).coerceAtMost(3000L))
        true
      }
    }

  private fun <T> Flow<T>.asUiState(fallbackError: String): Flow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallbackError, rootError)
        emit(UiState.Error(rootError.message ?: fallbackError))
      }

  private companion object {
    const val TAG = "SchoolChatVM"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }
}
