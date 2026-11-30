package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.SchoolSession
import com.example.data.model.UserRole
import kotlinx.coroutines.flow.first

private val Context.portalSessionDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "school_chat_session"
)

object PortalSessionCodec {
  const val MAX_NOTIFIED_IDS = 250

  fun encodeSession(session: SchoolSession): String {
    val classesPart = session.enrolledClassIds.joinToString(",") { escape(it) }
    val idsPart = encodeMap(session.enrolledStudentIdsByClass)
    val namesPart = encodeMap(session.enrolledStudentNamesByClass)
    return listOf(
      "v2",
      escape(session.role.name),
      escape(session.actorId),
      escape(session.displayName),
      escape(session.identifier),
      classesPart,
      idsPart,
      namesPart,
      escape(session.schoolId),
    ).joinToString("\n")
  }

  fun decodeSession(raw: String): SchoolSession? {
    if (raw.isBlank()) return null
    val lines = raw.split('\n')
    val version = lines.firstOrNull() ?: return null
    if ((version != "v1" && version != "v2") || lines.size < 8) return null
    val roleName = unescape(lines[1])
    val role = UserRole.entries.firstOrNull { it.name == roleName } ?: return null
    val actorId = unescape(lines[2])
    if (actorId.isBlank()) return null
    val displayName = unescape(lines[3])
    val identifier = unescape(lines[4])
    val enrolledClasses =
      if (lines[5].isEmpty()) {
        emptySet()
      } else {
        lines[5].split(',').map(::unescape).filter { it.isNotBlank() }.toSet()
      }
    val idsByClass = decodeMap(lines[6])
    val namesByClass = decodeMap(lines[7])
    val schoolId = if (version == "v2" && lines.size >= 9) unescape(lines[8]) else ""
    return SchoolSession(
      role = role,
      actorId = actorId,
      displayName = displayName,
      identifier = identifier,
      enrolledClassIds = enrolledClasses,
      enrolledStudentIdsByClass = idsByClass,
      enrolledStudentNamesByClass = namesByClass,
      schoolId = schoolId,
    )
  }

  fun encodeIdList(ids: List<String>, maxCount: Int = MAX_NOTIFIED_IDS): String =
    ids.filter { it.isNotBlank() }.distinct().takeLast(maxCount).joinToString(",") { escape(it) }

  fun decodeIdList(raw: String): List<String> =
    if (raw.isBlank()) {
      emptyList()
    } else {
      raw.split(',').map(::unescape).filter { it.isNotBlank() }
    }

  fun encodeLongMap(map: Map<String, Long>): String =
    map.entries
      .filter { (k, v) -> k.isNotBlank() && v > 0L }
      .joinToString("|") { (k, v) -> "${escape(k)}=$v" }

  fun decodeLongMap(raw: String): Map<String, Long> {
    if (raw.isBlank()) return emptyMap()
    val result = mutableMapOf<String, Long>()
    raw.split('|').forEach { entry ->
      val eqIdx = entry.indexOf('=')
      if (eqIdx > 0) {
        val key = unescape(entry.substring(0, eqIdx))
        val value = entry.substring(eqIdx + 1).toLongOrNull()
        if (key.isNotBlank() && value != null && value > 0L) {
          result[key] = value
        }
      }
    }
    return result
  }

  private fun encodeMap(map: Map<String, List<String>>): String =
    map.entries.joinToString("|") { (key, values) ->
      val encodedVals = values.joinToString(",") { escape(it) }
      "${escape(key)}=$encodedVals"
    }

  private fun decodeMap(raw: String): Map<String, List<String>> {
    if (raw.isEmpty()) return emptyMap()
    val result = mutableMapOf<String, List<String>>()
    raw.split('|').forEach { entry ->
      val eqIdx = entry.indexOf('=')
      if (eqIdx >= 0) {
        val key = unescape(entry.substring(0, eqIdx))
        val valPart = entry.substring(eqIdx + 1)
        val values =
          if (valPart.isEmpty()) {
            emptyList()
          } else {
            valPart.split(',').map(::unescape).filter { it.isNotBlank() }
          }
        if (key.isNotBlank()) {
          result[key] = values
        }
      }
    }
    return result
  }

  private fun escape(value: String): String = buildString(value.length) {
    for (ch in value) {
      when (ch) {
        '\\' -> append("\\\\")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        '|' -> append("\\p")
        ',' -> append("\\c")
        '=' -> append("\\e")
        else -> append(ch)
      }
    }
  }

  private fun unescape(value: String): String = buildString(value.length) {
    var i = 0
    while (i < value.length) {
      val ch = value[i]
      if (ch == '\\' && i + 1 < value.length) {
        when (value[i + 1]) {
          '\\' -> append('\\')
          'n' -> append('\n')
          'r' -> append('\r')
          'p' -> append('|')
          'c' -> append(',')
          'e' -> append('=')
          else -> append(value[i + 1])
        }
        i += 2
      } else {
        append(ch)
        i++
      }
    }
  }
}

class PortalSessionStore(context: Context) {
  private val appContext = context.applicationContext
  private val dataStore = appContext.portalSessionDataStore

  private fun sessionKey(uid: String) = stringPreferencesKey("session_$uid")
  private fun baselineKey(uid: String) = longPreferencesKey("notif_baseline_$uid")
  private fun notifiedIdsKey(uid: String) = stringPreferencesKey("notified_ids_$uid")
  private fun readCursorsKey(uid: String) = stringPreferencesKey("read_cursors_$uid")
  private fun readMsgIdsKey(uid: String) = stringPreferencesKey("read_msg_ids_$uid")

