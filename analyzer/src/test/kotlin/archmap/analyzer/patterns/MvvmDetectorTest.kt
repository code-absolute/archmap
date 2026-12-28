package archmap.analyzer.patterns

import archmap.analyzer.patterns.DetectorFixture.EdgeKind.PARAMETER
import archmap.analyzer.patterns.DetectorFixture.FixtureEdge
import archmap.analyzer.patterns.DetectorFixture.FixtureType
import archmap.model.Confidence
import archmap.model.PatternKind
import archmap.model.TypeKind
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class MvvmDetectorTest {
    @Test
    fun `emits high-confidence mvvm group for compose view viewmodel and ui state`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType(
                    id = "com.example.ui.HomeScreen",
                    kind = TypeKind.COMPOSABLE_FUNCTION,
                    layerId = "ui",
                    facts = TypeFacts(
                        annotations = setOf("Composable"),
                        usesViewModelFactoryDefault = true,
                    ),
                ),
                FixtureType(
                    id = "com.example.ui.HomeViewModel",
                    layerId = "ui",
                    facts = TypeFacts(
                        annotations = setOf("HiltViewModel"),
                        supertypes = setOf("ViewModel"),
                        stateHolders = listOf(StateHolderFact("StateFlow", setOf("HomeUiState"))),
                    ),
                ),
                FixtureType("com.example.ui.HomeUiState", layerId = "ui"),
            ),
            edges = listOf(
                FixtureEdge("com.example.ui.HomeScreen", "com.example.ui.HomeViewModel", PARAMETER),
                FixtureEdge("com.example.ui.HomeViewModel", "com.example.ui.HomeUiState", PARAMETER),
            ),
        )

        val group = output.patterns.single { it.pattern == PatternKind.MVVM }
        assertThat(group.confidence).isEqualTo(Confidence.HIGH)
        assertThat(group.participants).containsExactlyInAnyOrder(
            "com.example.ui.HomeScreen",
            "com.example.ui.HomeViewModel",
            "com.example.ui.HomeUiState",
        )
        assertThat(group.evidence.map { it.kind.name }).contains("ANNOTATION", "SUPERTYPE", "STATE_HOLDER", "EDGE", "STRUCTURE")
    }

    @Test
    fun `emits ui-state role on state type held by viewmodel`() {
        val output = mvvmFixture()

        assertThat(DetectorFixture.rolesOf(output, "com.example.ui.HomeUiState")).containsExactly("ui-state")
    }

    @Test
    fun `does not emit mvvm group without a viewmodel`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType("com.example.ui.HomeScreen", kind = TypeKind.COMPOSABLE_FUNCTION, layerId = "ui"),
            ),
        )

        assertThat(output.patterns).noneMatch { it.pattern == PatternKind.MVVM }
    }

    @Test
    fun `reports mvvm and mvi overlap for a viewmodel with intent channel`() {
        val output = mvvmFixture(
            viewModelFacts = TypeFacts(
                annotations = setOf("HiltViewModel"),
                supertypes = setOf("ViewModel"),
                stateHolders = listOf(StateHolderFact("StateFlow", setOf("HomeUiState"))),
                hasIntentDispatchMethod = true,
                intentDispatchParameterTypes = setOf("HomeIntent"),
            ),
            extraTypes = listOf(FixtureType("com.example.ui.HomeIntent", layerId = "ui")),
            extraEdges = listOf(
                FixtureEdge("com.example.ui.HomeViewModel", "com.example.ui.HomeIntent", PARAMETER),
            ),
        )

        assertThat(output.patterns.map { it.pattern }).contains(PatternKind.MVVM, PatternKind.MVI)
    }

    companion object {
        fun mvvmFixture(
            viewModelFacts: TypeFacts = TypeFacts(
                annotations = setOf("HiltViewModel"),
                supertypes = setOf("ViewModel"),
                stateHolders = listOf(StateHolderFact("StateFlow", setOf("HomeUiState"))),
            ),
            extraTypes: List<FixtureType> = emptyList(),
            extraEdges: List<FixtureEdge> = emptyList(),
        ): DetectionOutput = DetectorFixture.run(
            types = listOf(
                FixtureType("com.example.ui.HomeScreen", kind = TypeKind.COMPOSABLE_FUNCTION, layerId = "ui"),
                FixtureType("com.example.ui.HomeViewModel", layerId = "ui", facts = viewModelFacts),
                FixtureType("com.example.ui.HomeUiState", layerId = "ui"),
            ) + extraTypes,
            edges = listOf(
                FixtureEdge("com.example.ui.HomeScreen", "com.example.ui.HomeViewModel", PARAMETER),
                FixtureEdge("com.example.ui.HomeViewModel", "com.example.ui.HomeUiState", PARAMETER),
            ) + extraEdges,
        )
    }
}
