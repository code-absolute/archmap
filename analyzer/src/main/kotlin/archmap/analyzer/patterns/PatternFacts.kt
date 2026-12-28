package archmap.analyzer.patterns

import archmap.model.Confidence
import archmap.model.Evidence
import archmap.model.EvidenceKind

data class StateHolderFact(
    val container: String,
    val referencedTypeNames: Set<String>,
)

data class TypeFacts(
    val annotations: Set<String> = emptySet(),
    val supertypes: Set<String> = emptySet(),
    val hasInvokeStyleCallable: Boolean = false,
    val hasIntentDispatchMethod: Boolean = false,
    val intentDispatchParameterTypes: Set<String> = emptySet(),
    val stateHolders: List<StateHolderFact> = emptyList(),
    val usesViewModelFactoryDefault: Boolean = false,
    val hasInjectConstructor: Boolean = false,
) {
    fun hasSupertype(simpleName: String): Boolean = simpleName in supertypes

    fun hasAnnotation(simpleName: String): Boolean = simpleName in annotations

    fun hasStateHolderOf(vararg typeNames: String): Boolean = stateHolders.any { holder ->
        holder.referencedTypeNames.any { name -> name in typeNames }
    }
}

object EvidenceRules {
    private val STRONG_KINDS = setOf(
        EvidenceKind.ANNOTATION,
        EvidenceKind.SUPERTYPE,
        EvidenceKind.EDGE,
        EvidenceKind.STATE_HOLDER,
        EvidenceKind.CONFIG,
        EvidenceKind.STRUCTURE,
    )

    fun deduplicate(evidence: List<Evidence>): List<Evidence> {
        val seen = linkedSetOf<Triple<EvidenceKind, String, List<String>>>()
        val result = mutableListOf<Evidence>()
        for (item in evidence) {
            val key = Triple(item.kind, item.summary, item.typeIds)
            if (seen.add(key)) result += item
        }
        return result
    }

    fun confidence(evidence: List<Evidence>): Confidence? {
        val items = deduplicate(evidence)
        if (items.isEmpty()) return null
        val strongCount = items.count { it.kind in STRONG_KINDS }
        return when {
            strongCount >= 1 && items.size >= 2 -> Confidence.HIGH
            strongCount >= 1 || items.size >= 2 -> Confidence.MEDIUM
            else -> Confidence.LOW
        }
    }

    fun evidence(kind: EvidenceKind, summary: String, typeIds: List<String> = emptyList()): Evidence =
        Evidence(kind = kind, summary = summary, typeIds = typeIds)
}