  data class RestoredLocalSnapshot(
    val session: SchoolSession?,
    val baselineMs: Long,
    val notifiedIds: List<String>,
    val readCursors: Map<String, Long>,
    val readMessageIds: Set<String>,
  )

  suspend fun loadSnapshot(
    uid: String,
    defaultBaselineMs: Long,
  ): RestoredLocalSnapshot {
    if (uid.isBlank()) {
      return RestoredLocalSnapshot(
        session = null,
        baselineMs = defaultBaselineMs,
        notifiedIds = emptyList(),
        readCursors = emptyMap(),
        readMessageIds = emptySet(),
      )
    }
    val prefs = runCatching { dataStore.data.first() }.getOrNull()
    val rawSession = prefs?.get(sessionKey(uid))
    val session = rawSession?.let { PortalSessionCodec.decodeSession(it) }
    val existingBaseline = prefs?.get(baselineKey(uid))
    val baselineMs =
      if (existingBaseline != null && existingBaseline > 0L) {
        existingBaseline
      } else {
        defaultBaselineMs
      }
    val notifiedIds =
      PortalSessionCodec.decodeIdList(prefs?.get(notifiedIdsKey(uid)).orEmpty())
    val readCursors =
      PortalSessionCodec.decodeLongMap(prefs?.get(readCursorsKey(uid)).orEmpty())
    val readIds =
      PortalSessionCodec.decodeIdList(prefs?.get(readMsgIdsKey(uid)).orEmpty()).toSet()
    return RestoredLocalSnapshot(
      session = session,
      baselineMs = baselineMs,
      notifiedIds = notifiedIds,
      readCursors = readCursors,
      readMessageIds = readIds,
    )
  }

  suspend fun loadSession(uid: String): SchoolSession? {
    if (uid.isBlank()) return null
    val prefs = runCatching { dataStore.data.first() }.getOrNull() ?: return null
    val raw = prefs[sessionKey(uid)] ?: return null
    return PortalSessionCodec.decodeSession(raw)
  }

  suspend fun saveSession(uid: String, session: SchoolSession) {
    if (uid.isBlank()) return
    val encoded = PortalSessionCodec.encodeSession(session)
    dataStore.edit { prefs ->
      prefs[sessionKey(uid)] = encoded
    }
  }

  suspend fun clearSession(uid: String) {
    if (uid.isBlank()) return
    dataStore.edit { prefs ->
      prefs.remove(sessionKey(uid))
      prefs.remove(baselineKey(uid))
      prefs.remove(notifiedIdsKey(uid))
      prefs.remove(readCursorsKey(uid))
      prefs.remove(readMsgIdsKey(uid))
    }
  }

  suspend fun setNotificationBaseline(uid: String, baselineMs: Long) {
    if (uid.isBlank()) return
    dataStore.edit { prefs ->
      prefs[baselineKey(uid)] = baselineMs
    }
  }

  suspend fun getOrInitNotificationBaseline(uid: String, defaultBaselineMs: Long): Long {
    if (uid.isBlank()) return defaultBaselineMs
    val prefs = runCatching { dataStore.data.first() }.getOrNull()
    val existing = prefs?.get(baselineKey(uid))
    if (existing != null && existing > 0L) return existing
    dataStore.edit { mutable ->
      mutable[baselineKey(uid)] = defaultBaselineMs
    }
    return defaultBaselineMs
  }

  suspend fun loadNotifiedMessageIds(uid: String): List<String> {
    if (uid.isBlank()) return emptyList()
    val prefs = runCatching { dataStore.data.first() }.getOrNull() ?: return emptyList()
    return PortalSessionCodec.decodeIdList(prefs[notifiedIdsKey(uid)].orEmpty())
  }

  suspend fun recordNotifiedMessageIds(uid: String, newIds: Collection<String>) {
    if (uid.isBlank() || newIds.isEmpty()) return
    dataStore.edit { prefs ->
      val current = PortalSessionCodec.decodeIdList(prefs[notifiedIdsKey(uid)].orEmpty())
      val merged = (current + newIds).distinct().takeLast(PortalSessionCodec.MAX_NOTIFIED_IDS)
      prefs[notifiedIdsKey(uid)] = PortalSessionCodec.encodeIdList(merged)
    }
  }

  suspend fun loadReadCursors(uid: String): Map<String, Long> {
    if (uid.isBlank()) return emptyMap()
    val prefs = runCatching { dataStore.data.first() }.getOrNull() ?: return emptyMap()
    return PortalSessionCodec.decodeLongMap(prefs[readCursorsKey(uid)].orEmpty())
  }

  suspend fun loadReadMessageIds(uid: String): Set<String> {
    if (uid.isBlank()) return emptySet()
    val prefs = runCatching { dataStore.data.first() }.getOrNull() ?: return emptySet()
    return PortalSessionCodec.decodeIdList(prefs[readMsgIdsKey(uid)].orEmpty()).toSet()
  }

  suspend fun saveReadProgress(
    uid: String,
    cursors: Map<String, Long>,
    readIds: Collection<String>,
  ) {
    if (uid.isBlank()) return
    dataStore.edit { prefs ->
      prefs[readCursorsKey(uid)] = PortalSessionCodec.encodeLongMap(cursors)
      prefs[readMsgIdsKey(uid)] =
        PortalSessionCodec.encodeIdList(readIds.toList(), maxCount = 500)
    }
  }
}
