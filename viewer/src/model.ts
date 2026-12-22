export type ArchitectureDiagram = {
  kind: "architecture-diagram";
  schemaVersion: string;
  project: {
    name: string;
    analyzedAt: string;
  };
  coverageReports: {
    provided: number;
  };
  modules: unknown[];
  layers: unknown[];
  types: unknown[];
  edges: unknown[];
  patterns: unknown[];
};
