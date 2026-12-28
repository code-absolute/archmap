package archmap.analyzer.layout

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ElkLayoutSpec(
    val engine: String,
    val options: Map<String, String>,
    val node: NodeSize,
    val padding: Padding,
    val viewerDefaults: ViewerDefaults,
) {
    @Serializable
    data class NodeSize(val width: Double, val height: Double)

    @Serializable
    data class Padding(val layer: Double, @SerialName("package") val packagePadding: Double)

    @Serializable
    data class ViewerDefaults(val collapsePackagesAboveTypes: Int)

    companion object {
        private const val RESOURCE = "archmap/elk-layout-spec.json"

        val DEFAULT: ElkLayoutSpec by lazy {
            val stream = checkNotNull(ElkLayoutSpec::class.java.classLoader.getResourceAsStream(RESOURCE)) {
                "Missing shared ELK layout spec: $RESOURCE"
            }
            Json.decodeFromString<ElkLayoutSpec>(stream.use { it.readBytes().toString(Charsets.UTF_8) })
        }
    }
}
