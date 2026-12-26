package archmap.analyzer

import archmap.model.GradleModelDescriptor
import archmap.model.GradleModuleKind
import archmap.model.GradleModuleDescriptor
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class SourceAnalyzerTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `analyzes kotlin source roots into types and edges`() {
        val src = tempDir.resolve("src/main/kotlin/com/example")
        Files.createDirectories(src)
        Files.writeString(
            src.resolve("Sample.kt"),
            """
            package com.example

            interface Repo {
                fun get(name: String): String
            }

            class RepoImpl(private val name: String) : Repo {
                override fun get(name: String): String = name
            }
            """.trimIndent(),
        )

        val descriptor = GradleModelDescriptor(
            projectDir = tempDir.toAbsolutePath().normalize().toString(),
            modules = listOf(
                GradleModuleDescriptor(
                    gradlePath = ":app",
                    kind = GradleModuleKind.JVM,
                    sourceRoots = listOf(tempDir.resolve("src/main/kotlin").toString()),
                    classpath = emptyList(),
                    jdkHome = System.getProperty("java.home"),
                ),
            ),
        )

        val diagram = SourceAnalyzer().analyze(descriptor, "sample")

        assertThat(diagram.types.map { it.id }).contains("com.example.Repo", "com.example.RepoImpl")
    }

    @Test
    fun `emits implements edge for interface implementation`() {
        val src = tempDir.resolve("src/main/kotlin/com/example")
        Files.createDirectories(src)
        Files.writeString(
            src.resolve("Sample.kt"),
            """
            package com.example

            interface Repo
            class RepoImpl : Repo
            """.trimIndent(),
        )

        val descriptor = GradleModelDescriptor(
            projectDir = tempDir.toAbsolutePath().normalize().toString(),
            modules = listOf(
                GradleModuleDescriptor(
                    gradlePath = ":app",
                    kind = GradleModuleKind.JVM,
                    sourceRoots = listOf(tempDir.resolve("src/main/kotlin").toString()),
                    classpath = emptyList(),
                    jdkHome = System.getProperty("java.home"),
                ),
            ),
        )

        val diagram = SourceAnalyzer().analyze(descriptor, "sample")

        assertThat(diagram.edges).anyMatch { edge ->
            edge.source == "com.example.RepoImpl" && edge.target == "com.example.Repo" && edge.counts.implements == 1
        }
    }
}
