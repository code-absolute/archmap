package archmap.analyzer.patterns

import archmap.analyzer.patterns.DetectorFixture.EdgeKind.PARAMETER
import archmap.analyzer.patterns.DetectorFixture.FixtureEdge
import archmap.analyzer.patterns.DetectorFixture.FixtureType
import archmap.model.Confidence
import archmap.model.PatternKind
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class MviDetectorTest {
    @Test
    fun `emits high-confidence mvi group for store with state dispatch and intent`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType(
                    id = "com.example.ui.FeedStore",
                    layerId = "ui",
                    facts = TypeFacts(
                        supertypes = setOf("ViewModel"),
                        stateHolders = listOf(StateHolderFact("StateFlow", setOf("FeedUiState"))),
                        hasIntentDispatchMethod = true,
                        intentDispatchParameterTypes = setOf("FeedIntent"),
                    ),
                ),
                FixtureType("com.example.ui.FeedUiState", layerId = "ui"),
                FixtureType("com.example.ui.FeedIntent", layerId = "ui"),
            ),
            edges = listOf(
                FixtureEdge("com.example.ui.FeedStore", "com.example.ui.FeedUiState", PARAMETER),
                FixtureEdge("com.example.ui.FeedStore", "com.example.ui.FeedIntent", PARAMETER),
            ),
        )

        val group = output.patterns.single { it.pattern == PatternKind.MVI }
        assertThat(group.confidence).isEqualTo(Confidence.HIGH)
    }

    @Test
    fun `assigns mvi-store and ui-intent roles`() {
        val output = storeFixture()

        assertThat(DetectorFixture.rolesOf(output, "com.example.ui.FeedStore")).contains("mvi-store")
        assertThat(DetectorFixture.rolesOf(output, "com.example.ui.FeedIntent")).contains("ui-intent")
    }

    @Test
    fun `does not emit mvi for viewmodel with state holder but no intent channel`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType(
                    id = "com.example.ui.FeedViewModel",
                    layerId = "ui",
                    facts = TypeFacts(
                        supertypes = setOf("ViewModel"),
                        stateHolders = listOf(StateHolderFact("StateFlow", setOf("FeedUiState"))),
                    ),
                ),
                FixtureType("com.example.ui.FeedUiState", layerId = "ui"),
            ),
        )

        assertThat(output.patterns).noneMatch { it.pattern == PatternKind.MVI }
    }

    companion object {
        fun storeFixture(): DetectionOutput = DetectorFixture.run(
            types = listOf(
                FixtureType(
                    id = "com.example.ui.FeedStore",
                    layerId = "ui",
                    facts = TypeFacts(
                        supertypes = setOf("ViewModel"),
                        stateHolders = listOf(StateHolderFact("StateFlow", setOf("FeedUiState"))),
                        hasIntentDispatchMethod = true,
                    ),
                ),
                FixtureType("com.example.ui.FeedUiState", layerId = "ui"),
                FixtureType("com.example.ui.FeedIntent", layerId = "ui"),
            ),
            edges = listOf(
                FixtureEdge("com.example.ui.FeedStore", "com.example.ui.FeedUiState", PARAMETER),
                FixtureEdge("com.example.ui.FeedStore", "com.example.ui.FeedIntent", PARAMETER),
            ),
        )
    }
}
