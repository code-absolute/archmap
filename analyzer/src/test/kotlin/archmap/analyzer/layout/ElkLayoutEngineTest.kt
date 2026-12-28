package archmap.analyzer.layout

import archmap.model.ArchitectureDiagram
import archmap.model.DiagramLayout
import archmap.model.Edge
import archmap.model.EdgeCounts
import archmap.model.GeneratorInfo
import archmap.model.Layer
import archmap.model.Module
import archmap.model.Project
import archmap.model.TypeKind
import archmap.model.TypeNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ElkLayoutEngineTest {
    @Test
    fun `shared spec keeps viewer collapse threshold at 200 types`() {
        assertThat(ElkLayoutSpec.DEFAULT.viewerDefaults.collapsePackagesAboveTypes).isEqualTo(200)
    }

    @Test
    fun `layout assigns positions to every type`() {
        val diagram = ElkLayoutEngine.layout(smallDiagram())

        assertThat(diagram.layout.nodes.keys).containsExactlyInAnyOrder("a.ViewModel", "b.Repository")
    }

    @Test
    fun `layout sizes root layer and package containers`() {
        val diagram = ElkLayoutEngine.layout(smallDiagram())

        assertThat(diagram.layout.groups.keys).contains("root", "layer:ui", "layer:data", "package:ui::app:a", "package:data::app:b")
    }

    @Test
    fun `layout computes positive container widths`() {
        val diagram = ElkLayoutEngine.layout(smallDiagram())

        assertThat(diagram.layout.groups.values.map { it.width }).allSatisfy { assertThat(it).isPositive() }
    }

    @Test
    fun `layout computes positive container heights`() {
        val diagram = ElkLayoutEngine.layout(smallDiagram())

        assertThat(diagram.layout.groups.values.map { it.height }).allSatisfy { assertThat(it).isPositive() }
    }

    @Test
    fun `layout computes edge routes with sections`() {
        val diagram = ElkLayoutEngine.layout(smallDiagram())

        assertThat(diagram.layout.edgeRoutes["e1"]?.sections).isNotEmpty()
    }

    @Test
    fun `layout uses shared engine name`() {
        val diagram = ElkLayoutEngine.layout(smallDiagram())

        assertThat(diagram.layout.engine).isEqualTo("elk-layered")
    }

    @Test
    fun `layout is deterministic for the same input`() {
        val diagram = smallDiagram()

        assertThat(ElkLayoutEngine.layout(diagram).layout).isEqualTo(ElkLayoutEngine.layout(diagram).layout)
    }

    @Test
    fun `layout precomputes every node above viewer collapse threshold`() {
        val diagram = largeDiagram(ElkLayoutSpec.DEFAULT.viewerDefaults.collapsePackagesAboveTypes + 20)

        assertThat(ElkLayoutEngine.layout(diagram).layout.nodes).hasSize(diagram.types.size)
    }

    @Test
    fun `layout precomputes every edge route above viewer collapse threshold`() {
        val diagram = largeDiagram(ElkLayoutSpec.DEFAULT.viewerDefaults.collapsePackagesAboveTypes + 20)

        assertThat(ElkLayoutEngine.layout(diagram).layout.edgeRoutes).hasSize(diagram.edges.size)
    }

    private fun smallDiagram(): ArchitectureDiagram = ArchitectureDiagram(
        generator = GeneratorInfo("archmap", "0.1.0"),
        project = Project("Sample", "2026-12-22T00:00:00Z"),
        modules = listOf(Module(":app", "app", "app")),
        layers = listOf(Layer("ui", "UI", 0), Layer("data", "Data", 1)),
        types = listOf(
            type("a.ViewModel", "ViewModel", "a", "ui"),
            type("b.Repository", "Repository", "b", "data"),
        ),
        edges = listOf(
            Edge("e1", "a.ViewModel", "b.Repository", EdgeCounts(field = 1), 1),
        ),
    )

    private fun largeDiagram(typeCount: Int): ArchitectureDiagram {
        val types = (0 until typeCount).map { index ->
            type("com.example.Type$index", "Type$index", "com.example", if (index % 2 == 0) "ui" else "data")
        }
        val edges = (1 until typeCount).map { index ->
            val source = types[index - 1].id
            val target = types[index].id
            Edge("$source->$target", source, target, EdgeCounts(field = 1), 1)
        }
        return ArchitectureDiagram(
            generator = GeneratorInfo("archmap", "0.1.0"),
            project = Project("Sample", "2026-12-22T00:00:00Z"),
            modules = listOf(Module(":app", "app", "app")),
            layers = listOf(Layer("ui", "UI", 0), Layer("data", "Data", 1)),
            types = types,
            edges = edges,
        )
    }

    private fun type(id: String, name: String, packageName: String, layerId: String): TypeNode = TypeNode(
        id = id,
        name = name,
        kind = TypeKind.CLASS,
        moduleId = ":app",
        packageName = packageName,
        layerId = layerId,
    )
}
