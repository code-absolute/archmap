package archmap.model

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ArchitectureDiagramSerializationTest {
    @Test
    fun `round trips a minimal no-coverage diagram`() {
        val diagram = minimalNoCoverageDiagram()

        val json = diagram.toJsonString()
        val decoded = architectureDiagramFromJson(json)

        assertThat(decoded).isEqualTo(diagram)
        assertThat(json).contains("\"kind\": \"architecture-diagram\"")
        assertThat(json).contains("\"schemaVersion\": \"1.0.0\"")
        assertThat(json).contains("\"provided\": 0")
        assertThat(json).contains("\"coverage\": null")
        assertThat(json).contains("\"roles\": [")
        assertThat(json).contains("\"COMPOSABLE_FUNCTION\"")
    }

    @Test
    fun `round trips a diagram with coverage patterns and layout`() {
        val diagram = diagramWithCoverageAndPatterns()

        val decoded = architectureDiagramFromJson(diagram.toJsonString())

        assertThat(decoded).isEqualTo(diagram)
        assertThat(decoded.types.single().coverage?.lines?.covered).isEqualTo(8)
        assertThat(decoded.patterns.single().evidence.single().kind).isEqualTo(EvidenceKind.NAMING)
        assertThat(decoded.layout.nodes["com.example.HomeViewModel"]?.x).isEqualTo(10.0)
    }
}

fun minimalNoCoverageDiagram(): ArchitectureDiagram = ArchitectureDiagram(
    generator = GeneratorInfo(name = "archmap", version = "0.1.0"),
    project = Project(name = "RokuCast", analyzedAt = "2026-12-22T00:00:00Z"),
    coverageReports = CoverageReports(provided = 0),
    modules = listOf(Module(id = ":app", name = "app", dir = "app")),
    layers = listOf(
        Layer(id = "ui", name = "UI", order = 0),
        Layer(id = "unclassified", name = "Unclassified", order = 99),
    ),
    types = listOf(
        TypeNode(
            id = "com.example.ui.HomeScreen",
            name = "HomeScreen",
            kind = TypeKind.COMPOSABLE_FUNCTION,
            moduleId = ":app",
            packageName = "com.example.ui",
            layerId = "ui",
            filePath = "app/src/main/kotlin/com/example/ui/HomeScreen.kt",
            coverage = null,
            roles = listOf("view"),
        ),
        TypeNode(
            id = "com.example.ui.HomeViewModel",
            name = "HomeViewModel",
            kind = TypeKind.CLASS,
            moduleId = ":app",
            packageName = "com.example.ui",
            layerId = "ui",
            filePath = "app/src/main/kotlin/com/example/ui/HomeViewModel.kt",
            coverage = null,
            roles = listOf("view-model"),
        ),
    ),
    edges = listOf(
        Edge(
            id = "com.example.ui.HomeScreen->com.example.ui.HomeViewModel",
            source = "com.example.ui.HomeScreen",
            target = "com.example.ui.HomeViewModel",
            counts = EdgeCounts(field = 1),
            count = 1,
        ),
    ),
    patterns = emptyList(),
    layout = DiagramLayout(),
)

fun diagramWithCoverageAndPatterns(): ArchitectureDiagram = ArchitectureDiagram(
    generator = GeneratorInfo(name = "archmap", version = "0.1.0"),
    project = Project(name = "Sample", analyzedAt = "2026-12-22T00:00:00Z"),
    coverageReports = CoverageReports(provided = 1),
    modules = listOf(Module(id = ":app", name = "app", dir = "app")),
    layers = listOf(Layer(id = "ui", name = "UI", order = 0)),
    types = listOf(
        TypeNode(
            id = "com.example.HomeViewModel",
            name = "HomeViewModel",
            kind = TypeKind.CLASS,
            moduleId = ":app",
            packageName = "com.example",
            layerId = "ui",
            filePath = "app/src/main/kotlin/com/example/HomeViewModel.kt",
            coverage = Coverage(
                lines = CoverageCounter(covered = 8, total = 10),
                branches = CoverageCounter(covered = 2, total = 4),
                methods = CoverageCounter(covered = 3, total = 3),
            ),
            roles = listOf("view-model"),
        ),
    ),
    patterns = listOf(
        PatternInstance(
            id = "mvvm:com.example.HomeViewModel",
            pattern = PatternKind.MVVM,
            confidence = Confidence.HIGH,
            participants = listOf("com.example.HomeViewModel"),
            evidence = listOf(
                Evidence(
                    kind = EvidenceKind.NAMING,
                    summary = "Class name ends with ViewModel",
                    typeIds = listOf("com.example.HomeViewModel"),
                ),
            ),
        ),
    ),
    layout = DiagramLayout(
        nodes = mapOf(
            "com.example.HomeViewModel" to NodeLayout(x = 10.0, y = 20.0, width = 180.0, height = 80.0),
        ),
    ),
)
