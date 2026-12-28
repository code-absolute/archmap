import { coverageBucket, coverageLabel, lineCoveragePercent } from "../coverage";
import {
  dominantRelationKind,
  packageGroupId,
  type ArchitectureDiagram,
  type Edge,
  type PatternInstance,
  type RelationKind,
  type TypeNode,
} from "../model";
import { COVERAGE_COLORS, KIND_GLYPHS, RELATION_COLORS, layerColor, roleLabel } from "../theme";

export type Selection = {
  typeId?: string;
  patternId?: string;
  edgeId?: string;
  packageId?: string;
};

type Props = {
  diagram: ArchitectureDiagram;
  selection: Selection;
  onSelectType: (typeId: string) => void;
  onClose: () => void;
};

export function Inspector({ diagram, selection, onSelectType, onClose }: Props) {
  const type = selection.typeId ? diagram.types.find((item) => item.id === selection.typeId) : undefined;
  const pattern = selection.patternId ? diagram.patterns.find((item) => item.id === selection.patternId) : undefined;
  const edge = selection.edgeId ? diagram.edges.find((item) => item.id === selection.edgeId) : undefined;
  const packageTypes = selection.packageId
    ? diagram.types.filter((item) => packageGroupId(item) === selection.packageId)
    : undefined;

  return (
    <aside className="inspector">
      <div className="inspector-header">
        <span>Inspector</span>
        {(type || pattern || edge || packageTypes) && (
          <button type="button" className="inspector-close" onClick={onClose} title="Clear selection">×</button>
        )}
      </div>
      <div className="inspector-body">
        {type && <TypeDetails diagram={diagram} type={type} onSelectType={onSelectType} />}
        {pattern && <PatternDetails diagram={diagram} pattern={pattern} onSelectType={onSelectType} />}
        {edge && <EdgeDetails diagram={diagram} edge={edge} onSelectType={onSelectType} />}
        {packageTypes && (
          <PackageDetails packageId={selection.packageId!} types={packageTypes} onSelectType={onSelectType} />
        )}
        {!type && !pattern && !edge && !packageTypes && (
          <div className="empty-inspector">
            <p>Click a type, pattern, edge, or package to inspect it.</p>
            <p>Hover a node to trace its neighbours.</p>
          </div>
        )}
      </div>
    </aside>
  );
}

function TypeDetails({ diagram, type, onSelectType }: { diagram: ArchitectureDiagram; type: TypeNode; onSelectType: (id: string) => void }) {
  const coverageProvided = diagram.coverageReports.provided > 0;
  const percent = coverageProvided ? lineCoveragePercent(type.coverage) : null;
  const bucket = coverageBucket(percent);
  const outgoing = diagram.edges.filter((edge) => edge.source === type.id);
  const incoming = diagram.edges.filter((edge) => edge.target === type.id);
  const patterns = diagram.patterns.filter((pattern) => pattern.participants.includes(type.id));
  return (
    <>
      <div className="detail-title">
        <span className="kind-glyph large" style={{ color: layerColor(type.layerId), borderColor: layerColor(type.layerId) }}>
          {KIND_GLYPHS[type.kind]}
        </span>
        <div>
          <h2>{type.name}</h2>
          <span className="subtle">{type.kind}{type.isTest ? " · Test" : ""}</span>
        </div>
      </div>
      <dl className="detail-list">
        <dt>Layer</dt><dd>{diagram.layers.find((layer) => layer.id === type.layerId)?.name ?? type.layerId}</dd>
        <dt>Module</dt><dd>{type.moduleId}</dd>
        <dt>Package</dt><dd className="wrap">{type.packageName || "(default)"}</dd>
        {type.filePath && <><dt>File</dt><dd className="wrap">{type.filePath}</dd></>}
      </dl>
      {type.roles.length > 0 && (
        <Section title="Roles">
          <div className="role-pills detail-pills">
            {type.roles.map((role) => <span className="role-pill" key={role}>{roleLabel(role)}</span>)}
          </div>
        </Section>
      )}
      {coverageProvided && (
        <Section title="Coverage">
          <div className="coverage-detail">
            <span className="coverage-dot" style={{ backgroundColor: COVERAGE_COLORS[bucket] }} />
            <strong>{coverageLabel(percent)}</strong>
            <span className="subtle">lines</span>
          </div>
          {type.coverage && (
            <div className="subtle small">
              branches {type.coverage.branches.covered}/{type.coverage.branches.total} ·
              methods {type.coverage.methods.covered}/{type.coverage.methods.total}
            </div>
          )}
        </Section>
      )}
      {type.externalSupertypes.length > 0 && (
        <Section title="External supertypes">
          {type.externalSupertypes.map((supertype) => (
            <div className="subtle small" key={`${supertype.relation}:${supertype.name}`}>
              {supertype.relation} {supertype.name}
            </div>
          ))}
        </Section>
      )}
      <Section title={`Outgoing (${outgoing.length})`}>
        {outgoing.length === 0 && <div className="subtle small">None</div>}
        {outgoing.map((edge) => (
          <button type="button" className="link-row" key={edge.id} onClick={() => onSelectType(edge.target)}>
            <span style={{ color: RELATION_COLORS[dominantRelationKind(edge)] }}>→</span>
            <span className="wrap">{diagram.types.find((item) => item.id === edge.target)?.name ?? edge.target}</span>
            <span className="subtle small">{edge.count}</span>
          </button>
        ))}
      </Section>
      <Section title={`Incoming (${incoming.length})`}>
        {incoming.length === 0 && <div className="subtle small">None</div>}
        {incoming.map((edge) => (
          <button type="button" className="link-row" key={edge.id} onClick={() => onSelectType(edge.source)}>
            <span style={{ color: RELATION_COLORS[dominantRelationKind(edge)] }}>←</span>
            <span className="wrap">{diagram.types.find((item) => item.id === edge.source)?.name ?? edge.source}</span>
            <span className="subtle small">{edge.count}</span>
          </button>
        ))}
      </Section>
      {patterns.length > 0 && (
        <Section title="Patterns">
          {patterns.map((pattern) => (
            <div className="subtle small" key={pattern.id}>◈ {pattern.pattern} · {pattern.confidence}</div>
          ))}
        </Section>
      )}
    </>
  );
}

