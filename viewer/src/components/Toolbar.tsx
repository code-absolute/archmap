import { COVERAGE_COLORS, RELATION_COLORS } from "../theme";
import type { ArchitectureDiagram, PatternKind, TypeKind } from "../model";

export type ToolbarState = {
  search: string;
  layerFilter: string | null;
  kindFilter: TypeKind | null;
  patternFilter: string | null;
  coverageFilter: string | null;
  coverageHeat: boolean;
  showTests: boolean;
  showPatterns: boolean;
};

type Props = {
  diagram: ArchitectureDiagram;
  state: ToolbarState;
  onChange: (patch: Partial<ToolbarState>) => void;
  onCollapseAll: () => void;
  onExpandAll: () => void;
  onRelayout: () => void;
  isLayingOut: boolean;
  needsManualRelayout: boolean;
  onExportPng: () => void;
  onExportSvg: () => void;
};

const KINDS: TypeKind[] = ["CLASS", "INTERFACE", "ENUM", "OBJECT", "ANNOTATION_CLASS", "COMPOSABLE_FUNCTION"];
const KIND_SHORT: Record<TypeKind, string> = {
  CLASS: "Class",
  INTERFACE: "Interface",
  ENUM: "Enum",
  OBJECT: "Object",
  ANNOTATION_CLASS: "Annotation",
  COMPOSABLE_FUNCTION: "Composable",
};
const COVERAGE_FILTERS = [
  { id: "uncovered", label: "No match / <40%" },
  { id: "low", label: "<40%" },
  { id: "high", label: "≥70%" },
];

export function Toolbar({
  diagram,
  state,
  onChange,
  onCollapseAll,
  onExpandAll,
  onRelayout,
  isLayingOut,
  needsManualRelayout,
  onExportPng,
  onExportSvg,
}: Props) {
  const coverageProvided = diagram.coverageReports.provided > 0;
  const layers = [...diagram.layers].sort((a, b) => a.order - b.order || a.id.localeCompare(b.id));
  const activeHeat = coverageProvided && state.coverageHeat;
  return (
    <header className="toolbar">
      <div className="toolbar-row">
        <div className="brand">
          <span className="brand-name">archmap</span>
          <span className="project-name">{diagram.project.name}</span>
          <span className="counts">{diagram.types.length} types · {diagram.edges.length} edges</span>
        </div>
        <input
          className="search-input"
          type="search"
          placeholder="Search types, packages, roles…"
          value={state.search}
          onChange={(event) => onChange({ search: event.target.value })}
        />
        <div className="toolbar-actions">
          <button type="button" onClick={onCollapseAll}>Collapse all</button>
          <button type="button" onClick={onExpandAll}>Expand all</button>
          <button type="button" className={state.showTests ? "active" : ""} onClick={() => onChange({ showTests: !state.showTests })}>
            Tests
          </button>
          <button type="button" className={state.showPatterns ? "active" : ""} onClick={() => onChange({ showPatterns: !state.showPatterns })}>
            ◈ Patterns
          </button>
          <button type="button" onClick={onExportSvg}>SVG</button>
          <button type="button" onClick={onExportPng}>PNG</button>
          {(needsManualRelayout || isLayingOut) && (
            <button type="button" disabled={isLayingOut} onClick={onRelayout}>
              {isLayingOut ? "Laying out…" : "Relayout"}
            </button>
          )}
          {isLayingOut && !needsManualRelayout && <span className="status-note">Laying out…</span>}
        </div>
      </div>
      <div className="toolbar-row filter-row">
        <span className="filter-label">Layer</span>
        {layers.map((layer) => (
          <button
            type="button"
            key={layer.id}
            className={`chip ${state.layerFilter === layer.id ? "active" : ""}`}
            onClick={() => onChange({ layerFilter: state.layerFilter === layer.id ? null : layer.id })}
          >
            {layer.name}
          </button>
        ))}
        <span className="filter-label">Kind</span>
        {KINDS.map((kind) => (
          <button
            type="button"
            key={kind}
            className={`chip ${state.kindFilter === kind ? "active" : ""}`}
            onClick={() => onChange({ kindFilter: state.kindFilter === kind ? null : kind })}
          >
            {KIND_SHORT[kind]}
          </button>
        ))}
        {coverageProvided ? (
          <>
            <button type="button" className={`chip ${activeHeat ? "active" : ""}`} onClick={() => onChange({ coverageHeat: !state.coverageHeat })}>
              Coverage heat
            </button>
            {activeHeat && (
              <>
                <span className="filter-label">Coverage</span>
                {COVERAGE_FILTERS.map((filter) => (
                  <button
                    type="button"
                    key={filter.id}
                    className={`chip ${state.coverageFilter === filter.id ? "active" : ""}`}
                    onClick={() => onChange({ coverageFilter: state.coverageFilter === filter.id ? null : filter.id })}
                  >
                    {filter.label}
                  </button>
                ))}
                <span className="legend">
                  {(["low", "medium", "high", "excellent"] as const).map((bucket) => (
                    <span className="legend-item" key={bucket}>
                      <i style={{ backgroundColor: COVERAGE_COLORS[bucket] }} />
                      {bucket === "low" ? "<40" : bucket === "medium" ? "40–69" : bucket === "high" ? "70–89" : "90+"}
                    </span>
                  ))}
                </span>
              </>
            )}
          </>
        ) : (
          <span className="no-coverage-note">No coverage report</span>
        )}
      </div>
      {state.showPatterns && diagram.patterns.length > 0 && (
        <div className="toolbar-row pattern-row">
          <span className="filter-label">Patterns</span>
          {diagram.patterns.map((pattern) => (
            <button
              type="button"
              key={pattern.id}
              title={`${pattern.pattern} · ${pattern.confidence}`}
              className={`chip pattern-chip ${state.patternFilter === pattern.id ? "active" : ""}`}
              onClick={() => onChange({ patternFilter: state.patternFilter === pattern.id ? null : pattern.id })}
            >
              ◈ {pattern.pattern as PatternKind} <em>{pattern.confidence[0]}</em>
            </button>
          ))}
        </div>
      )}
      <div className="toolbar-row relation-legend">
        {Object.entries(RELATION_COLORS).map(([kind, color]) => (
          <span className="legend-item" key={kind}>
            <i style={{ backgroundColor: color }} /> {kind}
          </span>
        ))}
      </div>
    </header>
  );
}
