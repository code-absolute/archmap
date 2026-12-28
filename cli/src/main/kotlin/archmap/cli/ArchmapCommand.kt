package archmap.cli

import archmap.cli.config.ConfigException
import archmap.cli.config.ConfigLoader
import archmap.cli.config.LoadedConfig
import archmap.analyzer.GradleProjectInspectionException
import archmap.analyzer.GradleProjectInspector
import archmap.analyzer.LayerOverridesConfig
import archmap.analyzer.SourceAnalyzer
import archmap.analyzer.layout.ElkLayoutEngine
import archmap.model.ArchitectureDiagram
import archmap.model.architectureDiagramFromJson
import archmap.model.toJsonString
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.optional
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.isDirectory

open class ArchmapCommand : CliktCommand(name = "archmap") {
    override fun help(context: Context): String = "Generate an architecture diagram for a Kotlin/Java repository."

    private val repoArg: String? by argument(name = "REPO", help = "Repository root to analyze").optional()

    private val configPath: String? by option("--config", help = "Path to YAML config")

    private val outDirArg: String? by option("--out", help = "Output directory")

    private val coverageReports: List<String> by option("--coverage", help = "Coverage XML report path (repeatable)").multiple()

    private val openOutput: Boolean by option("--open", help = "Open the generated HTML report")
        .flag(default = false)

