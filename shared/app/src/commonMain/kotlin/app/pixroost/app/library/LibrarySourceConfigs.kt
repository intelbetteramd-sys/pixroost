package app.pixroost.app.library

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** JSON is stored only in the private source row; this format contains no cloud credentials. */
object LibrarySourceConfigs {
    fun encode(config: LibrarySourceConfig): String = buildJsonObject {
        config.path?.let { put("path", it) }
        config.rootIdentity?.let { put("rootIdentity", it) }
        put("knownVolumes", JsonArray(config.knownVolumes.sorted().map(::JsonPrimitive)))
    }.toString()

    fun decode(value: String): LibrarySourceConfig {
        val json = Json.parseToJsonElement(value) as? JsonObject ?: error("Invalid source configuration")
        val volumes = json["knownVolumes"]?.let {
            require(it is JsonArray) { "Invalid volume configuration" }
            it.map { volume -> checkNotNull(optionalString(volume)) }.toSet()
        }.orEmpty()
        return LibrarySourceConfig(
            path = optionalString(json["path"]),
            rootIdentity = optionalString(json["rootIdentity"]),
            knownVolumes = volumes,
        )
    }

    private fun optionalString(value: JsonElement?): String? {
        if (value == null || value == JsonNull) return null
        require(value is JsonPrimitive && value.isString) { "Expected a string in source configuration" }
        return value.contentOrNull
    }
}
