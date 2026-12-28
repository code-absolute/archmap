package archmap.analyzer.patterns

import archmap.analyzer.patterns.DetectorFixture.EdgeKind.FIELD
import archmap.analyzer.patterns.DetectorFixture.FixtureEdge
import archmap.analyzer.patterns.DetectorFixture.FixtureType
import archmap.model.TypeKind
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class UseCaseDetectorTest {
    @Test
    fun `assigns use-case role for domain use case with invoke callable and port dependency`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType("com.example.domain.GetUserUseCase", layerId = "domain", facts = TypeFacts(hasInvokeStyleCallable = true)),
                FixtureType("com.example.domain.UserRepository", kind = TypeKind.INTERFACE, layerId = "domain"),
            ),
            edges = listOf(
                FixtureEdge("com.example.domain.GetUserUseCase", "com.example.domain.UserRepository", FIELD),
            ),
        )

        assertThat(DetectorFixture.rolesOf(output, "com.example.domain.GetUserUseCase")).contains("use-case")
    }

    @Test
    fun `assigns interactor role for interactor naming`() {
        val output = DetectorFixture.run(
            types = listOf(FixtureType("com.example.domain.LoadFeedInteractor", layerId = "domain")),
        )

        assertThat(DetectorFixture.rolesOf(output, "com.example.domain.LoadFeedInteractor")).contains("interactor")
    }

    @Test
    fun `assigns low-confidence naming role without domain layer or callable`() {
        val output = DetectorFixture.run(
            types = listOf(FixtureType("com.example.RandomUseCase")),
        )

        assertThat(DetectorFixture.rolesOf(output, "com.example.RandomUseCase")).containsExactly("use-case")
    }

    @Test
    fun `does not emit standalone use-case pattern group`() {
        val output = DetectorFixture.run(
            types = listOf(FixtureType("com.example.domain.GetUserUseCase", layerId = "domain", facts = TypeFacts(hasInvokeStyleCallable = true))),
        )

        assertThat(output.patterns).isEmpty()
    }
}