    override fun run() {
        try {
            runCommand()
        } catch (e: ConfigException) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(ExitCodes.BAD_INPUT)
        } catch (e: AnalysisException) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(ExitCodes.ANALYSIS_FAILED)
        } catch (e: ProgramResult) {
            throw e
        } catch (e: Exception) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(ExitCodes.ANALYSIS_FAILED)
        }
    }

    private fun runCommand() {
        val repoRoot = Path.of(repoArg ?: ".").toAbsolutePath().normalize()
        if (!repoRoot.exists() || !repoRoot.isDirectory()) {
            throw ConfigException("Repository path does not exist or is not a directory: $repoRoot")
        }

        val loadedConfig = configPath?.let { ConfigLoader.load(Path.of(it)) }
        val resolvedCoverage = resolveCoverageReports(loadedConfig)
        ConfigLoader.validateCoverageReports(resolvedCoverage)

        val outputDirectory = Path.of(outDirArg ?: ".").toAbsolutePath().normalize()
        ensureWritableOutputDir(outputDirectory)

        val loaded = loadDiagram(repoRoot, loadedConfig, resolvedCoverage)
        if (loaded.types.isEmpty()) {
            throw AnalysisException("No types found. Check REPO and inputs.modules filters.")
        }
        val diagram = ElkLayoutEngine.layout(loaded)

        val json = diagram.toJsonString()
        val html = renderViewerHtml(diagram)

        val jsonPath = outputDirectory.resolve("architecture.json")
        val htmlPath = outputDirectory.resolve("architecture.html")
        atomicWrite(jsonPath, json)
        atomicWrite(htmlPath, html)

        if (openOutput) {
            openHtml(htmlPath)
        }
    }

    private fun resolveCoverageReports(loadedConfig: LoadedConfig?): List<Path> {
        val configured = loadedConfig?.resolveCoverageReports(emptyList()) ?: emptyList()
        val cli = coverageReports.map { Path.of(it).toAbsolutePath().normalize() }
        return configured + cli
    }

    private fun loadDiagram(
        repoRoot: Path,
        loadedConfig: LoadedConfig?,
        coverageReportPaths: List<Path>,
    ): ArchitectureDiagram {
        val modelFile = loadedConfig?.resolveModelFile()
        if (modelFile != null) {
            if (!Files.exists(modelFile) || !Files.isRegularFile(modelFile)) {
                throw ConfigException("inputs.modelFile not found or not a file: $modelFile")
            }
            val content = try {
                Files.readString(modelFile)
            } catch (e: Exception) {
                throw ConfigException("inputs.modelFile is not readable: $modelFile (${e.message})")
            }
            val diagram = try {
                architectureDiagramFromJson(content)
            } catch (e: Exception) {
                throw ConfigException("inputs.modelFile is not valid architecture JSON: $modelFile (${e.message})")
            }
            val coverageResult = archmap.analyzer.CoverageIngestor.ingest(
                reportPaths = coverageReportPaths,
                types = diagram.types,
                sourceRoots = emptyList(),
            )
            for (warning in coverageResult.warnings) {
                echo("Warning: $warning", err = true)
            }
            return archmap.analyzer.CoverageIngestor.apply(diagram, coverageResult)
        }

        val modules = loadedConfig?.config?.inputs?.modules
        val variant = loadedConfig?.config?.inputs?.variant
        val descriptor = try {
            GradleProjectInspector().inspect(
                projectDir = repoRoot,
                modules = modules,
                variant = variant,
            )
        } catch (e: GradleProjectInspectionException) {
            val variantError = missingVariantMessage(e)
            if (variantError != null) {
                throw ConfigException(variantError)
            }
            throw AnalysisException("Failed to inspect Gradle project: ${e.message}")
        }

        val projectName = repoRoot.fileName?.toString()?.ifBlank { "project" } ?: "project"
        val layerOverrides = loadedConfig?.config?.layers?.overrides?.let {
            LayerOverridesConfig(
                packages = it.packages,
                types = it.types,
                modules = it.modules,
            )
        } ?: LayerOverridesConfig()
        return try {
            SourceAnalyzer().analyze(
                descriptor = descriptor,
                projectName = projectName,
                layerOverrides = layerOverrides,
                coverageReportPaths = coverageReportPaths,
            )
        } catch (e: Exception) {
            throw AnalysisException("Analysis failed: ${e.message}")
        }
    }

    private fun ensureWritableOutputDir(dir: Path) {
        try {
            dir.createDirectories()
        } catch (e: Exception) {
            throw ConfigException("Output directory is not writable: $dir (${e.message})")
        }
        if (!Files.isWritable(dir)) {
            throw ConfigException("Output directory is not writable: $dir")
        }
    }

    private fun atomicWrite(target: Path, content: String) {
        val parent = target.parent ?: Path.of(".")
        parent.createDirectories()
        val temp = Files.createTempFile(parent, "${target.fileName}.", ".tmp")
        try {
            Files.writeString(temp, content)
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
            } catch (e: Exception) {
                Files.deleteIfExists(temp)
                throw e
            }
        }
    }

    protected open fun loadViewerTemplate(): String {
        val resource = ArchmapCommand::class.java.getResource("/archmap/viewer-template.html")
        if (resource == null) {
            throw AnalysisException("Viewer template not found: archmap/viewer-template.html")
        }
        return try {
            resource.readText()
        } catch (e: Exception) {
            throw AnalysisException("Viewer template is not readable: ${e.message}")
        }
    }

    private fun renderViewerHtml(diagram: ArchitectureDiagram): String {
        val template = loadViewerTemplate()
        return renderViewerHtml(template, diagram)
    }

    internal fun renderViewerHtml(template: String, diagram: ArchitectureDiagram): String {
        val marker = """<script id="archmap-data" type="application/json">__ARCHMAP_DATA__</script>"""
        if (template.split(marker).size - 1 != 1) {
            throw AnalysisException("Viewer template must contain exactly one archmap-data script slot")
        }
        val json = diagram.toJsonString().replace("<", "\\u003c")
        return template.replace(marker, """<script id="archmap-data" type="application/json">$json</script>""")
    }

    private fun openHtml(path: Path) {
        val os = System.getProperty("os.name").lowercase()
        val command = when {
            os.contains("mac") -> listOf("open", path.toString())
            os.contains("win") -> listOf("cmd", "/c", "start", "", path.toString())
            else -> listOf("xdg-open", path.toString())
        }
        try {
            ProcessBuilder(command).start()
        } catch (e: Exception) {
            echo("Warning: could not open HTML report: ${e.message}", err = true)
        }
    }

}

internal fun missingVariantMessage(e: Throwable): String? {
    val message = generateSequence(e) { it.cause }
        .mapNotNull { it.message }
        .firstOrNull { it.contains("Requested variant '") && it.contains("Available variants:") }
        ?: return null
    return message.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.contains("Requested variant '") && it.contains("Available variants:") }
        ?: message.trim()
}
