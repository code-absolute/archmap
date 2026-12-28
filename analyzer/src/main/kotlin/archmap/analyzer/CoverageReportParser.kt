package archmap.analyzer

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory

data class CoverageClassEntry(
    val classVmName: String,
    val sourceFileName: String?,
    val line: CounterValues,
    val branch: CounterValues,
    val method: CounterValues,
)

data class CounterValues(
    val missed: Int,
    val covered: Int,
) {
    val total: Int get() = missed + covered

    operator fun plus(other: CounterValues): CounterValues = CounterValues(
        missed = missed + other.missed,
        covered = covered + other.covered,
    )
}

object CoverageReportParser {
    fun parse(reportPath: Path): List<CoverageClassEntry> {
        Files.newInputStream(reportPath).use { input ->
            return parse(input)
        }
    }

    fun parse(input: InputStream): List<CoverageClassEntry> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false)
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        factory.isXIncludeAware = false
        factory.setExpandEntityReferences(false)

        val builder = factory.newDocumentBuilder()
        val document = builder.parse(input)
        val root = document.documentElement
        require(root.tagName == "report") { "Unsupported coverage report root: ${root.tagName}" }

        val entries = mutableListOf<CoverageClassEntry>()
        collectPackages(root, entries)
        return entries
    }

    private fun collectPackages(element: Element, out: MutableList<CoverageClassEntry>) {
        for (child in element.childElements()) {
            when (child.tagName) {
                "package" -> collectClasses(child, out)
                "group" -> collectPackages(child, out)
                "sessioninfo", "counter", "sourcefile" -> Unit
            }
        }
    }

    private fun collectClasses(packageElement: Element, out: MutableList<CoverageClassEntry>) {
        for (child in packageElement.childElements()) {
            when (child.tagName) {
                "class" -> out += parseClass(child)
                "sourcefile", "counter" -> Unit
            }
        }
    }

    private fun parseClass(element: Element): CoverageClassEntry {
        val name = element.getAttribute("name")
        val sourceFileName = element.getAttribute("sourcefilename").ifBlank { null }
        val counters = readCounters(element)
        return CoverageClassEntry(
            classVmName = name,
            sourceFileName = sourceFileName,
            line = counters["LINE"] ?: CounterValues(0, 0),
            branch = counters["BRANCH"] ?: CounterValues(0, 0),
            method = counters["METHOD"] ?: CounterValues(0, 0),
        )
    }

    private fun readCounters(element: Element): Map<String, CounterValues> {
        val result = mutableMapOf<String, CounterValues>()
        for (child in element.childElements()) {
            if (child.tagName != "counter") continue
            val type = child.getAttribute("type")
            val missed = child.getAttribute("missed").toIntOrNull() ?: 0
            val covered = child.getAttribute("covered").toIntOrNull() ?: 0
            result[type] = CounterValues(missed = missed, covered = covered)
        }
        return result
    }

    private fun Element.childElements(): List<Element> {
        val result = mutableListOf<Element>()
        val nodes = childNodes
        for (index in 0 until nodes.length) {
            val node = nodes.item(index)
            if (node.nodeType == Node.ELEMENT_NODE) {
                result += node as Element
            }
        }
        return result
    }
}
