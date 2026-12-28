package archmap.analyzer

import archmap.model.Coverage
import archmap.model.CoverageCounter
import archmap.model.TypeKind
import archmap.model.TypeNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CoverageIngestorTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `matches JaCoCo report to exact and nested types`() {
        val sourceRoot = tempDir.resolve("src/main/kotlin")
        Files.createDirectories(sourceRoot.resolve("com/example"))
        Files.writeString(sourceRoot.resolve("com/example/Outer.kt"), "package com.example\nclass Outer")
        Files.writeString(sourceRoot.resolve("com/example/Foo.kt"), "package com.example\nclass Foo")

        val outer = typeNode(
            id = "com.example.Outer",
            name = "Outer",
            packageName = "com.example",
            filePath = "src/main/kotlin/com/example/Outer.kt",
        )
        val inner = typeNode(
            id = "com.example.Outer.Inner",
            name = "Inner",
            packageName = "com.example",
            filePath = "src/main/kotlin/com/example/Outer.kt",
            outerTypeId = "com.example.Outer",
        )
        val companion = typeNode(
            id = "com.example.Outer.Companion",
            name = "Companion",
            kind = TypeKind.OBJECT,
            packageName = "com.example",
            filePath = "src/main/kotlin/com/example/Outer.kt",
            outerTypeId = "com.example.Outer",
            isCompanion = true,
        )
        val foo = typeNode(
            id = "com.example.Foo",
            name = "Foo",
            packageName = "com.example",
            filePath = "src/main/kotlin/com/example/Foo.kt",
        )

        val report = tempDir.resolve("jacoco.xml")
        Files.writeString(
            report,
            """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?><!DOCTYPE report PUBLIC "-//JACOCO//DTD Report 1.1//EN" "report.dtd">
            <report name="test">
              <package name="com/example">
                <class name="com/example/Foo" sourcefilename="Foo.kt">
                  <counter type="LINE" missed="1" covered="3"/>
                  <counter type="BRANCH" missed="0" covered="2"/>
                  <counter type="METHOD" missed="0" covered="1"/>
                </class>
                <class name="com/example/Outer" sourcefilename="Outer.kt">
                  <counter type="LINE" missed="2" covered="2"/>
                  <counter type="BRANCH" missed="1" covered="1"/>
                  <counter type="METHOD" missed="1" covered="1"/>
                </class>
                <class name="com/example/Outer${'$'}Inner" sourcefilename="Outer.kt">
                  <counter type="LINE" missed="0" covered="5"/>
                  <counter type="BRANCH" missed="0" covered="0"/>
                  <counter type="METHOD" missed="0" covered="2"/>
                </class>
                <class name="com/example/Outer${'$'}Companion" sourcefilename="Outer.kt">
                  <counter type="LINE" missed="1" covered="0"/>
                  <counter type="BRANCH" missed="0" covered="0"/>
                  <counter type="METHOD" missed="1" covered="0"/>
                </class>
              </package>
            </report>
            """.trimIndent(),
        )

        val result = CoverageIngestor.ingest(
            reportPaths = listOf(report),
            types = listOf(outer, inner, companion, foo),
            sourceRoots = listOf(sourceRoot),
        )

        assertThat(result.providedReports).isEqualTo(1)
        assertThat(result.warnings).isEmpty()
        assertThat(result.coverageByTypeId["com.example.Foo"]).isEqualTo(
            Coverage(
                lines = CoverageCounter(covered = 3, total = 4),
                branches = CoverageCounter(covered = 2, total = 2),
                methods = CoverageCounter(covered = 1, total = 1),
            ),
        )
        assertThat(result.coverageByTypeId["com.example.Outer.Inner"]).isEqualTo(
            Coverage(
                lines = CoverageCounter(covered = 5, total = 5),
                branches = CoverageCounter(covered = 0, total = 0),
                methods = CoverageCounter(covered = 2, total = 2),
            ),
        )
        assertThat(result.coverageByTypeId["com.example.Outer.Companion"]).isEqualTo(
            Coverage(
                lines = CoverageCounter(covered = 0, total = 1),
                branches = CoverageCounter(covered = 0, total = 0),
                methods = CoverageCounter(covered = 0, total = 1),
            ),
        )
    }

    @Test
    fun `matches Kover report and attributes auxiliary classes to owner`() {
        val sourceRoot = tempDir.resolve("src/main/kotlin")
        Files.createDirectories(sourceRoot.resolve("com/example"))
        Files.writeString(sourceRoot.resolve("com/example/Bar.kt"), "package com.example\nclass Bar")

        val bar = typeNode(
            id = "com.example.Bar",
            name = "Bar",
            packageName = "com.example",
            filePath = "src/main/kotlin/com/example/Bar.kt",
        )

        val report = tempDir.resolve("kover.xml")
        Files.writeString(
            report,
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <report name="Kover report">
              <package name="com.example">
                <class name="com/example/Bar" sourcefilename="Bar.kt">
                  <counter type="INSTRUCTION" missed="0" covered="5"/>
                  <counter type="BRANCH" missed="0" covered="0"/>
                  <counter type="LINE" missed="0" covered="2"/>
                  <counter type="METHOD" missed="0" covered="1"/>
                </class>
                <class name="com/example/Bar${'$'}Companion" sourcefilename="Bar.kt">
                  <counter type="INSTRUCTION" missed="2" covered="0"/>
                  <counter type="BRANCH" missed="0" covered="0"/>
                  <counter type="LINE" missed="1" covered="0"/>
                  <counter type="METHOD" missed="1" covered="0"/>
                </class>
                <class name="com/example/Bar${'$'}special${'$'}${'$'}inlined${'$'}map${'$'}1" sourcefilename="SafeCollector.common.kt">
                  <counter type="INSTRUCTION" missed="0" covered="1"/>
                  <counter type="BRANCH" missed="0" covered="0"/>
                  <counter type="LINE" missed="0" covered="1"/>
                  <counter type="METHOD" missed="0" covered="1"/>
                </class>
              </package>
            </report>
            """.trimIndent(),
        )

        val result = CoverageIngestor.ingest(
            reportPaths = listOf(report),
            types = listOf(bar),
            sourceRoots = listOf(sourceRoot),
        )

        assertThat(result.warnings).isEmpty()
        assertThat(result.coverageByTypeId["com.example.Bar"]).isEqualTo(
            Coverage(
                lines = CoverageCounter(covered = 3, total = 4),
                branches = CoverageCounter(covered = 0, total = 0),
                methods = CoverageCounter(covered = 2, total = 3),
            ),
        )
    }

    @Test
    fun `reports unmatched coverage entry as warning`() {
        val sourceRoot = tempDir.resolve("src/main/kotlin")
        Files.createDirectories(sourceRoot.resolve("com/example"))
        Files.writeString(sourceRoot.resolve("com/example/Foo.kt"), "package com.example\nclass Foo")

        val foo = typeNode(
            id = "com.example.Foo",
            name = "Foo",
            packageName = "com.example",
            filePath = "src/main/kotlin/com/example/Foo.kt",
        )
        val report = tempDir.resolve("jacoco.xml")
        Files.writeString(
            report,
            """
            <report name="test">
              <package name="com/example">
                <class name="com/example/Unknown" sourcefilename="Unknown.kt">
                  <counter type="LINE" missed="0" covered="1"/>
                  <counter type="BRANCH" missed="0" covered="0"/>
                  <counter type="METHOD" missed="0" covered="1"/>
                </class>
              </package>
            </report>
            """.trimIndent(),
        )

        val result = CoverageIngestor.ingest(
            reportPaths = listOf(report),
            types = listOf(foo),
            sourceRoots = listOf(sourceRoot),
        )

        assertThat(result.coverageByTypeId).isEmpty()
        assertThat(result.warnings).anyMatch { it.contains("Unmatched coverage entry") && it.contains("com/example/Unknown") }
    }

    @Test
    fun `no coverage reports returns provided zero and no coverage`() {
        val result = CoverageIngestor.ingest(
            reportPaths = emptyList(),
            types = listOf(
                typeNode(
                    id = "com.example.Foo",
                    name = "Foo",
                    packageName = "com.example",
                    filePath = null,
                ),
            ),
            sourceRoots = emptyList(),
        )

        assertThat(result.providedReports).isEqualTo(0)
        assertThat(result.coverageByTypeId).isEmpty()
        assertThat(result.warnings).isEmpty()
    }

    private fun typeNode(
        id: String,
        name: String,
        packageName: String,
        filePath: String?,
        kind: TypeKind = TypeKind.CLASS,
        moduleId: String = ":app",
        outerTypeId: String? = null,
        isCompanion: Boolean = false,
        isTest: Boolean = false,
        layerId: String = "unclassified",
    ): TypeNode = TypeNode(
        id = id,
        name = name,
        kind = kind,
        moduleId = moduleId,
        packageName = packageName,
        outerTypeId = outerTypeId,
        isCompanion = isCompanion,
        isTest = isTest,
        layerId = layerId,
        filePath = filePath,
        externalSupertypes = emptyList(),
        coverage = null,
        roles = emptyList(),
    )
}
