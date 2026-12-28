package archmap.analyzer.patterns

import archmap.analyzer.patterns.DetectorSupport.ev
import archmap.analyzer.patterns.DetectorSupport.group
import archmap.analyzer.patterns.DetectorSupport.hasSuffix
import archmap.analyzer.patterns.DetectorSupport.isViewModelType
import archmap.model.Evidence
import archmap.model.EvidenceKind.ANNOTATION
import archmap.model.EvidenceKind.EDGE
import archmap.model.EvidenceKind.LAYER
import archmap.model.EvidenceKind.NAMING
import archmap.model.EvidenceKind.STATE_HOLDER
import archmap.model.EvidenceKind.STRUCTURE
import archmap.model.EvidenceKind.SUPERTYPE
import archmap.model.PatternInstance
import archmap.model.PatternKind
import archmap.model.TypeKind

internal class MvvmGroupDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        return context.typesWithRole("view-model").mapNotNull { viewModel ->
            val facts = context.factsOf(viewModel.id)
            val evidence = mutableListOf<Evidence>()
            if (facts.hasAnnotation("HiltViewModel")) {
                evidence += ev(ANNOTATION, "@HiltViewModel on ViewModel", viewModel.id)
            }
            if (facts.supertypes.any { it.substringAfterLast('.') in DetectorSupport.VIEW_MODEL_SUPERTYPES }) {
                evidence += ev(SUPERTYPE, "Extends ViewModel or AndroidViewModel", viewModel.id)
            }
            val stateTypes = context.resolveStateHolderTypes(viewModel.id)
                .filter { context.hasRole(it.id, "ui-state") }
            if (stateTypes.isNotEmpty()) {
                evidence += ev(STATE_HOLDER, "ViewModel holds UI state", *stateTypes.map { it.id }.toTypedArray())
            }
            val views = context.typesWithRole("view")
                .filter { context.edge(it.id, viewModel.id) != null }
            if (views.isNotEmpty()) {
                evidence += ev(EDGE, "View references ViewModel", *views.map { it.id }.toTypedArray())
            }
            val diViews = views.filter { context.factsOf(it.id).usesViewModelFactoryDefault }
            if (diViews.isNotEmpty()) {
                evidence += ev(
                    STRUCTURE,
                    "View obtains ViewModel via hiltViewModel() or viewModel()",
                    *diViews.map { it.id }.toTypedArray(),
                )
            }
            group(
                id = "mvvm:${viewModel.id}",
                pattern = PatternKind.MVVM,
                participants = listOf(viewModel.id) + stateTypes.map { it.id } + views.map { it.id },
                evidence = evidence,
            )
        }
    }
}

internal class MviGroupDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        return context.typesWithRole("mvi-store").mapNotNull { store ->
            val facts = context.factsOf(store.id)
            val stateTypes = context.resolveStateHolderTypes(store.id)
                .filter { context.hasRole(it.id, "ui-state") }
            val intentTypes = context.types.filter { type ->
                context.hasRole(type.id, "ui-intent") && context.edge(store.id, type.id) != null
            }
            val effectTypes = context.types.filter { type ->
                context.hasRole(type.id, "ui-effect") && context.edge(store.id, type.id) != null
            }
            val views = context.typesWithRole("view")
                .filter { context.edge(it.id, store.id) != null }

            val evidence = mutableListOf<Evidence>()
            if (stateTypes.isNotEmpty()) {
                evidence += ev(STATE_HOLDER, "Store exposes UI state", *stateTypes.map { it.id }.toTypedArray())
            }
            if (facts.hasIntentDispatchMethod) {
                evidence += ev(STRUCTURE, "Store has intent dispatch method", store.id)
            }
            if (intentTypes.isNotEmpty()) {
                evidence += ev(EDGE, "Store references UI intents", *intentTypes.map { it.id }.toTypedArray())
            }
            if (effectTypes.isNotEmpty()) {
                evidence += ev(EDGE, "Store references UI effects", *effectTypes.map { it.id }.toTypedArray())
            }
            if (facts.supertypes.any { it.substringAfterLast('.') in DetectorSupport.VIEW_MODEL_SUPERTYPES }) {
                evidence += ev(SUPERTYPE, "Store extends ViewModel", store.id)
            }
            if (views.isNotEmpty()) {
                evidence += ev(EDGE, "View references store", *views.map { it.id }.toTypedArray())
            }
            group(
                id = "mvi:${store.id}",
                pattern = PatternKind.MVI,
                participants = listOf(store.id) + stateTypes.map { it.id } +
                    intentTypes.map { it.id } + effectTypes.map { it.id } + views.map { it.id },
                evidence = evidence,
            )
        }
    }
}

internal class MvpGroupDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        return context.typesWithRole("presenter").mapNotNull { presenter ->
            val viewInterfaces = context.typesWithRole("view")
                .filter { it.kind == TypeKind.INTERFACE && context.edge(presenter.id, it.id) != null }
            if (viewInterfaces.isEmpty()) return@mapNotNull null

