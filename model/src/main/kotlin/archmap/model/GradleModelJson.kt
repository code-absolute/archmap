package archmap.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val GradleModelJson: Json = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
    encodeDefaults = true
    explicitNulls = true
    ignoreUnknownKeys = true
}

fun GradleModelDescriptor.toJsonString(): String = GradleModelJson.encodeToString(this)

fun gradleModelDescriptorFromJson(json: String): GradleModelDescriptor = GradleModelJson.decodeFromString(json)
