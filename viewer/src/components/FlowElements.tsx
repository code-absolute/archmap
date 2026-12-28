import { Handle, Position, type EdgeProps, type NodeProps } from "@xyflow/react";
import { coverageBucket, coverageLabel, lineCoveragePercent } from "../coverage";
import type { FlowEdgeData, FlowNodeData } from "../layoutGraph";
import {
  COVERAGE_COLORS,
  KIND_GLYPHS,
  RELATION_COLORS,
  RELATION_DASH,
  layerColor,
  roleLabel,
} from "../theme";

function nodeHandles() {
  return (
    <>
      <Handle type="target" position={Position.Bottom} />
      <Handle type="source" position={Position.Top} />
    </>
  );
}

export function LayerBandNode({ data }: NodeProps) {
  const info = data as unknown as FlowNodeData;
  return (
    <>
      {nodeHandles()}
      <div className="layer-band" style={{ borderTopColor: layerColor(info.layerId ?? "") }}>
        <span className="layer-band-title">{info.label}</span>
      </div>
    </>
  );
}

export function PackageHullNode({ data }: NodeProps) {
  const info = data as unknown as FlowNodeData;
  return (
    <>
      {nodeHandles()}
      <div className="package-hull" style={{ borderColor: `${layerColor(info.layerId ?? "")}55` }}>
        <div className="package-hull-header">
          <span className="package-hull-name">{info.label}</span>
          <span className="package-hull-count">{info.typeCount} types</span>
          <button
            type="button"
            className="package-toggle"
            title="Collapse package"
            onClick={(event) => {
              event.stopPropagation();
              info.onToggle?.();
            }}
          >
            −
          </button>
        </div>
      </div>
    </>
  );
}

export function PackageChipNode({ data }: NodeProps) {
  const info = data as unknown as FlowNodeData;
  return (
    <>
      {nodeHandles()}
      <div
        className={`package-chip ${info.dimmed ? "dimmed" : ""}`}
        style={{ borderColor: layerColor(info.layerId ?? "") }}
      >
        <span className="kind-glyph" style={{ backgroundColor: `${layerColor(info.layerId ?? "")}33` }}>
          ◫
        </span>
        <div className="chip-text">
          <span className="chip-title">{info.label}</span>
          <span className="chip-sub">{info.typeCount} types · click to expand</span>
        </div>
      </div>
    </>
  );
}

export function TypeCardNode({ data }: NodeProps) {
  const info = data as unknown as FlowNodeData;
  const type = info.typeNode;
  if (!type) return null;
  const percent = info.coverageProvided ? lineCoveragePercent(type.coverage) : null;
  const bucket = coverageBucket(percent);
  const color = layerColor(type.layerId);
  return (
    <>
      {nodeHandles()}
      <div
        className={`type-card ${info.dimmed ? "dimmed" : ""} ${info.isTest ? "test-card" : ""}`}
        style={{
          borderLeftColor: color,
          backgroundColor: info.coverageProvided ? `${COVERAGE_COLORS[bucket]}10` : undefined,
        }}
      >
        <span className="kind-glyph" style={{ borderColor: color, color }}>
          {KIND_GLYPHS[type.kind]}
        </span>
        <div className="type-card-body">
          <div className="type-card-top">
            <span className="type-name">{info.label}</span>
            {info.patternIds && info.patternIds.length > 0 && (
              <span className="pattern-marker" title="Pattern member">◈</span>
            )}
          </div>
          {info.coverageProvided && (
            <div className="coverage-bar" title={`Line coverage ${coverageLabel(percent)}`}>
              <div
                className="coverage-fill"
                style={{ width: `${percent ?? 0}%`, backgroundColor: COVERAGE_COLORS[bucket] }}
              />
              <span className="coverage-text">{coverageLabel(percent)}</span>
            </div>
          )}
          {info.roles && info.roles.length > 0 && (
            <div className="role-pills">
              {info.roles.slice(0, 3).map((role) => (
                <span className="role-pill" key={role}>{roleLabel(role)}</span>
              ))}
            </div>
          )}
        </div>
      </div>
    </>
  );
}

export function PatternHullNode({ data }: NodeProps) {
  const info = data as unknown as FlowNodeData;
  return <div className="pattern-hull" style={{ borderColor: info.label }} />;
}

export function ElkEdge({ id, data }: EdgeProps) {
  const info = data as unknown as FlowEdgeData;
  const dominant = info.dominant ?? "FIELD";
  const color = RELATION_COLORS[dominant];
  const dash = RELATION_DASH[dominant];
  return (
    <>
      <g id={id} className={`elk-edge ${info.dimmed ? "dimmed" : ""}`}>
        <path
          d={edgePath(info)}
          fill="none"
          stroke={color}
          strokeWidth={info.dimmed ? 1 : 1.5}
          strokeDasharray={dash || undefined}
          markerEnd={`url(#arrow-${dominant})`}
          opacity={info.dimmed ? 0.18 : 0.75}
        />
        {info.count > 1 && (() => {
          const position = countBadgePosition(info);
          return (
            <g transform={`translate(${position.x},${position.y})`}>
              <circle r="10" fill="#1a1b26" stroke={color} strokeWidth="1" />
              <text textAnchor="middle" dominantBaseline="central" fill={color} fontSize="10" fontWeight="600">
                {info.count}
              </text>
            </g>
          );
        })()}
      </g>
    </>
  );
}

export function edgeSections(data: FlowEdgeData): {
  startX: number;
  startY: number;
  endX: number;
  endY: number;
  bendPoints: { x: number; y: number }[];
}[] {
  return ((data as FlowEdgeData & { sections?: unknown }).sections ?? []).map((section) => {
    const record = section as Record<string, unknown>;
    return {
      startX: typeof record.startX === "number" ? record.startX : 0,
      startY: typeof record.startY === "number" ? record.startY : 0,
      endX: typeof record.endX === "number" ? record.endX : 0,
      endY: typeof record.endY === "number" ? record.endY : 0,
      bendPoints: Array.isArray(record.bendPoints) ? (record.bendPoints as { x: number; y: number }[]) : [],
    };
  });
}

function edgePath(info: FlowEdgeData): string {
  return edgeSections(info)
    .map((section) => {
      const points = [
        { x: section.startX, y: section.startY },
        ...section.bendPoints,
        { x: section.endX, y: section.endY },
      ];
      return points.map((point, index) => `${index === 0 ? "M" : "L"}${point.x},${point.y}`).join(" ");
    })
    .join(" ");
}

function countBadgePosition(info: FlowEdgeData): { x: number; y: number } {
  const section = edgeSections(info)[0];
  if (!section) return { x: 0, y: 0 };
  const points = [
    { x: section.startX, y: section.startY },
    ...section.bendPoints,
    { x: section.endX, y: section.endY },
  ];
  return points[Math.floor(points.length / 2)];
}
