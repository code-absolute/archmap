import type { CoverageBucket } from "./coverage";
import type { RelationKind, TypeKind } from "./model";

export const LAYER_COLORS: Record<string, string> = {
  ui: "#7aa2f7",
  domain: "#bb9af7",
  data: "#7dcfff",
  di: "#e0af68",
  platform: "#ff9e64",
  core: "#9ece6a",
  test: "#f7768e",
  unclassified: "#6c7086",
};

export const RELATION_COLORS: Record<RelationKind, string> = {
  EXTENDS: "#f7768e",
  IMPLEMENTS: "#bb9af7",
  FIELD: "#7aa2f7",
  PARAMETER: "#7dcfff",
  RETURN: "#9ece6a",
};

export const RELATION_DASH: Record<RelationKind, string> = {
  EXTENDS: "",
  IMPLEMENTS: "6 4",
  FIELD: "",
  PARAMETER: "3 4",
  RETURN: "8 3",
};

export const COVERAGE_COLORS: Record<CoverageBucket, string> = {
  low: "#f7768e",
  medium: "#e0af68",
  high: "#9ece6a",
  excellent: "#73daca",
  neutral: "#414868",
};

export const KIND_GLYPHS: Record<TypeKind, string> = {
  CLASS: "C",
  INTERFACE: "I",
  ENUM: "E",
  OBJECT: "O",
  ANNOTATION_CLASS: "@",
  COMPOSABLE_FUNCTION: "ƒ",
};

export function layerColor(layerId: string): string {
  return LAYER_COLORS[layerId] ?? LAYER_COLORS.unclassified;
}

export function roleLabel(role: string): string {
  return role
    .split("-")
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join(" ");
}

export const PATTERN_COLORS: Record<string, string> = {
  mvvm: "#7aa2f7",
  mvi: "#bb9af7",
  mvp: "#7dcfff",
  repository: "#9ece6a",
  "use-case": "#e0af68",
  di: "#ff9e64",
  "clean-architecture": "#f7768e",
};
