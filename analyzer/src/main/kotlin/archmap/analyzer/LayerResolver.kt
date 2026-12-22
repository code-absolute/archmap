package archmap.analyzer

data class LayerRule(
    val id: String,
    val order: Int,
)

val DEFAULT_LAYERS: List<LayerRule> = listOf(
    LayerRule("ui", 0),
    LayerRule("domain", 1),
    LayerRule("data", 2),
    LayerRule("di", 3),
    LayerRule("platform", 4),
    LayerRule("core", 5),
    LayerRule("unclassified", 99),
)

data class LayerOverridesConfig(
    val packages: Map<String, String> = emptyMap(),
    val types: Map<String, String> = emptyMap(),
    val modules: Map<String, String> = emptyMap(),
)

class LayerResolver(
    private val overrides: LayerOverridesConfig = LayerOverridesConfig(),
) {
    private val packageOverrides = overrides.packages.entries
        .map { (prefix, layerId) -> prefix to layerId }
        .sortedByDescending { it.first.length }

    fun resolve(
        typeQualifiedName: String,
        packageName: String,
        modulePath: String,
        outerTypeLayerId: String?,
    ): String {
        overrides.types[typeQualifiedName]?.let { return it }

        val packageMatch = findPackageOverride(packageName)
        if (packageMatch != null) {
            return packageMatch
        }

        val moduleMatch = overrides.modules[modulePath]
        if (moduleMatch != null) {
            return moduleMatch
        }

        if (outerTypeLayerId != null) {
            return outerTypeLayerId
        }

        return classifyByTokens(packageName, modulePath)
    }

    private fun findPackageOverride(packageName: String): String? {
        for ((prefix, layerId) in packageOverrides) {
            if (matchesPackagePrefix(packageName, prefix)) {
                return layerId
            }
        }
        return null
    }

    private fun matchesPackagePrefix(packageName: String, prefix: String): Boolean {
        if (packageName == prefix) return true
        if (packageName.startsWith("$prefix.")) return true
        return false
    }

    private fun classifyByTokens(packageName: String, modulePath: String): String {
        val packageSegments = packageName.split('.').filter { it.isNotBlank() }
        val moduleSegments = modulePath.split(':', '/', '-', '_', '.').filter { it.isNotBlank() }

        val packageMatch = deepestTokenMatch(packageSegments)
        if (packageMatch != null) return packageMatch

        val moduleMatch = deepestTokenMatch(moduleSegments)
        if (moduleMatch != null) return moduleMatch

        return "unclassified"
    }

    private fun deepestTokenMatch(segments: List<String>): String? {
        for (index in segments.indices.reversed()) {
            val layer = tokenToLayer(segments[index])
            if (layer != null) return layer
        }
        return null
    }

    private fun tokenToLayer(token: String): String? {
        return when (token.lowercase()) {
            "ui", "view", "views", "screen", "screens", "compose", "presentation" -> "ui"
            "domain", "usecase", "usecases", "interactor", "interactors", "model", "models" -> "domain"
            "data", "repository", "repositories", "datasource", "datasources", "network", "db", "database", "api" -> "data"
            "di", "injection" -> "di"
            "platform", "infra", "infrastructure", "framework" -> "platform"
            "core", "common", "shared", "util", "utils" -> "core"
            else -> null
        }
    }
}
