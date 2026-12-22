package archmap.cli.config

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import java.nio.file.Files
import java.nio.file.Path

class ConfigException(message: String) : RuntimeException(message)

object ConfigLoader {
    private val yaml = Yaml(configuration = YamlConfiguration(strictMode = false))

    fun load(configPath: Path): LoadedConfig {
        val normalizedPath = configPath.toAbsolutePath().normalize()
        if (!Files.exists(normalizedPath)) {
            throw ConfigException("Config file not found: $normalizedPath")
        }
        if (!Files.isRegularFile(normalizedPath)) {
            throw ConfigException("Config path is not a file: $normalizedPath")
        }

        val content = try {
            Files.readString(normalizedPath)
        } catch (e: Exception) {
            throw ConfigException("Config file is not readable: $normalizedPath (${e.message})")
        }

        val config = try {
            yaml.decodeFromString(ArchmapConfig.serializer(), content)
        } catch (e: Exception) {
            throw ConfigException("Config file is malformed: $normalizedPath (${e.message})")
        }

        validate(config, normalizedPath)
        return LoadedConfig(config = config, path = normalizedPath)
    }

    fun validate(config: ArchmapConfig, configPath: Path) {
        if (config.configVersion != CURRENT_CONFIG_VERSION) {
            throw ConfigException(
                "Unsupported configVersion: ${config.configVersion} (supported: $CURRENT_CONFIG_VERSION)"
            )
        }

        val overrideEntries = config.layers.overrides.packages.entries +
            config.layers.overrides.types.entries +
            config.layers.overrides.modules.entries
        for ((key, layerId) in overrideEntries) {
            if (layerId !in DEFAULT_LAYER_IDS) {
                throw ConfigException("Unknown layer id '$layerId' in override for '$key'")
            }
        }

        config.inputs.modules?.forEach { module ->
            if (module.isBlank()) {
                throw ConfigException("inputs.modules contains a blank entry")
            }
        }

        config.coverage.reports.forEach { report ->
            if (report.isBlank()) {
                throw ConfigException("coverage.reports contains a blank entry")
            }
        }
    }

    fun resolvePath(base: Path, value: String): Path {
        val path = Path.of(value)
        val resolved = if (path.isAbsolute) path else base.resolve(path)
        return resolved.normalize()
    }

    fun validateCoverageReports(paths: List<Path>) {
        for (path in paths) {
            if (!Files.exists(path)) {
                throw ConfigException("Declared coverage report not found: $path")
            }
            if (!Files.isRegularFile(path)) {
                throw ConfigException("Declared coverage report is not a file: $path")
            }
            if (!Files.isReadable(path)) {
                throw ConfigException("Declared coverage report is not readable: $path")
            }
        }
    }
}

data class LoadedConfig(
    val config: ArchmapConfig,
    val path: Path,
) {
    val baseDir: Path = path.parent ?: Path.of(".").toAbsolutePath().normalize()

    fun resolveModelFile(): Path? = config.inputs.modelFile?.let { ConfigLoader.resolvePath(baseDir, it) }

    fun resolveCoverageReports(extraReports: List<String>): List<Path> {
        val configured = config.coverage.reports.map { ConfigLoader.resolvePath(baseDir, it) }
        val extra = extraReports.map { ConfigLoader.resolvePath(Path.of(".").toAbsolutePath().normalize(), it) }
        return configured + extra
    }
}
