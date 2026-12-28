import { ELK_LAYOUT_OPTIONS, ELK_LAYOUT_SPEC } from "./layoutOptions";
import {
  dominantRelationKind,
  layerGroupId,
  packageGroupId,
  type ArchitectureDiagram,
  type Edge,
  type RelationKind,
  type RouteSection,
  type TypeKind,
  type TypeNode,
} from "./model";

export type Box = { x: number; y: number; width: number; height: number };

export type LayoutGraphNode = {
  id: string;
  x?: number;
  y?: number;
  width?: number;
  height?: number;
  properties?: Record<string, unknown>;
  children?: LayoutGraphNode[];
  edges?: LayoutGraphEdge[];
};

export type LayoutGraphEdge = {
  id: string;
  sources: string[];
  targets: string[];
  sections?: RouteSection[];
};

export type LayoutGraph = {
  id: string;
  x?: number;
  y?: number;
  layoutOptions?: Record<string, string>;
  children?: LayoutGraphNode[];
  edges?: LayoutGraphEdge[];
};

export type LayoutResult = {
  typeBoxes: Record<string, Box>;
  chipBoxes: Record<string, Box>;
  packageBoxes: Record<string, Box>;
  layerBoxes: Record<string, Box>;
  edgeRoutes: Record<string, RouteSection[]>;
  edgeEndpoints: Record<string, { source: string; target: string }>;
};

export type FlowNodeData = {
  label: string;
  nodeType: "layer" | "package" | "type" | "chip";
  typeNode?: TypeNode;
  packageId?: string;
  layerId?: string;
  typeCount?: number;
  roles?: string[];
  patternIds?: string[];
  coverageProvided: boolean;
  dimmed?: boolean;
  isTest?: boolean;
  onToggle?: () => void;
};

export type FlowEdgeData = {
  edge?: Edge;
  dominant?: RelationKind;
  count: number;
  dimmed?: boolean;
  sections?: RouteSection[];
};

export type FlowNode = {
  id: string;
  type: string;
  position: { x: number; y: number };
  width: number;
  height: number;
  data: FlowNodeData;
  zIndex?: number;
  selectable?: boolean;
  draggable?: boolean;
};

export type FlowEdge = {
  id: string;
  type: string;
  source: string;
  target: string;
  data: FlowEdgeData;
  selectable?: boolean;
};

export type GraphOptions = {
  collapsedPackages: Set<string>;
  showTests: boolean;
  search: string;
  layerFilter: string | null;
  kindFilter: TypeKind | null;
  patternFilter: string | null;
  coverageFilter: string | null;
  hoveredType: string | null;
  selectedType: string | null;
  selectedPattern: string | null;
};

export function packageNodes(diagram: ArchitectureDiagram): Map<string, TypeNode[]> {
  const result = new Map<string, TypeNode[]>();
  for (const type of diagram.types) {
    const id = packageGroupId(type);
    const list = result.get(id) ?? [];
    list.push(type);
    result.set(id, list);
  }
  return result;
}

export function typeIdForGraph(type: TypeNode): string {
  return `type:${type.id}`;
}

export function chipIdForGraph(packageId: string): string {
  return `chip:${packageId}`;
}

