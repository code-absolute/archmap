package archmap.analyzer

import archmap.model.GradleModuleKind
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assumptions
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

    @Test
    fun `inspects only requested modules in a multi-module jvm project`() {
        val projectDir = tempDir.resolve("multi")
        Files.createDirectories(projectDir.resolve("app/src/main/kotlin"))
        Files.createDirectories(projectDir.resolve("lib/src/main/kotlin"))
        Files.writeString(
            projectDir.resolve("settings.gradle.kts"),
            """
            rootProject.name = "multi"
            include(":app", ":lib")
            """.trimIndent(),
        )
        Files.writeString(
            projectDir.resolve("build.gradle.kts"),
            """
            plugins { kotlin("jvm") version "2.0.21" apply false }
            """.trimIndent(),
        )
        Files.writeString(
            projectDir.resolve("app/build.gradle.kts"),
            """
            plugins { kotlin("jvm") version "2.0.21" }
            repositories { mavenCentral() }
            """.trimIndent(),
        )
        Files.writeString(
            projectDir.resolve("lib/build.gradle.kts"),
            """
            plugins { kotlin("jvm") version "2.0.21" }
            repositories { mavenCentral() }
            """.trimIndent(),
        )
        copyWrapper(projectDir)

        val descriptor = GradleProjectInspector().inspect(
            projectDir = projectDir,
            modules = listOf(":app"),
            variant = null,
        )

        assertThat(descriptor.modules.map { it.gradlePath }).containsExactly(":app")
    }

    @Test
    fun `inspects RokuCast with module and variant selection when local checkout is available`() {
        val rokuCast = Path.of("..", "roku", "RokuCast").toAbsolutePath().normalize()
        Assumptions.assumeTrue(Files.isDirectory(rokuCast.resolve("app")), "RokuCast checkout not available")
        Assumptions.assumeTrue(
            Files.exists(rokuCast.resolve("local.properties")) ||
                System.getenv("ANDROID_HOME") != null ||
                System.getenv("ANDROID_SDK_ROOT") != null,
            "Android SDK not configured for RokuCast",
        )

        val descriptor = GradleProjectInspector().inspect(
            projectDir = rokuCast,
            modules = listOf(":app"),
            variant = "debug",
        )

        val module = descriptor.modules.single()
        assertThat(module.gradlePath).isEqualTo(":app")
        assertThat(module.variant).isEqualTo("debug")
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
