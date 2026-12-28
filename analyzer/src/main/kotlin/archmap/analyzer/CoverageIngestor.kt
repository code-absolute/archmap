package archmap.analyzer

import archmap.model.ArchitectureDiagram
import archmap.model.Coverage
import archmap.model.CoverageCounter
import archmap.model.CoverageReports
import archmap.model.TypeNode
import java.nio.file.Files
import java.nio.file.Path

data class CoverageIngestionResult(
    val coverageByTypeId: Map<String, Coverage>,
    val warnings: List<String>,
    val providedReports: Int,
)

object CoverageIngestor {
    fun ingest(
        reportPaths: List<Path>,
        types: List<TypeNode>,
        sourceRoots: List<Path>,
    ): CoverageIngestionResult {
        if (reportPaths.isEmpty()) {
            return CoverageIngestionResult(
                coverageByTypeId = emptyMap(),
                warnings = emptyList(),
                providedReports = 0,
            )
        }

        val sourceRootBasenames = collectSourceRootBasenames(sourceRoots)
        val typeByJvmName = buildJvmNameIndex(types)
        val aggregated = linkedMapOf<String, AggregatedCoverage>()
        val warnings = mutableListOf<String>()

        for (reportPath in reportPaths) {
            val entries = CoverageReportParser.parse(reportPath)
            for (entry in entries) {
                val match = matchEntry(entry, typeByJvmName, sourceRootBasenames)
                if (match == null) {
                    warnings += "Unmatched coverage entry '${entry.classVmName}' in $reportPath"
                    continue
                }
                val existing = aggregated[match.typeId]
                if (existing == null) {
                    aggregated[match.typeId] = AggregatedCoverage(
                        line = entry.line,
                        branch = entry.branch,
                        method = entry.method,
                    )
                } else {
                    aggregated[match.typeId] = AggregatedCoverage(
                        line = existing.line + entry.line,
                        branch = existing.branch + entry.branch,
                        method = existing.method + entry.method,
                    )
                }
            }
        }

        val coverageByTypeId = aggregated.mapValues { (_, value) ->
            Coverage(
                lines = value.line.toCounter(),
                branches = value.branch.toCounter(),
                methods = value.method.toCounter(),
            )
        }

        return CoverageIngestionResult(
            coverageByTypeId = coverageByTypeId,
            warnings = warnings,
            providedReports = reportPaths.size,
        )
    }

    fun apply(diagram: ArchitectureDiagram, result: CoverageIngestionResult): ArchitectureDiagram {
        val updatedTypes = diagram.types.map { type ->
            val coverage = result.coverageByTypeId[type.id]
            if (coverage == null) type.copy(coverage = null) else type.copy(coverage = coverage)
        }
        return diagram.copy(
            coverageReports = CoverageReports(provided = result.providedReports),
            types = updatedTypes,
        )
    }

    private data class AggregatedCoverage(
        val line: CounterValues,
        val branch: CounterValues,
        val method: CounterValues,
    )

    private data class Match(
        val typeId: String,
    )

    private fun matchEntry(
        entry: CoverageClassEntry,
        typeByJvmName: Map<String, TypeNode>,
        sourceRootBasenames: Set<String>,
    ): Match? {
        val dottedName = entry.classVmName.replace('/', '.')
        val sourceFileIsValid = isSourceFileValid(entry.sourceFileName, sourceRootBasenames)

        val exact = typeByJvmName[dottedName]
        if (exact != null) {
            return Match(typeId = exact.id)
        }

        val auxiliaryOwner = findAuxiliaryOwner(dottedName, typeByJvmName)
        if (auxiliaryOwner != null) {
            // Peel $ only for auxiliary attribution. Source filename validation is
            // performed against source roots; a foreign inline source filename does
            // not block binary-name attribution.
            if (entry.sourceFileName != null && !sourceFileIsValid) {
                // Keep auxiliary attribution by binary name; source file is a hint.
            }
            return Match(typeId = auxiliaryOwner.id)
        }

        // No source-file-only fallback. Binary name matching is authoritative.
        return null
    }

    private fun isSourceFileValid(sourceFileName: String?, sourceRootBasenames: Set<String>): Boolean {
        if (sourceFileName == null) return true
        if (sourceRootBasenames.isEmpty()) return false
        return sourceFileName in sourceRootBasenames
    }

    private fun findAuxiliaryOwner(
        dottedClassName: String,
        typeByJvmName: Map<String, TypeNode>,
    ): TypeNode? {
        var candidate = dottedClassName
        while (candidate.contains('$')) {
            candidate = candidate.substringBeforeLast('$')
            val owner = typeByJvmName[candidate]
            if (owner != null) {
                return owner
            }
        }
        return null
    }

    private fun buildJvmNameIndex(types: List<TypeNode>): Map<String, TypeNode> {
        val byId = types.associateBy { it.id }
        val index = linkedMapOf<String, TypeNode>()
        for (type in types) {
            index[jvmDottedName(type, byId)] = type
        }
        return index
    }

    private fun jvmDottedName(type: TypeNode, byId: Map<String, TypeNode>): String {
        val outerId = type.outerTypeId
        if (outerId == null) {
            return if (type.packageName.isEmpty()) type.name else "${type.packageName}.${type.name}"
        }
        val outer = byId[outerId]
        return if (outer == null) {
            if (type.packageName.isEmpty()) type.name else "${type.packageName}.${type.name}"
        } else {
            jvmDottedName(outer, byId) + "$" + type.name
        }
    }

    private fun collectSourceRootBasenames(sourceRoots: List<Path>): Set<String> {
        val names = linkedSetOf<String>()
        for (root in sourceRoots) {
            if (!Files.exists(root)) continue
            Files.walk(root).use { stream ->
                stream.filter { Files.isRegularFile(it) }.forEach { path ->
                    names += path.fileName.toString()
                }
            }
        }
        return names
    }

    private fun CounterValues.toCounter(): CoverageCounter = CoverageCounter(
        covered = covered,
        total = missed + covered,
    )
}
