package archmap.analyzer.patterns

import archmap.model.Evidence
import archmap.model.EvidenceKind
import archmap.model.PatternInstance
import archmap.model.PatternKind
import archmap.model.TypeNode

internal object DetectorSupport {
    val VIEW_MODEL_SUPERTYPES = setOf("ViewModel", "AndroidViewModel")
    val ANDROID_VIEW_SUPERTYPES = setOf("Activity", "ComponentActivity", "Fragment", "View")
    val UI_STATE_SUFFIXES = listOf("UiState", "ScreenState", "ViewState")
    val REPOSITORY_SUFFIXES = listOf("Repository", "Repo")
    val REPOSITORY_IMPL_PATTERNS = listOf("RepositoryImpl", "Repository")

    fun hasSuffix(name: String, suffixes: List<String>): Boolean =
        suffixes.any { name.endsWith(it, ignoreCase = true) }

    fun isUiStateCandidate(type: TypeNode): Boolean =
        hasSuffix(type.name, UI_STATE_SUFFIXES) || type.layerId in setOf("ui", "core")

    fun isViewModelType(context: DetectorContext, typeId: String): Boolean {
        val facts = context.factsOf(typeId)
        return facts.supertypes.any { it.substringAfterLast('.') in VIEW_MODEL_SUPERTYPES } ||
            facts.hasAnnotation("HiltViewModel")
    }

    fun isViewType(context: DetectorContext, typeId: String): Boolean {
        val facts = context.factsOf(typeId)
        return facts.supertypes.any { it.substringAfterLast('.') in ANDROID_VIEW_SUPERTYPES } ||
            facts.supertypes.any {
                val simple = it.substringAfterLast('.')
                simple.endsWith("Activity") || simple.endsWith("Fragment")
            }
    }

    fun ev(kind: EvidenceKind, summary: String, vararg typeIds: String): Evidence =
        EvidenceRules.evidence(kind, summary, typeIds.toList())

    fun group(
        id: String,
        pattern: PatternKind,
        participants: Collection<String>,
        evidence: List<Evidence>,
    ): PatternInstance? {
        val uniqueEvidence = EvidenceRules.deduplicate(evidence)
        val confidence = EvidenceRules.confidence(uniqueEvidence) ?: return null
        return PatternInstance(
            id = id,
            pattern = pattern,
            confidence = confidence,
            participants = participants.distinct().sorted(),
            evidence = uniqueEvidence,
        )
    }
}
