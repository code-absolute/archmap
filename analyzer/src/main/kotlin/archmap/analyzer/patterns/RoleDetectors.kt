package archmap.analyzer.patterns

import archmap.analyzer.patterns.DetectorSupport.ev
import archmap.analyzer.patterns.DetectorSupport.hasSuffix
import archmap.analyzer.patterns.DetectorSupport.isViewType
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
import archmap.model.TypeKind

internal class ViewRoleDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        for (type in context.types) {
            val evidence = mutableListOf<Evidence>()
            val facts = context.factsOf(type.id)
            when {
                type.kind == TypeKind.COMPOSABLE_FUNCTION -> {
                    evidence += ev(ANNOTATION, "@Composable top-level screen/view function", type.id)
                    evidence += ev(NAMING, "Name ends with Screen or View", type.id)
                }
                isViewType(context, type.id) -> {
                    evidence += ev(SUPERTYPE, "Extends Android Activity, Fragment, or View", type.id)
                    if (facts.hasAnnotation("AndroidEntryPoint")) {
                        evidence += ev(ANNOTATION, "@AndroidEntryPoint on Android view", type.id)
                    }
                }
            }
            if (EvidenceRules.confidence(evidence) != null) {
                context.addRole(type.id, "view")
            }
        }
        return emptyList()
    }
}

internal class ViewModelRoleDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        for (type in context.types) {
            val facts = context.factsOf(type.id)
            val evidence = mutableListOf<Evidence>()
            if (facts.supertypes.any { it.substringAfterLast('.') in DetectorSupport.VIEW_MODEL_SUPERTYPES }) {
                evidence += ev(SUPERTYPE, "Extends ViewModel or AndroidViewModel", type.id)
            }
            if (facts.hasAnnotation("HiltViewModel")) {
                evidence += ev(ANNOTATION, "@HiltViewModel on ViewModel", type.id)
            }
            val stateTypes = context.resolveStateHolderTypes(type.id)
                .filter { DetectorSupport.isUiStateCandidate(it) }
            if (stateTypes.isNotEmpty()) {
                evidence += ev(
                    STATE_HOLDER,
                    "Exposes state holder of a UI state type",
                    *stateTypes.map { it.id }.toTypedArray(),
                )
            }
            if (evidence.isEmpty() && type.name.endsWith("ViewModel", ignoreCase = true)) {
                evidence += ev(NAMING, "Name ends with ViewModel", type.id)
                if (type.layerId == "ui") evidence += ev(LAYER, "Located in ui layer", type.id)
            }
            if (EvidenceRules.confidence(evidence) != null) {
                context.addRole(type.id, "view-model")
            }
        }
        return emptyList()
    }
}

internal class UiStateRoleDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        val viewModels = context.typesWithRole("view-model")
        val stateHolderNames = viewModels
            .flatMap { context.factsOf(it.id).stateHolders }
            .flatMap { it.referencedTypeNames }
            .toSet()
        for (type in context.types) {
            val evidence = mutableListOf<Evidence>()
            val namedUiState = hasSuffix(type.name, DetectorSupport.UI_STATE_SUFFIXES)
            if (type.name in stateHolderNames && DetectorSupport.isUiStateCandidate(type)) {
                val holders = viewModels.filter { vm ->
                    context.factsOf(vm.id).stateHolders.any { holder ->
                        type.name in holder.referencedTypeNames
                    }
                }
                if (holders.isNotEmpty()) {
                    evidence += ev(
                        STATE_HOLDER,
                        "Held by detected ViewModel state holder",
                        type.id,
                        *holders.map { it.id }.toTypedArray(),
                    )
                }
                val referencedBy = holders.filter { context.edge(it.id, type.id) != null }
                if (referencedBy.isNotEmpty()) {
                    evidence += ev(
                        EDGE,
                        "Referenced by a detected ViewModel state holder",
                        type.id,
                        *referencedBy.map { it.id }.toTypedArray(),
                    )
                }
            }
            if (namedUiState) {
                evidence += ev(NAMING, "Name ends with UiState, ScreenState, or ViewState", type.id)
                if (type.layerId == "ui") evidence += ev(LAYER, "Located in ui layer", type.id)
            }
            if (EvidenceRules.confidence(evidence) != null) {
                context.addRole(type.id, "ui-state")
            }
        }
        return emptyList()
    }
}