function PatternDetails({ diagram, pattern, onSelectType }: { diagram: ArchitectureDiagram; pattern: PatternInstance; onSelectType: (id: string) => void }) {
  return (
    <>
      <div className="detail-title">
        <span className="pattern-title">◈ {pattern.pattern}</span>
        <span className={`confidence confidence-${pattern.confidence.toLowerCase()}`}>{pattern.confidence}</span>
      </div>
      <Section title={`Evidence (${pattern.evidence.length})`}>
        {pattern.evidence.map((evidence, index) => (
          <div className="evidence-item" key={`${evidence.kind}:${index}`}>
            <span className="evidence-kind">{evidence.kind}</span>
            <span>{evidence.summary}</span>
          </div>
        ))}
      </Section>
      <Section title={`Members (${pattern.participants.length})`}>
        {pattern.participants.map((id) => (
          <button type="button" className="link-row" key={id} onClick={() => onSelectType(id)}>
            <span className="wrap">{diagram.types.find((type) => type.id === id)?.name ?? id}</span>
          </button>
        ))}
      </Section>
    </>
  );
}

function EdgeDetails({ diagram, edge, onSelectType }: { diagram: ArchitectureDiagram; edge: Edge; onSelectType: (id: string) => void }) {
  const source = diagram.types.find((type) => type.id === edge.source);
  const target = diagram.types.find((type) => type.id === edge.target);
  return (
    <>
      <div className="detail-title"><h2>Relation</h2></div>
      <div className="edge-detail-pair">
        <button type="button" className="link-row" onClick={() => onSelectType(edge.source)}>{source?.name ?? edge.source}</button>
        <span style={{ color: RELATION_COLORS[dominantRelationKind(edge)] }}>→</span>
        <button type="button" className="link-row" onClick={() => onSelectType(edge.target)}>{target?.name ?? edge.target}</button>
      </div>
      <Section title="Breakdown">
        {(Object.entries(edge.counts) as [RelationKind, number][]).filter(([, count]) => count > 0).map(([kind, count]) => (
          <div className="breakdown-row" key={kind}>
            <span style={{ color: RELATION_COLORS[kind] }}>{kind}</span>
            <strong>{count}</strong>
          </div>
        ))}
      </Section>
    </>
  );
}

function PackageDetails({ packageId, types, onSelectType }: { packageId: string; types: TypeNode[]; onSelectType: (id: string) => void }) {
  return (
    <>
      <div className="detail-title"><h2>{packageId.split(":").slice(3).join(":") || "(default)"}</h2></div>
      <Section title={`Types (${types.length})`}>
        {types.map((type) => (
          <button type="button" className="link-row" key={type.id} onClick={() => onSelectType(type.id)}>
            <span className="kind-glyph small" style={{ color: layerColor(type.layerId), borderColor: layerColor(type.layerId) }}>
              {KIND_GLYPHS[type.kind]}
            </span>
            <span className="wrap">{type.name}</span>
          </button>
        ))}
      </Section>
    </>
  );
}

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <section className="detail-section">
      <h3>{title}</h3>
      {children}
    </section>
  );
}