/** Build the ELK.js input graph for the visible structural (collapse/expand) state. */
export function buildElkInputGraph(diagram: ArchitectureDiagram, collapsedPackages: Set<string>): LayoutGraph {
  const packages = packageNodes(diagram);
  const layerOrder = [...diagram.layers]
    .sort((a, b) => a.order - b.order || a.id.localeCompare(b.id))
    .map((layer, index) => ({ id: layer.id, partition: index }));
  const typesById = new Map(diagram.types.map((type) => [type.id, type]));
  const padding = ELK_LAYOUT_SPEC.padding;

  const children: LayoutGraphNode[] = layerOrder.map(({ id: layerId, partition }) => {
    const layerPackages = [...packages.entries()]
      .filter(([, types]) => types[0].layerId === layerId)
      .sort(([a], [b]) => a.localeCompare(b));
    const layerChildren: LayoutGraphNode[] = [];
    for (const [packageId, types] of layerPackages) {
      if (collapsedPackages.has(packageId)) {
        layerChildren.push({
          id: chipIdForGraph(packageId),
          width: ELK_LAYOUT_SPEC.node.width,
          height: ELK_LAYOUT_SPEC.node.height,
        });
      } else {
        layerChildren.push({
          id: packageId,
          properties: { "elk.padding": paddingSpec(padding.package) },
          children: [...types]
            .sort((a, b) => a.id.localeCompare(b.id))
            .map((type) => ({
              id: typeIdForGraph(type),
              width: ELK_LAYOUT_SPEC.node.width,
              height: ELK_LAYOUT_SPEC.node.height,
            })),
        });
      }
    }
    return {
      id: layerGroupId(layerId),
      properties: {
        "elk.partitioning.partition": partition,
        "elk.padding": paddingSpec(padding.layer),
      },
      children: layerChildren,
    };
  });

  const edgeMap = new Map<string, LayoutGraphEdge>();
  for (const edge of [...diagram.edges].sort((a, b) => a.id.localeCompare(b.id))) {
    const source = collapsedEndpoint(edge.source, typesById, collapsedPackages);
    const target = collapsedEndpoint(edge.target, typesById, collapsedPackages);
    if (!source || !target || source === target) continue;
    const key = `${source}->${target}`;
    const existing = edgeMap.get(key);
    if (existing) {
      existing.id = `${existing.id}|${edge.id}`;
    } else {
      edgeMap.set(key, { id: edge.id, sources: [source], targets: [target] });
    }
  }

  return {
    id: "root",
    layoutOptions: { ...ELK_LAYOUT_OPTIONS },
    children,
    edges: [...edgeMap.values()],
  };
}

function paddingSpec(value: number): string {
  return `[top=${value},left=${value},bottom=${value},right=${value}]`;
}

function collapsedEndpoint(
  typeId: string,
  typesById: Map<string, TypeNode>,
  collapsedPackages: Set<string>,
): string | null {
  const type = typesById.get(typeId);
  if (!type) return null;
  const packageId = packageGroupId(type);
  return collapsedPackages.has(packageId)
    ? chipIdForGraph(packageId)
    : typeIdForGraph(type);
}

/** Rebuild an ELK-shaped output tree from the CLI-precomputed DiagramLayout. */
export function precomputedAsLayoutGraph(diagram: ArchitectureDiagram): LayoutGraph {
  const childrenByParent = new Map<string, string[]>();
  const typesById = new Map(diagram.types.map((type) => [type.id, type]));
  for (const id of Object.keys(diagram.layout.groups)) {
    if (id === "root") continue;
    const parent = id.startsWith("package:") ? layerGroupId(id.split(":")[1]) : "root";
    const list = childrenByParent.get(parent) ?? [];
    list.push(id);
    childrenByParent.set(parent, list);
  }
  const typesByPackage = new Map<string, TypeNode[]>();
  for (const type of diagram.types) {
    const id = packageGroupId(type);
    const list = typesByPackage.get(id) ?? [];
    list.push(type);
    typesByPackage.set(id, list);
  }

  const buildNode = (id: string): LayoutGraphNode => {
    const group = diagram.layout.groups[id];
    const children: LayoutGraphNode[] = (childrenByParent.get(id) ?? []).map(buildNode);
    if (id.startsWith("package:")) {
      for (const type of [...(typesByPackage.get(id) ?? [])].sort((a, b) => a.id.localeCompare(b.id))) {
        const box = diagram.layout.nodes[type.id];
        if (box) {
          children.push({
            id: typeIdForGraph(type),
            x: box.x,
            y: box.y,
            width: box.width,
            height: box.height,
          });
        }
      }
    }
    const node: LayoutGraphNode = {
      id,
      x: group?.x ?? 0,
      y: group?.y ?? 0,
      width: group?.width ?? 0,
      height: group?.height ?? 0,
    };
    if (children.length > 0) node.children = children;
    return node;
  };

  return {
    id: "root",
    x: diagram.layout.groups["root"]?.x ?? 0,
    y: diagram.layout.groups["root"]?.y ?? 0,
    children: (childrenByParent.get("root") ?? []).map(buildNode),
    edges: Object.entries(diagram.layout.edgeRoutes).map(([id, route]) => {
      const [source, target] = id.split("->");
      return {
        id,
        sources: [typesById.has(source) ? typeIdForGraph(typesById.get(source)!) : source],
        targets: [typesById.has(target) ? typeIdForGraph(typesById.get(target)!) : target],
        sections: route.sections,
      };
    }),
  };
}

