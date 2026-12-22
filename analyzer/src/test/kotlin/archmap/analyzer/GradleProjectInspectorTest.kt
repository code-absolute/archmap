package archmap.analyzer

import archmap.model.GradleModuleKind
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

class GradleProjectInspectorTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `init script resource is bundled`() {
        val resource = javaClass.classLoader.getResource("archmap/init.gradle")

        assertThat(resource).isNotNull()
    }

    @Test
    fun `inspects a minimal jvm gradle project`() {
        val projectDir = tempDir.resolve("sample")
        Files.createDirectories(projectDir.resolve("src/main/kotlin"))
        Files.writeString(
            projectDir.resolve("settings.gradle.kts"),
            "rootProject.name = \"sample\"\n",
        )
        Files.writeString(
            projectDir.resolve("build.gradle.kts"),
            """
            plugins {
                kotlin("jvm") version "2.0.21"
            }
            repositories { mavenCentral() }
            """.trimIndent(),
        )
        copyWrapper(projectDir)

        val descriptor = GradleProjectInspector().inspect(
            projectDir = projectDir,
            modules = null,
            variant = null,
        )

        assertThat(descriptor.schemaVersion).isEqualTo("1.0.0")
        assertThat(descriptor.modules).hasSize(1)
        val module = descriptor.modules.single()
        assertThat(module.gradlePath).isEqualTo(":")
        assertThat(module.kind).isEqualTo(GradleModuleKind.JVM)
        assertThat(module.sourceRoots.any { it.endsWith("src/main/kotlin") }).isTrue()
    }

    private fun copyWrapper(projectDir: Path) {
        val repoRoot = findRepoRoot()
        val wrapperFiles = listOf(
            "gradlew",
            "gradlew.bat",
            "gradle/wrapper/gradle-wrapper.jar",
            "gradle/wrapper/gradle-wrapper.properties",
        )
        for (relative in wrapperFiles) {
            val source = repoRoot.resolve(relative)
            val target = projectDir.resolve(relative)
            Files.createDirectories(target.parent)
            Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES)
        }
        targetExecutable(projectDir.resolve("gradlew"))
    }

    private fun findRepoRoot(): Path {
        var current = Path.of("").toAbsolutePath().normalize()
        while (true) {
            if (Files.exists(current.resolve("gradlew")) && Files.exists(current.resolve("settings.gradle.kts"))) {
                return current
            }
            current = current.parent ?: error("Could not find repo root")
        }
    }

    private fun targetExecutable(path: Path) {
        path.toFile().setExecutable(true)
    }
}
