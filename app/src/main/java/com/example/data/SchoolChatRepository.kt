package com.example.data

import android.content.Context
import android.util.Base64
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.SchoolAdmin
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolPermissions
import com.example.data.model.SchoolSession
import com.example.data.model.StudentMember
import com.example.data.model.UserRole
import com.example.security.PasswordHasher
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class SchoolChatRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
  private val appContext: Context? = null,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    ),
    appContext = context.applicationContext,
  )

  private val _asyncWriteErrors = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val asyncWriteErrors: SharedFlow<String> = _asyncWriteErrors.asSharedFlow()

  private val localCreationOrder = ConcurrentHashMap<String, Long>()
  private val localCreationSeq = AtomicLong(0L)

  private suspend fun requireUserId(): String {
    val current = auth.currentUser
    if (current != null) return current.uid
    val signedIn =
      runCatching {
        withTimeoutOrNull(2500L) {
          auth.signInAnonymously().await()
        }
      }.getOrNull()
    return signedIn?.user?.uid ?: auth.currentUser?.uid ?: "local_device_user_id"
  }

  private fun registryDoc(): DocumentReference =
    db.collection("school_registry").document(DEFAULT_REGISTRY_ID)

  private fun schoolDoc(schoolId: String): DocumentReference =
    db.collection("schools").document(schoolId)

  private fun membersCol(schoolId: String) =
    schoolDoc(schoolId).collection("members")

  private fun loginDirectoryCol(schoolId: String) =
    schoolDoc(schoolId).collection("login_directory")

  private fun superAdminClaimDoc(schoolId: String): DocumentReference =
    schoolDoc(schoolId).collection("settings").document(SUPER_ADMIN_CLAIM_DOC_ID)

  private fun permissionsDoc(schoolId: String): DocumentReference =
    schoolDoc(schoolId).collection("settings").document(SchoolPermissions.PERMISSIONS_DOC_ID)

  suspend fun resolveExistingSchoolId(
    legacyCandidateUid: String = auth.currentUser?.uid.orEmpty(),
  ): String? {
    val regCache =
      runCatching { registryDoc().get(Source.CACHE).await() }.getOrNull()
    val regFromCache = regCache?.takeIf { it.exists() }?.getString("schoolId")?.trim()
    if (!regFromCache.isNullOrBlank()) return regFromCache

    val regServer =
      runCatching {
        withTimeoutOrNull(3500L) { registryDoc().get().await() }
      }.getOrNull()
    val regFromServer = regServer?.takeIf { it.exists() }?.getString("schoolId")?.trim()
    if (!regFromServer.isNullOrBlank()) return regFromServer

    val (hasLegacyClasses, primaryExists) =
      coroutineScope {
        val legacyJob =
          async {
            if (legacyCandidateUid.isBlank()) {
              false
            } else {
              runCatching {
                withTimeoutOrNull(3000L) {
                  schoolDoc(legacyCandidateUid).collection("classes").limit(1).get().await()
                }
              }.getOrNull()?.isEmpty == false
            }
          }
        val primaryJob =
          async {
            runCatching {
              withTimeoutOrNull(3000L) { schoolDoc(DEFAULT_SCHOOL_ID).get().await().exists() }
            }.getOrNull() == true
          }
        legacyJob.await() to primaryJob.await()
      }
    if (hasLegacyClasses) return legacyCandidateUid
    if (primaryExists) return DEFAULT_SCHOOL_ID

    return null
  }

  suspend fun ensureSuperAdminWorkspace(
    preferredSchoolId: String?,
    superAdminClaimDigest: String = "",
  ): Result<String> {
    var docPath = "schools"
    return try {
      val uid = requireUserId()
      val existingSchoolId =
        preferredSchoolId?.takeIf { it.isNotBlank() } ?: resolveExistingSchoolId(uid)
      val schoolId = existingSchoolId ?: DEFAULT_SCHOOL_ID

      val rootRef = schoolDoc(schoolId)
      docPath = rootRef.path
      val cachedRoot = runCatching { rootRef.get(Source.CACHE).await() }.getOrNull()
      val rootExisted =
        if (cachedRoot?.exists() == true) {
          true
        } else {
          runCatching { withTimeoutOrNull(4000L) { rootRef.get().await() } }
            .getOrNull()
            ?.exists() == true
        }
      if (!rootExisted) {
        val created =
          withTimeoutOrNull(6000L) {
            rootRef.set(
              mapOf(
                "schoolId" to schoolId,
                "name" to "School Chat",
                "ownerUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
              )
            ).await()
            true
          }
        if (created == null) {
          return Result.failure(IllegalStateException("Network is slow. Please try again."))
        }
      }

      val memberRef = membersCol(schoolId).document(uid)
      docPath = memberRef.path
      val memberPayload =
        mutableMapOf<String, Any>(
          "authUid" to uid,
          "schoolId" to schoolId,
          "role" to UserRole.SUPER_ADMIN.name,
          "actorId" to "super_admin",
          "actorIds" to listOf("super_admin"),
          "enrolledClassIds" to emptyList<String>(),
          "displayName" to "Super Admin",
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      if (superAdminClaimDigest.isNotBlank()) {
        memberPayload["portalClaimDigest"] = superAdminClaimDigest
      }

      val memberOk =
        coroutineScope {
          val claimJob =
            if (superAdminClaimDigest.isNotBlank()) {
              async {
                runCatching {
                  withTimeoutOrNull(4000L) {
                    superAdminClaimDoc(schoolId).set(
                      mapOf(
                        "schoolId" to schoolId,
                        "claimDigest" to superAdminClaimDigest,
                        "createdAt" to FieldValue.serverTimestamp(),
                      )
                    ).await()
                  }
                }
              }
            } else {
              null
            }
          val registryJob =
            async {
              runCatching {
                withTimeoutOrNull(4000L) {
                  val regSnap = registryDoc().get().await()
                  if (!regSnap.exists()) {
                    registryDoc().set(
                      mapOf(
                        "schoolId" to schoolId,
                        "ownerUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                      )
                    ).await()
                  } else if (regSnap.getString("schoolId") != schoolId) {
                    registryDoc().update(
                      mapOf(
                        "schoolId" to schoolId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                      )
                    ).await()
                  }
                }
              }
            }
          val memberWrite =
            withTimeoutOrNull(6000L) {
              memberRef.set(memberPayload).await()
              true
            }
          claimJob?.await()
          registryJob.await()
          memberWrite == true
        }
      if (!memberOk) {
        return Result.failure(IllegalStateException("Unable to reach server. Please check your internet connection."))
      }

      Result.success(schoolId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun ensureMemberAccess(
    schoolId: String,
    session: SchoolSession,
    credentialDigest: String = "",
  ): Result<Unit> {
    if (schoolId.isBlank()) return Result.failure(IllegalArgumentException("School ID is required"))
    var docPath = "schools/$schoolId/members"
    return try {
      val uid = requireUserId()
      val memberRef = membersCol(schoolId).document(uid)
      docPath = memberRef.path

      val actorIds =
        if (session.role == UserRole.STUDENT) {
          (session.enrolledStudentIdsByClass.values.flatten() + session.actorId)
            .filter { it.isNotBlank() }
            .distinct()
            .take(50)
        } else {
          listOf(session.actorId.ifBlank { uid })
        }
      val enrolledClasses =
        if (session.role == UserRole.STUDENT) {
          session.enrolledClassIds.filter { it.isNotBlank() }.distinct().take(50)
        } else {
          emptyList()
        }

      val payload =
        mutableMapOf<String, Any>(
          "authUid" to uid,
          "schoolId" to schoolId,
          "role" to session.role.name,
          "actorId" to session.actorId,
          "actorIds" to actorIds,
          "enrolledClassIds" to enrolledClasses,
          "displayName" to session.displayName.take(80),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      if (credentialDigest.isNotBlank()) {
        if (session.role == UserRole.SUPER_ADMIN) {
          payload["portalClaimDigest"] = credentialDigest
        } else {
          payload["credentialDigest"] = credentialDigest
        }
      }
      val committed =
        withTimeoutOrNull(6000L) {
          memberRef.set(payload).await()
          true
        }
      if (committed != true) {
        return Result.failure(IllegalStateException("Network timed out while verifying access. Please try again."))
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun refreshStudentSessionFromDirectory(
    schoolId: String,
    session: SchoolSession,
  ): SchoolSession? {
    if (schoolId.isBlank() || session.role != UserRole.STUDENT) return null
    val cleanId = session.identifier.trim()
    if (cleanId.isBlank()) return null
    return try {
      val keys = candidateLookupKeysForIdentifier(cleanId)
      if (keys.isEmpty()) return null
      val snapshots =
        coroutineScope {
          keys.map { key ->
            async {
              val ref = loginDirectoryCol(schoolId).document(key)
              runCatching { withTimeoutOrNull(4000L) { ref.get().await() } }.getOrNull()
                ?: runCatching { ref.get(Source.CACHE).await() }.getOrNull()
            }
          }.awaitAll()
        }
      val existingIds =
        (session.enrolledStudentIdsByClass.values.flatten() + session.actorId)
          .filter { it.isNotBlank() }
          .toSet()

      val matchedStubs = mutableListOf<StudentMember>()
      var baselineSalt = ""
      var baselineHash = ""

      val allEntries = snapshots.filterNotNull().flatMap { extractDirectoryEntries(it) }
      // Find matching salt/hash from already-enrolled student entry first
      val anchorEntry = allEntries.firstOrNull { it.role == UserRole.STUDENT.name && it.actorId in existingIds }
      if (anchorEntry != null) {
        baselineSalt = anchorEntry.passwordSalt
        baselineHash = anchorEntry.passwordHash
      }

      allEntries
        .filter { it.role == UserRole.STUDENT.name }
        .forEach { entry ->
          val sameCredentials =
            entry.actorId in existingIds ||
              (baselineHash.isNotBlank() &&
                entry.passwordSalt == baselineSalt &&
                entry.passwordHash == baselineHash)
          if (sameCredentials && entry.classId.isNotBlank()) {
            matchedStubs.add(
              StudentMember(
                id = entry.actorId,
                userId = schoolId,
                classId = entry.classId,
                className = entry.className,
                name = entry.displayName,
                email = if ('@' in entry.identifier) entry.identifier else "",
                phone = if ('@' !in entry.identifier) entry.identifier else "",
              )
            )
          }
        }

      if (matchedStubs.isEmpty()) return null
      val distinctStubs = matchedStubs.distinctBy { it.id }
      val refreshed = SchoolSession.fromStudentMatches(distinctStubs, schoolId = schoolId)
      if (refreshed != session) {
        ensureMemberAccess(schoolId, refreshed)
      }
      refreshed
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      null
    }
  }

  suspend fun syncLoginDirectory(schoolId: String) {
    if (schoolId.isBlank()) return
    try {
      requireUserId()
      val adminsSnap = runCatching { schoolDoc(schoolId).collection("admins").get().await() }.getOrNull()
      val studentsSnap = runCatching { schoolDoc(schoolId).collection("students").get().await() }.getOrNull()
      val admins =
        adminsSnap?.toObjects(SchoolAdmin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()
      val students =
        studentsSnap?.toObjects(StudentMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()

      val desiredByKey = linkedMapOf<String, MutableList<Map<String, Any>>>()

      admins.forEach { admin ->
        val entry =
          directoryEntryMap(
            role = UserRole.ADMIN.name,
            actorId = admin.id,
            displayName = admin.name,
            identifier = admin.email.ifBlank { admin.phone.ifBlank { admin.name } },
            classId = "",
            className = "",
            passwordSalt = admin.passwordSalt,
            passwordHash = admin.passwordHash,
            active = admin.active,
          )
        lookupKeysForActor(admin.name, admin.email, admin.phone).forEach { key ->
          desiredByKey.getOrPut(key) { mutableListOf() }.add(entry)
        }
      }

      students.forEach { stu ->
        val entry =
          directoryEntryMap(
            role = UserRole.STUDENT.name,
            actorId = stu.id,
            displayName = stu.name,
            identifier = stu.email.ifBlank { stu.phone.ifBlank { stu.name } },
            classId = stu.classId,
            className = stu.className,
            passwordSalt = stu.passwordSalt,
            passwordHash = stu.passwordHash,
            active = true,
          )
        lookupKeysForActor(stu.name, stu.email, stu.phone).forEach { key ->
          desiredByKey.getOrPut(key) { mutableListOf() }.add(entry)
        }
      }

      desiredByKey.entries.chunked(300).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { (key, entries) ->
          batch.set(
            loginDirectoryCol(schoolId).document(key),
            mapOf(
              "schoolId" to schoolId,
              "entries" to entries.distinctBy { it["actorId"] }.take(30),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
        runCatching { batch.commit().await() }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      // Best-effort index sync
    }
  }

  fun observeAdmins(schoolId: String): Flow<List<SchoolAdmin>> = flow {
    require(schoolId.isNotBlank()) { "School ID must not be blank" }
    val path = "schools/$schoolId/admins"
    val collectionRef = schoolDoc(schoolId).collection("admins")
    val cached = runCatching { collectionRef.get(Source.CACHE).await() }.getOrNull()
    if (cached != null && !cached.isEmpty) {
      emit(
        cached
          .toObjects(SchoolAdmin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
      )
    }
    emitAll(
      collectionRef
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(SchoolAdmin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          logFlowErrorIfSignedIn(error, OperationType.LIST, path)
          throw error
        }
    )
  }.flowOn(Dispatchers.IO)

  fun observeClasses(schoolId: String): Flow<List<SchoolClass>> = flow {
    require(schoolId.isNotBlank()) { "School ID must not be blank" }
    val path = "schools/$schoolId/classes"
    val collectionRef = schoolDoc(schoolId).collection("classes")
    val cached = runCatching { collectionRef.get(Source.CACHE).await() }.getOrNull()
    if (cached != null && !cached.isEmpty) {
      emit(sortClassesSnapshot(cached))
    }
    emitAll(
      collectionRef
        .snapshots()
        .map(::sortClassesSnapshot)
        .catch { error ->
          logFlowErrorIfSignedIn(error, OperationType.LIST, path)
          throw error
        }
    )
  }.flowOn(Dispatchers.IO)

  private fun sortClassesSnapshot(snapshot: QuerySnapshot): List<SchoolClass> {
    val entries =
      snapshot.documents.map { doc ->
        val rawCls =
          doc.toObject(SchoolClass::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: SchoolClass(id = doc.id)
        val cls = rawCls.normalizeDisplay()
        val committedCreatedAt =
          doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.PREVIOUS)
        if (committedCreatedAt == null && cls.id != SchoolClass.ALL_CLASSES_ID) {
          localCreationOrder.putIfAbsent(cls.id, localCreationSeq.incrementAndGet())
        }
        Triple(cls, committedCreatedAt, localCreationOrder[cls.id] ?: Long.MAX_VALUE)
      }

    return entries
      .sortedWith { (a, tsA, seqA), (b, tsB, seqB) ->
        val aIsAll = a.id == SchoolClass.ALL_CLASSES_ID
        val bIsAll = b.id == SchoolClass.ALL_CLASSES_ID
        if (aIsAll != bIsAll) {
          return@sortedWith if (aIsAll) -1 else 1
        }
        val orderCmp = a.sortOrder.compareTo(b.sortOrder)
        if (orderCmp != 0) return@sortedWith orderCmp
        when {
          tsA != null && tsB != null -> {
            val cmp = tsA.compareTo(tsB)
            if (cmp != 0) return@sortedWith cmp
          }
          tsA == null && tsB != null -> return@sortedWith 1
          tsA != null && tsB == null -> return@sortedWith -1
          else -> {
            val seqCmp = seqA.compareTo(seqB)
            if (seqCmp != 0) return@sortedWith seqCmp
          }
        }
        val nameCmp = SchoolClass.naturalCompare(a.name, b.name)
        if (nameCmp != 0) nameCmp else a.id.compareTo(b.id)
      }
      .map { it.first }
  }

  fun observeAllStudents(schoolId: String): Flow<List<StudentMember>> = flow {
    require(schoolId.isNotBlank()) { "School ID must not be blank" }
    val path = "schools/$schoolId/students"
    val collectionRef = schoolDoc(schoolId).collection("students")
    val cached = runCatching { collectionRef.get(Source.CACHE).await() }.getOrNull()
    if (cached != null && !cached.isEmpty) {
      emit(
        cached
          .toObjects(StudentMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .sortedBy { it.name.lowercase() }
      )
    }
    emitAll(
      collectionRef
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(StudentMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.name.lowercase() }
        }
        .catch { error ->
          logFlowErrorIfSignedIn(error, OperationType.LIST, path)
          throw error
        }
    )
  }.flowOn(Dispatchers.IO)

  fun observeStudentMembersByIds(schoolId: String, studentIds: List<String>): Flow<List<StudentMember>> {
    val cleanIds = studentIds.filter { it.isNotBlank() }.distinct()
    if (schoolId.isBlank() || cleanIds.isEmpty()) return flowOf(emptyList())
    val studentsRef = schoolDoc(schoolId).collection("students")
    val docFlows =
      cleanIds.map { id ->
        studentsRef
          .document(id)
          .snapshots()
          .map { snap ->
            if (snap.exists()) {
              snap.toObject(StudentMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
              null
            }
          }
          .catch { err ->
            val firestoreErr =
              generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
              emit(null)
            } else {
              logFlowErrorIfSignedIn(err, OperationType.GET, "schools/$schoolId/students/$id")
              throw err
            }
          }
      }
    return combine(docFlows) { results ->
      results.filterNotNull().sortedBy { it.name.lowercase() }
    }.flowOn(Dispatchers.IO)
  }

  fun observeMessages(schoolId: String, classId: String): Flow<List<ChatMessage>> = flow {
    require(schoolId.isNotBlank() && classId.isNotBlank()) { "School ID and Class ID required" }
    val path = "schools/$schoolId/classes/$classId/messages"
    val collectionRef = schoolDoc(schoolId).collection("classes").document(classId).collection("messages")
    val cached = runCatching { collectionRef.get(Source.CACHE).await() }.getOrNull()
    if (cached != null) {
      emit(
        cached
          .toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .sortedBy { it.createdAt ?: PENDING_MESSAGE_TIMESTAMP }
      )
    }
    emitAll(
      collectionRef
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.createdAt ?: PENDING_MESSAGE_TIMESTAMP }
        }
        .catch { error ->
          logFlowErrorIfSignedIn(error, OperationType.LIST, path)
          throw error
        }
    )
  }.flowOn(Dispatchers.IO)

  fun observePermissions(schoolId: String): Flow<SchoolPermissions> = flow {
    require(schoolId.isNotBlank()) { "School ID must not be blank" }
    val path = "schools/$schoolId/settings/${SchoolPermissions.PERMISSIONS_DOC_ID}"
    val docRef = permissionsDoc(schoolId)
    val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
    if (cached != null) {
      val cachedPerm =
        if (cached.exists()) {
          cached.toObject(SchoolPermissions::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: SchoolPermissions(userId = schoolId)
        } else {
          SchoolPermissions(userId = schoolId)
        }
      emit(cachedPerm)
    }
    emitAll(
      docRef
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(SchoolPermissions::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
              ?: SchoolPermissions(userId = schoolId)
          } else {
            SchoolPermissions(userId = schoolId)
          }
        }
        .catch { error ->
          logFlowErrorIfSignedIn(error, OperationType.GET, path)
          throw error
        }
    )
  }.flowOn(Dispatchers.IO)

  suspend fun ensureInitialPermissions(schoolId: String): Result<Unit> {
    if (schoolId.isBlank()) return Result.failure(IllegalArgumentException("School ID is required"))
    requireUserId()
    val permRef = permissionsDoc(schoolId)
    return try {
      val cached = runCatching { permRef.get(Source.CACHE).await() }.getOrNull()
      if (cached != null && cached.exists()) return Result.success(Unit)
      val existing = permRef.get().await()
      if (existing.exists()) return Result.success(Unit)
      awaitFastWrite(
        permRef.set(defaultPermissionsPayload(schoolId)),
        OperationType.CREATE,
        permRef.path,
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, permRef.path)
      Result.failure(e)
    }
  }

  private fun defaultPermissionsPayload(schoolId: String): Map<String, Any> =
    mapOf(
      "userId" to schoolId,
      "chatEnabled" to true,
      "superAdminMicEnabled" to true,
      "adminCanSendMessages" to true,
      "adminMicEnabled" to true,
      "adminMediaEnabled" to true,
      "adminCanManageStudents" to true,
      "studentsCanChat" to false,
      "studentsMicEnabled" to true,
      "studentsMediaEnabled" to true,
      "developerContact" to SchoolPermissions.DEFAULT_DEVELOPER_CONTACT,
      "chatDisabledReason" to "",
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  suspend fun updatePermissions(schoolId: String, permissions: SchoolPermissions): Result<Unit> {
    var docPath = "schools/$schoolId/settings/${SchoolPermissions.PERMISSIONS_DOC_ID}"
    return try {
      requireUserId()
      require(schoolId.isNotBlank()) { "School ID required" }
      val permRef = permissionsDoc(schoolId)
      docPath = permRef.path
      val devContact = permissions.developerContact.trim().ifBlank { SchoolPermissions.DEFAULT_DEVELOPER_CONTACT }.take(120)
      val reason = permissions.chatDisabledReason.trim().take(200)
      val updateFields =
        mapOf(
          "userId" to schoolId,
          "chatEnabled" to permissions.chatEnabled,
          "superAdminMicEnabled" to permissions.superAdminMicEnabled,
          "adminCanSendMessages" to permissions.adminCanSendMessages,
          "adminMicEnabled" to permissions.adminMicEnabled,
          "adminMediaEnabled" to permissions.adminMediaEnabled,
          "adminCanManageStudents" to permissions.adminCanManageStudents,
          "studentsCanChat" to permissions.studentsCanChat,
          "studentsMicEnabled" to permissions.studentsMicEnabled,
          "studentsMediaEnabled" to permissions.studentsMediaEnabled,
          "developerContact" to devContact,
          "chatDisabledReason" to reason,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      val createFields =
        updateFields + mapOf("createdAt" to FieldValue.serverTimestamp())

      val cacheExists =
        runCatching { permRef.get(Source.CACHE).await() }.getOrNull()?.exists() == true
      val serverExists =
        if (cacheExists) true
        else runCatching { withTimeoutOrNull(PERMISSION_WRITE_WAIT_MS) { permRef.get().await().exists() } }.getOrNull() == true

      if (serverExists) {
        val updateResult = awaitFastWrite(permRef.update(updateFields), OperationType.UPDATE, docPath, PERMISSION_WRITE_WAIT_MS)
        val err = updateResult.exceptionOrNull()
        val isNotFound =
          err is FirebaseFirestoreException && err.code == FirebaseFirestoreException.Code.NOT_FOUND
        if (isNotFound) {
          awaitFastWrite(permRef.set(createFields), OperationType.CREATE, docPath, PERMISSION_WRITE_WAIT_MS)
        } else {
          updateResult
        }
      } else {
        val createResult = awaitFastWrite(permRef.set(createFields), OperationType.CREATE, docPath, PERMISSION_WRITE_WAIT_MS)
        val err = createResult.exceptionOrNull()
        if (err is FirebaseFirestoreException &&
          (err.code == FirebaseFirestoreException.Code.ALREADY_EXISTS ||
            err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
        ) {
          awaitFastWrite(permRef.update(updateFields), OperationType.UPDATE, docPath, PERMISSION_WRITE_WAIT_MS)
        } else {
          createResult
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun ensureInitialClasses(schoolId: String): Result<Unit> {
    if (schoolId.isBlank()) return Result.failure(IllegalArgumentException("School ID is required"))
    requireUserId()
    val classesRef = schoolDoc(schoolId).collection("classes")
    return try {
      val cachedAll =
        runCatching { classesRef.document(SchoolClass.ALL_CLASSES_ID).get(Source.CACHE).await() }
          .getOrNull()
      val cachedAny = runCatching { classesRef.limit(1).get(Source.CACHE).await() }.getOrNull()
      val cachedNeedsRename =
        cachedAll != null &&
          cachedAll.exists() &&
          (cachedAll.getString("name").equals("All Classes", ignoreCase = true) ||
            cachedAll.getString("section").equals("School-wide", ignoreCase = true) ||
            cachedAll.getString("section").equals("School Wide", ignoreCase = true))
      if (cachedAll != null && cachedAll.exists() && !cachedNeedsRename && cachedAny != null && !cachedAny.isEmpty) {
        return Result.success(Unit)
      }

      val existingAll =
        withTimeoutOrNull(5000L) { classesRef.document(SchoolClass.ALL_CLASSES_ID).get().await() }
          ?: return Result.success(Unit)
      val existingAny =
        withTimeoutOrNull(5000L) { classesRef.limit(1).get().await() }
          ?: return Result.success(Unit)

      val batch = db.batch()
      var hasWrites = false

      if (!existingAll.exists()) {
        hasWrites = true
        batch.set(
          classesRef.document(SchoolClass.ALL_CLASSES_ID),
          mapOf(
            "userId" to schoolId,
            "name" to SchoolClass.ALL_CLASSES_DEFAULT_NAME,
            "section" to "",
            "description" to "School-wide circular for all students",
            "adminId" to "super_admin",
            "adminName" to "School Admin",
            "lastMessageText" to "Circular announcements appear here.",
            "lastMessageSender" to "School Chat",
            "studentCount" to 0L,
            "sortOrder" to 0L,
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      } else {
        val currentName = existingAll.getString("name").orEmpty()
        val currentSection = existingAll.getString("section").orEmpty()
        if (currentName.equals("All Classes", ignoreCase = true) ||
          currentSection.equals("School-wide", ignoreCase = true) ||
          currentSection.equals("School Wide", ignoreCase = true)
        ) {
          hasWrites = true
          val currentDesc = existingAll.getString("description").orEmpty()
          batch.update(
            classesRef.document(SchoolClass.ALL_CLASSES_ID),
            mapOf(
              "name" to SchoolClass.ALL_CLASSES_DEFAULT_NAME,
              "section" to "",
              "description" to currentDesc.ifBlank { "School-wide circular for all students" },
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
      }

      if (existingAny.isEmpty) {
        hasWrites = true
        val defaults =
          listOf(
            Triple("Class 1", "Section A", "First class group for announcements & study updates"),
            Triple("Class 2", "Section A", "Second class group for homework & updates"),
            Triple("Class 3", "Section A", "Third class group for school notices"),
          )
        defaults.forEachIndexed { idx, (name, section, desc) ->
          val docRef = classesRef.document("class_${idx + 1}")
          batch.set(
            docRef,
            mapOf(
              "userId" to schoolId,
              "name" to name,
              "section" to section,
              "description" to desc,
              "adminId" to "super_admin",
              "adminName" to "School Admin",
              "lastMessageText" to "Group created. Updates appear here.",
              "lastMessageSender" to "School Chat",
              "studentCount" to 0L,
              "sortOrder" to (idx + 1L),
              "lastMessageAt" to FieldValue.serverTimestamp(),
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
      }

      if (!hasWrites) return Result.success(Unit)
      awaitFastWrite(batch.commit(), OperationType.CREATE, "schools/$schoolId/classes")
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, "schools/$schoolId/classes")
      Result.failure(e)
    }
  }

  suspend fun authenticatePortal(
    identifier: String,
    password: String,
    preferredSchoolId: String? = null,
    cachedAdmins: List<SchoolAdmin> = emptyList(),
    cachedStudents: List<StudentMember> = emptyList(),
  ): Result<SchoolSession> {
    val cleanId = identifier.trim()
    val cleanPassword = password.trim()
    if (cleanId.isBlank() || cleanPassword.isBlank()) {
      return Result.failure(IllegalArgumentException("Please enter your login ID and password."))
    }
    val isEmail = '@' in cleanId
    val normalizedEmail = if (isEmail) cleanId.lowercase() else ""
    val normalizedPhone = PasswordHasher.normalizePhone(cleanId)

    return try {
      val uid = requireUserId()

      // 1. Super Admin Login (initializes or joins shared school workspace)
      if (isEmail && PasswordHasher.verifySuperAdmin(normalizedEmail, cleanPassword)) {
        val claimDigest = PasswordHasher.computeSuperAdminClaimDigest(cleanPassword)
        val schoolId = preferredSchoolId?.takeIf { it.isNotBlank() } ?: DEFAULT_SCHOOL_ID
        runCatching { ensureSuperAdminWorkspace(schoolId, claimDigest) }
        return Result.success(
          SchoolSession(
            role = UserRole.SUPER_ADMIN,
            actorId = "super_admin",
            displayName = "Super Admin",
            identifier = normalizedEmail,
            schoolId = schoolId,
          )
        )
      }

      // Resolve shared school ID for Admin / Student login
      val schoolId =
        preferredSchoolId?.takeIf { it.isNotBlank() }
          ?: resolveExistingSchoolId(uid)
          ?: DEFAULT_SCHOOL_ID

      val memberClaimDigest = PasswordHasher.computeMemberClaimDigest(cleanPassword)

      // 2. Check Zero-Trust Hashed Login Directory (works from ANY Google account / device)
      val candidateKeys = candidateLookupKeysForIdentifier(cleanId)
      val dirDocs =
        coroutineScope {
          candidateKeys.map { key ->
            async {
              val ref = loginDirectoryCol(schoolId).document(key)
              runCatching { withTimeoutOrNull(4000L) { ref.get().await() } }.getOrNull()
                ?: runCatching { ref.get(Source.CACHE).await() }.getOrNull()
            }
          }.awaitAll()
        }.filterNotNull()
      val dirEntries = dirDocs.flatMap { extractDirectoryEntries(it) }.distinctBy { it.actorId }

      // 2a. Match Student entries in directory first
      val matchingStudentEntries =
        dirEntries.filter { entry ->
          entry.role == UserRole.STUDENT.name &&
            PasswordHasher.verifyPassword(cleanPassword, entry.passwordSalt, entry.passwordHash)
        }
      if (matchingStudentEntries.isNotEmpty()) {
        val studentStubs =
          matchingStudentEntries.map { entry ->
            StudentMember(
              id = entry.actorId,
              userId = schoolId,
              classId = entry.classId,
              className = entry.className,
              name = entry.displayName,
              email = if ('@' in entry.identifier) entry.identifier else "",
              phone = if ('@' !in entry.identifier) entry.identifier else "",
            )
          }
        val session = SchoolSession.fromStudentMatches(studentStubs, schoolId = schoolId)
        runCatching { ensureMemberAccess(schoolId, session, memberClaimDigest) }
        return Result.success(session)
      }

      // 2b. Match Admin entries in directory
      val matchingAdminEntry =
        dirEntries.firstOrNull { entry ->
          entry.role == UserRole.ADMIN.name &&
            entry.active &&
            PasswordHasher.verifyPassword(cleanPassword, entry.passwordSalt, entry.passwordHash)
        }
      if (matchingAdminEntry != null) {
        val session =
          SchoolSession(
            role = UserRole.ADMIN,
            actorId = matchingAdminEntry.actorId,
            displayName = matchingAdminEntry.displayName,
            identifier = matchingAdminEntry.identifier.ifBlank { cleanId },
            schoolId = schoolId,
          )
        runCatching { ensureMemberAccess(schoolId, session, memberClaimDigest) }
        return Result.success(session)
      }

      // 3. Cached/Owner fallback (e.g. legacy same-owner device before login_directory sync)
      fun matchesStudent(stu: StudentMember): Boolean {
        val matchesIdentity =
          (isEmail && stu.email.isNotBlank() && stu.email.trim().equals(normalizedEmail, ignoreCase = true)) ||
            (normalizedPhone.length >= 5 && stu.phone.isNotBlank() && PasswordHasher.normalizePhone(stu.phone) == normalizedPhone) ||
            (stu.email.isNotBlank() && stu.email.trim().equals(cleanId, ignoreCase = true)) ||
            (stu.name.isNotBlank() && stu.name.trim().equals(cleanId, ignoreCase = true)) ||
            (stu.id.isNotBlank() && stu.id.trim().equals(cleanId, ignoreCase = true))
        return matchesIdentity && PasswordHasher.verifyPassword(cleanPassword, stu.passwordSalt, stu.passwordHash)
      }

      var studentMatches = cachedStudents.filter(::matchesStudent)
      if (studentMatches.isEmpty()) {
        val fetchedStudents =
          runCatching {
            withTimeoutOrNull(4000L) {
              schoolDoc(schoolId)
                .collection("students")
                .get()
                .await()
                .toObjects(StudentMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
          }.getOrNull()
            ?: runCatching {
              schoolDoc(schoolId)
                .collection("students")
                .get(Source.CACHE)
                .await()
                .toObjects(StudentMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrDefault(emptyList())
        studentMatches = fetchedStudents.filter(::matchesStudent)
      }

      if (studentMatches.isNotEmpty()) {
        val session = SchoolSession.fromStudentMatches(studentMatches, schoolId = schoolId)
        runCatching { ensureMemberAccess(schoolId, session, memberClaimDigest) }
        return Result.success(session)
      }

      fun matchesAdmin(admin: SchoolAdmin): Boolean {
        if (!admin.active) return false
        val matchesIdentity =
          (isEmail && admin.email.isNotBlank() && admin.email.trim().equals(normalizedEmail, ignoreCase = true)) ||
            (normalizedPhone.length >= 5 && admin.phone.isNotBlank() && PasswordHasher.normalizePhone(admin.phone) == normalizedPhone) ||
            (admin.email.isNotBlank() && admin.email.trim().equals(cleanId, ignoreCase = true)) ||
            (admin.name.isNotBlank() && admin.name.trim().equals(cleanId, ignoreCase = true)) ||
            (admin.id.isNotBlank() && admin.id.trim().equals(cleanId, ignoreCase = true))
        return matchesIdentity && PasswordHasher.verifyPassword(cleanPassword, admin.passwordSalt, admin.passwordHash)
      }

      var adminMatch = cachedAdmins.firstOrNull(::matchesAdmin)
      if (adminMatch == null) {
        val fetchedAdmins =
          runCatching {
            withTimeoutOrNull(4000L) {
              schoolDoc(schoolId)
                .collection("admins")
                .get()
                .await()
                .toObjects(SchoolAdmin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
          }.getOrNull()
            ?: runCatching {
              schoolDoc(schoolId)
                .collection("admins")
                .get(Source.CACHE)
                .await()
                .toObjects(SchoolAdmin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrDefault(emptyList())
        adminMatch = fetchedAdmins.firstOrNull(::matchesAdmin)
      }

      if (adminMatch != null) {
        val session =
          SchoolSession(
            role = UserRole.ADMIN,
            actorId = adminMatch.id,
            displayName = adminMatch.name,
            identifier =
              if (isEmail) {
                adminMatch.email.trim().lowercase()
              } else {
                adminMatch.phone.trim().ifBlank { adminMatch.name.trim() }
              },
            schoolId = schoolId,
          )
        runCatching { ensureMemberAccess(schoolId, session, memberClaimDigest) }
        return Result.success(session)
      }

      Result.failure(IllegalArgumentException("Invalid login ID or password. Please check your credentials."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, "schools/auth")
      Result.failure(e)
    }
  }

  suspend fun addAdmin(
    schoolId: String,
    name: String,
    email: String,
    phone: String,
    password: String,
  ): Result<Unit> {
    val cleanName = name.trim()
    val cleanEmail = email.trim().lowercase()
    val cleanPhone = PasswordHasher.normalizePhone(phone)
    if (schoolId.isBlank()) {
      return Result.failure(IllegalArgumentException("School workspace is not ready."))
    }
    if (cleanName.isBlank() || cleanName.length > 60) {
      return Result.failure(IllegalArgumentException("Admin name must be 1 to 60 characters."))
    }
    if (cleanEmail.length < 3 || '@' !in cleanEmail || '.' !in cleanEmail.substringAfter('@')) {
      return Result.failure(IllegalArgumentException("Provide a valid email address."))
    }
    if (password.length < 4) {
      return Result.failure(IllegalArgumentException("Password must be at least 4 characters."))
    }

    var docPath = "schools/$schoolId/admins"
    return try {
      requireUserId()
      val docRef = schoolDoc(schoolId).collection("admins").document()
      docPath = docRef.path
      val (salt, hash, claimDigest) =
        withContext(Dispatchers.Default) {
          val s = PasswordHasher.generateSalt()
          Triple(
            s,
            PasswordHasher.hashPassword(password, s),
            PasswordHasher.computeMemberClaimDigest(password),
          )
        }
      val lookupKeys = lookupKeysForActor(cleanName, cleanEmail, cleanPhone)
      val existingDirSnaps = fetchDirectoryDocs(schoolId, lookupKeys)

      val batch = db.batch()
      batch.set(
        docRef,
        mapOf(
          "userId" to schoolId,
          "name" to cleanName,
          "email" to cleanEmail.take(100),
          "phone" to cleanPhone.take(20),
          "passwordSalt" to salt,
          "passwordHash" to hash,
          "claimDigest" to claimDigest,
          "active" to true,
          "canSendMessages" to true,
          "canUseMic" to true,
          "canSendMedia" to true,
          "canManageStudents" to true,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      val entry =
        directoryEntryMap(
          role = UserRole.ADMIN.name,
          actorId = docRef.id,
          displayName = cleanName,
          identifier = cleanEmail.ifBlank { cleanPhone.ifBlank { cleanName } },
          classId = "",
          className = "",
          passwordSalt = salt,
          passwordHash = hash,
          active = true,
        )
      upsertDirectoryEntriesInBatch(batch, schoolId, docRef.id, entry, lookupKeys, existingDirSnaps)
      awaitFastWrite(batch.commit(), OperationType.CREATE, docPath)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun toggleAdminActive(
    schoolId: String,
    adminId: String,
    active: Boolean,
  ): Result<Unit> {
    var docPath = "schools/$schoolId/admins/$adminId"
    return try {
      requireUserId()
      require(schoolId.isNotBlank() && adminId.isNotBlank()) { "School ID and Admin ID required" }
      val docRef = schoolDoc(schoolId).collection("admins").document(adminId)
      docPath = docRef.path
      val snap = runCatching { docRef.get().await() }.getOrNull()
      val admin = snap?.toObject(SchoolAdmin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      if (admin == null) {
        awaitFastWrite(
          docRef.update(mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp())),
          OperationType.UPDATE,
          docPath,
        )
      } else {
        val lookupKeys = lookupKeysForActor(admin.name, admin.email, admin.phone)
        val existingDirSnaps = fetchDirectoryDocs(schoolId, lookupKeys)
        val batch = db.batch()
        batch.update(docRef, mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp()))
        val entry =
          directoryEntryMap(
            role = UserRole.ADMIN.name,
            actorId = adminId,
            displayName = admin.name,
            identifier = admin.email.ifBlank { admin.phone.ifBlank { admin.name } },
            classId = "",
            className = "",
            passwordSalt = admin.passwordSalt,
            passwordHash = admin.passwordHash,
            active = active,
          )
        upsertDirectoryEntriesInBatch(batch, schoolId, adminId, entry, lookupKeys, existingDirSnaps)
        awaitFastWrite(batch.commit(), OperationType.UPDATE, docPath)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateAdminPermissions(
    schoolId: String,
    adminId: String,
    canSendMessages: Boolean,
    canUseMic: Boolean,
    canSendMedia: Boolean,
    canManageStudents: Boolean,
  ): Result<Unit> {
    var docPath = "schools/$schoolId/admins/$adminId"
    return try {
      requireUserId()
      require(schoolId.isNotBlank() && adminId.isNotBlank()) { "School ID and Admin ID required" }
      val docRef = schoolDoc(schoolId).collection("admins").document(adminId)
      docPath = docRef.path
      val writeTask =
        docRef.update(
          mapOf(
            "canSendMessages" to canSendMessages,
            "canUseMic" to canUseMic,
            "canSendMedia" to canSendMedia,
            "canManageStudents" to canManageStudents,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
      awaitFastWrite(writeTask, OperationType.UPDATE, docPath, PERMISSION_WRITE_WAIT_MS)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteAdmin(schoolId: String, adminId: String): Result<Unit> {
    var docPath = "schools/$schoolId/admins/$adminId"
    return try {
      requireUserId()
      require(schoolId.isNotBlank() && adminId.isNotBlank()) { "School ID and Admin ID required" }
      val docRef = schoolDoc(schoolId).collection("admins").document(adminId)
      docPath = docRef.path
      val existingAdmin =
        runCatching { docRef.get().await() }.getOrNull()
          ?.toObject(SchoolAdmin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      if (existingAdmin == null) {
        awaitFastWrite(docRef.delete(), OperationType.DELETE, docPath)
      } else {
        val lookupKeys = lookupKeysForActor(existingAdmin.name, existingAdmin.email, existingAdmin.phone)
        val existingDirSnaps = fetchDirectoryDocs(schoolId, lookupKeys)
        val batch = db.batch()
        batch.delete(docRef)
        removeDirectoryEntriesInBatch(batch, schoolId, setOf(adminId), lookupKeys, existingDirSnaps)
        awaitFastWrite(batch.commit(), OperationType.DELETE, docPath)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun createClass(
    schoolId: String,
    name: String,
    section: String,
    description: String,
    adminId: String,
    adminName: String,
    sortOrder: Long = 1L,
  ): Result<String> {
    val cleanName = name.trim()
    val cleanSection = section.trim()
    val cleanDesc = description.trim()
    if (schoolId.isBlank()) {
      return Result.failure(IllegalArgumentException("School workspace is not ready."))
    }
    if (cleanName.isBlank() || cleanName.length > 60) {
      return Result.failure(IllegalArgumentException("Class name must be 1 to 60 characters."))
    }

    var docPath = "schools/$schoolId/classes"
    return try {
      requireUserId()
      val docRef = schoolDoc(schoolId).collection("classes").document()
      docPath = docRef.path
      localCreationOrder[docRef.id] = localCreationSeq.incrementAndGet()
      val writeTask =
        docRef.set(
          mapOf(
            "userId" to schoolId,
            "name" to cleanName,
            "section" to cleanSection.take(40),
            "description" to cleanDesc.take(200),
            "adminId" to adminId.ifBlank { "admin" }.take(128),
            "adminName" to adminName.ifBlank { "Admin" }.take(60),
            "lastMessageText" to "Class group created",
            "lastMessageSender" to adminName.ifBlank { "Admin" }.take(60),
            "studentCount" to 0L,
            "sortOrder" to sortOrder.coerceIn(1L, 1_000_000L),
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
      awaitFastWrite(writeTask, OperationType.CREATE, docPath).map { docRef.id }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateClassesOrder(
    schoolId: String,
    orderedRegularClasses: List<SchoolClass>,
  ): Result<Unit> {
    val classesToUpdate = orderedRegularClasses.filter { it.id != SchoolClass.ALL_CLASSES_ID && it.id.isNotBlank() }
    if (schoolId.isBlank() || classesToUpdate.isEmpty()) return Result.success(Unit)
    var docPath = "schools/$schoolId/classes"
    return try {
      requireUserId()
      val classesRef = schoolDoc(schoolId).collection("classes")
      docPath = classesRef.path
      val batch = db.batch()
      classesToUpdate.forEachIndexed { idx, cls ->
        batch.update(
          classesRef.document(cls.id),
          mapOf(
            "sortOrder" to (idx + 1L),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      awaitFastWrite(batch.commit(), OperationType.UPDATE, docPath)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteClass(
    schoolId: String,
    classId: String,
    knownStudents: List<StudentMember> = emptyList(),
  ): Result<Unit> {
    if (schoolId.isBlank()) {
      return Result.failure(IllegalArgumentException("School workspace is not ready."))
    }
    if (classId.isBlank() || classId == SchoolClass.ALL_CLASSES_ID) {
      return Result.failure(IllegalArgumentException("The default Circular group cannot be deleted."))
    }
    var docPath = "schools/$schoolId/classes/$classId"
    return try {
      requireUserId()
      val classRef = schoolDoc(schoolId).collection("classes").document(classId)
      val studentsRef = schoolDoc(schoolId).collection("students")
      val messagesRef = classRef.collection("messages")
      docPath = classRef.path

      val classStudents =
        knownStudents
          .filter { it.classId == classId }
          .ifEmpty {
            runCatching {
              studentsRef.whereEqualTo("classId", classId).get(Source.CACHE).await()
                .toObjects(StudentMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrDefault(emptyList())
          }
      val cachedMessageIds =
        runCatching { messagesRef.get(Source.CACHE).await().documents.map { it.id } }
          .getOrDefault(emptyList())

      val batch = db.batch()
      batch.delete(classRef)
      val maxPrimaryExtras = 400
      var extraCount = 0
      classStudents.forEach { stu ->
        if (extraCount < maxPrimaryExtras) {
          batch.delete(studentsRef.document(stu.id))
          extraCount++
        }
      }
      cachedMessageIds.forEach { msgId ->
        if (extraCount < maxPrimaryExtras) {
          batch.delete(messagesRef.document(msgId))
          extraCount++
        }
      }
      val res = awaitFastWrite(batch.commit(), OperationType.DELETE, docPath)
      if (res.isSuccess && classStudents.isNotEmpty()) {
        val removeIds = classStudents.map { it.id }.toSet()
        val lookupKeys =
          classStudents.flatMap { lookupKeysForActor(it.name, it.email, it.phone) }.distinct()
        if (lookupKeys.isNotEmpty()) {
          val snaps = fetchDirectoryDocs(schoolId, lookupKeys)
          val dirBatch = db.batch()
          removeDirectoryEntriesInBatch(dirBatch, schoolId, removeIds, lookupKeys, snaps)
          runCatching { dirBatch.commit().await() }
        }
      }
      res
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun cleanupOrphanedClassData(schoolId: String, classId: String) {
    if (schoolId.isBlank() || classId.isBlank() || classId == SchoolClass.ALL_CLASSES_ID) return
    if (auth.currentUser == null) return
    val classRef = schoolDoc(schoolId).collection("classes").document(classId)
    val studentsRef = schoolDoc(schoolId).collection("students")
    val messagesRef = classRef.collection("messages")

    try {
      val studentSnaps =
        runCatching { studentsRef.whereEqualTo("classId", classId).get().await() }.getOrNull()
      val studentDocs = studentSnaps?.documents.orEmpty()
      val deletedStudents =
        studentSnaps
          ?.toObjects(StudentMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .orEmpty()
      if (deletedStudents.isNotEmpty()) {
        val removeIds = deletedStudents.map { it.id }.toSet()
        val lookupKeys = deletedStudents.flatMap { lookupKeysForActor(it.name, it.email, it.phone) }.distinct()
        if (lookupKeys.isNotEmpty()) {
          val snaps = fetchDirectoryDocs(schoolId, lookupKeys)
          val dirBatch = db.batch()
          removeDirectoryEntriesInBatch(dirBatch, schoolId, removeIds, lookupKeys, snaps)
          runCatching { dirBatch.commit().await() }
        }
      }
      studentDocs.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { batch.delete(it.reference) }
        runCatching { batch.commit().await() }
      }

      val messageDocs =
        runCatching { messagesRef.get().await().documents }.getOrDefault(emptyList())
      messageDocs.forEach { msgDoc ->
        val chunkDocs =
          runCatching { msgDoc.reference.collection("chunks").get().await().documents }
            .getOrDefault(emptyList())
        chunkDocs.chunked(400).forEach { chunkBatchDocs ->
          val batch = db.batch()
          chunkBatchDocs.forEach { batch.delete(it.reference) }
          runCatching { batch.commit().await() }
        }
      }
      messageDocs.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { batch.delete(it.reference) }
        runCatching { batch.commit().await() }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      // Best-effort server cleanup
    }
  }

  suspend fun addStudentToClass(
    schoolId: String,
    classId: String,
    className: String,
    studentName: String,
    studentEmail: String,
    studentPassword: String,
    addedByAdminName: String,
    studentPhone: String = "",
  ): Result<Unit> {
    val cleanName = studentName.trim()
    val cleanEmail = studentEmail.trim().lowercase()
    val cleanPhone = PasswordHasher.normalizePhone(studentPhone)
    if (schoolId.isBlank() || classId.isBlank()) {
      return Result.failure(IllegalArgumentException("Invalid class selection."))
    }
    if (cleanName.isBlank() || cleanName.length > 60) {
      return Result.failure(IllegalArgumentException("Student name must be 1 to 60 characters."))
    }
    if (cleanEmail.isBlank() && cleanPhone.isBlank()) {
      return Result.failure(IllegalArgumentException("Provide an email address or phone number for the student."))
    }
    if (cleanEmail.isNotBlank() && (cleanEmail.length < 5 || cleanEmail.length > 100 || '@' !in cleanEmail || '.' !in cleanEmail.substringAfter('@'))) {
      return Result.failure(IllegalArgumentException("Enter a valid student email address."))
    }
    if (cleanPhone.isNotBlank() && cleanPhone.length < 5) {
      return Result.failure(IllegalArgumentException("Phone number must have at least 5 digits."))
    }
    if (studentPassword.length < 4) {
      return Result.failure(IllegalArgumentException("Password must be at least 4 characters."))
    }

    var docPath = "schools/$schoolId/students"
    return try {
      requireUserId()
      val studentsRef = schoolDoc(schoolId).collection("students")
      val classRef = schoolDoc(schoolId).collection("classes").document(classId)
      val studentRef = studentsRef.document()
      docPath = studentRef.path

      val (salt, hash, claimDigest) =
        withContext(Dispatchers.Default) {
          val s = PasswordHasher.generateSalt()
          Triple(
            s,
            PasswordHasher.hashPassword(studentPassword, s),
            PasswordHasher.computeMemberClaimDigest(studentPassword),
          )
        }

      val lookupKeys = lookupKeysForActor(cleanName, cleanEmail, cleanPhone)
      val existingDirSnaps = fetchDirectoryDocs(schoolId, lookupKeys)

      val batch = db.batch()
      batch.set(
        studentRef,
        mapOf(
          "userId" to schoolId,
          "classId" to classId,
          "className" to className.take(60),
          "name" to cleanName,
          "email" to cleanEmail,
          "phone" to cleanPhone.take(20),
          "passwordSalt" to salt,
          "passwordHash" to hash,
          "claimDigest" to claimDigest,
          "addedByAdminName" to addedByAdminName.ifBlank { "Admin" }.take(60),
          "canSendMessages" to true,
          "canSendVoice" to true,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.update(
        classRef,
        mapOf(
          "studentCount" to FieldValue.increment(1L),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      val entry =
        directoryEntryMap(
          role = UserRole.STUDENT.name,
          actorId = studentRef.id,
          displayName = cleanName,
          identifier = cleanEmail.ifBlank { cleanPhone.ifBlank { cleanName } },
          classId = classId,
          className = className.take(60),
          passwordSalt = salt,
          passwordHash = hash,
          active = true,
        )
      upsertDirectoryEntriesInBatch(batch, schoolId, studentRef.id, entry, lookupKeys, existingDirSnaps)
      awaitFastWrite(batch.commit(), OperationType.CREATE, docPath)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateStudent(
    schoolId: String,
    previousStudent: StudentMember,
    studentName: String,
    studentEmail: String,
    studentPhone: String,
    newPassword: String = "",
  ): Result<Unit> {
    val studentId = previousStudent.id
    if (schoolId.isBlank() || studentId.isBlank()) {
      return Result.failure(IllegalArgumentException("Invalid student record."))
    }
    val cleanName = studentName.trim()
    val cleanEmail = studentEmail.trim().lowercase()
    val cleanPhone = PasswordHasher.normalizePhone(studentPhone).take(20)
    if (cleanName.isBlank() || cleanName.length > 60) {
      return Result.failure(IllegalArgumentException("Student name must be 1 to 60 characters."))
    }
    if (cleanEmail.isBlank() && cleanPhone.isBlank()) {
      return Result.failure(IllegalArgumentException("Provide an email address or phone number for the student."))
    }
    if (cleanEmail.isNotBlank() && (cleanEmail.length < 5 || cleanEmail.length > 100 || '@' !in cleanEmail || '.' !in cleanEmail.substringAfter('@'))) {
      return Result.failure(IllegalArgumentException("Enter a valid student email address."))
    }
    if (cleanPhone.isNotBlank() && cleanPhone.length < 5) {
      return Result.failure(IllegalArgumentException("Phone number must have at least 5 digits."))
    }
    if (newPassword.isNotBlank() && newPassword.length < 4) {
      return Result.failure(IllegalArgumentException("New password must be at least 4 characters."))
    }

    var docPath = "schools/$schoolId/students/$studentId"
    return try {
      requireUserId()
      val studentRef = schoolDoc(schoolId).collection("students").document(studentId)
      docPath = studentRef.path

      val updates =
        mutableMapOf<String, Any>(
          "name" to cleanName,
          "email" to cleanEmail,
          "phone" to cleanPhone,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      var finalSalt = previousStudent.passwordSalt
      var finalHash = previousStudent.passwordHash
      if (newPassword.isNotBlank()) {
        val (salt, hash, claimDigest) =
          withContext(Dispatchers.Default) {
            val s = PasswordHasher.generateSalt()
            Triple(
              s,
              PasswordHasher.hashPassword(newPassword, s),
              PasswordHasher.computeMemberClaimDigest(newPassword),
            )
          }
        updates["passwordSalt"] = salt
        updates["passwordHash"] = hash
        updates["claimDigest"] = claimDigest
        finalSalt = salt
        finalHash = hash
      }

      val oldKeys = lookupKeysForActor(previousStudent.name, previousStudent.email, previousStudent.phone)
      val newKeys = lookupKeysForActor(cleanName, cleanEmail, cleanPhone)
      val allKeys = (oldKeys + newKeys).distinct()
      val existingDirSnaps = fetchDirectoryDocs(schoolId, allKeys)

      val batch = db.batch()
      batch.update(studentRef, updates)
      val removedKeys = oldKeys.filter { it !in newKeys }
      if (removedKeys.isNotEmpty()) {
        removeDirectoryEntriesInBatch(batch, schoolId, setOf(studentId), removedKeys, existingDirSnaps)
      }
      val entry =
        directoryEntryMap(
          role = UserRole.STUDENT.name,
          actorId = studentId,
          displayName = cleanName,
          identifier = cleanEmail.ifBlank { cleanPhone.ifBlank { cleanName } },
          classId = previousStudent.classId,
          className = previousStudent.className,
          passwordSalt = finalSalt,
          passwordHash = finalHash,
          active = true,
        )
      upsertDirectoryEntriesInBatch(batch, schoolId, studentId, entry, newKeys, existingDirSnaps)
      awaitFastWrite(batch.commit(), OperationType.UPDATE, docPath)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateStudentPermissions(
    schoolId: String,
    studentId: String,
    canSendMessages: Boolean,
    canSendVoice: Boolean,
  ): Result<Unit> {
    if (schoolId.isBlank() || studentId.isBlank()) {
      return Result.failure(IllegalArgumentException("Invalid student record."))
    }
    var docPath = "schools/$schoolId/students/$studentId"
    return try {
      requireUserId()
      val studentRef = schoolDoc(schoolId).collection("students").document(studentId)
      docPath = studentRef.path
      val writeTask =
        studentRef.update(
          mapOf(
            "canSendMessages" to canSendMessages,
            "canSendVoice" to canSendVoice,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
      awaitFastWrite(writeTask, OperationType.UPDATE, docPath, PERMISSION_WRITE_WAIT_MS)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun removeStudentFromClass(
    schoolId: String,
    student: StudentMember,
    knownStudentCount: Long? = null,
  ): Result<Unit> {
    var docPath = "schools/$schoolId/students/${student.id}"
    return try {
      requireUserId()
      require(schoolId.isNotBlank() && student.id.isNotBlank() && student.classId.isNotBlank())
      val studentRef = schoolDoc(schoolId).collection("students").document(student.id)
      val classRef = schoolDoc(schoolId).collection("classes").document(student.classId)
      docPath = studentRef.path

      val cachedCount =
        knownStudentCount
          ?: runCatching { classRef.get(Source.CACHE).await().getLong("studentCount") }.getOrNull()

      val lookupKeys = lookupKeysForActor(student.name, student.email, student.phone)
      val existingDirSnaps = fetchDirectoryDocs(schoolId, lookupKeys)

      val batch = db.batch()
      batch.delete(studentRef)
      val countValue: Any =
        if (cachedCount != null && cachedCount <= 0L) {
          0L
        } else {
          FieldValue.increment(-1L)
        }
      batch.update(
        classRef,
        mapOf(
          "studentCount" to countValue,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      removeDirectoryEntriesInBatch(batch, schoolId, setOf(student.id), lookupKeys, existingDirSnaps)
      awaitFastWrite(batch.commit(), OperationType.DELETE, docPath)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  private fun chunkDocId(index: Int): String =
    String.format(Locale.US, "chunk_%05d", index)

  suspend fun ensureVideoFile(
    context: Context,
    schoolId: String,
    message: ChatMessage,
    onProgress: (Float) -> Unit = {},
  ): Result<File> =
    withContext(Dispatchers.IO) {
      val appContext = context.applicationContext
      val cached = VideoMediaCodec.playbackCacheFile(appContext, message.id)
      if (cached.exists() && cached.length() > 0L) {
        onProgress(1f)
        return@withContext Result.success(cached)
      }

      if (message.videoBase64.isNotBlank()) {
        val written = VideoMediaCodec.writeVideoTempFile(appContext, message.id, message.videoBase64)
        return@withContext if (written != null) {
          onProgress(1f)
          Result.success(written)
        } else {
          Result.failure(IllegalStateException("Unable to decode video file."))
        }
      }

      if (schoolId.isBlank() || message.videoChunkCount <= 0 || message.classId.isBlank() || message.id.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("No video payload found in this message."))
      }

      var path = "schools/$schoolId/classes/${message.classId}/messages/${message.id}/chunks"
      val tempFile = File(cached.parentFile, "${cached.name}.downloading")
      try {
        requireUserId()
        val chunksRef =
          schoolDoc(schoolId)
            .collection("classes")
            .document(message.classId)
            .collection("messages")
            .document(message.id)
            .collection("chunks")
        path = chunksRef.path

        val total = message.videoChunkCount
        FileOutputStream(tempFile).use { fos ->
          var start = 0
          val windowSize = 6
          while (start < total) {
            val end = minOf(start + windowSize, total)
            val snapshots =
              coroutineScope {
                (start until end).map { idx ->
                  async {
                    chunksRef.document(chunkDocId(idx)).get().await()
                  }
                }.awaitAll()
              }
            snapshots.forEachIndexed { offset, snap ->
              if (!snap.exists()) {
                throw IllegalStateException("Video chunk ${start + offset} is missing.")
              }
              val chunkB64 =
                snap.getString("dataBase64")
                  ?: throw IllegalStateException("Video chunk ${start + offset} is empty.")
              val decoded = Base64.decode(chunkB64, Base64.DEFAULT)
              fos.write(decoded)
            }
            start = end
            onProgress((end.toFloat() / total.toFloat()).coerceIn(0f, 0.99f))
          }
          fos.flush()
        }

        if (!tempFile.exists() || tempFile.length() == 0L) {
          return@withContext Result.failure(IllegalStateException("Downloaded video was empty."))
        }
        if (cached.exists()) runCatching { cached.delete() }
        if (!tempFile.renameTo(cached)) {
          tempFile.copyTo(cached, overwrite = true)
          runCatching { tempFile.delete() }
        }
        onProgress(1f)
        Result.success(cached)
      } catch (e: CancellationException) {
        runCatching { tempFile.delete() }
        throw e
      } catch (e: Exception) {
        runCatching { tempFile.delete() }
        handleFirestoreError(e, OperationType.GET, path)
        Result.failure(e)
      }
    }

  suspend fun sendMessage(
    schoolId: String,
    classId: String,
    senderId: String,
    senderName: String,
    senderRole: UserRole,
    text: String,
    imageBase64: String = "",
    audioBase64: String = "",
    audioDurationMs: Long = 0L,
    videoBase64: String = "",
    videoThumbnailBase64: String = "",
    videoDurationMs: Long = 0L,
    videoFilePath: String = "",
    videoSizeBytes: Long = 0L,
    appContext: Context? = null,
    onVideoUploadProgress: (Float) -> Unit = {},
  ): Result<Unit> {
    val cleanText = text.trim()
    val cleanImage = imageBase64.trim()
    val cleanAudio = audioBase64.trim()
    val cleanAudioDuration = audioDurationMs.coerceIn(0L, 300_000L)
    var cleanVideo = videoBase64.trim()
    val cleanVideoThumb = videoThumbnailBase64.trim()
    val cleanVideoDuration = videoDurationMs.coerceIn(0L, VideoMediaCodec.MAX_VIDEO_DURATION_MS)
    val videoFile = videoFilePath.takeIf { it.isNotBlank() }?.let { File(it) }
    val hasVideoInput = cleanVideo.isNotBlank() || (videoFile != null && videoFile.exists() && videoFile.length() > 0L)

    if (schoolId.isBlank() ||
      classId.isBlank() ||
      (cleanText.isBlank() && cleanImage.isBlank() && cleanAudio.isBlank() && !hasVideoInput)
    ) {
      return Result.failure(
        IllegalArgumentException("Enter a message, attach a photo or video, or record a voice note.")
      )
    }
    if (cleanText.length > 2000) {
      return Result.failure(IllegalArgumentException("Message must be under 2000 characters."))
    }
    if (cleanImage.length > 350_000) {
      return Result.failure(IllegalArgumentException("Image is too large."))
    }
    if (cleanAudio.length > VoiceAudioCodec.MAX_AUDIO_BASE64_LENGTH) {
      return Result.failure(IllegalArgumentException("Voice message is too long."))
    }
    if (cleanVideo.length > 620_000) {
      return Result.failure(IllegalArgumentException("Inline video is too large."))
    }
    if (cleanVideoThumb.length > 120_000) {
      return Result.failure(IllegalArgumentException("Video thumbnail is too large."))
    }
    if (videoFile != null && videoFile.length() > VideoMediaCodec.MAX_VIDEO_FILE_BYTES) {
      return Result.failure(
        IllegalArgumentException(
          "Unable to send this video. Please try a shorter or smaller video."
        )
      )
    }

    var docPath = "schools/$schoolId/classes/$classId/messages"
    val createdChunkRefs = mutableListOf<DocumentReference>()
    return try {
      val uid = requireUserId()
      val classRef = schoolDoc(schoolId).collection("classes").document(classId)
      val msgRef = classRef.collection("messages").document()
      docPath = msgRef.path

      var resolvedVideoSize = videoSizeBytes.coerceAtLeast(0L)
      var resolvedChunkCount = 0
      var resolvedStorageMode = if (cleanVideo.isNotBlank()) "inline" else ""

      if (videoFile != null && videoFile.exists() && videoFile.length() > 0L) {
        val fileLen = videoFile.length()
        resolvedVideoSize = fileLen

        if (fileLen <= VideoMediaCodec.INLINE_VIDEO_MAX_BYTES) {
          val inlineBytes = withContext(Dispatchers.IO) { videoFile.readBytes() }
          cleanVideo = Base64.encodeToString(inlineBytes, Base64.NO_WRAP)
          resolvedStorageMode = "inline"
          onVideoUploadProgress(1f)
        } else {
          val totalChunks =
            ((fileLen + VideoMediaCodec.VIDEO_CHUNK_RAW_BYTES - 1L) /
              VideoMediaCodec.VIDEO_CHUNK_RAW_BYTES).toInt()
          if (totalChunks > VideoMediaCodec.MAX_VIDEO_CHUNKS) {
            return Result.failure(
              IllegalArgumentException("Unable to send this video. Please try a shorter or smaller video.")
            )
          }
          resolvedChunkCount = totalChunks
          resolvedStorageMode = "chunked"
          onVideoUploadProgress(0.02f)

          val chunksRef = msgRef.collection("chunks")
          val chunksPerBatch = 2

          withContext(Dispatchers.IO) {
            FileInputStream(videoFile).use { fis ->
              val buffer = ByteArray(VideoMediaCodec.VIDEO_CHUNK_RAW_BYTES)
              var chunkIndex = 0
              var batch = db.batch()
              var opsInBatch = 0
              while (true) {
                var offset = 0
                while (offset < buffer.size) {
                  val read = fis.read(buffer, offset, buffer.size - offset)
                  if (read == -1) break
                  offset += read
                }
                if (offset <= 0) break

                val chunkBytes = if (offset == buffer.size) buffer else buffer.copyOf(offset)
                val chunkB64 = Base64.encodeToString(chunkBytes, Base64.NO_WRAP)
                val chunkDoc = chunksRef.document(chunkDocId(chunkIndex))
                createdChunkRefs.add(chunkDoc)
                batch.set(
                  chunkDoc,
                  mapOf(
                    "userId" to schoolId,
                    "classId" to classId,
                    "messageId" to msgRef.id,
                    "chunkIndex" to chunkIndex,
                    "dataBase64" to chunkB64,
                    "sizeBytes" to offset,
                    "createdAt" to FieldValue.serverTimestamp(),
                  ),
                )
                chunkIndex++
                opsInBatch++
                if (opsInBatch >= chunksPerBatch) {
                  batch.commit().await()
                  onVideoUploadProgress(
                    (chunkIndex.toFloat() / totalChunks.toFloat()).coerceIn(0.02f, 0.98f)
                  )
                  batch = db.batch()
                  opsInBatch = 0
                }
              }
              if (opsInBatch > 0) {
                batch.commit().await()
                onVideoUploadProgress(0.99f)
              }
            }
          }
        }

        if (appContext != null) {
          VideoMediaCodec.cacheFileForPlayback(appContext, msgRef.id, videoFile)
        }
      }

      val hasFinalVideo = cleanVideo.isNotBlank() || resolvedChunkCount > 0
      val sizeLabel =
        if (resolvedVideoSize > 0L) " • ${VideoMediaCodec.formatFileSize(resolvedVideoSize)}" else ""
      val previewText =
        when {
          hasFinalVideo && cleanText.isNotBlank() ->
            "🎥 Video (${VideoMediaCodec.formatDuration(cleanVideoDuration)}$sizeLabel): ${cleanText.take(450)}"
          hasFinalVideo ->
            "🎥 Video (${VideoMediaCodec.formatDuration(cleanVideoDuration)}$sizeLabel)"
          cleanAudio.isNotBlank() ->
            "🎤 Voice message (${VoiceAudioCodec.formatDuration(cleanAudioDuration)})"
          cleanImage.isNotBlank() && cleanText.isNotBlank() -> "Photo: ${cleanText.take(490)}"
          cleanImage.isNotBlank() -> "Photo"
          else -> cleanText.take(500)
        }

      val payload =
        mutableMapOf<String, Any>(
          "userId" to schoolId,
          "classId" to classId,
          "senderId" to senderId.ifBlank { uid }.take(128),
          "senderName" to senderName.ifBlank { "Admin" }.take(60),
          "senderRole" to senderRole.name,
          "text" to cleanText,
          "imageBase64" to cleanImage,
          "seenByStudentIds" to emptyList<String>(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      if (cleanAudio.isNotBlank()) {
        payload["audioBase64"] = cleanAudio
        payload["audioDurationMs"] = cleanAudioDuration
      }
      if (hasFinalVideo) {
        if (cleanVideo.isNotBlank()) {
          payload["videoBase64"] = cleanVideo
        }
        if (cleanVideoThumb.isNotBlank()) {
          payload["videoThumbnailBase64"] = cleanVideoThumb
        }
        payload["videoDurationMs"] = cleanVideoDuration
        if (resolvedVideoSize > 0L) {
          payload["videoSizeBytes"] = resolvedVideoSize
        }
        if (resolvedChunkCount > 0) {
          payload["videoChunkCount"] = resolvedChunkCount
        }
        if (resolvedStorageMode.isNotBlank()) {
          payload["videoStorageMode"] = resolvedStorageMode
        }
      }

      val batch = db.batch()
      batch.set(msgRef, payload)
      batch.update(
        classRef,
        mapOf(
          "lastMessageText" to previewText,
          "lastMessageSender" to senderName.ifBlank { "Admin" }.take(60),
          "lastMessageAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      val waitWindow =
        if (resolvedChunkCount > 0 || cleanImage.isNotBlank() || cleanAudio.isNotBlank()) {
          MEDIA_WRITE_WAIT_MS
        } else {
          MESSAGE_WRITE_WAIT_MS
        }
      val writeResult = awaitFastWrite(batch.commit(), OperationType.CREATE, docPath, waitWindow)
      if (writeResult.isSuccess && hasFinalVideo) {
        onVideoUploadProgress(1f)
      }
      writeResult
    } catch (e: CancellationException) {
      createdChunkRefs.chunked(400).forEach { refs ->
        runCatching {
          val cleanup = db.batch()
          refs.forEach { cleanup.delete(it) }
          cleanup.commit()
        }
      }
      throw e
    } catch (e: Exception) {
      createdChunkRefs.chunked(400).forEach { refs ->
        runCatching {
          val cleanup = db.batch()
          refs.forEach { cleanup.delete(it) }
          cleanup.commit()
        }
      }
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteMessage(
    schoolId: String,
    classId: String,
    messageId: String,
    deletedWasLatest: Boolean,
    newLatestMessage: ChatMessage?,
  ): Result<Unit> {
    if (schoolId.isBlank() || classId.isBlank() || messageId.isBlank()) {
      return Result.failure(IllegalArgumentException("Invalid message selection."))
    }
    var docPath = "schools/$schoolId/classes/$classId/messages/$messageId"
    return try {
      requireUserId()
      val classRef = schoolDoc(schoolId).collection("classes").document(classId)
      val msgRef = classRef.collection("messages").document(messageId)
      docPath = msgRef.path

      val chunkDocs =
        runCatching { msgRef.collection("chunks").get().await().documents }
          .getOrDefault(emptyList())
      chunkDocs.chunked(400).forEach { chunkGroup ->
        val chunkBatch = db.batch()
        chunkGroup.forEach { chunkBatch.delete(it.reference) }
        runCatching { chunkBatch.commit().await() }
      }

      val batch = db.batch()
      batch.delete(msgRef)
      if (deletedWasLatest) {
        val nextPreview =
          when {
            newLatestMessage == null -> "No messages yet"
            newLatestMessage.hasVideoMedia() && newLatestMessage.text.isNotBlank() ->
              "🎥 Video (${VideoMediaCodec.formatDuration(newLatestMessage.videoDurationMs)}): ${newLatestMessage.text.take(470)}"
            newLatestMessage.hasVideoMedia() ->
              "🎥 Video (${VideoMediaCodec.formatDuration(newLatestMessage.videoDurationMs)})"
            newLatestMessage.audioBase64.isNotBlank() ->
              "🎤 Voice message (${VoiceAudioCodec.formatDuration(newLatestMessage.audioDurationMs)})"
            newLatestMessage.imageBase64.isNotBlank() && newLatestMessage.text.isNotBlank() ->
              "Photo: ${newLatestMessage.text.take(490)}"
            newLatestMessage.imageBase64.isNotBlank() -> "Photo"
            else -> newLatestMessage.text.take(500)
          }
        val nextSender =
          newLatestMessage?.senderName?.ifBlank { "Admin" }?.take(60) ?: "School Chat"
        batch.update(
          classRef,
          mapOf(
            "lastMessageText" to nextPreview,
            "lastMessageSender" to nextSender,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      awaitFastWrite(batch.commit(), OperationType.DELETE, docPath)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun markMessagesSeen(
    schoolId: String,
    classId: String,
    messageIds: List<String>,
    studentIds: List<String>,
  ): Result<Unit> {
    val cleanStudentIds = studentIds.filter { it.isNotBlank() }.distinct()
    if (schoolId.isBlank() || classId.isBlank() || cleanStudentIds.isEmpty() || messageIds.isEmpty()) {
      return Result.success(Unit)
    }
    var docPath = "schools/$schoolId/classes/$classId/messages"
    return try {
      requireUserId()
      val msgsRef = schoolDoc(schoolId).collection("classes").document(classId).collection("messages")
      val studentIdArray = cleanStudentIds.toTypedArray()
      messageIds.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { msgId ->
          val ref = msgsRef.document(msgId)
          docPath = ref.path
          batch.update(
            ref,
            mapOf(
              "seenByStudentIds" to FieldValue.arrayUnion(*studentIdArray),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
        }
        batch.commit().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  private fun lookupKeysForActor(name: String, email: String, phone: String): List<String> {
    val keys = linkedSetOf<String>()
    val cleanEmail = email.trim().lowercase()
    if (cleanEmail.isNotBlank()) {
      keys.add(PasswordHasher.computeLookupKey("email", cleanEmail))
    }
    val cleanPhone = PasswordHasher.normalizePhone(phone)
    if (cleanPhone.length >= 5) {
      keys.add(PasswordHasher.computeLookupKey("phone", cleanPhone))
    }
    val cleanName = name.trim().lowercase()
    if (cleanName.isNotBlank()) {
      keys.add(PasswordHasher.computeLookupKey("name", cleanName))
    }
    return keys.toList()
  }

  private fun candidateLookupKeysForIdentifier(rawIdentifier: String): List<String> {
    val clean = rawIdentifier.trim()
    if (clean.isBlank()) return emptyList()
    val keys = linkedSetOf<String>()
    if ('@' in clean) {
      keys.add(PasswordHasher.computeLookupKey("email", clean.lowercase()))
    } else {
      val normPhone = PasswordHasher.normalizePhone(clean)
      if (normPhone.length >= 5) {
        keys.add(PasswordHasher.computeLookupKey("phone", normPhone))
      }
      keys.add(PasswordHasher.computeLookupKey("name", clean.lowercase()))
      keys.add(PasswordHasher.computeLookupKey("email", clean.lowercase()))
    }
    return keys.toList()
  }

  private suspend fun fetchDirectoryDocs(
    schoolId: String,
    keys: List<String>,
  ): Map<String, DocumentSnapshot?> {
    if (keys.isEmpty()) return emptyMap()
    return coroutineScope {
      keys.map { key ->
        key to async {
          runCatching { loginDirectoryCol(schoolId).document(key).get().await() }.getOrNull()
        }
      }.associate { (k, deferred) -> k to deferred.await() }
    }
  }

  private fun directoryEntryMap(
    role: String,
    actorId: String,
    displayName: String,
    identifier: String,
    classId: String,
    className: String,
    passwordSalt: String,
    passwordHash: String,
    active: Boolean,
  ): Map<String, Any> =
    mapOf(
      "role" to role,
      "actorId" to actorId,
      "displayName" to displayName.take(60),
      "identifier" to identifier.take(100),
      "classId" to classId.take(128),
      "className" to className.take(60),
      "passwordSalt" to passwordSalt,
      "passwordHash" to passwordHash,
      "active" to active,
    )

  private data class DirectoryEntry(
    val role: String,
    val actorId: String,
    val displayName: String,
    val identifier: String,
    val classId: String,
    val className: String,
    val passwordSalt: String,
    val passwordHash: String,
    val active: Boolean,
  )

  private fun extractDirectoryEntries(snap: DocumentSnapshot): List<DirectoryEntry> {
    if (!snap.exists()) return emptyList()
    val rawList = snap.get("entries") as? List<*> ?: return emptyList()
    return rawList.mapNotNull { item ->
      val m = item as? Map<*, *> ?: return@mapNotNull null
      val role = m["role"] as? String ?: return@mapNotNull null
      val actorId = m["actorId"] as? String ?: return@mapNotNull null
      val passwordSalt = m["passwordSalt"] as? String ?: ""
      val passwordHash = m["passwordHash"] as? String ?: ""
      DirectoryEntry(
        role = role,
        actorId = actorId,
        displayName = (m["displayName"] as? String).orEmpty(),
        identifier = (m["identifier"] as? String).orEmpty(),
        classId = (m["classId"] as? String).orEmpty(),
        className = (m["className"] as? String).orEmpty(),
        passwordSalt = passwordSalt,
        passwordHash = passwordHash,
        active = (m["active"] as? Boolean) ?: true,
      )
    }
  }

  private fun directoryEntryToMap(entry: DirectoryEntry): Map<String, Any> =
    directoryEntryMap(
      role = entry.role,
      actorId = entry.actorId,
      displayName = entry.displayName,
      identifier = entry.identifier,
      classId = entry.classId,
      className = entry.className,
      passwordSalt = entry.passwordSalt,
      passwordHash = entry.passwordHash,
      active = entry.active,
    )

  private fun upsertDirectoryEntriesInBatch(
    batch: WriteBatch,
    schoolId: String,
    actorId: String,
    newEntry: Map<String, Any>,
    keys: List<String>,
    existingDocs: Map<String, DocumentSnapshot?>,
  ) {
    keys.forEach { key ->
      val existingList =
        existingDocs[key]
          ?.let(::extractDirectoryEntries)
          ?.filter { it.actorId != actorId }
          ?.map(::directoryEntryToMap)
          .orEmpty()
      val merged = (existingList + newEntry).takeLast(30)
      batch.set(
        loginDirectoryCol(schoolId).document(key),
        mapOf(
          "schoolId" to schoolId,
          "entries" to merged,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
    }
  }

  private fun removeDirectoryEntriesInBatch(
    batch: WriteBatch,
    schoolId: String,
    actorIdsToRemove: Set<String>,
    keys: List<String>,
    existingDocs: Map<String, DocumentSnapshot?>,
  ) {
    keys.forEach { key ->
      val snap = existingDocs[key] ?: return@forEach
      if (!snap.exists()) return@forEach
      val remaining =
        extractDirectoryEntries(snap)
          .filter { it.actorId !in actorIdsToRemove }
          .map(::directoryEntryToMap)
      val docRef = loginDirectoryCol(schoolId).document(key)
      if (remaining.isEmpty()) {
        batch.delete(docRef)
      } else {
        batch.set(
          docRef,
          mapOf(
            "schoolId" to schoolId,
            "entries" to remaining,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
    }
  }

  private suspend fun awaitFastWrite(
    task: Task<Void>,
    operationType: OperationType,
    docPath: String,
    waitMs: Long = FAST_WRITE_WAIT_MS,
  ): Result<Unit> {
    val handled = AtomicBoolean(false)
    task.addOnFailureListener { e ->
      if (handled.compareAndSet(false, true)) {
        handleFirestoreError(e, operationType, docPath)
        _asyncWriteErrors.tryEmit(e.localizedMessage ?: "Sync failed. Please check your connection.")
      }
    }
    return try {
      val completed =
        withTimeoutOrNull(waitMs) {
          task.await()
          true
        }
      if (completed == true) {
        handled.set(true)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (handled.compareAndSet(false, true)) {
        handleFirestoreError(e, operationType, docPath)
      }
      Result.failure(e)
    }
  }

  private fun logFlowErrorIfSignedIn(
    error: Throwable,
    operationType: OperationType,
    path: String,
  ) {
    val firestoreError =
      generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    val exceptionToLog = firestoreError ?: (error as? Exception)
    if (exceptionToLog != null && auth.currentUser != null) {
      handleFirestoreError(exceptionToLog, operationType, path)
    }
  }

  private companion object {
    const val DEFAULT_REGISTRY_ID = "default"
    const val DEFAULT_SCHOOL_ID = "primary_school"
    const val SUPER_ADMIN_CLAIM_DOC_ID = "super_admin_claim"
    const val FAST_WRITE_WAIT_MS = 2500L
    const val PERMISSION_WRITE_WAIT_MS = 6000L
    const val MESSAGE_WRITE_WAIT_MS = 12_000L
    const val MEDIA_WRITE_WAIT_MS = 15_000L
    val PENDING_MESSAGE_TIMESTAMP = Timestamp(253_402_300_799L, 0)
  }
}
