import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Background, Controls, ReactFlow, type Edge, type Node } from "@xyflow/react";
import "@xyflow/react/dist/style.css";
import devModel from "./dev-model.json";
import { Toolbar, type ToolbarState } from "./components/Toolbar";
import { Inspector, type Selection } from "./components/Inspector";
import { ElkEdge, LayerBandNode, PackageChipNode, PackageHullNode, PatternHullNode, TypeCardNode } from "./components/FlowElements";
import { downloadPng, downloadSvg, renderSvg } from "./export";
import type { FlowEdge, FlowNode } from "./layoutGraph";
import { runElkLayoutInWorker } from "./layoutClient";
import {
  buildElkInputGraph,
  buildFlowGraph,
  flattenLayoutGraph,
  packageNodes,
  precomputedAsLayoutGraph,
  visibleLeafCount,
  type LayoutResult,
} from "./layoutGraph";
import { COLLAPSE_DEFAULT_THRESHOLD } from "./layoutOptions";
import { PATTERN_COLORS } from "./theme";
import { isDiagram, type ArchitectureDiagram } from "./model";
import "./style.css";

const nodeTypes = {
  layerBand: LayerBandNode,
  packageHull: PackageHullNode,
  packageChip: PackageChipNode,
  typeCard: TypeCardNode,
  patternHull: PatternHullNode,
};
const edgeTypes = { elkEdge: ElkEdge };
const MANUAL_RELAYOUT_THRESHOLD = 500;

