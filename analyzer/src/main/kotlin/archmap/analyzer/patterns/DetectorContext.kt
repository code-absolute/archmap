package archmap.analyzer.patterns

import archmap.model.ArchitectureDiagram
import archmap.model.Confidence
import archmap.model.Edge
import archmap.model.PatternInstance
import archmap.model.TypeNode

class DetectorContext(
    val diagram: ArchitectureDiagram,
    val facts: Map<String, TypeFacts>,
) {
    val types: List<TypeNode> = diagram.types
    val typeById: Map<String, TypeNode> = types.associateBy { it.id }
    val edges: List<Edge> = diagram.edges
    private val roles = types.associate { it.id to linkedSetOf<String>() }
        .toMutableMap()
    private val outgoing = edges.groupBy { it.source }
    private val bySimpleName: Map<String, List<TypeNode>> = types.groupBy { it.name }

    fun factsOf(typeId: String): TypeFacts = facts[typeId] ?: TypeFacts()

    fun addRole(typeId: String, role: String) {
        roles[typeId]?.add(role)
    }

    fun rolesOf(typeId: String): Set<String> = roles[typeId].orEmpty()

    fun hasRole(typeId: String, role: String): Boolean = role in rolesOf(typeId)

    fun edge(source: String, target: String): Edge? =
        outgoing[source]?.firstOrNull { it.target == target }

    fun outgoingOf(typeId: String): List<Edge> = outgoing[typeId].orEmpty()

    fun implements(typeId: String, supertypeId: String): Boolean =
        (edge(typeId, supertypeId)?.counts?.implements ?: 0) > 0

    fun typesWithRole(role: String): List<TypeNode> =
        types.filter { hasRole(it.id, role) }

    fun typesBySimpleName(name: String): List<TypeNode> =
        bySimpleName[name].orEmpty()

    fun resolveStateHolderTypes(typeId: String): List<TypeNode> {
        val result = linkedSetOf<TypeNode>()
        for (holder in factsOf(typeId).stateHolders) {
            for (name in holder.referencedTypeNames) {
                result.addAll(typesBySimpleName(name))
            }
        }
        return result.toList()
    }
}

data class DetectionOutput(
    val types: List<TypeNode>,
    val patterns: List<PatternInstance>,
)

interface PatternDetector {
    fun detect(context: DetectorContext): List<PatternInstance>
}

class PatternDetectorRunner(
    private val detectors: List<PatternDetector> = DEFAULT_DETECTORS,
) {
    fun detect(diagram: ArchitectureDiagram, facts: Map<String, TypeFacts>): DetectionOutput {
        val context = DetectorContext(diagram, facts)
        val instances = mutableListOf<PatternInstance>()
        for (detector in detectors) {
            instances += detector.detect(context)
        }

        val unique = instances
            .distinctBy { it.pattern to it.participants.toSet() }
            .sortedWith(
                compareByDescending<PatternInstance> { confidenceWeight(it.confidence) }
                    .thenBy { it.pattern.name }
                    .thenBy { it.id },
            )

        val updatedTypes = diagram.types.map { type ->
            type.copy(roles = context.rolesOf(type.id).sorted())
        }
        return DetectionOutput(types = updatedTypes, patterns = unique)
    }

    private fun confidenceWeight(confidence: Confidence): Int = when (confidence) {
        Confidence.HIGH -> 3
        Confidence.MEDIUM -> 2
        Confidence.LOW -> 1
    }

    companion object {
        val DEFAULT_DETECTORS: List<PatternDetector> = listOf(
            ViewRoleDetector(),
            UseCaseRoleDetector(),
            DiRoleDetector(),
            ViewModelRoleDetector(),
            UiStateRoleDetector(),
            RepositoryPortRoleDetector(),
            RepositoryImplRoleDetector(),
            MviStoreRoleDetector(),
            IntentEffectRoleDetector(),
            PresenterRoleDetector(),
            MvvmGroupDetector(),
            MviGroupDetector(),
            MvpGroupDetector(),
            RepositoryGroupDetector(),
            DiGroupDetector(),
            CleanArchitectureGroupDetector(),
        )
    }
}
