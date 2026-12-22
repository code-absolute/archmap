package archmap.analyzer

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class LayerResolverTest {
    private val resolver = LayerResolver()

    @Test
    fun `classifies by package token with deepest match winning`() {
        val layer = resolver.resolve(
            typeQualifiedName = "com.example.feature.ui.HomeViewModel",
            packageName = "com.example.feature.ui",
            modulePath = ":feature:cast",
            outerTypeLayerId = null,
        )

        assertThat(layer).isEqualTo("ui")
    }

    @Test
    fun `type override wins over package override`() {
        val resolver = LayerResolver(
            LayerOverridesConfig(
                packages = mapOf("com.example.ui" to "ui"),
                types = mapOf("com.example.ui.HomeViewModel" to "domain"),
            ),
        )

        val layer = resolver.resolve(
            typeQualifiedName = "com.example.ui.HomeViewModel",
            packageName = "com.example.ui",
            modulePath = ":app",
            outerTypeLayerId = null,
        )

        assertThat(layer).isEqualTo("domain")
    }

    @Test
    fun `outer type inheritance applies when no direct rule matches`() {
        val layer = resolver.resolve(
            typeQualifiedName = "com.example.ui.HomeViewModel.State",
            packageName = "com.example.ui",
            modulePath = ":app",
            outerTypeLayerId = "ui",
        )

        assertThat(layer).isEqualTo("ui")
    }
}