/** Convert nested ELK (Java or elkjs) output into absolute root coordinates. */
export function flattenLayoutGraph(root: LayoutGraph): LayoutResult {
  const result: LayoutResult = {
    typeBoxes: {},
    chipBoxes: {},
    packageBoxes: {},
    layerBoxes: {},
    edgeRoutes: {},
    edgeEndpoints: {},
  };
  const origins: { x: number; y: number }[] = [{ x: root.x ?? 0, y: root.y ?? 0 }];
  const nodeOrigins = new Map<string, { x: number; y: number }>();
  const edgeContainers: LayoutGraphEdge[][] = [];

  const visit = (node: LayoutGraphNode, offsetX: number, offsetY: number) => {
    const x = offsetX + (node.x ?? 0);
    const y = offsetY + (node.y ?? 0);
    const box: Box = { x, y, width: node.width ?? 0, height: node.height ?? 0 };
    origins.push({ x, y });
    nodeOrigins.set(node.id, { x, y });
    if (node.id.startsWith("type:")) {
      result.typeBoxes[node.id.slice("type:".length)] = box;
    } else if (node.id.startsWith("chip:")) {
      result.chipBoxes[node.id.slice("chip:".length)] = box;
    } else if (node.id.startsWith("package:")) {
      result.packageBoxes[node.id] = box;
    } else if (node.id.startsWith("layer:")) {
      result.layerBoxes[node.id] = box;
    }
    if (node.edges && node.edges.length > 0) edgeContainers.push(node.edges);
    for (const child of node.children ?? []) visit(child, x, y);
  };
  for (const child of root.children ?? []) visit(child, root.x ?? 0, root.y ?? 0);
  if (root.edges && root.edges.length > 0) edgeContainers.push(root.edges);

  const leafBoxById = new Map<string, Box>([
    ...Object.entries(result.typeBoxes).map(([id, box]) => [typeIdForId(id), box] as const),
    ...Object.entries(result.chipBoxes).map(([id, box]) => [chipIdForGraph(id), box] as const),
  ]);

  for (const edges of edgeContainers) {
    for (const edge of edges) {
      result.edgeEndpoints[edge.id] = {
        source: edge.sources[0] ?? "",
        target: edge.targets[0] ?? "",
      };
      if (!edge.sections || edge.sections.length === 0) continue;
      const sourceBox = leafBoxById.get(edge.sources[0] ?? "");
      const origin = resolveEdgeOrigin(edge, sourceBox, origins, nodeOrigins);
      result.edgeRoutes[edge.id] = (edge.sections as unknown as Record<string, unknown>[]).map((section) => {
        return toRouteSection(section, origin);
      });
    }
  }
  return result;
}

function typeIdForId(id: string): string {
  return id.startsWith("type:") ? id : `type:${id}`;
}

function resolveEdgeOrigin(
  edge: LayoutGraphEdge,
  source: Box | undefined,
  origins: { x: number; y: number }[],
  nodeOrigins: Map<string, { x: number; y: number }>,
): { x: number; y: number } {
  if (source === undefined) return { x: 0, y: 0 };
  const containerId = (edge as Record<string, unknown>).container;
  if (typeof containerId === "string") {
    return nodeOrigins.get(containerId) ?? { x: 0, y: 0 };
  }
  return inferEdgeOrigin(edge.sections![0] as unknown as RouteSection, source, origins);
}

