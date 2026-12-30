package dev.classycam

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

internal data class MemoryRoll(val id: String, val name: String, val createdAt: Long, val cover: Uri? = null)
internal data class PersonalCamera(val id: String, val name: String, val settings: Settings)
internal data class MemoryAsset(
    val uri: Uri,
    val capturedAt: Long,
    val settings: Settings,
    val kind: String,
    val cameraName: String?,
    val rollIds: Set<String> = emptySet(),
    val motionUri: Uri? = null
)

// Media lives in MediaStore. This private index owns no copies of the original bytes.
// The camera's main-thread completion callbacks are the only writers.
internal class MemoryStore(context: Context, prefsName: String = "classycam_memories_v1") {
    private val prefs = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    var rolls by mutableStateOf<List<MemoryRoll>>(emptyList())
        private set
    var assets by mutableStateOf<List<MemoryAsset>>(emptyList())
        private set
    var cameras by mutableStateOf<List<PersonalCamera>>(emptyList())
        private set
    private var activeRollId by mutableStateOf<String?>(null)
    private var activeCameraId by mutableStateOf<String?>(null)

    val activeRoll get() = rolls.find { it.id == activeRollId }
    val activeCamera get() = cameras.find { it.id == activeCameraId }

    init {
        val json = runCatching { JSONObject(prefs.getString("library", null) ?: "{}") }
            .onFailure { Log.w("ClassyCam", "Cannot read memory index", it) }
            .getOrElse { JSONObject() }
        rolls = json.objects("rolls").mapNotNull { value ->
            runCatching { MemoryRoll(value.getString("id"), value.getString("name"), value.getLong("createdAt"),
                value.optionalText("cover")?.let(Uri::parse)) }.getOrNull()
        }
        cameras = json.objects("cameras").mapNotNull { value ->
            runCatching { PersonalCamera(value.getString("id"), value.getString("name"),
                decodeSettings(value.getJSONObject("settings"))) }.getOrNull()
        }
        val ids = rolls.map { it.id }.toSet()
        assets = json.objects("assets").mapNotNull { value ->
            runCatching { MemoryAsset(Uri.parse(value.getString("uri")), value.getLong("capturedAt"),
                decodeSettings(value.getJSONObject("settings")), value.optString("kind", "photo"),
                value.optionalText("cameraName"), value.strings("rollIds").filter { it in ids }.toSet(),
                value.optionalText("motionUri")?.let(Uri::parse)) }.getOrNull()
        }
        activeRollId = json.optionalText("activeRollId")?.takeIf { id -> rolls.any { it.id == id } }
        activeCameraId = json.optionalText("activeCameraId")?.takeIf { id -> cameras.any { it.id == id } }
    }

    fun createRoll(name: String): MemoryRoll {
        val roll = MemoryRoll(UUID.randomUUID().toString(), cleanName(name), System.currentTimeMillis())
        rolls = listOf(roll) + rolls
        activeRollId = roll.id
        persist()
        return roll
    }

    fun selectRoll(id: String?) {
        activeRollId = id?.takeIf { candidate -> rolls.any { it.id == candidate } }
        persist()
    }

    fun renameRoll(id: String, name: String) {
        val cleaned = cleanName(name)
        rolls = rolls.map { if (it.id == id) it.copy(name = cleaned) else it }
        persist()
    }

    fun deleteRoll(id: String) {
        rolls = rolls.filterNot { it.id == id }
        assets = assets.map { it.copy(rollIds = it.rollIds - id) }
        if (activeRollId == id) activeRollId = null
        persist()
    }

    fun members(id: String): List<MemoryAsset> = assets.filter { id in it.rollIds }.sortedByDescending { it.capturedAt }

    fun coverFor(id: String): MemoryAsset? {
        val members = members(id)
        val chosen = rolls.find { it.id == id }?.cover
        return members.find { it.uri == chosen } ?: members.firstOrNull()
    }

    fun setCover(id: String, uri: Uri) {
        if (assets.none { it.uri == uri && id in it.rollIds }) return
        rolls = rolls.map { if (it.id == id) it.copy(cover = uri) else it }
        persist()
    }

    fun addToRoll(id: String, uri: Uri) {
        if (rolls.none { it.id == id }) return
        assets = assets.map { if (it.uri == uri) it.copy(rollIds = it.rollIds + id) else it }
        persist()
    }

    fun removeFromRoll(id: String, uri: Uri) {
        assets = assets.map { if (it.uri == uri) it.copy(rollIds = it.rollIds - id) else it }
        rolls = rolls.map { if (it.id == id && it.cover == uri) it.copy(cover = null) else it }
        persist()
    }

    // Removes from this index only, never from Android Photos or another app.
    fun forget(uri: Uri) {
        assets = assets.filterNot { it.uri == uri }
        rolls = rolls.map { if (it.cover == uri) it.copy(cover = null) else it }
        persist()
    }

    fun saveCamera(name: String, settings: Settings, id: String? = null): PersonalCamera {
        val camera = PersonalCamera(id ?: UUID.randomUUID().toString(), cleanName(name), snapshot(settings))
        cameras = cameras.filterNot { it.id == camera.id }.let { listOf(camera) + it }
        activeCameraId = camera.id
        persist()
        return camera
    }

