package com.hexman1999.tapcraft.data.codec

import com.hexman1999.tapcraft.data.db.SavedProfileEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * A single JSON file holding every saved profile, so a user can move their templates between
 * installs. Ids are local to one database and are not exported: an imported profile is always a
 * new row.
 */
object ProfileArchive {

    private const val FORMAT = "tapcraft.profiles"
    private const val VERSION = 1
    private val KINDS = setOf("WRITE", "TASK")

    fun encode(profiles: List<SavedProfileEntity>): String {
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(JSONObject().apply {
                put("name", profile.name)
                put("kind", profile.kind)
                put("payloadJson", profile.payloadJson)
                put("byteSize", profile.byteSize)
                put("itemCount", profile.itemCount)
                put("updatedAtMs", profile.updatedAtMs)
            })
        }
        return JSONObject().apply {
            put("format", FORMAT)
            put("version", VERSION)
            put("profiles", array)
        }.toString(2)
    }

    /** @throws IllegalArgumentException when the text is not a TapCraft profile archive. */
    fun decode(json: String): List<SavedProfileEntity> {
        val root = runCatching { JSONObject(json) }
            .getOrElse { throw IllegalArgumentException("Not a JSON object") }
        if (root.optString("format") != FORMAT) {
            throw IllegalArgumentException("Not a TapCraft profile archive")
        }
        if (root.optInt("version", 0) > VERSION) {
            throw IllegalArgumentException("Archive version ${root.optInt("version")} is newer than this app")
        }
        val array = root.optJSONArray("profiles")
            ?: throw IllegalArgumentException("Archive has no profiles list")
        val out = ArrayList<SavedProfileEntity>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()
            val kind = item.optString("kind")
            val payload = item.optString("payloadJson")
            if (name.isEmpty() || payload.isEmpty() || kind !in KINDS) continue
            out.add(
                SavedProfileEntity(
                    name = name,
                    kind = kind,
                    payloadJson = payload,
                    byteSize = item.optInt("byteSize", 0),
                    itemCount = item.optInt("itemCount", 0),
                    updatedAtMs = item.optLong("updatedAtMs", System.currentTimeMillis())
                )
            )
        }
        return out
    }
}
