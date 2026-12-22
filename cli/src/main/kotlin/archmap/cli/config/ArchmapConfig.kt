package archmap.cli.config

import kotlinx.serialization.Serializable

const val CURRENT_CONFIG_VERSION: Int = 1

val DEFAULT_LAYER_IDS: Set<String> = setOf("ui", "domain", "data", "di", "platform", "core", "unclassified")

@Serializable
data class ArchmapConfig(
    val configVersion: Int,
    val inputs: InputsConfig = InputsConfig(),
    val layers: LayersConfig = LayersConfig(),
    val coverage: CoverageConfig = CoverageConfig(),
    val tests: TestsConfig = TestsConfig(),
)

@Serializable
data class InputsConfig(
    val modules: List<String>? = null,
    val variant: String? = null,
    val modelFile: String? = null,
)

@Serializable
data class LayersConfig(
    val overrides: LayerOverrides = LayerOverrides(),
)

@Serializable
data class LayerOverrides(
    val packages: Map<String, String> = emptyMap(),
    val types: Map<String, String> = emptyMap(),
    val modules: Map<String, String> = emptyMap(),
)

@Serializable
data class CoverageConfig(
    val reports: List<String> = emptyList(),
)

@Serializable
data class TestsConfig(
    val include: List<String> = emptyList(),
    val exclude: List<String> = emptyList(),
)
