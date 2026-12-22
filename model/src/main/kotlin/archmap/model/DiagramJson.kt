package archmap.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val DiagramJson: Json = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
    encodeDefaults = true
    explicitNulls = true
}

fun ArchitectureDiagram.toJsonString(): String = DiagramJson.encodeToString(this)

fun architectureDiagramFromJson(json: String): ArchitectureDiagram = DiagramJson.decodeFromString(json)
