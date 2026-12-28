package archmap.analyzer.patterns

import archmap.analyzer.patterns.DetectorFixture.EdgeKind.IMPLEMENTS
import archmap.analyzer.patterns.DetectorFixture.EdgeKind.PARAMETER
import archmap.analyzer.patterns.DetectorFixture.FixtureEdge
import archmap.analyzer.patterns.DetectorFixture.FixtureType
import archmap.model.Confidence
import archmap.model.EvidenceKind
import archmap.model.PatternKind
import archmap.model.TypeKind
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CleanArchitectureDetectorTest {
    @Test
    fun `emits high-confidence clean architecture group for layered feature`() {
        val output = DetectorFixture.run(
            types = cleanTypes(),
            edges = listOf(
                FixtureEdge(UI_SCREEN, UI_VIEW_MODEL, PARAMETER),
                FixtureEdge(UI_VIEW_MODEL, DOMAIN_USE_CASE, PARAMETER),
                FixtureEdge(DOMAIN_USE_CASE, DOMAIN_PORT, PARAMETER),
                FixtureEdge(DATA_IMPL, DOMAIN_PORT, IMPLEMENTS),
            ),
        )

        val group = output.patterns.single { it.pattern == PatternKind.CLEAN_ARCHITECTURE }
        assertThat(group.confidence).isEqualTo(Confidence.HIGH)
        assertThat(group.evidence.map { it.kind }).contains(EvidenceKind.STRUCTURE)
    }

    @Test
    fun `flags dependency-direction violation as edge evidence`() {
        val output = DetectorFixture.run(
            types = cleanTypes(),
            edges = listOf(
                FixtureEdge(UI_SCREEN, UI_VIEW_MODEL, PARAMETER),
                FixtureEdge(DOMAIN_USE_CASE, DATA_IMPL, PARAMETER),
                FixtureEdge(DATA_IMPL, DOMAIN_PORT, IMPLEMENTS),
            ),
        )

        val group = output.patterns.single { it.pattern == PatternKind.CLEAN_ARCHITECTURE }
        assertThat(group.evidence).anySatisfy { evidence ->
            assertThat(evidence.kind).isEqualTo(EvidenceKind.EDGE)
            assertThat(evidence.summary).contains("violation")
        }
    }

    @Test
    fun `does not emit clean architecture group for single-layer module`() {
        val output = DetectorFixture.run(
            types = listOf(FixtureType(UI_SCREEN, layerId = "ui")),
        )

        assertThat(output.patterns).noneMatch { it.pattern == PatternKind.CLEAN_ARCHITECTURE }
    }

    @Test
    fun `emits clean architecture group for two core bands with boundary roles`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType(DOMAIN_USE_CASE, layerId = "domain", facts = TypeFacts(hasInvokeStyleCallable = true)),
                FixtureType(DATA_IMPL, layerId = "data"),
            ),
            edges = listOf(FixtureEdge(DATA_IMPL, DOMAIN_USE_CASE, PARAMETER)),
        )

        val group = output.patterns.single { it.pattern == PatternKind.CLEAN_ARCHITECTURE }
        assertThat(group.participants).contains(DOMAIN_USE_CASE)
    }

    companion object {
        private const val UI_SCREEN = "com.example.ui.HomeScreen"
        private const val UI_VIEW_MODEL = "com.example.ui.HomeViewModel"
        private const val DOMAIN_USE_CASE = "com.example.domain.GetUserUseCase"
        private const val DOMAIN_PORT = "com.example.domain.UserRepository"
        private const val DATA_IMPL = "com.example.data.UserRepositoryImpl"

        fun cleanTypes(): List<FixtureType> = listOf(
            FixtureType(UI_SCREEN, kind = TypeKind.COMPOSABLE_FUNCTION, layerId = "ui"),
            FixtureType(UI_VIEW_MODEL, layerId = "ui", facts = TypeFacts(supertypes = setOf("ViewModel"))),
            FixtureType(DOMAIN_USE_CASE, layerId = "domain", facts = TypeFacts(hasInvokeStyleCallable = true)),
            FixtureType(DOMAIN_PORT, kind = TypeKind.INTERFACE, layerId = "domain"),
            FixtureType(DATA_IMPL, layerId = "data"),
        )
    }
}
