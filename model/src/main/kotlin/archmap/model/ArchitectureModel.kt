package archmap.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val DIAGRAM_KIND: String = "architecture-diagram"
const val SCHEMA_VERSION: String = "1.0.0"

@Serializable
data class ArchitectureDiagram(
    val kind: String = DIAGRAM_KIND,
    val schemaVersion: String = SCHEMA_VERSION,
    val generator: GeneratorInfo,
    val project: Project,
    val coverageReports: CoverageReports = CoverageReports(),
    val modules: List<Module> = emptyList(),
    val layers: List<Layer> = emptyList(),
    val types: List<TypeNode> = emptyList(),
    val edges: List<Edge> = emptyList(),
    val patterns: List<PatternInstance> = emptyList(),
    val layout: DiagramLayout = DiagramLayout(),
)

@Serializable
data class GeneratorInfo(
    val name: String,
    val version: String,
)

@Serializable
data class Project(
    val name: String,
    val analyzedAt: String,
)

@Serializable
data class CoverageReports(
    val provided: Int = 0,
)

@Serializable
data class Module(
    val id: String,
    val name: String,
    val dir: String,
)

@Serializable
data class Layer(
    val id: String,
    val name: String,
    val order: Int,
    val color: String? = null,
    val description: String? = null,
)

@Serializable
enum class TypeKind {
    @SerialName("CLASS") CLASS,
    @SerialName("INTERFACE") INTERFACE,
    @SerialName("ENUM") ENUM,
    @SerialName("OBJECT") OBJECT,
    @SerialName("ANNOTATION_CLASS") ANNOTATION_CLASS,
    @SerialName("COMPOSABLE_FUNCTION") COMPOSABLE_FUNCTION,
}

@Serializable
data class TypeNode(
    val id: String,
    val name: String,
    val kind: TypeKind,
    val moduleId: String,
    val packageName: String,
    val outerTypeId: String? = null,
    val isCompanion: Boolean = false,
    val isTest: Boolean = false,
    val layerId: String,
    val filePath: String? = null,
    val externalSupertypes: List<ExternalSupertype> = emptyList(),
    val coverage: Coverage? = null,
    val roles: List<String> = emptyList(),
)

@Serializable
enum class SupertypeRelation {
    @SerialName("EXTENDS") EXTENDS,
    @SerialName("IMPLEMENTS") IMPLEMENTS,
}

@Serializable
data class ExternalSupertype(
    val name: String,
    val relation: SupertypeRelation,
)

@Serializable
data class Coverage(
    val lines: CoverageCounter = CoverageCounter(),
    val branches: CoverageCounter = CoverageCounter(),
    val methods: CoverageCounter = CoverageCounter(),
)

@Serializable
data class CoverageCounter(
    val covered: Int = 0,
    val total: Int = 0,
)

@Serializable
data class Edge(
    val id: String,
    val source: String,
    val target: String,
    val counts: EdgeCounts = EdgeCounts(),
    val count: Int = 0,
)

@Serializable
data class EdgeCounts(
    @SerialName("EXTENDS") val extends: Int = 0,
    @SerialName("IMPLEMENTS") val implements: Int = 0,
    @SerialName("FIELD") val field: Int = 0,
    @SerialName("PARAMETER") val parameter: Int = 0,
    @SerialName("RETURN") val returns: Int = 0,
)

@Serializable
enum class PatternKind {
    @SerialName("mvvm") MVVM,
    @SerialName("mvi") MVI,
    @SerialName("mvp") MVP,
    @SerialName("repository") REPOSITORY,
    @SerialName("use-case") USE_CASE,
    @SerialName("di") DI,
    @SerialName("clean-architecture") CLEAN_ARCHITECTURE,
}

@Serializable
enum class Confidence {
    @SerialName("HIGH") HIGH,
    @SerialName("MEDIUM") MEDIUM,
    @SerialName("LOW") LOW,
}

@Serializable
data class PatternInstance(
    val id: String,
    val pattern: PatternKind,
    val confidence: Confidence,
    val participants: List<String> = emptyList(),
    val evidence: List<Evidence> = emptyList(),
)

@Serializable
enum class EvidenceKind {
    @SerialName("ANNOTATION") ANNOTATION,
    @SerialName("SUPERTYPE") SUPERTYPE,
    @SerialName("NAMING") NAMING,
    @SerialName("PACKAGE") PACKAGE,
    @SerialName("LAYER") LAYER,
    @SerialName("EDGE") EDGE,
    @SerialName("STATE_HOLDER") STATE_HOLDER,
    @SerialName("STRUCTURE") STRUCTURE,
    @SerialName("CONFIG") CONFIG,
}

@Serializable
data class Evidence(
    val kind: EvidenceKind,
    val summary: String,
    val typeIds: List<String> = emptyList(),
)

@Serializable
data class DiagramLayout(
    val engine: String = "elk-layered",
    val nodes: Map<String, NodeLayout> = emptyMap(),
    val groups: Map<String, GroupLayout> = emptyMap(),
    val edgeRoutes: Map<String, EdgeRoute> = emptyMap(),
)

@Serializable
data class NodeLayout(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
)

@Serializable
data class GroupLayout(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
)

@Serializable
data class EdgeRoute(
    val sections: List<RouteSection> = emptyList(),
)

@Serializable
data class RouteSection(
    val startX: Double,
    val startY: Double,
    val endX: Double,
    val endY: Double,
    val bendPoints: List<Point> = emptyList(),
)

@Serializable
data class Point(
    val x: Double,
    val y: Double,
)