internal class UseCaseRoleDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        for (type in context.types) {
            val (role, suffix) = when {
                type.name.endsWith("UseCase", ignoreCase = true) -> "use-case" to "UseCase"
                type.name.endsWith("Interactor", ignoreCase = true) -> "interactor" to "Interactor"
                else -> continue
            }
            val facts = context.factsOf(type.id)
            val evidence = mutableListOf<Evidence>(
                ev(NAMING, "Name ends with $suffix", type.id),
            )
            if (type.layerId == "domain") {
                evidence += ev(LAYER, "Located in domain layer", type.id)
            }
            if (facts.hasInvokeStyleCallable) {
                evidence += ev(STRUCTURE, "Single invoke-style callable", type.id)
            }
            val domainDependencies = context.outgoingOf(type.id)
                .mapNotNull { context.typeById[it.target] }
                .filter { target ->
                    hasSuffix(target.name, DetectorSupport.REPOSITORY_SUFFIXES + "DataSource") ||
                        (target.layerId == "domain" && target.kind == TypeKind.INTERFACE)
                }
                .map { it.id }
                .distinct()
            if (domainDependencies.isNotEmpty()) {
                evidence += ev(EDGE, "Depends on domain port or repository", *domainDependencies.toTypedArray())
            }
            if (EvidenceRules.confidence(evidence) != null) {
                context.addRole(type.id, role)
            }
        }
        return emptyList()
    }
}

internal class DiRoleDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        for (type in context.types) {
            val facts = context.factsOf(type.id)
            val moduleEvidence = mutableListOf<Evidence>()
            for (annotation in listOf("Module", "InstallIn", "EntryPoint")) {
                if (facts.hasAnnotation(annotation)) {
                    moduleEvidence += ev(ANNOTATION, "@$annotation on DI module", type.id)
                }
            }
            if (hasSuffix(type.name, listOf("Module", "Bindings"))) {
                moduleEvidence += ev(NAMING, "Name ends with Module or Bindings", type.id)
                if (type.layerId == "di") {
                    moduleEvidence += ev(LAYER, "Located in di layer", type.id)
                }
            }
            if (EvidenceRules.confidence(moduleEvidence) != null) {
                context.addRole(type.id, "di-module")
            }

            val entryPointEvidence = mutableListOf<Evidence>()
            if (facts.hasAnnotation("HiltAndroidApp")) {
                entryPointEvidence += ev(ANNOTATION, "@HiltAndroidApp on application entry point", type.id)
            }
            if (facts.supertypes.any { it.substringAfterLast('.') == "Application" }) {
                entryPointEvidence += ev(SUPERTYPE, "Extends Application", type.id)
            }
            if (EvidenceRules.confidence(entryPointEvidence) != null) {
                context.addRole(type.id, "app-entry-point")
            }
        }
        return emptyList()
    }
}

internal class RepositoryPortRoleDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        for (type in context.types) {
            if (type.kind != TypeKind.INTERFACE || !hasSuffix(type.name, DetectorSupport.REPOSITORY_SUFFIXES)) {
                continue
            }
            val evidence = mutableListOf<Evidence>(
                ev(NAMING, "Interface named *Repository or *Repo", type.id),
            )
            if (type.layerId == "domain") {
                evidence += ev(LAYER, "Located in domain layer", type.id)
            }
            val consumers = context.types.filter { consumer ->
                consumer.id != type.id &&
                    (context.hasRole(consumer.id, "use-case") || context.hasRole(consumer.id, "interactor") || context.hasRole(consumer.id, "view-model")) &&
                    context.outgoingOf(consumer.id).any { it.target == type.id }
            }
            if (consumers.isNotEmpty()) {
                evidence += ev(
                    EDGE,
                    "Referenced by a use case, interactor, or view model",
                    *consumers.map { it.id }.toTypedArray(),
                )
            }
            if (EvidenceRules.confidence(evidence) != null) {
                context.addRole(type.id, "repository")
            }
        }
        return emptyList()
    }
}

internal class RepositoryImplRoleDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        val ports = context.typesWithRole("repository")
        for (type in context.types) {
            if (type.kind == TypeKind.INTERFACE) continue
            val implementedPorts = ports.filter { context.implements(type.id, it.id) }
            val matchingName = hasSuffix(type.name, DetectorSupport.REPOSITORY_IMPL_PATTERNS) ||
                ("Default" in type.name && hasSuffix(type.name, DetectorSupport.REPOSITORY_SUFFIXES))
            if (implementedPorts.isEmpty() && !matchingName) continue

            val evidence = mutableListOf<Evidence>()
            if (implementedPorts.isNotEmpty()) {
                evidence += ev(
                    SUPERTYPE,
                    "Implements repository port",
                    *implementedPorts.map { it.id }.toTypedArray(),
                )
            }
            if (matchingName) {
                evidence += ev(NAMING, "Name matches repository implementation convention", type.id)
            }
            if (type.layerId == "data") {
                evidence += ev(LAYER, "Located in data layer", type.id)
            }
            if (EvidenceRules.confidence(evidence) != null) {
                context.addRole(type.id, "repository-impl")
            }
        }
        return emptyList()
    }
}

internal class MviStoreRoleDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        for (type in context.types) {
            val facts = context.factsOf(type.id)
            val viewModelBase = isViewModelType(context, type.id)
            val storeByName = hasSuffix(type.name, listOf("Store"))
            if (!viewModelBase && !storeByName) continue

