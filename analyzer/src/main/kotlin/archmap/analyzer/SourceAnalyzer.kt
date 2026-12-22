package archmap.analyzer

import archmap.model.ArchitectureDiagram
import archmap.model.CoverageReports
import archmap.model.DiagramLayout
import archmap.model.GeneratorInfo
import archmap.model.GradleModelDescriptor
import archmap.model.Layer
import archmap.model.Module
import archmap.model.Project
import archmap.model.TypeKind
import archmap.model.TypeNode
import com.intellij.openapi.Disposable
import com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.analysis.api.standalone.buildStandaloneAnalysisAPISession
import org.jetbrains.kotlin.analysis.project.structure.builder.KtSdkModuleBuilder
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtLibraryModule
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtSdkModule
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtSourceModule
import org.jetbrains.kotlin.config.LanguageVersionSettingsImpl
import org.jetbrains.kotlin.platform.jvm.JvmPlatforms
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class SourceAnalyzer {
    fun analyze(descriptor: GradleModelDescriptor, projectName: String): ArchitectureDiagram {
        val disposable = Disposer.newDisposable("archmap-analysis")
        try {
            return analyzeWithDisposable(descriptor, projectName, disposable)
        } finally {
            Disposer.dispose(disposable)
        }
    }

    private fun analyzeWithDisposable(
        descriptor: GradleModelDescriptor,
        projectName: String,
        disposable: Disposable,
    ): ArchitectureDiagram {
        val session = buildStandaloneAnalysisAPISession(disposable) {
            buildKtModuleProvider {
                platform = JvmPlatforms.defaultJvmPlatform
                val jdkModule = buildKtSdkModule {
                    platform = JvmPlatforms.defaultJvmPlatform
                    addBinaryRootsFromJdkHome(Path.of(System.getProperty("java.home")), isJre = true)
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

                for (module in descriptor.modules) {
                    val sourceRoots = module.sourceRoots.map(Path::of).filter(Files::exists)
                    if (sourceRoots.isEmpty()) continue
                    buildKtSourceModule {
                        platform = JvmPlatforms.defaultJvmPlatform
                        moduleName = module.gradlePath
                        languageVersionSettings = LanguageVersionSettingsImpl.DEFAULT
                        addSourceRoots(sourceRoots)
                        addSourceVirtualFiles(collectVirtualFiles(sourceRoots))
                        addRegularDependency(jdkModule)
                        addRegularDependency(libraryModule)
                    }
                }
            }
        }

        val modules = descriptor.modules.map { module ->
            Module(id = module.gradlePath, name = module.gradlePath.removePrefix(":").ifBlank { "root" }, dir = module.gradlePath.removePrefix(":").replace(':', '/'))
        }

        val layerResolver = LayerResolver()
        val types = mutableListOf<TypeNode>()

        val sourceRootToModule = descriptor.modules.flatMap { module ->
            module.sourceRoots.map { root -> Path.of(root).toAbsolutePath().normalize().toString() to module.gradlePath }
        }.toMap()

        for ((_, psiFiles) in session.modulesWithFiles) {
            if (psiFiles.isEmpty()) continue
            val firstPath = (psiFiles.first() as? KtFile)?.virtualFilePath?.replace('\\', '/')
            val modulePath = firstPath?.let { findModulePath(it, sourceRootToModule) } ?: continue
            val moduleDescriptor = descriptor.modules.firstOrNull { it.gradlePath == modulePath }
            val moduleDir = moduleDescriptor?.gradlePath?.removePrefix(":")?.replace(':', '/').orEmpty()
            for (psiFile in psiFiles) {
                val ktFile = psiFile as? KtFile ?: continue
                val packageName = ktFile.packageFqName.asString()
                val filePath = relativeFilePath(descriptor.projectDir, ktFile.virtualFilePath, moduleDir)
                for (declaration in ktFile.declarations) {
                    val classOrObject = declaration as? KtClassOrObject ?: continue
                    collectType(
                        declaration = classOrObject,
                        modulePath = modulePath,
                        packageName = packageName,
                        filePath = filePath,
                        outerTypeId = null,
                        outerLayerId = null,
                        isTestSource = isTestPath(filePath),
                        layerResolver = layerResolver,
                        out = types,
                    )
                }
            }
        }

        return ArchitectureDiagram(
            generator = GeneratorInfo(name = "archmap", version = "0.1.0"),
            project = Project(name = projectName, analyzedAt = Instant.now().toString()),
            coverageReports = CoverageReports(provided = 0),
            modules = modules,
            layers = DEFAULT_LAYERS.map { Layer(id = it.id, name = layerDisplayName(it.id), order = it.order) },
            types = types.sortedBy { it.id },
            edges = emptyList(),
            patterns = emptyList(),
            layout = DiagramLayout(),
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
        out: MutableList<TypeNode>,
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

        out += TypeNode(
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
