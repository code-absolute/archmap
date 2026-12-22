package archmap.model

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class GoldenFixtureTest {
    @Test
    fun `minimal no-coverage fixture matches model`() {
        val json = readFixture("fixtures/minimal-no-coverage.json")

        val diagram = architectureDiagramFromJson(json)

        assertThat(diagram).isEqualTo(minimalNoCoverageDiagram())
    }

    @Test
    fun `coverage and patterns fixture matches model`() {
        val json = readFixture("fixtures/small-with-coverage-and-patterns.json")

        val diagram = architectureDiagramFromJson(json)

        assertThat(diagram).isEqualTo(diagramWithCoverageAndPatterns())
    }

    private fun readFixture(name: String): String =
        checkNotNull(javaClass.classLoader.getResource(name)) { "Missing fixture: $name" }.readText()
}