function toRouteSection(section: Record<string, unknown>, origin: { x: number; y: number }): RouteSection {
  const point = (pointField: "startPoint" | "endPoint", axis: "x" | "y"): number => {
    const pointRecord = section[pointField];
    if (pointRecord && typeof pointRecord === "object") {
      const value = (pointRecord as Record<string, unknown>)[axis];
      if (typeof value === "number") return value;
    }
    const directField = axis === "x" ? (pointField === "startPoint" ? "startX" : "endX") : (pointField === "startPoint" ? "startY" : "endY");
    const value = section[directField];
    return typeof value === "number" ? value : 0;
  };
  return {
    startX: point("startPoint", "x") + origin.x,
    startY: point("startPoint", "y") + origin.y,
    endX: point("endPoint", "x") + origin.x,
    endY: point("endPoint", "y") + origin.y,
    bendPoints: bendPointsOf(section).map((point) => ({ x: point.x + origin.x, y: point.y + origin.y })),
  };
}

function bendPointsOf(record: Record<string, unknown>): { x: number; y: number }[] {
  if (!Array.isArray(record.bendPoints)) return [];
  return record.bendPoints as { x: number; y: number }[];
}

function inferEdgeOrigin(section: RouteSection, source: Box, origins: { x: number; y: number }[]): { x: number; y: number } {
  const ports = [
    { x: source.x + source.width / 2, y: source.y + source.height },
    { x: source.x + source.width / 2, y: source.y },
    { x: source.x, y: source.y + source.height / 2 },
    { x: source.x + source.width, y: source.y + source.height / 2 },
  ];
  for (const origin of origins) {
    for (const port of ports) {
      if (Math.abs(port.x - origin.x - section.startX) <= 1 && Math.abs(port.y - origin.y - section.startY) <= 1) {
        return origin;
      }
    }
  }
  return { x: 0, y: 0 };
}