            val stateTypes = context.resolveStateHolderTypes(type.id)
                .filter { context.hasRole(it.id, "ui-state") || hasSuffix(it.name, DetectorSupport.UI_STATE_SUFFIXES) }
            val intentTargets = context.outgoingOf(type.id)
                .mapNotNull { context.typeById[it.target] }
                .filter { hasSuffix(it.name, listOf("Intent", "Action", "Event")) }
                .map { it.id }
                .distinct()
            if (stateTypes.isEmpty() || (!facts.hasIntentDispatchMethod && intentTargets.isEmpty())) continue

            val evidence = mutableListOf<Evidence>(
                ev(STATE_HOLDER, "Exposes StateFlow/State of a UI state type", *stateTypes.map { it.id }.toTypedArray()),
            )
            if (facts.hasIntentDispatchMethod) {
                evidence += ev(STRUCTURE, "Intent dispatch method", type.id)
            }
            if (intentTargets.isNotEmpty()) {
                evidence += ev(EDGE, "References intent-like types", *intentTargets.toTypedArray())
            }
            if (facts.supertypes.any { it.substringAfterLast('.') in DetectorSupport.VIEW_MODEL_SUPERTYPES }) {
                evidence += ev(SUPERTYPE, "Extends ViewModel or AndroidViewModel", type.id)
            }
            if (facts.hasAnnotation("HiltViewModel")) {
                evidence += ev(ANNOTATION, "@HiltViewModel on store", type.id)
            }
            if (EvidenceRules.confidence(evidence) != null) {
                context.addRole(type.id, "mvi-store")
            }
        }
        return emptyList()
    }
}

internal class IntentEffectRoleDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        val stores = context.typesWithRole("mvi-store")
        for (type in context.types) {
            val isIntent = hasSuffix(type.name, listOf("Intent", "Action", "Event"))
            val isEffect = hasSuffix(type.name, listOf("Effect", "SideEffect"))
            if (!isIntent && !isEffect) continue

            val evidence = mutableListOf<Evidence>()
            val referencingStores = stores.filter { store ->
                val facts = context.factsOf(store.id)
                context.edge(store.id, type.id) != null ||
                    facts.intentDispatchParameterTypes.contains(type.name) ||
                    facts.stateHolders.any { holder -> type.name in holder.referencedTypeNames }
            }
            if (referencingStores.isNotEmpty()) {
                evidence += ev(
                    EDGE,
                    "Referenced by a detected MVI store",
                    *referencingStores.map { it.id }.toTypedArray(),
                )
            }
            evidence += ev(
                NAMING,
                if (isIntent) "Name ends with Intent, Action, or Event" else "Name ends with Effect or SideEffect",
                type.id,
            )
            if (type.layerId == "ui") {
                evidence += ev(LAYER, "Located in ui layer", type.id)
            }
            if (EvidenceRules.confidence(evidence) != null) {
                context.addRole(type.id, if (isIntent) "ui-intent" else "ui-effect")
            }
        }
        return emptyList()
    }
}

internal class PresenterRoleDetector : PatternDetector {
    override fun detect(context: DetectorContext): List<PatternInstance> {
        val presenterCandidates = context.types.filter { hasSuffix(it.name, listOf("Presenter")) }
        val mvpViewInterfaces = context.types.filter { type ->
            type.kind == TypeKind.INTERFACE &&
                (type.name == "View" || hasSuffix(type.name, listOf("View"))) &&
                (type.layerId == "ui" || presenterCandidates.any { context.edge(it.id, type.id) != null })
        }

        for (view in mvpViewInterfaces) {
            val evidence = mutableListOf<Evidence>(
                ev(NAMING, "MVP view interface named *View or Contract.View", view.id),
            )
            if (view.layerId == "ui") evidence += ev(LAYER, "Located in ui layer", view.id)
            val presenters = presenterCandidates.filter { context.edge(it.id, view.id) != null }
            if (presenters.isNotEmpty()) {
                evidence += ev(
                    EDGE,
                    "Referenced by a presenter",
                    *presenters.map { it.id }.toTypedArray(),
                )
            }
            if (EvidenceRules.confidence(evidence) != null) {
                context.addRole(view.id, "view")
            }
        }

        for (presenter in presenterCandidates) {
            val linkedViews = context.typesWithRole("view")
                .filter { it.kind == TypeKind.INTERFACE && context.edge(presenter.id, it.id) != null }
            val evidence = mutableListOf<Evidence>(
                ev(NAMING, "Name ends with Presenter", presenter.id),
            )
            if (presenter.layerId == "ui") evidence += ev(LAYER, "Located in ui layer", presenter.id)
            if (linkedViews.isNotEmpty()) {
                evidence += ev(
                    EDGE,
                    "References an MVP view interface",
                    *linkedViews.map { it.id }.toTypedArray(),
                )
            }
            if (EvidenceRules.confidence(evidence) != null) {
                context.addRole(presenter.id, "presenter")
            }
        }
        return emptyList()
    }
}
