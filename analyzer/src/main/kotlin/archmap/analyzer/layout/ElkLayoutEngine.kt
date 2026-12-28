package archmap.analyzer.layout

import archmap.model.ArchitectureDiagram
import archmap.model.DiagramLayout
import archmap.model.EdgeRoute
import archmap.model.GroupLayout
import archmap.model.NodeLayout
import archmap.model.Point
import archmap.model.RouteSection
import org.eclipse.elk.alg.layered.options.LayeredMetaDataProvider
import org.eclipse.elk.core.RecursiveGraphLayoutEngine
import org.eclipse.elk.core.data.LayoutMetaDataService
import org.eclipse.elk.core.math.ElkPadding
import org.eclipse.elk.core.options.CoreOptions
import org.eclipse.elk.core.util.BasicProgressMonitor
import org.eclipse.elk.graph.ElkEdge
import org.eclipse.elk.graph.ElkNode
import org.eclipse.elk.graph.properties.IProperty
import org.eclipse.elk.graph.util.ElkGraphUtil

object ElkLayoutEngine {
    private val registrationLock = Any()
    private var registered = false

    fun layout(diagram: ArchitectureDiagram, spec: ElkLayoutSpec = ElkLayoutSpec.DEFAULT): ArchitectureDiagram {
        ensureRegistered()
        val service = LayoutMetaDataService.getInstance()
        val root = ElkGraphUtil.createGraph().apply {
            identifier = "root"
            for ((key, value) in spec.options) {
                val canonicalKey = key.replaceFirst("elk.", "org.eclipse.elk.")
                val option = checkNotNull(service.getOptionData(canonicalKey)) { "Unknown ELK option: $key" }
                val parsed = checkNotNull(option.parseValue(value)) { "Invalid ELK option value: $key=$value" }
                setProperty(option as IProperty<Any>, parsed)
            }
        }

        val layerOrder = diagram.layers.sortedWith(compareBy({ it.order }, { it.id }))
            .withIndex()
            .associate { (index, layer) -> layer.id to index }
        val groupsById = mutableMapOf("root" to root)
        val typeNodesById = linkedMapOf<String, ElkNode>()
        val elkEdgesById = linkedMapOf<String, ElkEdge>()

        val orderedTypes = diagram.types.sortedBy { it.id }
        val byLayer = orderedTypes.groupBy { it.layerId }
            .toSortedMap(compareBy<String> { layerOrder[it] ?: Int.MAX_VALUE }.thenBy { it })

        for ((layerId, types) in byLayer) {
            val layerNode = ElkGraphUtil.createNode(root).apply {
                identifier = "layer:$layerId"
                setProperty(CoreOptions.PARTITIONING_PARTITION, layerOrder[layerId] ?: 0)
                setProperty(CoreOptions.PADDING, ElkPadding(spec.padding.layer))
            }
            groupsById[layerNode.identifier] = layerNode

            val packages = types.groupBy { Triple(it.moduleId, it.packageName, it.layerId) }
                .toSortedMap(compareBy<Triple<String, String, String>> { it.first }
                    .thenBy { it.second }
                    .thenBy { it.third })
            for ((key, packageTypes) in packages) {
                val (moduleId, packageName) = key
                val groupId = "package:$layerId:$moduleId:$packageName"
                val packageNode = ElkGraphUtil.createNode(layerNode).apply {
                    identifier = groupId
                    setProperty(CoreOptions.PADDING, ElkPadding(spec.padding.packagePadding))
                }
                groupsById[groupId] = packageNode

                for (type in packageTypes.sortedBy { it.id }) {
                    val typeNode = ElkGraphUtil.createNode(packageNode).apply {
                        identifier = type.id
                        width = spec.node.width
                        height = spec.node.height
                    }
                    typeNodesById[type.id] = typeNode
                }
            }
        }

        for (edge in diagram.edges.sortedBy { it.id }) {
            val source = typeNodesById[edge.source] ?: continue
            val target = typeNodesById[edge.target] ?: continue
            val elkEdge = ElkGraphUtil.createSimpleEdge(source, target).apply {
                identifier = edge.id
            }
            elkEdgesById[edge.id] = elkEdge
        }

        RecursiveGraphLayoutEngine().layout(root, BasicProgressMonitor())

        val nodeLayouts = typeNodesById.entries.associate { (id, node) ->
            id to NodeLayout(x = node.x, y = node.y, width = node.width, height = node.height)
        }
        val groupLayouts = groupsById.entries.associate { (id, node) ->
            id to GroupLayout(x = node.x, y = node.y, width = node.width, height = node.height)
        }
        val edgeRoutes = elkEdgesById.entries.associate { (id, edge) ->
            val sections = edge.sections.map { section ->
                RouteSection(
                    startX = section.startX,
                    startY = section.startY,
                    endX = section.endX,
                    endY = section.endY,
                    bendPoints = section.bendPoints.map { Point(x = it.x, y = it.y) },
                )
            }
            id to EdgeRoute(sections = sections)
        }

        return diagram.copy(
            layout = DiagramLayout(
                engine = spec.engine,
                nodes = nodeLayouts.toSortedMap(),
                groups = groupLayouts.toSortedMap(),
                edgeRoutes = edgeRoutes.toSortedMap(),
            ),
        )
    }

    private fun ensureRegistered() {
        synchronized(registrationLock) {
            if (registered) return
            LayoutMetaDataService.getInstance()
                .registerLayoutMetaDataProviders(CoreOptions(), LayeredMetaDataProvider())
            registered = true
        }
    }
}