/** Assemble React Flow nodes/edges from absolute layout and current view filters. */
export function buildFlowGraph(
  diagram: ArchitectureDiagram,
  layout: LayoutResult,
  options: GraphOptions,
  onTogglePackage: (packageId: string) => void,
): { nodes: FlowNode[]; edges: FlowEdge[] } {
  const coverageProvided = diagram.coverageReports.provided > 0;
  const layers = [...diagram.layers].sort((a, b) => a.order - b.order || a.id.localeCompare(b.id));
  const maxLayerWidth = Math.max(0, ...Object.values(layout.layerBoxes).map((box) => box.width));
  const bandWidth = Math.max(maxLayerWidth + ELK_LAYOUT_SPEC.padding.layer * 2, 1200);
  const nodes: FlowNode[] = [];

  for (const layer of layers) {
    const box = layout.layerBoxes[layerGroupId(layer.id)];
    if (!box) continue;
    nodes.push({
      id: layerGroupId(layer.id),
      type: "layerBand",
      position: { x: 0, y: box.y - ELK_LAYOUT_SPEC.padding.layer },
      width: bandWidth,
      height: box.height + ELK_LAYOUT_SPEC.padding.layer * 2,
      data: { label: layer.name, nodeType: "layer", layerId: layer.id, coverageProvided },
      zIndex: 0,
      selectable: false,
      draggable: false,
    });
  }

  const packages = packageNodes(diagram);
  const patternIdsByType = new Map<string, string[]>();
  for (const pattern of diagram.patterns) {
    for (const participant of pattern.participants) {
      const list = patternIdsByType.get(participant) ?? [];
      list.push(pattern.id);
      patternIdsByType.set(participant, list);
    }
  }

  const visibleTypeIds = new Set<string>();
  for (const type of diagram.types) {
    if (matchesFilters(type, options, patternIdsByType, coverageProvided)) visibleTypeIds.add(type.id);
  }
  const neighbourIds = neighbourSet(diagram, options.hoveredType ?? options.selectedType);

  for (const [packageId, types] of packages) {
    const layerId = types[0].layerId;
    const layerBox = layout.layerBoxes[layerGroupId(layerId)];
    const layerOrigin = layerBox ? { x: layerBox.x, y: layerBox.y } : { x: 0, y: 0 };
    if (options.collapsedPackages.has(packageId)) {
      const chipBox = layout.chipBoxes[packageId];
      if (!chipBox) continue;
      nodes.push({
        id: chipIdForGraph(packageId),
        type: "packageChip",
        position: { x: chipBox.x - layerOrigin.x, y: chipBox.y - layerOrigin.y },
        width: chipBox.width,
        height: chipBox.height,
        data: {
          label: shortPackageName(types[0].packageName),
          nodeType: "chip",
          packageId,
          layerId,
          typeCount: types.length,
          coverageProvided,
          dimmed: !types.some((type) => visibleTypeIds.has(type.id)),
        },
        zIndex: 2,
        draggable: false,
      });
      continue;
    }
    const packageBox = layout.packageBoxes[packageId];
    if (!packageBox) continue;
    nodes.push({
      id: packageId,
      type: "packageHull",
      position: { x: packageBox.x - layerOrigin.x, y: packageBox.y - layerOrigin.y },
      width: packageBox.width,
      height: packageBox.height,
      data: {
        label: shortPackageName(types[0].packageName),
        nodeType: "package",
        packageId,
        layerId,
        typeCount: types.length,
        coverageProvided,
        onToggle: () => onTogglePackage(packageId),
      },
      zIndex: 1,
      selectable: false,
      draggable: false,
    });
    for (const type of types) {
      const box = layout.typeBoxes[type.id];
      if (!box) continue;
      if (type.isTest && !options.showTests) continue;
      const dimmed = !visibleTypeIds.has(type.id) || (neighbourIds !== null && !neighbourIds.has(type.id));
      nodes.push({
        id: type.id,
        type: "typeCard",
        position: { x: box.x - layerOrigin.x, y: box.y - layerOrigin.y },
        width: box.width,
        height: box.height,
        data: {
          label: type.name,
          nodeType: "type",
          typeNode: type,
          layerId: type.layerId,
          roles: type.roles,
          patternIds: patternIdsByType.get(type.id) ?? [],
          coverageProvided,
          dimmed,
          isTest: type.isTest,
        },
        zIndex: 3,
        draggable: false,
      });
    }
  }

  const activeFocus = options.hoveredType ?? options.selectedType;
  const typesById = new Map(diagram.types.map((type) => [type.id, type]));
  const endpointsByRawPair = new Map<string, Edge[]>();
  for (const edge of diagram.edges) {
    const key = `${endpointKey(edge.source, typesById, options.collapsedPackages)}->${endpointKey(edge.target, typesById, options.collapsedPackages)}`;
    const list = endpointsByRawPair.get(key) ?? [];
    list.push(edge);
    endpointsByRawPair.set(key, list);
  }

  const edges: FlowEdge[] = [];
  for (const [key, sections] of Object.entries(layout.edgeRoutes)) {
    const endpoints = layout.edgeEndpoints[key];
    if (!endpoints) continue;
    const sourceKey = stripGraphPrefix(endpoints.source);
    const targetKey = stripGraphPrefix(endpoints.target);
    const relatedEdges = endpointsByRawPair.get(`${sourceKey}->${targetKey}`) ?? [];
    if (relatedEdges.length === 0) continue;
    const focusActive = activeFocus !== null;
    const touchesFocus = relatedEdges.some((edge) => edge.source === activeFocus || edge.target === activeFocus);
    const visibleTouch = relatedEdges.some((edge) => visibleTypeIds.has(edge.source) || visibleTypeIds.has(edge.target));
    edges.push({
      id: key,
      type: "elkEdge",
      source: flowNodeId(endpoints.source),
      target: flowNodeId(endpoints.target),
      data: {
        edge: relatedEdges.length === 1 ? relatedEdges[0] : undefined,
        dominant: dominantEdges(relatedEdges),
        count: relatedEdges.reduce((total, edge) => total + Math.max(1, edge.count), 0),
        dimmed: (focusActive && !touchesFocus) || !visibleTouch,
        sections,
      },
      selectable: relatedEdges.length === 1,
    });
  }

  return { nodes, edges };
}

