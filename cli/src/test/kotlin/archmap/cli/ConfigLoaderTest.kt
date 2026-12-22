package archmap.cli

import archmap.cli.config.ConfigException
import archmap.cli.config.ConfigLoader
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ConfigLoaderTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `loads valid config`() {
        val configFile = tempDir.resolve("archmap.yaml")
        Files.writeString(
            configFile,
            """
            configVersion: 1
            inputs:
              variant: debug
            layers:
              overrides:
                packages:
                  com.example.ui: ui
            coverage:
              reports:
                - reports/kover.xml
            """.trimIndent(),
        )

        val loaded = ConfigLoader.load(configFile)

        assertThat(loaded.config.inputs.variant).isEqualTo("debug")
        assertThat(loaded.config.layers.overrides.packages["com.example.ui"]).isEqualTo("ui")
        assertThat(loaded.resolveCoverageReports(emptyList())).containsExactly(tempDir.resolve("reports/kover.xml").normalize())
    }

    @Test
    fun `rejects unsupported configVersion`() {
        val configFile = tempDir.resolve("archmap.yaml")
        Files.writeString(configFile, "configVersion: 2\n")

        assertThatThrownBy { ConfigLoader.load(configFile) }
            .isInstanceOf(ConfigException::class.java)
            .hasMessageContaining("Unsupported configVersion")
    }

    @Test
    fun `rejects unknown layer id in overrides`() {
        val configFile = tempDir.resolve("archmap.yaml")
        Files.writeString(
            configFile,
            """
            configVersion: 1
            layers:
              overrides:
                types:
                  com.example.Foo: banana
            """.trimIndent(),
        )

        assertThatThrownBy { ConfigLoader.load(configFile) }
            .isInstanceOf(ConfigException::class.java)
            .hasMessageContaining("Unknown layer id")
    }

    @Test
    fun `rejects missing declared coverage report`() {
        val missing = tempDir.resolve("missing.xml")

        assertThatThrownBy { ConfigLoader.validateCoverageReports(listOf(missing)) }
            .isInstanceOf(ConfigException::class.java)
            .hasMessageContaining("Declared coverage report not found")
    }
}
