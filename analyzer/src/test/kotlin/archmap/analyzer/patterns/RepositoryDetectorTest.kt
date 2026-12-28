package archmap.analyzer.patterns

import archmap.analyzer.patterns.DetectorFixture.EdgeKind.FIELD
import archmap.analyzer.patterns.DetectorFixture.EdgeKind.IMPLEMENTS
import archmap.analyzer.patterns.DetectorFixture.FixtureEdge
import archmap.analyzer.patterns.DetectorFixture.FixtureType
import archmap.model.Confidence
import archmap.model.PatternKind
import archmap.model.TypeKind
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RepositoryDetectorTest {
    @Test
    fun `emits high-confidence repository group for port and implementation`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType("com.example.domain.UserRepository", kind = TypeKind.INTERFACE, layerId = "domain"),
                FixtureType("com.example.data.UserRepositoryImpl", layerId = "data"),
                FixtureType("com.example.domain.GetUserUseCase", layerId = "domain"),
            ),
            edges = listOf(
                FixtureEdge("com.example.data.UserRepositoryImpl", "com.example.domain.UserRepository", IMPLEMENTS),
                FixtureEdge("com.example.domain.GetUserUseCase", "com.example.domain.UserRepository", FIELD),
            ),
        )

        val group = output.patterns.single { it.pattern == PatternKind.REPOSITORY }
        assertThat(group.confidence).isEqualTo(Confidence.HIGH)
        assertThat(group.participants).containsExactly(
            "com.example.data.UserRepositoryImpl",
            "com.example.domain.UserRepository",
        )
    }

    @Test
    fun `assigns repository port role when referenced by use case`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType("com.example.domain.UserRepository", kind = TypeKind.INTERFACE, layerId = "domain"),
                FixtureType("com.example.domain.GetUserUseCase", layerId = "domain"),
            ),
            edges = listOf(
                FixtureEdge("com.example.domain.GetUserUseCase", "com.example.domain.UserRepository", FIELD),
            ),
        )

        assertThat(DetectorFixture.rolesOf(output, "com.example.domain.UserRepository")).contains("repository")
    }

    @Test
    fun `assigns repository-impl role by naming and data layer without port`() {
        val output = DetectorFixture.run(
            types = listOf(FixtureType("com.example.data.UserRepositoryImpl", layerId = "data")),
        )

        assertThat(DetectorFixture.rolesOf(output, "com.example.data.UserRepositoryImpl"))
            .containsExactly("repository-impl")
    }

    @Test
    fun `does not emit repository group for lone implementation`() {
        val output = DetectorFixture.run(
            types = listOf(FixtureType("com.example.data.UserRepositoryImpl", layerId = "data")),
        )

        assertThat(output.patterns).noneMatch { it.pattern == PatternKind.REPOSITORY }
    }
}
