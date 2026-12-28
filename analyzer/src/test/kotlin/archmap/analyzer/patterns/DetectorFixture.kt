package archmap.analyzer.patterns

import archmap.model.ArchitectureDiagram
import archmap.model.CoverageReports
import archmap.model.DiagramLayout
import archmap.model.Edge
import archmap.model.EdgeCounts
import archmap.model.GeneratorInfo
import archmap.model.Layer
import archmap.model.Module
import archmap.model.Project
import archmap.model.TypeKind
import archmap.model.TypeNode

object DetectorFixture {
    enum class EdgeKind { EXTENDS, IMPLEMENTS, FIELD, PARAMETER, RETURN }

    data class FixtureType(
        val id: String,
        val name: String = id.substringAfterLast('.'),
        val kind: TypeKind = TypeKind.CLASS,
        val layerId: String = "unclassified",
        val moduleId: String = ":app",
        val packageName: String = id.substringBeforeLast('.', ""),
        val facts: TypeFacts = TypeFacts(),
    )

    data class FixtureEdge(
        val source: String,
        val target: String,
        val kind: EdgeKind = EdgeKind.PARAMETER,
    )

    fun run(
        types: List<FixtureType>,
        edges: List<FixtureEdge> = emptyList(),
        modules: List<String> = listOf(":app"),
    ): DetectionOutput {
        val diagram = ArchitectureDiagram(
            generator = GeneratorInfo(name = "archmap", version = "0.1.0"),
            project = Project(name = "Fixture", analyzedAt = "2026-12-28T00:00:00Z"),
            coverageReports = CoverageReports(provided = 0),
            modules = modules.map { Module(id = it, name = it.removePrefix(":"), dir = it.removePrefix(":")) },
            layers = DEFAULT_FIXTURE_LAYERS.map { Layer(id = it, name = it, order = 0) },
            types = types.map { fixture ->
                TypeNode(
                    id = fixture.id,
                    name = fixture.name,
                    kind = fixture.kind,
                    moduleId = fixture.moduleId,
                    packageName = fixture.packageName,
                    outerTypeId = null,
                    isCompanion = false,
                    isTest = false,
                    layerId = fixture.layerId,
                    filePath = null,
                    externalSupertypes = emptyList(),
                    coverage = null,
                    roles = emptyList(),
                )
            },
            edges = edges.map { edge ->
                val counts = EdgeCounts(
                    extends = if (edge.kind == EdgeKind.EXTENDS) 1 else 0,
                    implements = if (edge.kind == EdgeKind.IMPLEMENTS) 1 else 0,
                    field = if (edge.kind == EdgeKind.FIELD) 1 else 0,
                    parameter = if (edge.kind == EdgeKind.PARAMETER) 1 else 0,
                    returns = if (edge.kind == EdgeKind.RETURN) 1 else 0,
                )
                Edge(
                    id = "${edge.source}->${edge.target}",
                    source = edge.source,
                    target = edge.target,
                    counts = counts,
                    count = 1,
                )
            },
            patterns = emptyList(),
            layout = DiagramLayout(),
        )
        val facts = types.associate { it.id to it.facts }
        return PatternDetectorRunner().detect(diagram, facts)
    }

    fun rolesOf(output: DetectionOutput, typeId: String): Set<String> =
        output.types.first { it.id == typeId }.roles.toSet()

    private val DEFAULT_FIXTURE_LAYERS = listOf("ui", "domain", "data", "di", "platform", "core", "unclassified")
}
