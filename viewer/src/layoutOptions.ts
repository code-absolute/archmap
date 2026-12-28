import elkLayoutSpec from "../../model/src/main/resources/archmap/elk-layout-spec.json";

// Single shared spec consumed by both ELK Java (CLI) and elkjs (viewer).
export const ELK_LAYOUT_SPEC = elkLayoutSpec;
export const ELK_LAYOUT_OPTIONS: Record<string, string> = elkLayoutSpec.options;
export const COLLAPSE_DEFAULT_THRESHOLD = elkLayoutSpec.viewerDefaults.collapsePackagesAboveTypes;