function endpointKey(typeId: string, typesById: Map<string, TypeNode>, collapsedPackages: Set<string>): string {
  const type = typesById.get(typeId);
  if (!type) return typeId;
  const packageId = packageGroupId(type);
  return collapsedPackages.has(packageId) ? packageId : typeId;
}

function flowNodeId(endpoint: string): string {
  if (endpoint.startsWith("type:")) return endpoint.slice("type:".length);
  if (endpoint.startsWith("chip:")) return endpoint;
  return endpoint;
}

function stripGraphPrefix(id: string): string {
  if (id.startsWith("type:")) return id.slice("type:".length);
  if (id.startsWith("chip:")) return id.slice("chip:".length);
  return id;
}

function dominantEdges(edges: Edge[]): RelationKind {
  const totals: Record<RelationKind, number> = {
    EXTENDS: 0,
    IMPLEMENTS: 0,
    FIELD: 0,
    PARAMETER: 0,
    RETURN: 0,
  };
  for (const edge of edges) {
    for (const kind of Object.keys(totals) as RelationKind[]) {
      totals[kind] += edge.counts[kind];
    }
  }
  return dominantRelationKind({ ...edges[0], counts: totals });
}

function matchesFilters(
  type: TypeNode,
  options: GraphOptions,
  patternIdsByType: Map<string, string[]>,
  coverageProvided: boolean,
): boolean {
  if (options.layerFilter && type.layerId !== options.layerFilter) return false;
  if (options.kindFilter && type.kind !== options.kindFilter) return false;
  if (options.patternFilter && !(patternIdsByType.get(type.id) ?? []).includes(options.patternFilter)) return false;
  if (options.search) {
    const query = options.search.toLowerCase();
    const haystack = `${type.name} ${type.packageName} ${type.roles.join(" ")}`.toLowerCase();
    if (!haystack.includes(query)) return false;
  }
  if (options.coverageFilter && coverageProvided) {
    const covered = type.coverage && type.coverage.lines.total > 0
      ? (type.coverage.lines.covered / type.coverage.lines.total) * 100
      : null;
    if (options.coverageFilter === "uncovered" && covered !== null && covered >= 40) return false;
    if (options.coverageFilter === "low" && (covered === null || covered >= 40)) return false;
    if (options.coverageFilter === "high" && (covered === null || covered < 70)) return false;
  }
  return true;
}

function neighbourSet(diagram: ArchitectureDiagram, focus: string | null): Set<string> | null {
  if (!focus) return null;
  const result = new Set<string>([focus]);
  for (const edge of diagram.edges) {
    if (edge.source === focus) result.add(edge.target);
    if (edge.target === focus) result.add(edge.source);
  }
  return result;
}

export function shortPackageName(packageName: string): string {
  if (!packageName) return "(default)";
  const parts = packageName.split(".");
  return parts.length <= 2 ? packageName : `…${parts.slice(-2).join(".")}`;
}

export function visibleLeafCount(diagram: ArchitectureDiagram, collapsedPackages: Set<string>, showTests: boolean): number {
  const visibleTypes = new Set<string>();
  for (const type of diagram.types) {
    if (type.isTest && !showTests) continue;
    visibleTypes.add(packageGroupId(type));
  }
  let count = 0;
  for (const type of diagram.types) {
    if (type.isTest && !showTests) continue;
    if (collapsedPackages.has(packageGroupId(type))) {
      if (visibleTypes.has(packageGroupId(type))) {
        count++;
        visibleTypes.delete(packageGroupId(type));
      }
    } else {
      count++;
    }
  }
  return count;
}
