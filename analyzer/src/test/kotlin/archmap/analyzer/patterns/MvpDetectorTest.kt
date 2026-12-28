package archmap.analyzer.patterns

import archmap.analyzer.patterns.DetectorFixture.EdgeKind.PARAMETER
import archmap.analyzer.patterns.DetectorFixture.FixtureEdge
import archmap.analyzer.patterns.DetectorFixture.FixtureType
import archmap.model.Confidence
import archmap.model.PatternKind
import archmap.model.TypeKind
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class MvpDetectorTest {
    @Test
    fun `emits mvp group for presenter linked to view interface and implementor`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType("com.example.ui.LoginPresenter", layerId = "ui"),
                FixtureType("com.example.ui.LoginContract.View", name = "View", kind = TypeKind.INTERFACE, layerId = "ui"),
                FixtureType("com.example.ui.LoginActivity", layerId = "ui", facts = TypeFacts(supertypes = setOf("Activity"))),
            ),
            edges = listOf(
                FixtureEdge("com.example.ui.LoginPresenter", "com.example.ui.LoginContract.View", PARAMETER),
                FixtureEdge("com.example.ui.LoginActivity", "com.example.ui.LoginContract.View", DetectorFixture.EdgeKind.IMPLEMENTS),
            ),
        )

        val group = output.patterns.single { it.pattern == PatternKind.MVP }
        assertThat(group.participants).containsExactlyInAnyOrder(
            "com.example.ui.LoginPresenter",
            "com.example.ui.LoginContract.View",
            "com.example.ui.LoginActivity",
        )
    }

    @Test
    fun `assigns presenter role only when linked to view interface`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType("com.example.ui.LoginPresenter", layerId = "ui"),
                FixtureType("com.example.ui.LoginContract.View", name = "View", kind = TypeKind.INTERFACE, layerId = "ui"),
            ),
            edges = listOf(
                FixtureEdge("com.example.ui.LoginPresenter", "com.example.ui.LoginContract.View", PARAMETER),
            ),
        )

        assertThat(DetectorFixture.rolesOf(output, "com.example.ui.LoginPresenter")).isEqualTo(setOf("presenter"))
    }

    @Test
    fun `does not emit mvp group for presenter without view interface`() {
        val output = DetectorFixture.run(
            types = listOf(FixtureType("com.example.ui.LoginPresenter", layerId = "ui")),
        )

        assertThat(output.patterns).noneMatch { it.pattern == PatternKind.MVP }
    }

    @Test
    fun `computes high confidence with supertype evidence from view implementor`() {
        val output = DetectorFixture.run(
            types = listOf(
                FixtureType("com.example.ui.LoginPresenter", layerId = "ui"),
                FixtureType("com.example.ui.LoginView", kind = TypeKind.INTERFACE, layerId = "ui"),
                FixtureType("com.example.ui.LoginActivity", layerId = "ui"),
            ),
            edges = listOf(
                FixtureEdge("com.example.ui.LoginPresenter", "com.example.ui.LoginView", PARAMETER),
                FixtureEdge("com.example.ui.LoginActivity", "com.example.ui.LoginView", DetectorFixture.EdgeKind.IMPLEMENTS),
            ),
        )

        val group = output.patterns.single { it.pattern == PatternKind.MVP }
        assertThat(group.confidence).isEqualTo(Confidence.HIGH)
    }
}
