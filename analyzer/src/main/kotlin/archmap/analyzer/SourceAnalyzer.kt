package archmap.analyzer

import archmap.analyzer.patterns.PatternDetectorRunner
import archmap.analyzer.patterns.PatternFactCollector
import archmap.analyzer.patterns.TypeFacts
import archmap.model.ArchitectureDiagram
import archmap.model.CoverageReports
import archmap.model.DiagramLayout
import archmap.model.Edge
import archmap.model.EdgeCounts
import archmap.model.ExternalSupertype
import archmap.model.GeneratorInfo
import archmap.model.GradleModelDescriptor
import archmap.model.Layer
import archmap.model.Module
import archmap.model.Project
import archmap.model.SupertypeRelation
import archmap.model.TypeKind
import archmap.model.TypeNode
import com.intellij.openapi.Disposable
import com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaClassKind
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolOrigin
import org.jetbrains.kotlin.analysis.api.scopes.declaredMemberScope
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.standalone.buildStandaloneAnalysisAPISession
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtLibraryModule
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtSdkModule
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtSourceModule
import org.jetbrains.kotlin.config.ApiVersion
import org.jetbrains.kotlin.config.LanguageVersion
import org.jetbrains.kotlin.config.LanguageVersionSettings
import org.jetbrains.kotlin.config.LanguageVersionSettingsImpl
import org.jetbrains.kotlin.platform.jvm.JvmPlatforms
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.psiUtil.visibilityModifierType
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class SourceAnalyzer {
    fun analyze(
        descriptor: GradleModelDescriptor,
        projectName: String,
        layerOverrides: LayerOverridesConfig = LayerOverridesConfig(),
        coverageReportPaths: List<Path> = emptyList(),
    ): ArchitectureDiagram {
        val disposable = Disposer.newDisposable("archmap-analysis")
        try {
            return analyzeWithDisposable(descriptor, projectName, layerOverrides, coverageReportPaths, disposable)
        } finally {
            Disposer.dispose(disposable)
        }
    }

    private fun analyzeWithDisposable(
        descriptor: GradleModelDescriptor,
        projectName: String,
        layerOverrides: LayerOverridesConfig,
        coverageReportPaths: List<Path>,
        disposable: Disposable,
    ): ArchitectureDiagram {
        val session = buildStandaloneAnalysisAPISession(disposable) {
            buildKtModuleProvider {
                platform = JvmPlatforms.defaultJvmPlatform
                val jdkHome = descriptor.modules.firstNotNullOfOrNull { it.jdkHome }?.let(Path::of)
                    ?: Path.of(System.getProperty("java.home"))
                val jdkModule = buildKtSdkModule {
                    platform = JvmPlatforms.defaultJvmPlatform
                    addBinaryRootsFromJdkHome(jdkHome, isJre = true)
                    libraryName = "jdk"
                }

                val libraryModule = buildKtLibraryModule {
                    platform = JvmPlatforms.defaultJvmPlatform
                    libraryName = "dependencies"
                    val seen = linkedSetOf<Path>()
                    for (module in descriptor.modules) {
                        for (classpathEntry in module.classpath) {
                            val path = Path.of(classpathEntry)
                            if (Files.exists(path)) {
                                seen.add(path)
                            }
                        }
                    }
                    for (path in seen) {
                        addBinaryRoot(path)
                    }
                    addRegularDependency(jdkModule)
                }

                addModule(jdkModule)
                addModule(libraryModule)

                for (module in descriptor.modules) {
                    val sourceRoots = module.sourceRoots.map(Path::of).filter(Files::exists)
                    if (sourceRoots.isEmpty()) continue
                    val sourceModule = buildKtSourceModule {
                        platform = JvmPlatforms.defaultJvmPlatform
                        moduleName = module.gradlePath
                        languageVersionSettings = languageVersionSettingsFor(module.languageVersion, module.apiVersion)
                        addSourceRoots(sourceRoots)
                        addSourceVirtualFiles(collectVirtualFiles(sourceRoots))
                        addRegularDependency(jdkModule)
                        addRegularDependency(libraryModule)
                    }
                    addModule(sourceModule)
                }
            }
        }

        val modules = descriptor.modules.map { module ->
            Module(
                id = module.gradlePath,
                name = module.gradlePath.removePrefix(":").ifBlank { "root" },
                dir = module.gradlePath.removePrefix(":").replace(':', '/'),
            )
        }

        val layerResolver = LayerResolver(layerOverrides)
        val collected = mutableListOf<CollectedType>()
        val sourceRootToModule = descriptor.modules.flatMap { module ->
            module.sourceRoots.map { root -> Path.of(root).toAbsolutePath().normalize().toString() to module.gradlePath }
        }.toMap()

        for ((_, psiFiles) in session.modulesWithFiles) {
            if (psiFiles.isEmpty()) continue
            for (psiFile in psiFiles) {
                val ktFile = psiFile as? KtFile ?: continue
                val filePathNormalized = ktFile.virtualFilePath.replace('\\', '/')
                val modulePath = findModulePath(filePathNormalized, sourceRootToModule) ?: continue
                val moduleDescriptor = descriptor.modules.firstOrNull { it.gradlePath == modulePath }
                val moduleDir = moduleDescriptor?.gradlePath?.removePrefix(":")?.replace(':', '/').orEmpty()
                val packageName = ktFile.packageFqName.asString()
                val filePath = relativeFilePath(descriptor.projectDir, ktFile.virtualFilePath, moduleDir)
                if (isGeneratedPath(filePath)) continue
                val isTest = isTestPath(filePath)

                for (declaration in ktFile.declarations) {
                    val classOrObject = declaration as? KtClassOrObject ?: continue
                    collectType(
                        declaration = classOrObject,
                        modulePath = modulePath,
                        packageName = packageName,
                        filePath = filePath,
                        outerTypeId = null,
                        outerLayerId = null,
                        isTestSource = isTest,
                        layerResolver = layerResolver,
                        out = collected,
                    )
                }

                collectComposableFunctions(
                    ktFile = ktFile,
                    modulePath = modulePath,
                    packageName = packageName,
                    filePath = filePath,
                    isTestSource = isTest,
                    layerResolver = layerResolver,
                    out = collected,
                )
            }
        }

        val byId = linkedMapOf<String, CollectedType>()
        for (type in collected) {
            val existing = byId[type.node.id]
            if (existing != null) {
                System.err.println(
                    "Warning: duplicate type id '${type.node.id}' from '${type.node.filePath}' conflicts with '${existing.node.filePath}'; keeping first",
                )
                continue
            }
            byId[type.node.id] = type
        }

        val knownIds = byId.keys
        val typeNodes = mutableListOf<TypeNode>()
        val factsById = linkedMapOf<String, TypeFacts>()
        val edgeAccumulator = linkedMapOf<Pair<String, String>, EdgeCountsAccumulator>()

        for (entry in byId.values) {
            val node = entry.node
            val externalSupertypes = mutableListOf<ExternalSupertype>()
            val declaration = entry.declaration
            if (declaration != null) {
                factsById[node.id] = PatternFactCollector.collect(declaration)
                analyze(declaration) {
                    val symbol = declaration.symbol
                    if (symbol is KaClassSymbol) {
                        for (superType in symbol.superTypes) {
                            val classId = (superType as? KaClassType)?.classId?.asSingleFqName()?.asString()
                            if (classId == null) continue
                            if (isSkippableSupertype(classId)) continue
                            val superSymbol = (superType as? KaClassType)?.symbol as? KaClassSymbol
                            val relation = when (superSymbol?.classKind) {
                                KaClassKind.INTERFACE -> SupertypeRelation.IMPLEMENTS
                                KaClassKind.CLASS, KaClassKind.ENUM_CLASS, KaClassKind.ANNOTATION_CLASS -> SupertypeRelation.EXTENDS
                                else -> if (symbol.classKind == KaClassKind.INTERFACE) SupertypeRelation.IMPLEMENTS else SupertypeRelation.EXTENDS
                            }
                            if (classId in knownIds) {
                                addEdge(edgeAccumulator, node.id, classId, relation)
                            } else {
                                externalSupertypes += ExternalSupertype(name = classId, relation = relation)
                            }
                        }
                        collectReferenceEdgesFromScope(
                            constructors = symbol.declaredMemberScope.constructors.toList(),
                            callables = symbol.declaredMemberScope.callables.toList(),
                            sourceId = node.id,
                            knownIds = knownIds,
                            edges = edgeAccumulator,
                        )
                    } else if (symbol is KaNamedFunctionSymbol) {
                        collectReferenceEdgesFromScope(
                            constructors = emptyList(),
                            callables = listOf(symbol),
                            sourceId = node.id,
                            knownIds = knownIds,
                            edges = edgeAccumulator,
                        )
                    }
                }
            }

            typeNodes += node.copy(externalSupertypes = externalSupertypes.distinct())
        }

        val edges = edgeAccumulator.entries
            .map { (key, counts) -> counts.toEdge(source = key.first, target = key.second) }
            .sortedWith(compareBy({ it.source }, { it.target }))

        val sortedTypes = typeNodes.sortedBy { it.id }
        val sourceRoots = descriptor.modules.flatMap { module -> module.sourceRoots.map(Path::of) }
        val coverageResult = CoverageIngestor.ingest(
            reportPaths = coverageReportPaths,
            types = sortedTypes,
            sourceRoots = sourceRoots,
        )
        for (warning in coverageResult.warnings) {
            System.err.println("Warning: $warning")
        }
        val baseDiagram = ArchitectureDiagram(
            generator = GeneratorInfo(name = "archmap", version = "0.1.0"),
            project = Project(name = projectName, analyzedAt = Instant.now().toString()),
            coverageReports = CoverageReports(provided = 0),
            modules = modules,
            layers = DEFAULT_LAYERS.map { Layer(id = it.id, name = layerDisplayName(it.id), order = it.order) },
            types = sortedTypes,
            edges = edges,
            patterns = emptyList(),
            layout = DiagramLayout(),
        )
        val detection = PatternDetectorRunner().detect(
            diagram = baseDiagram,
            facts = factsById,
        )
        return CoverageIngestor.apply(
            baseDiagram.copy(types = detection.types, patterns = detection.patterns),
            coverageResult,
        )
    }

    private fun collectType(
        declaration: KtClassOrObject,
        modulePath: String,
        packageName: String,
        filePath: String?,
        outerTypeId: String?,
        outerLayerId: String?,
        isTestSource: Boolean,
        layerResolver: LayerResolver,
        out: MutableList<CollectedType>,
    ) {
        val name = declaration.name ?: return
        val qualifiedName = declaration.fqName?.asString() ?: buildQualifiedName(packageName, outerTypeId, name)
        val kind = typeKind(declaration)
        val isCompanion = declaration is KtObjectDeclaration && declaration.isCompanion()
        val layerId = layerResolver.resolve(
            typeQualifiedName = qualifiedName,
            packageName = packageName,
            modulePath = modulePath,
            outerTypeLayerId = outerLayerId,
        )

        out += CollectedType(
            node = TypeNode(
                id = qualifiedName,
                name = name,
                kind = kind,
                moduleId = modulePath,
                packageName = packageName,
                outerTypeId = outerTypeId,
                isCompanion = isCompanion,
                isTest = isTestSource,
                layerId = layerId,
                filePath = filePath,
                externalSupertypes = emptyList(),
                coverage = null,
                roles = emptyList(),
            ),
            declaration = declaration,
        )

        for (child in declaration.declarations) {
            val childClassOrObject = child as? KtClassOrObject ?: continue
            collectType(
                declaration = childClassOrObject,
                modulePath = modulePath,
                packageName = packageName,
                filePath = filePath,
                outerTypeId = qualifiedName,
                outerLayerId = layerId,
                isTestSource = isTestSource,
                layerResolver = layerResolver,
                out = out,
            )
        }
    }

    private fun collectComposableFunctions(
        ktFile: KtFile,
        modulePath: String,
        packageName: String,
        filePath: String?,
        isTestSource: Boolean,
        layerResolver: LayerResolver,
        out: MutableList<CollectedType>,
    ) {
        for (declaration in ktFile.declarations) {
            val function = declaration as? KtNamedFunction ?: continue
            val name = function.name ?: continue
            if (!name.endsWith("Screen") && !name.endsWith("View")) continue
            if (!function.isTopLevel) continue
            if (!isPublic(function)) continue
            if (!hasComposableAnnotation(function)) continue
            val qualifiedName = function.fqName?.asString() ?: buildQualifiedName(packageName, null, name)
            val layerId = layerResolver.resolve(
                typeQualifiedName = qualifiedName,
                packageName = packageName,
                modulePath = modulePath,
                outerTypeLayerId = null,
            )
            out += CollectedType(
                node = TypeNode(
                    id = qualifiedName,
                    name = name,
                    kind = TypeKind.COMPOSABLE_FUNCTION,
                    moduleId = modulePath,
                    packageName = packageName,
                    outerTypeId = null,
                    isCompanion = false,
                    isTest = isTestSource,
                    layerId = layerId,
                    filePath = filePath,
                    externalSupertypes = emptyList(),
                    coverage = null,
                    roles = emptyList(),
                ),
                declaration = function,
            )
        }
    }

    private fun isPublic(function: KtNamedFunction): Boolean {
        val modifier = function.visibilityModifierType()?.value
        return modifier == null || modifier == "public"
    }

    private fun hasComposableAnnotation(function: KtNamedFunction): Boolean {
        return function.annotationEntries.any { entry ->
            val shortName = entry.shortName?.asString()
            shortName == "Composable"
        }
    }

    private fun isSkippableSupertype(classId: String): Boolean {
        return classId == "kotlin.Any" || classId == "java.lang.Object" || classId == "kotlin.Enum" || classId == "java.lang.Enum" || classId == "kotlin.Annotation"
    }

    private fun collectReferenceEdgesFromScope(
        constructors: List<org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol>,
        callables: List<org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol>,
        sourceId: String,
        knownIds: Set<String>,
        edges: MutableMap<Pair<String, String>, EdgeCountsAccumulator>,
    ) {
        val seenFieldTargets = mutableSetOf<String>()
        val seenParamTargets = mutableSetOf<String>()
        val seenReturnTargets = mutableSetOf<String>()

        for (ctor in constructors) {
            for (param in ctor.valueParameters) {
                recordTypeReferences(param.returnType, sourceId, knownIds, seenParamTargets) { target ->
                    addEdge(edges, sourceId, target, EdgeKind.PARAMETER)
                }
            }
        }

        for (callable in callables) {
            when (callable) {
                is KaNamedFunctionSymbol -> {
                    for (param in callable.valueParameters) {
                        recordTypeReferences(param.returnType, sourceId, knownIds, seenParamTargets) { target ->
                            addEdge(edges, sourceId, target, EdgeKind.PARAMETER)
                        }
                    }
                    recordTypeReferences(callable.returnType, sourceId, knownIds, seenReturnTargets) { target ->
                        addEdge(edges, sourceId, target, EdgeKind.RETURN)
                    }
                }
                else -> {
                    // properties / fields
                    recordTypeReferences(callable.returnType, sourceId, knownIds, seenFieldTargets) { target ->
                        addEdge(edges, sourceId, target, EdgeKind.FIELD)
                    }
                }
            }
        }
    }

    private fun recordTypeReferences(
        type: KaType,
        sourceId: String,
        knownIds: Set<String>,
        seen: MutableSet<String>,
        onTarget: (String) -> Unit,
    ) {
        for (classId in referencedClassIds(type)) {
            if (classId == sourceId) continue
            if (classId !in knownIds) continue
            if (seen.add(classId)) onTarget(classId)
        }
    }

    private fun referencedClassIds(type: KaType): Set<String> {
        val out = linkedSetOf<String>()
        collectClassIds(type, out)
        return out
    }

    private fun collectClassIds(type: KaType, out: MutableSet<String>) {
        val classType = type as? KaClassType ?: return
        val classId = classType.classId.asSingleFqName().asString()
        if (!classId.startsWith("kotlin.") && !classId.startsWith("java.") && !classId.startsWith("javax.")) {
            out += classId
        }
        for (arg in classType.typeArguments) {
            val argType = arg.type ?: continue
            collectClassIds(argType, out)
        }
    }

    private fun addEdge(
        edges: MutableMap<Pair<String, String>, EdgeCountsAccumulator>,
        source: String,
        target: String,
        kind: EdgeKind,
    ) {
        if (source == target) return
        val acc = edges.getOrPut(source to target) { EdgeCountsAccumulator() }
        acc.increment(kind)
    }

    private fun addEdge(
        edges: MutableMap<Pair<String, String>, EdgeCountsAccumulator>,
        source: String,
        target: String,
        relation: SupertypeRelation,
    ) {
        val kind = when (relation) {
            SupertypeRelation.EXTENDS -> EdgeKind.EXTENDS
            SupertypeRelation.IMPLEMENTS -> EdgeKind.IMPLEMENTS
        }
        addEdge(edges, source, target, kind)
    }

    private fun typeKind(declaration: KtClassOrObject): TypeKind {
        return when (declaration) {
            is KtObjectDeclaration -> TypeKind.OBJECT
            is KtClass -> when {
                declaration.isInterface() -> TypeKind.INTERFACE
                declaration.isEnum() -> TypeKind.ENUM
                declaration.isAnnotation() -> TypeKind.ANNOTATION_CLASS
                else -> TypeKind.CLASS
            }
            else -> TypeKind.CLASS
        }
    }

    private fun buildQualifiedName(packageName: String, outerTypeId: String?, name: String): String {
        if (outerTypeId != null) return "$outerTypeId.$name"
        return if (packageName.isBlank()) name else "$packageName.$name"
    }

    private fun relativeFilePath(projectDir: String, filePath: String, moduleDir: String): String? {
        val normalized = filePath.replace('\\', '/')
        val root = projectDir.replace('\\', '/').trimEnd('/')
        if (normalized.startsWith("$root/")) {
            return normalized.removePrefix("$root/")
        }
        return normalized
    }

    private fun isTestPath(filePath: String?): Boolean {
        if (filePath == null) return false
        val normalized = filePath.replace('\\', '/')
        return normalized.contains("/src/test/") || normalized.contains("/src/androidTest/") || normalized.contains("/src/commonTest/")
    }

    private fun isGeneratedPath(filePath: String?): Boolean {
        if (filePath == null) return false
        val normalized = filePath.replace('\\', '/')
        return normalized.contains("/build/") || normalized.contains("/generated/")
    }

    private fun layerDisplayName(id: String): String = when (id) {
        "ui" -> "UI"
        "domain" -> "Domain"
        "data" -> "Data"
        "di" -> "DI"
        "platform" -> "Platform"
        "core" -> "Core"
        "unclassified" -> "Unclassified"
        else -> id.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    private fun findModulePath(filePath: String, sourceRootToModule: Map<String, String>): String? {
        val normalized = filePath.replace('\\', '/')
        var bestMatch: Pair<String, String>? = null
        for ((root, modulePath) in sourceRootToModule) {
            val normalizedRoot = root.replace('\\', '/')
            if (normalized.startsWith("$normalizedRoot/") || normalized == normalizedRoot) {
                if (bestMatch == null || normalizedRoot.length > bestMatch.first.length) {
                    bestMatch = normalizedRoot to modulePath
                }
            }
        }
        return bestMatch?.second
    }

    private fun languageVersionSettingsFor(languageVersion: String?, apiVersion: String?): LanguageVersionSettings {
        val language = languageVersion?.let { LanguageVersion.fromVersionString(it) } ?: LanguageVersion.LATEST_STABLE
        val api = apiVersion?.let { ApiVersion.parse(it) } ?: ApiVersion.createByLanguageVersion(language)
        return LanguageVersionSettingsImpl(languageVersion = language, apiVersion = api)
    }

    @Suppress("UNCHECKED_CAST")
    private fun collectVirtualFiles(roots: List<Path>): List<com.intellij.openapi.vfs.VirtualFile> {
        return try {
            val localFsClass = Class.forName("com.intellij.openapi.vfs.LocalFileSystem")
            val instance = localFsClass.getMethod("getInstance").invoke(null)
            val findFileByPath = localFsClass.getMethod("findFileByPath", String::class.java)
            val refreshAndFind = localFsClass.methods.firstOrNull { it.name == "refreshAndFindFileByPath" && it.parameterCount == 1 }
            val result = mutableListOf<com.intellij.openapi.vfs.VirtualFile>()
            for (root in roots) {
                Files.walk(root).use { stream ->
                    stream.filter { Files.isRegularFile(it) && (it.toString().endsWith(".kt") || it.toString().endsWith(".java")) }
                        .forEach { path ->
                            val p = path.toAbsolutePath().normalize().toString()
                            val vf = if (refreshAndFind != null) refreshAndFind.invoke(instance, p) else findFileByPath.invoke(instance, p)
                            if (vf is com.intellij.openapi.vfs.VirtualFile) {
                                result.add(vf)
                            }
                        }
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }
}

private data class CollectedType(
    val node: TypeNode,
    val declaration: KtDeclaration?,
)

private enum class EdgeKind { EXTENDS, IMPLEMENTS, FIELD, PARAMETER, RETURN }

private class EdgeCountsAccumulator {
    var extendsCount: Int = 0
    var implementsCount: Int = 0
    var fieldCount: Int = 0
    var parameterCount: Int = 0
    var returnCount: Int = 0

    fun increment(kind: EdgeKind) {
        when (kind) {
            EdgeKind.EXTENDS -> extendsCount++
            EdgeKind.IMPLEMENTS -> implementsCount++
            EdgeKind.FIELD -> fieldCount++
            EdgeKind.PARAMETER -> parameterCount++
            EdgeKind.RETURN -> returnCount++
        }
    }

    fun toEdge(source: String, target: String): Edge {
        val counts = EdgeCounts(
            extends = extendsCount,
            implements = implementsCount,
            field = fieldCount,
            parameter = parameterCount,
            returns = returnCount,
        )
        val total = extendsCount + implementsCount + fieldCount + parameterCount + returnCount
        return Edge(
            id = "$source->$target",
            source = source,
            target = target,
            counts = counts,
            count = total,
        )
    }
}
