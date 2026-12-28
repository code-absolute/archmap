package archmap.cli

import archmap.analyzer.GradleProjectInspectionException
import archmap.model.architectureDiagramFromJson
import com.github.ajalt.clikt.testing.test
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ArchmapCommandTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `emits json and html from modelFile config`() {
        val model = tempDir.resolve("model.json")
        Files.writeString(model, minimalModelJson())
        val config = tempDir.resolve("archmap.yaml")
        Files.writeString(
            config,
            """
            configVersion: 1
            inputs:
              modelFile: model.json
            """.trimIndent(),
        )
        val out = tempDir.resolve("out")

        val result = ArchmapCommand().test("--config ${config} --out ${out}")

        assertThat(result.statusCode).isEqualTo(0)
        assertThat(out.resolve("architecture.json")).exists()
        assertThat(out.resolve("architecture.html")).exists()
        assertThat(Files.readString(out.resolve("architecture.json"))).contains("\"schemaVersion\": \"1.0.0\"")
        assertThat(Files.readString(out.resolve("architecture.html"))).contains("archmap: Sample")
    }

    @Test
    fun `writes precomputed node layout into architecture json`() {
        val model = tempDir.resolve("model.json")
        Files.writeString(model, minimalModelJson())
        val config = tempDir.resolve("archmap.yaml")
        Files.writeString(
            config,
            """
            configVersion: 1
            inputs:
              modelFile: model.json
            """.trimIndent(),
        )
        val out = tempDir.resolve("out")

        val result = ArchmapCommand().test("--config ${config} --out ${out}")

        assertThat(result.statusCode).isEqualTo(0)
        val diagram = architectureDiagramFromJson(Files.readString(out.resolve("architecture.json")))
        assertThat(diagram.layout.nodes).containsKey("com.example.Foo")
    }

    @Test
    fun `fails with exit 2 for unknown layer override`() {
        val config = tempDir.resolve("archmap.yaml")
        Files.writeString(
            config,
            """
            configVersion: 1
            layers:
              overrides:
                packages:
                  com.example: nope
            """.trimIndent(),
        )

        val result = ArchmapCommand().test("--config ${config}")

        assertThat(result.statusCode).isEqualTo(ExitCodes.BAD_INPUT)
        assertThat(result.stderr).contains("Unknown layer id")
    }

    @Test
    fun `fails with exit 2 for missing declared coverage report`() {
        val config = tempDir.resolve("archmap.yaml")
        Files.writeString(
            config,
            """
            configVersion: 1
            coverage:
              reports:
                - missing.xml
            """.trimIndent(),
        )

        val result = ArchmapCommand().test("--config ${config}")

        assertThat(result.statusCode).isEqualTo(ExitCodes.BAD_INPUT)
        assertThat(result.stderr).contains("Declared coverage report not found")
    }

    @Test
    fun `maps missing variant Gradle error to clean message`() {
        val error = GradleProjectInspectionException(
            "Failed to extract Gradle model: something",
            RuntimeException("Requested variant 'release' not found for :app. Available variants: [debug]"),
        )

        val message = missingVariantMessage(error)

        assertThat(message).isEqualTo("Requested variant 'release' not found for :app. Available variants: [debug]")
    }

    @Test
    fun `no coverage report produces provided 0 and null coverage`() {
        val model = tempDir.resolve("model.json")
        Files.writeString(model, minimalModelJson())
        val config = tempDir.resolve("archmap.yaml")
        Files.writeString(
            config,
            """
            configVersion: 1
            inputs:
              modelFile: model.json
            """.trimIndent(),
        )
        val out = tempDir.resolve("out")

        val result = ArchmapCommand().test("--config ${config} --out ${out}")

        assertThat(result.statusCode).isEqualTo(0)
        val json = Files.readString(out.resolve("architecture.json"))
        assertThat(json).contains("\"provided\": 0")
        assertThat(json).contains("\"coverage\": null")
    }

    @Test
    fun `coverage report is ingested and unmatched entries warn`() {
        val sourceDir = tempDir.resolve("src")
        Files.createDirectories(sourceDir)
        val model = tempDir.resolve("model.json")
        Files.writeString(model, minimalModelJson())
        val report = tempDir.resolve("jacoco.xml")
        Files.writeString(
            report,
            """
            <report name="test">
              <package name="com/example">
                <class name="com/example/Foo" sourcefilename="Foo.kt">
                  <counter type="LINE" missed="1" covered="3"/>
                  <counter type="BRANCH" missed="0" covered="2"/>
                  <counter type="METHOD" missed="0" covered="1"/>
                </class>
                <class name="com/example/Unknown" sourcefilename="Unknown.kt">
                  <counter type="LINE" missed="0" covered="1"/>
                  <counter type="BRANCH" missed="0" covered="0"/>
                  <counter type="METHOD" missed="0" covered="1"/>
                </class>
              </package>
            </report>
            """.trimIndent(),
        )
        val config = tempDir.resolve("archmap.yaml")
        Files.writeString(
            config,
            """
            configVersion: 1
            inputs:
              modelFile: model.json
            coverage:
              reports:
                - jacoco.xml
            """.trimIndent(),
        )
        val out = tempDir.resolve("out")

        val result = ArchmapCommand().test("--config ${config} --out ${out}")

        assertThat(result.statusCode).isEqualTo(0)
        val json = Files.readString(out.resolve("architecture.json"))
        assertThat(json).contains("\"provided\": 1")
        assertThat(json).contains("\"covered\": 3")
        assertThat(json).contains("\"total\": 4")
        assertThat(result.stderr).contains("Unmatched coverage entry")
    }

    private fun minimalModelJson(): String = """
        {
          "kind": "architecture-diagram",
          "schemaVersion": "1.0.0",
          "generator": {"name":"archmap","version":"0.1.0"},
          "project": {"name":"Sample","analyzedAt":"2026-12-22T00:00:00Z"},
          "coverageReports": {"provided": 0},
          "modules": [],
          "layers": [],
          "types": [
            {
              "id":"com.example.Foo",
              "name":"Foo",
              "kind":"CLASS",
              "moduleId":":app",
              "packageName":"com.example",
              "outerTypeId":null,
              "isCompanion":false,
              "isTest":false,
              "layerId":"unclassified",
              "filePath":null,
              "externalSupertypes":[],
              "coverage":null,
              "roles":[]
            }
          ],
          "edges": [],
          "patterns": [],
          "layout": {"engine":"elk-layered","nodes":{},"groups":{},"edgeRoutes":{}}
        }
    """.trimIndent()
}