function loadEmbeddedDiagram(): ArchitectureDiagram | null {
  const content = document.getElementById("archmap-data")?.textContent?.trim();
  if (!content || content === "__ARCHMAP_DATA__") return null;
  try {
    const parsed: unknown = JSON.parse(content);
    return isDiagram(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

function loadDiagram(): ArchitectureDiagram {
  const embedded = loadEmbeddedDiagram();
  if (embedded) return embedded;
  if (isDiagram(devModel)) return devModel;
  throw new Error("No valid architecture diagram available.");
}

function defaultCollapsedPackages(diagram: ArchitectureDiagram): Set<string> {
  if (diagram.types.length <= COLLAPSE_DEFAULT_THRESHOLD) return new Set();
  return new Set(packageNodes(diagram).keys());
}

export function App() {
  const [diagram, setDiagram] = useState<ArchitectureDiagram | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [toolbar, setToolbar] = useState<ToolbarState>({
    search: "",
    layerFilter: null,
    kindFilter: null,
    patternFilter: null,
    coverageFilter: null,
    coverageHeat: true,
    showTests: false,
    showPatterns: false,
  });
  const [collapsedPackages, setCollapsedPackages] = useState<Set<string>>(new Set());
  const [layout, setLayout] = useState<LayoutResult | null>(null);
  const [isLayingOut, setIsLayingOut] = useState(false);
  const [needsManualRelayout, setNeedsManualRelayout] = useState(false);
  const [selection, setSelection] = useState<Selection>({});
  const [hoveredType, setHoveredType] = useState<string | null>(null);
  const [hoveredPattern, setHoveredPattern] = useState<string | null>(null);
  const firstStructuralChange = useRef(true);

  const relayout = useCallback(async (target: ArchitectureDiagram, collapsed: Set<string>) => {
    setIsLayingOut(true);
    setNeedsManualRelayout(false);
    try {
      const graph = buildElkInputGraph(target, collapsed);
      const result = await runElkLayoutInWorker(graph);
      setLayout(flattenLayoutGraph(result));
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setIsLayingOut(false);
    }
  }, []);

  useEffect(() => {
    try {
      const loaded = loadDiagram();
      setDiagram(loaded);
      const collapsed = defaultCollapsedPackages(loaded);
      setCollapsedPackages(collapsed);
      if (Object.keys(loaded.layout.nodes).length > 0 && collapsed.size === 0) {
        setLayout(flattenLayoutGraph(precomputedAsLayoutGraph(loaded)));
      } else {
        void relayout(loaded, collapsed);
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  }, [relayout]);

  useEffect(() => {
    if (!diagram || firstStructuralChange.current) {
      firstStructuralChange.current = false;
      return;
    }
    const count = visibleLeafCount(diagram, collapsedPackages, toolbar.showTests);
    if (count > MANUAL_RELAYOUT_THRESHOLD) {
      setNeedsManualRelayout(true);
      return;
    }
    const timer = window.setTimeout(() => {
      void relayout(diagram, collapsedPackages);
    }, 200);
    return () => window.clearTimeout(timer);
  }, [diagram, collapsedPackages, toolbar.showTests, relayout]);

  const togglePackage = useCallback((packageId: string) => {
    setCollapsedPackages((previous) => {
      const next = new Set(previous);
      if (next.has(packageId)) next.delete(packageId);
      else next.add(packageId);
      return next;
    });
  }, []);

  const collapseAll = useCallback(() => {
    if (!diagram) return;
    setCollapsedPackages(new Set(packageNodes(diagram).keys()));
  }, [diagram]);

  const expandAll = useCallback(() => setCollapsedPackages(new Set()), []);

  const changeToolbar = useCallback((patch: Partial<ToolbarState>) => {
    setToolbar((previous) => ({ ...previous, ...patch }));
  }, []);

  const flowGraph = useMemo(() => {
    if (!diagram || !layout) return { nodes: [] as Node[], edges: [] as Edge[] };
    const built = buildFlowGraph(
      diagram,
      layout,
      {
        collapsedPackages,
        showTests: toolbar.showTests,
        search: toolbar.search,
        layerFilter: toolbar.layerFilter,
        kindFilter: toolbar.kindFilter,
        patternFilter: toolbar.patternFilter,
        coverageFilter: toolbar.coverageFilter,
        hoveredType,
        selectedType: selection.typeId ?? null,
        selectedPattern: selection.patternId ?? null,
      },
      togglePackage,
    );
    const nodes: Node[] = built.nodes as unknown as Node[];
    const edges: Edge[] = built.edges as unknown as Edge[];
    const activePatternId = toolbar.showPatterns ? (hoveredPattern ?? selection.patternId ?? toolbar.patternFilter) : null;
    const pattern = activePatternId ? diagram.patterns.find((item) => item.id === activePatternId) : undefined;
    if (pattern) {
      const boxes = pattern.participants
        .map((id) => layout.typeBoxes[id])
        .filter((box): box is NonNullable<typeof box> => Boolean(box));
      if (boxes.length > 0) {
        const minX = Math.min(...boxes.map((box) => box.x)) - 10;
        const minY = Math.min(...boxes.map((box) => box.y)) - 10;
        const maxX = Math.max(...boxes.map((box) => box.x + box.width)) + 10;
        const maxY = Math.max(...boxes.map((box) => box.y + box.height)) + 10;
        nodes.push({
          id: "pattern-hull",
          type: "patternHull",
          position: { x: minX, y: minY },
          width: maxX - minX,
          height: maxY - minY,
          data: { label: PATTERN_COLORS[pattern.pattern], nodeType: "layer", coverageProvided: false },
          zIndex: 4,
          selectable: false,
          draggable: false,
        } as unknown as Node);
      }
    }
    return { nodes, edges };
  }, [diagram, layout, collapsedPackages, toolbar, hoveredType, hoveredPattern, selection, togglePackage]);

  if (error) {
    return <main className="error-screen"><h1>archmap</h1><p>Failed to load model: {error}</p></main>;
  }
  if (!diagram || !layout) {
    return <main className="loading-screen"><h1>archmap</h1><p>Loading model…</p></main>;
  }

  const exportNodes = flowGraph.nodes as unknown as FlowNode[];
  const exportEdges = flowGraph.edges as unknown as FlowEdge[];
  const baseName = `${diagram.project.name.toLowerCase().replace(/[^a-z0-9]+/g, "-")}-architecture`;

  return (
    <div className="app-shell">
      <Toolbar
        diagram={diagram}
        state={toolbar}
        onChange={changeToolbar}
        onCollapseAll={collapseAll}
        onExpandAll={expandAll}
        onRelayout={() => void relayout(diagram, collapsedPackages)}
        isLayingOut={isLayingOut}
        needsManualRelayout={needsManualRelayout}
        onExportPng={() => void downloadPng(renderSvg(exportNodes, exportEdges), `${baseName}.png`)}
        onExportSvg={() => downloadSvg(renderSvg(exportNodes, exportEdges), `${baseName}.svg`)}
      />
      <div className="workspace">
        <div className="canvas-wrap">
          <svg className="arrow-defs" aria-hidden="true">
            <defs>
              {Object.entries({
                EXTENDS: "#f7768e",
                IMPLEMENTS: "#bb9af7",
                FIELD: "#7aa2f7",
                PARAMETER: "#7dcfff",
                RETURN: "#9ece6a",
              }).map(([kind, color]) => (
                <marker key={kind} id={`arrow-${kind}`} viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto">
                  <path d="M 0 0 L 10 5 L 0 10 z" fill={color} />
                </marker>
              ))}
            </defs>
          </svg>
          <ReactFlow
            nodes={flowGraph.nodes}
            edges={flowGraph.edges}
            nodeTypes={nodeTypes}
            edgeTypes={edgeTypes}
            fitView
            fitViewOptions={{ padding: 0.12 }}
            minZoom={0.08}
            maxZoom={2}
            nodesDraggable={false}
            nodesConnectable={false}
            elementsSelectable
            panOnScroll
            proOptions={{ hideAttribution: false }}
            onNodeClick={(_, node) => {
              const data = node.data as { nodeType?: string; typeNode?: { id: string }; packageId?: string };
              if (data.nodeType === "type" && data.typeNode) {
                setSelection({ typeId: data.typeNode.id });
              } else if (data.nodeType === "chip" && data.packageId) {
                togglePackage(data.packageId);
              } else if (data.nodeType === "package" && data.packageId) {
                setSelection({ packageId: data.packageId });
              }
            }}
            onNodeMouseEnter={(_, node) => {
              const data = node.data as { nodeType?: string; typeNode?: { id: string } };
              if (data.nodeType === "type" && data.typeNode) setHoveredType(data.typeNode.id);
            }}
            onNodeMouseLeave={() => setHoveredType(null)}
            onEdgeClick={(_, edge) => {
              const data = edge.data as { edge?: { id: string } };
              if (data?.edge) setSelection({ edgeId: data.edge.id });
            }}
          >
            <Background color="#262b3d" gap={24} />
            <Controls showInteractive={false} />
          </ReactFlow>
          {isLayingOut && <div className="laying-out">Laying out…</div>}
        </div>
        <Inspector diagram={diagram} selection={selection} onSelectType={(typeId) => setSelection({ typeId })} onClose={() => setSelection({})} />
      </div>
      {toolbar.showPatterns && diagram.patterns.length > 0 && (
        <div className="pattern-strip">
          {diagram.patterns.map((pattern) => (
            <button
              type="button"
              key={pattern.id}
              className="pattern-strip-item"
              onMouseEnter={() => setHoveredPattern(pattern.id)}
              onMouseLeave={() => setHoveredPattern(null)}
              onClick={() => setSelection({ patternId: pattern.id })}
            >
              ◈ {pattern.pattern} · {pattern.confidence} · {pattern.participants.length}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
