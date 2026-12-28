export type ArchitectureDiagram = {
  kind: "architecture-diagram";
  schemaVersion: string;
  generator: { name: string; version: string };
  project: { name: string; analyzedAt: string };
  coverageReports: { provided: number };
  modules: Module[];
  layers: Layer[];
  types: TypeNode[];
  edges: Edge[];
  patterns: PatternInstance[];
  layout: DiagramLayout;
};

export type Module = {
  id: string;
  name: string;
  dir: string;
};

export type Layer = {
  id: string;
  name: string;
  order: number;
  color: string | null;
  description: string | null;
};

export type TypeKind =
  | "CLASS"
  | "INTERFACE"
  | "ENUM"
  | "OBJECT"
  | "ANNOTATION_CLASS"
  | "COMPOSABLE_FUNCTION";

export type SupertypeRelation = "EXTENDS" | "IMPLEMENTS";

export type CoverageCounter = { covered: number; total: number };

export type Coverage = {
  lines: CoverageCounter;
  branches: CoverageCounter;
  methods: CoverageCounter;
};

export type TypeNode = {
  id: string;
  name: string;
  kind: TypeKind;
  moduleId: string;
  packageName: string;
  outerTypeId: string | null;
  isCompanion: boolean;
  isTest: boolean;
  layerId: string;
  filePath: string | null;
  externalSupertypes: { name: string; relation: SupertypeRelation }[];
  coverage: Coverage | null;
  roles: string[];
};

export type RelationKind = keyof EdgeCounts;

export type EdgeCounts = {
  EXTENDS: number;
  IMPLEMENTS: number;
  FIELD: number;
  PARAMETER: number;
  RETURN: number;
};

export type Edge = {
  id: string;
  source: string;
  target: string;
  counts: EdgeCounts;
  count: number;
};

export type PatternKind =
  | "mvvm"
  | "mvi"
  | "mvp"
  | "repository"
  | "use-case"
  | "di"
  | "clean-architecture";

export type Confidence = "HIGH" | "MEDIUM" | "LOW";

export type EvidenceKind =
  | "ANNOTATION"
  | "SUPERTYPE"
  | "NAMING"
  | "PACKAGE"
  | "LAYER"
  | "EDGE"
  | "STATE_HOLDER"
  | "STRUCTURE"
  | "CONFIG";

export type Evidence = {
  kind: EvidenceKind;
  summary: string;
  typeIds: string[];
};

export type PatternInstance = {
  id: string;
  pattern: PatternKind;
  confidence: Confidence;
  participants: string[];
  evidence: Evidence[];
};

export type Point = { x: number; y: number };

export type RouteSection = {
  startX: number;
  startY: number;
  endX: number;
  endY: number;
  bendPoints: Point[];
};

export type EdgeRoute = { sections: RouteSection[] };

export type NodeLayout = { x: number; y: number; width: number; height: number };

export type DiagramLayout = {
  engine: string;
  nodes: Record<string, NodeLayout>;
  groups: Record<string, NodeLayout>;
  edgeRoutes: Record<string, EdgeRoute>;
};

export const RELATION_KINDS: RelationKind[] = [
  "EXTENDS",
  "IMPLEMENTS",
  "FIELD",
  "PARAMETER",
  "RETURN",
];

export function isDiagram(value: unknown): value is ArchitectureDiagram {
  if (!value || typeof value !== "object") return false;
  const record = value as Record<string, unknown>;
  return (
    record.kind === "architecture-diagram" &&
    typeof record.schemaVersion === "string" &&
    typeof record.project === "object" &&
    record.project !== null &&
    typeof (record.project as Record<string, unknown>).name === "string" &&
    Array.isArray(record.modules) &&
    Array.isArray(record.layers) &&
    Array.isArray(record.types) &&
    Array.isArray(record.edges) &&
    Array.isArray(record.patterns) &&
    typeof record.layout === "object" &&
    record.layout !== null
  );
}

export function dominantRelationKind(edge: Edge): RelationKind {
  let dominant: RelationKind = "FIELD";
  let highest = -1;
  for (const kind of RELATION_KINDS) {
    if (edge.counts[kind] > highest) {
      highest = edge.counts[kind];
      dominant = kind;
    }
  }
  return dominant;
}

export function packageGroupId(type: TypeNode): string {
  return `package:${type.layerId}:${type.moduleId}:${type.packageName}`;
}

export function layerGroupId(layerId: string): string {
  return `layer:${layerId}`;
}