            val implementors = context.types
                .filter { type -> viewInterfaces.any { context.implements(type.id, it.id) } }
                .map { it.id }
            val evidence = mutableListOf<Evidence>(
                ev(NAMING, "Presenter references MVP view interface", presenter.id,
                    *viewInterfaces.map { it.id }.toTypedArray()),
                ev(EDGE, "Presenter -> view interface dependency", presenter.id,
                    *viewInterfaces.map { it.id }.toTypedArray()),
            )
            if (implementors.isNotEmpty()) {
                evidence += ev(SUPERTYPE, "View implementations", *implementors.toTypedArray())
            }
            group(
                id = "mvp:${presenter.id}",
                pattern = PatternKind.MVP,
                participants = listOf(presenter.id) + viewInterfaces.map { it.id } + implementors,
                evidence = evidence,
            )
        }
    }
}

internal class RepositoryGroupDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        val impls = context.typesWithRole("repository-impl")
        return context.typesWithRole("repository").mapNotNull { port ->
            val linkedImpls = impls.filter { context.implements(it.id, port.id) }
            if (linkedImpls.isEmpty()) return@mapNotNull null

            val evidence = mutableListOf<Evidence>()
            for (impl in linkedImpls) {
                evidence += ev(SUPERTYPE, "Implements repository port", impl.id, port.id)
            }
            if (hasSuffix(port.name, DetectorSupport.REPOSITORY_SUFFIXES)) {
                evidence += ev(NAMING, "Port named *Repository or *Repo", port.id)
            }
            group(
                id = "repository:${port.id}",
                pattern = PatternKind.REPOSITORY,
                participants = listOf(port.id) + linkedImpls.map { it.id },
                evidence = evidence,
            )
        }
    }
}

internal class DiGroupDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        return context.typesWithRole("di-module").mapNotNull { module ->
            val facts = context.factsOf(module.id)
            val referenced = context.outgoingOf(module.id)
                .map { it.target }
                .distinct()
            if (referenced.isEmpty()) return@mapNotNull null

            val evidence = mutableListOf<Evidence>()
            for (annotation in listOf("Module", "InstallIn", "EntryPoint")) {
                if (facts.hasAnnotation(annotation)) {
                    evidence += ev(ANNOTATION, "@$annotation on DI module", module.id)
                }
            }
            evidence += ev(
                EDGE,
                "DI module references bound or provided types",
                *referenced.toTypedArray(),
            )
            val injectConstructors = referenced.filter { context.factsOf(it).hasInjectConstructor }
            if (injectConstructors.isNotEmpty()) {
                evidence += ev(
                    STRUCTURE,
                    "Referenced types use @Inject constructor",
                    *injectConstructors.toTypedArray(),
                )
            }
            group(
                id = "di:${module.id}",
                pattern = PatternKind.DI,
                participants = listOf(module.id) + referenced,
                evidence = evidence,
            )
        }
    }
}

internal class CleanArchitectureGroupDetector : PatternDetector {
    private val coreBands = setOf("domain", "data", "ui")
    private val boundaryRoles = setOf(
        "use-case", "interactor", "repository", "repository-impl",
        "view-model", "presenter", "mvi-store",
    )

    override fun detect(context: DetectorContext): List<PatternInstance> {
        return context.diagram.modules.mapNotNull { module ->
            val moduleTypes = context.types.filter { it.moduleId == module.id }
            val bands = coreBands.filter { band -> moduleTypes.any { it.layerId == band } }
            if (bands.size < 2) return@mapNotNull null

            val hasDomainPort = moduleTypes.any { it.layerId == "domain" && context.hasRole(it.id, "repository") }
            val violations = mutableListOf<Pair<String, String>>()
            for (edge in context.edges) {
                val source = context.typeById[edge.source] ?: continue
                val target = context.typeById[edge.target] ?: continue
                if (source.moduleId != module.id || target.moduleId != module.id) continue
                if (context.hasRole(target.id, "repository")) continue
                val violates = when {
                    source.layerId == "domain" && target.layerId in setOf("data", "ui", "platform") -> true
                    source.layerId == "data" && target.layerId == "ui" -> true
                    source.layerId == "ui" && target.layerId == "data" && hasDomainPort -> true
                    else -> false
                }
                if (violates) violations += source.id to target.id
            }

            val evidence = mutableListOf<Evidence>()
            for (band in bands) {
                val typeIds = moduleTypes.filter { it.layerId == band }.take(5).map { it.id }
                evidence += ev(LAYER, "$band band present", *typeIds.toTypedArray())
            }
            if (violations.isEmpty() && bands.size >= 3) {
                val boundaryTypeIds = moduleTypes
                    .filter { type -> boundaryRoles.any { context.hasRole(type.id, it) } }
                    .map { it.id }
                evidence += ev(
                    STRUCTURE,
                    "Core bands present with no dependency-direction violations",
                    *boundaryTypeIds.take(5).toTypedArray(),
                )
            }
            for ((source, target) in violations) {
                val sourceLayer = context.typeById[source]?.layerId
                val targetLayer = context.typeById[target]?.layerId
                evidence += ev(EDGE, "Dependency-direction violation: $sourceLayer -> $targetLayer", source, target)
            }

            val boundaryTypes = moduleTypes.filter { type ->
                boundaryRoles.any { context.hasRole(type.id, it) }
            }.map { it.id }
            val participants = (violations.flatMap { listOf(it.first, it.second) } + boundaryTypes).distinct().sorted()
            group(
                id = "clean-architecture:${module.id}",
                pattern = PatternKind.CLEAN_ARCHITECTURE,
                participants = participants,
                evidence = evidence,
            )
        }
    }
}
