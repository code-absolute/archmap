package archmap.analyzer

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CoverageReportParserTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `parses JaCoCo xml class counters`() {
        val report = tempDir.resolve("jacoco.xml")
        Files.writeString(
            report,
            """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?><!DOCTYPE report PUBLIC "-//JACOCO//DTD Report 1.1//EN" "report.dtd">
            <report name="test">
              <sessioninfo id="x" start="0" dump="0"/>
              <package name="com/example">
                <class name="com/example/Foo" sourcefilename="Foo.kt">
                  <counter type="INSTRUCTION" missed="0" covered="3"/>
                  <counter type="BRANCH" missed="1" covered="2"/>
                  <counter type="LINE" missed="1" covered="4"/>
                  <counter type="COMPLEXITY" missed="1" covered="2"/>
                  <counter type="METHOD" missed="0" covered="2"/>
                  <counter type="CLASS" missed="0" covered="1"/>
                </class>
                <class name="com/example/Outer${'$'}Inner" sourcefilename="Outer.kt">
                  <counter type="INSTRUCTION" missed="0" covered="5"/>
                  <counter type="BRANCH" missed="0" covered="0"/>
                  <counter type="LINE" missed="0" covered="2"/>
                  <counter type="COMPLEXITY" missed="0" covered="1"/>
                  <counter type="METHOD" missed="0" covered="1"/>
                  <counter type="CLASS" missed="0" covered="1"/>
                </class>
                <sourcefile name="Foo.kt">
                  <counter type="LINE" missed="1" covered="4"/>
                </sourcefile>
                <counter type="LINE" missed="1" covered="6"/>
              </package>
              <counter type="LINE" missed="1" covered="6"/>
            </report>
            """.trimIndent(),
        )

        val entries = CoverageReportParser.parse(report)

        assertThat(entries).hasSize(2)
        val foo = entries.first { it.classVmName == "com/example/Foo" }
        assertThat(foo.sourceFileName).isEqualTo("Foo.kt")
        assertThat(foo.line).isEqualTo(CounterValues(missed = 1, covered = 4))
        assertThat(foo.branch).isEqualTo(CounterValues(missed = 1, covered = 2))
        assertThat(foo.method).isEqualTo(CounterValues(missed = 0, covered = 2))

        val inner = entries.first { it.classVmName == "com/example/Outer${'$'}Inner" }
        assertThat(inner.sourceFileName).isEqualTo("Outer.kt")
        assertThat(inner.line).isEqualTo(CounterValues(missed = 0, covered = 2))
    }

    @Test
    fun `parses Kover xml class counters`() {
        val report = tempDir.resolve("kover.xml")
        Files.writeString(
            report,
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <report name="Kover report">
              <package name="com.example">
                <class name="com/example/Bar" sourcefilename="Bar.kt">
                  <method name="baz" desc="()V">
                    <counter type="INSTRUCTION" missed="0" covered="5"/>
                    <counter type="BRANCH" missed="0" covered="0"/>
                    <counter type="LINE" missed="0" covered="2"/>
                  </method>
                  <counter type="INSTRUCTION" missed="0" covered="5"/>
                  <counter type="BRANCH" missed="0" covered="0"/>
                  <counter type="LINE" missed="0" covered="2"/>
                  <counter type="METHOD" missed="0" covered="1"/>
                </class>
                <sourcefile name="Bar.kt">
                  <line nr="1" mi="0" ci="5" mb="0" cb="0"/>
                  <counter type="INSTRUCTION" missed="0" covered="5"/>
                  <counter type="BRANCH" missed="0" covered="0"/>
                  <counter type="LINE" missed="0" covered="2"/>
                </sourcefile>
                <counter type="INSTRUCTION" missed="0" covered="5"/>
                <counter type="BRANCH" missed="0" covered="0"/>
                <counter type="LINE" missed="0" covered="2"/>
                <counter type="METHOD" missed="0" covered="1"/>
                <counter type="CLASS" missed="0" covered="1"/>
              </package>
              <counter type="INSTRUCTION" missed="0" covered="5"/>
              <counter type="BRANCH" missed="0" covered="0"/>
              <counter type="LINE" missed="0" covered="2"/>
              <counter type="METHOD" missed="0" covered="1"/>
              <counter type="CLASS" missed="0" covered="1"/>
            </report>
            """.trimIndent(),
        )

        val entries = CoverageReportParser.parse(report)

        assertThat(entries).hasSize(1)
        val bar = entries.single()
        assertThat(bar.classVmName).isEqualTo("com/example/Bar")
        assertThat(bar.sourceFileName).isEqualTo("Bar.kt")
        assertThat(bar.line).isEqualTo(CounterValues(missed = 0, covered = 2))
        assertThat(bar.branch).isEqualTo(CounterValues(missed = 0, covered = 0))
        assertThat(bar.method).isEqualTo(CounterValues(missed = 0, covered = 1))
    }

    @Test
    fun `parses grouped JaCoCo report`() {
        val report = tempDir.resolve("grouped.xml")
        Files.writeString(
            report,
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <report name="aggregate">
              <group name="module-a">
                <package name="com/example/a">
                  <class name="com/example/a/A" sourcefilename="A.kt">
                    <counter type="LINE" missed="1" covered="1"/>
                    <counter type="BRANCH" missed="0" covered="0"/>
                    <counter type="METHOD" missed="0" covered="1"/>
                  </class>
                </package>
              </group>
              <group name="module-b">
                <package name="com/example/b">
                  <class name="com/example/b/B" sourcefilename="B.kt">
                    <counter type="LINE" missed="0" covered="3"/>
                    <counter type="BRANCH" missed="0" covered="0"/>
                    <counter type="METHOD" missed="0" covered="1"/>
                  </class>
                </package>
              </group>
            </report>
            """.trimIndent(),
        )

        val entries = CoverageReportParser.parse(report)

        assertThat(entries.map { it.classVmName }).containsExactly(
            "com/example/a/A",
            "com/example/b/B",
        )
    }
}