    fun selectCamera(id: String?): PersonalCamera? {
        activeCameraId = id?.takeIf { candidate -> cameras.any { it.id == candidate } }
        persist()
        return activeCamera
    }

    fun deleteCamera(id: String) {
        cameras = cameras.filterNot { it.id == id }
        if (activeCameraId == id) activeCameraId = null
        persist()
    }

    fun record(
        uri: Uri, settings: Settings, kind: String = "photo", motionUri: Uri? = null,
        rollId: String? = activeRoll?.id, cameraName: String? = activeCamera?.name,
        capturedAt: Long = System.currentTimeMillis()
    ) {
        val membership = setOfNotNull(rollId?.takeIf { candidate -> rolls.any { it.id == candidate } })
        val previous = assets.find { it.uri == uri }
        if (previous != null) {
            assets = assets.map { if (it.uri == uri) it.copy(rollIds = it.rollIds + membership,
                motionUri = motionUri ?: it.motionUri, kind = if (kind == "motion") kind else it.kind) else it }
        } else {
            assets = listOf(MemoryAsset(uri, capturedAt, snapshot(settings), kind, cameraName, membership, motionUri)) + assets
        }
        persist()
    }

    fun attachMotion(uri: Uri, motionUri: Uri) {
        assets = assets.map { if (it.uri == uri) it.copy(kind = "motion", motionUri = motionUri) else it }
        persist()
    }

    private fun persist() {
        val json = JSONObject().apply {
            put("activeRollId", activeRollId)
            put("activeCameraId", activeCameraId)
            put("rolls", JSONArray(rolls.map { roll -> JSONObject().apply {
                put("id", roll.id); put("name", roll.name); put("createdAt", roll.createdAt); put("cover", roll.cover?.toString())
            } }))
            put("cameras", JSONArray(cameras.map { camera -> JSONObject().apply {
                put("id", camera.id); put("name", camera.name); put("settings", encodeSettings(camera.settings))
            } }))
            put("assets", JSONArray(assets.map { asset -> JSONObject().apply {
                put("uri", asset.uri.toString()); put("capturedAt", asset.capturedAt)
                put("settings", encodeSettings(asset.settings)); put("kind", asset.kind)
                put("cameraName", asset.cameraName); put("rollIds", JSONArray(asset.rollIds.toList()))
                put("motionUri", asset.motionUri?.toString())
            } }))
        }
        // ponytail: metadata is small and all changes commit one index; use Room if libraries become very large.
        prefs.edit().putString("library", json.toString()).apply()
    }
}

private fun cleanName(name: String): String = name.trim().take(48).also { require(it.isNotBlank()) }
private fun snapshot(settings: Settings) = settings.copy(flashLit = false, levels = settings.levels.toMap())

private fun JSONObject.optionalText(key: String): String? = if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotEmpty() } else null
private fun JSONObject.objects(key: String): List<JSONObject> = optJSONArray(key)?.let { array ->
    List(array.length()) { array.optJSONObject(it) }.filterNotNull()
}.orEmpty()
private fun JSONObject.strings(key: String): List<String> = optJSONArray(key)?.let { array ->
    List(array.length()) { array.optString(it) }.filter { it.isNotEmpty() }
}.orEmpty()

private fun encodeSettings(s: Settings) = JSONObject().apply {
    put("preset", s.preset)
    put("levels", JSONObject().apply { s.levels.forEach { (id, value) -> put(id.toString(), value.toDouble()) } })
    put("glow", s.glow.toDouble()); put("noise", s.noise); put("matchLens", s.matchLens)
    s.manualZoom?.let { put("manualZoom", it.toDouble()) }
    put("nightAssist", s.nightAssist); put("adaptive", s.adaptive); put("stamp", s.stamp)
    put("order", s.order.name); put("showTime", s.showTime); put("date", s.date?.toString())
}

private fun decodeSettings(j: JSONObject): Settings {
    val defaults = Settings()
    val levels = j.optJSONObject("levels")?.let { values ->
        values.keys().asSequence().mapNotNull { k ->
            val index = k.toIntOrNull() ?: return@mapNotNull null
            val level = values.optDouble(k).toFloat()
            if (!level.isFinite()) null else index to level.coerceIn(0f, 1f)
        }.toMap()
    }.orEmpty()
    fun level(key: String, fallback: Float) = j.optDouble(key, fallback.toDouble()).toFloat()
        .takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: fallback
    return Settings(
        preset = j.optInt("preset", defaults.preset).coerceIn(0, 7),
        levels = levels,
        glow = level("glow", defaults.glow),
        noise = j.optBoolean("noise", defaults.noise),
        matchLens = j.optBoolean("matchLens", defaults.matchLens),
        manualZoom = j.optDouble("manualZoom").toFloat().takeIf { it.isFinite() && it > 0f },
        nightAssist = j.optBoolean("nightAssist", defaults.nightAssist),
        adaptive = j.optBoolean("adaptive", defaults.adaptive),
        stamp = j.optBoolean("stamp", defaults.stamp),
        order = runCatching { DateOrder.valueOf(j.optString("order", defaults.order.name)) }.getOrDefault(defaults.order),
        showTime = j.optBoolean("showTime", defaults.showTime),
        date = j.optionalText("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    )
}
