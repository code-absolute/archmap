package archmap.analyzer

import archmap.model.GradleModelDescriptor
import archmap.model.gradleModelDescriptorFromJson
import org.gradle.tooling.GradleConnector
import org.gradle.tooling.ProjectConnection
import java.nio.file.Files
import java.nio.file.Path

class GradleProjectInspectionException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class GradleProjectInspector {
    fun inspect(
        projectDir: Path,
        modules: List<String>?,
        variant: String?,
        javaHome: Path? = null,
    ): GradleModelDescriptor {
        val normalizedProjectDir = projectDir.toAbsolutePath().normalize()
        if (!Files.isDirectory(normalizedProjectDir)) {
            throw GradleProjectInspectionException("Project directory does not exist: $normalizedProjectDir")
        }

        val outputFile = Files.createTempFile("archmap-gradle-model-", ".json")
        val initScript = extractInitScript()
        try {
            runCollector(normalizedProjectDir, initScript, outputFile, modules, variant, javaHome)
            val json = Files.readString(outputFile)
            if (json.isBlank()) {
                throw GradleProjectInspectionException("Gradle model collector produced no output")
            }
            return try {
                gradleModelDescriptorFromJson(json)
            } catch (e: Exception) {
                throw GradleProjectInspectionException("Gradle model descriptor is invalid: ${e.message}", e)
            }
        } finally {
            Files.deleteIfExists(outputFile)
            Files.deleteIfExists(initScript)
        }
    }

    private fun runCollector(
        projectDir: Path,
        initScript: Path,
        outputFile: Path,
        modules: List<String>?,
        variant: String?,
        javaHome: Path?,
    ) {
        val connector = GradleConnector.newConnector().forProjectDirectory(projectDir.toFile())
        val connection: ProjectConnection = connector.connect()
        try {
            val args = mutableListOf(
                "--init-script",
                initScript.toString(),
                "-Darchmap.output=${outputFile.toAbsolutePath().normalize()}",
                "-Darchmap.variant=${variant ?: "debug"}",
            )
            if (!modules.isNullOrEmpty()) {
                args += "-Darchmap.modules=${modules.joinToString(",")}"
            }

            val build = connection.newBuild()
                .forTasks("archmapCollectModel")
                .withArguments(args)
                .setStandardOutput(System.err)
                .setStandardError(System.err)

            if (javaHome != null) {
                build.setJavaHome(javaHome.toFile())
            }

            build.run()
        } catch (e: GradleProjectInspectionException) {
            throw e
        } catch (e: Exception) {
            throw GradleProjectInspectionException("Failed to extract Gradle model: ${e.message}", e)
        } finally {
            connection.close()
        }
    }

    private fun extractInitScript(): Path {
        val resource = javaClass.classLoader.getResourceAsStream("archmap/init.gradle")
            ?: throw GradleProjectInspectionException("Bundled init script resource not found: archmap/init.gradle")
        val temp = Files.createTempFile("archmap-init-", ".gradle")
        resource.use { input ->
            Files.newOutputStream(temp).use { output -> input.copyTo(output) }
        }
        return temp
    }
}
