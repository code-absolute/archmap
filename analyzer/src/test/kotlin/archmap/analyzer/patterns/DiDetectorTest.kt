package archmap.analyzer.patterns

import archmap.analyzer.patterns.DetectorFixture.EdgeKind.PARAMETER
import archmap.analyzer.patterns.DetectorFixture.FixtureEdge
import archmap.analyzer.patterns.DetectorFixture.FixtureType
import archmap.model.Confidence
import archmap.model.EvidenceKind
import archmap.model.PatternKind
import archmap.model.TypeKind
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class DiDetectorTest {
    @Test
    fun `emits high-confidence di group for module with bindings`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType(
                    id = "com.example.di.AppModule",
                    layerId = "di",
                    facts = TypeFacts(annotations = setOf("Module", "InstallIn")),
                ),
                FixtureType("com.example.data.ApiImpl", layerId = "data"),
            ),
            edges = listOf(
                FixtureEdge("com.example.di.AppModule", "com.example.data.ApiImpl", PARAMETER),
            ),
        )

        val group = output.patterns.single { it.pattern == PatternKind.DI }
        assertThat(group.confidence).isEqualTo(Confidence.HIGH)
        assertThat(group.participants).containsExactly("com.example.data.ApiImpl", "com.example.di.AppModule")
    }

    @Test
    fun `assigns app-entry-point role for HiltAndroidApp extending Application`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType(
                    id = "com.example.App",
                    facts = TypeFacts(annotations = setOf("HiltAndroidApp"), supertypes = setOf("Application")),
                ),
            ),
        )

        assertThat(DetectorFixture.rolesOf(output, "com.example.App")).containsExactly("app-entry-point")
    }

    @Test
    fun `does not assign app-entry-point role for AndroidEntryPoint activity`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType(
                    id = "com.example.MainActivity",
                    facts = TypeFacts(annotations = setOf("AndroidEntryPoint"), supertypes = setOf("ComponentActivity")),
                ),
            ),
        )

        assertThat(DetectorFixture.rolesOf(output, "com.example.MainActivity")).containsExactly("view")
    }

    @Test
    fun `does not assign di-module role for qualifier annotation alone`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType("com.example.di.IoDispatcher", layerId = "di", facts = TypeFacts(annotations = setOf("Qualifier"))),
            ),
        )

        assertThat(DetectorFixture.rolesOf(output, "com.example.di.IoDispatcher")).isEmpty()
    }

    @Test
    fun `adds structure evidence on mvvm group for hiltViewModel DI consumption`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType(
                    id = "com.example.ui.HomeScreen",
                    kind = TypeKind.COMPOSABLE_FUNCTION,
                    layerId = "ui",
                    facts = TypeFacts(annotations = setOf("Composable"), usesViewModelFactoryDefault = true),
                ),
                FixtureType(
                    id = "com.example.ui.HomeViewModel",
                    layerId = "ui",
                    facts = TypeFacts(annotations = setOf("HiltViewModel"), supertypes = setOf("ViewModel")),
                ),
            ),
            edges = listOf(FixtureEdge("com.example.ui.HomeScreen", "com.example.ui.HomeViewModel", PARAMETER)),
        )

        val group = output.patterns.single { it.pattern == PatternKind.MVVM }
        assertThat(group.evidence.map { it.kind }).contains(EvidenceKind.STRUCTURE)
    }

    @Test
    fun `emits no di group when module has no resolved references`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType("com.example.di.EmptyModule", layerId = "di", facts = TypeFacts(annotations = setOf("Module"))),
            ),
        )

        assertThat(output.patterns).noneMatch { it.pattern == PatternKind.DI }
    }
}
