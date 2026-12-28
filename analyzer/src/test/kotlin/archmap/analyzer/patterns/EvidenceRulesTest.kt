package archmap.analyzer.patterns

import archmap.model.Confidence
import archmap.model.EvidenceKind.ANNOTATION
import archmap.model.EvidenceKind.EDGE
import archmap.model.EvidenceKind.NAMING
import archmap.model.EvidenceKind.STRUCTURE
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class EvidenceRulesTest {
    @Test
    fun `strong signal with two signals yields high confidence`() {
        val evidence = listOf(
            EvidenceRules.evidence(ANNOTATION, "@HiltViewModel"),
            EvidenceRules.evidence(NAMING, "ends with ViewModel"),
        )

        assertThat(EvidenceRules.confidence(evidence)).isEqualTo(Confidence.HIGH)
    }

    @Test
    fun `single strong signal yields medium confidence`() {
        val evidence = listOf(EvidenceRules.evidence(EDGE, "references port"))

        assertThat(EvidenceRules.confidence(evidence)).isEqualTo(Confidence.MEDIUM)
    }

    @Test
    fun `two weak signals yield medium confidence`() {
        val evidence = listOf(
            EvidenceRules.evidence(NAMING, "ends with Repository"),
            EvidenceRules.evidence(archmap.model.EvidenceKind.LAYER, "in domain layer"),
        )

        assertThat(EvidenceRules.confidence(evidence)).isEqualTo(Confidence.MEDIUM)
    }

    @Test
    fun `single weak signal yields low confidence`() {
        val evidence = listOf(EvidenceRules.evidence(NAMING, "ends with Presenter"))

        assertThat(EvidenceRules.confidence(evidence)).isEqualTo(Confidence.LOW)
    }

    @Test
    fun `no evidence yields null confidence`() {
        assertThat(EvidenceRules.confidence(emptyList())).isNull()
    }

    @Test
    fun `deduplicates identical evidence`() {
        val item = EvidenceRules.evidence(STRUCTURE, "single invoke", listOf("com.example.UseCase"))

        assertThat(EvidenceRules.deduplicate(listOf(item, item))).containsExactly(item)
    }
}
