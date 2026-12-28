import { coverageBucket, coverageLabel, lineCoveragePercent } from "./coverage";
import type { FlowEdge, FlowNode } from "./layoutGraph";
import { edgeSections } from "./components/FlowElements";
import { COVERAGE_COLORS, KIND_GLYPHS, RELATION_COLORS, RELATION_DASH, layerColor, roleLabel } from "./theme";

export function renderSvg(nodes: FlowNode[], edges: FlowEdge[]): string {
  const minX = Math.min(0, ...nodes.map((node) => node.position.x));
  const minY = Math.min(0, ...nodes.map((node) => node.position.y));
  const maxX = Math.max(1200, ...nodes.map((node) => node.position.x + node.width));
  const maxY = Math.max(800, ...nodes.map((node) => node.position.y + node.height));
  const pad = 32;
  const viewBox = `${minX - pad} ${minY - pad} ${maxX - minX + pad * 2} ${maxY - minY + pad * 2}`;
  const markers = Object.entries(RELATION_COLORS)
    .map(([kind, color]) => `<marker id="export-arrow-${kind}" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto"><path d="M 0 0 L 10 5 L 0 10 z" fill="${color}"/></marker>`)
    .join("");

  const ordered = [...nodes].sort((a, b) => (a.zIndex ?? 0) - (b.zIndex ?? 0));
  const nodeMarkup = ordered.map((node) => renderNode(node)).join("\n");
  const edgeMarkup = edges.map((edge) => renderEdge(edge)).join("\n");
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${viewBox}" width="${Math.round(maxX - minX + pad * 2)}" height="${Math.round(maxY - minY + pad * 2)}"><defs>${markers}</defs><rect x="${minX - pad}" y="${minY - pad}" width="${maxX - minX + pad * 2}" height="${maxY - minY + pad * 2}" fill="#0f111a"/>${edgeMarkup}${nodeMarkup}</svg>`;
}

function escapeXml(value: string): string {
  return value.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
}

function renderNode(node: FlowNode): string {
  const { x, y } = node.position;
  const { width, height } = node;
  const data = node.data;
  const opacity = data.dimmed ? 0.25 : 1;
  if (node.type === "layerBand") {
    return `<g opacity="0.9"><rect x="${x}" y="${y}" width="${width}" height="${height}" fill="#161926" stroke="${layerColor(data.layerId ?? "")}55" stroke-width="1"/><text x="${x + 16}" y="${y + 26}" fill="${layerColor(data.layerId ?? "")}" font-size="14" font-weight="600" font-family="sans-serif">${escapeXml(data.label)}</text></g>`;
  }
  if (node.type === "packageHull") {
    return `<rect x="${x}" y="${y}" width="${width}" height="${height}" rx="10" fill="#1b1f2e88" stroke="${layerColor(data.layerId ?? "")}66" stroke-dasharray="5 4" opacity="${opacity}"/><text x="${x + 12}" y="${y + 20}" fill="#a9b1d6" font-size="11" font-family="sans-serif">${escapeXml(data.label)} · ${data.typeCount} types</text>`;
  }
  if (node.type === "packageChip") {
    return `<g opacity="${opacity}"><rect x="${x}" y="${y}" width="${width}" height="${height}" rx="8" fill="#1c2133" stroke="${layerColor(data.layerId ?? "")}"/><text x="${x + 12}" y="${y + 34}" fill="#d5d7e8" font-size="12" font-weight="600" font-family="sans-serif">◫ ${escapeXml(data.label)}</text><text x="${x + 12}" y="${y + 56}" fill="#8b93b8" font-size="11" font-family="sans-serif">${data.typeCount} types (collapsed)</text></g>`;
  }
  const type = data.typeNode;
  if (!type) return "";
  const percent = data.coverageProvided ? lineCoveragePercent(type.coverage) : null;
  const bucket = coverageBucket(percent);
  const color = layerColor(type.layerId);
  const fill = data.coverageProvided ? COVERAGE_COLORS[bucket] : "#414868";
  const roles = (data.roles ?? []).slice(0, 3).map(roleLabel);
  return `<g opacity="${opacity}">
    <rect x="${x}" y="${y}" width="${width}" height="${height}" rx="7" fill="#1a1e2e" stroke="${type.isTest ? color + "99" : "#323850"}" stroke-width="1" stroke-dasharray="${type.isTest ? "4 3" : ""}"/>
    <rect x="${x}" y="${y}" width="4" height="${height}" rx="2" fill="${color}"/>
    <text x="${x + 12}" y="${y + 22}" fill="${color}" font-size="11" font-weight="700" font-family="monospace">${KIND_GLYPHS[type.kind]}</text>
    <text x="${x + 30}" y="${y + 22}" fill="#d5d7e8" font-size="12" font-weight="600" font-family="sans-serif">${escapeXml(type.name.length > 26 ? type.name.slice(0, 25) + "…" : type.name)}</text>
    ${data.coverageProvided ? `<rect x="${x + 12}" y="${y + 32}" width="${width - 24}" height="4" rx="2" fill="#323850"/><rect x="${x + 12}" y="${y + 32}" width="${(width - 24) * (percent ?? 0) / 100}" height="4" rx="2" fill="${fill}"/><text x="${x + 12}" y="${y + 50}" fill="#8b93b8" font-size="10" font-family="sans-serif">${coverageLabel(percent)} lines</text>` : ""}
    <text x="${x + 12}" y="${y + 70}" fill="#8b93b8" font-size="10" font-family="sans-serif">${escapeXml(roles.join(" · "))}</text>
  </g>`;
}

function renderEdge(edge: FlowEdge): string {
  const dominant = edge.data.dominant ?? "FIELD";
  const color = RELATION_COLORS[dominant];
  const dash = RELATION_DASH[dominant];
  const opacity = edge.data.dimmed ? 0.18 : 0.75;
  const paths = edgeSections(edge.data).map((section) => {
    const points = [
      `${section.startX},${section.startY}`,
      ...section.bendPoints.map((point) => `${point.x},${point.y}`),
      `${section.endX},${section.endY}`,
    ];
    return `<path d="M ${points.join(" L ")}" fill="none" stroke="${color}" stroke-width="1.5" ${dash ? `stroke-dasharray="${dash}"` : ""} marker-end="url(#export-arrow-${dominant})" opacity="${opacity}"/>`;
  }).join("");
  const first = edgeSections(edge.data)[0];
  const badge = edge.data.count > 1 && first ? (() => {
    const points = [first.startX, ...first.bendPoints.map((p) => p.x), first.endX];
    const x = points[Math.floor(points.length / 2)];
    const y = [first.startY, ...first.bendPoints.map((p) => p.y), first.endY][Math.floor(points.length / 2)];
    return `<circle cx="${x}" cy="${y}" r="10" fill="#0f111a" stroke="${color}"/><text x="${x}" y="${y + 3}" text-anchor="middle" fill="${color}" font-size="10" font-weight="600" font-family="sans-serif">${edge.data.count}</text>`;
  })() : "";
  return paths + badge;
}

export function downloadSvg(svg: string, fileName: string): void {
  triggerDownload(new Blob([svg], { type: "image/svg+xml;charset=utf-8" }), fileName);
}

export async function downloadPng(svg: string, fileName: string): Promise<void> {
  const blob = new Blob([svg], { type: "image/svg+xml;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  try {
    const image = await loadImage(url);
    const canvas = document.createElement("canvas");
    canvas.width = image.width * 2;
    canvas.height = image.height * 2;
    const context = canvas.getContext("2d");
    if (!context) throw new Error("Canvas context unavailable");
    context.scale(2, 2);
    context.drawImage(image, 0, 0);
    const pngBlob = await new Promise<Blob>((resolve, reject) =>
      canvas.toBlob((result) => result ? resolve(result) : reject(new Error("PNG encoding failed")), "image/png"),
    );
    triggerDownload(pngBlob, fileName);
  } finally {
    URL.revokeObjectURL(url);
  }
}

function loadImage(url: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = () => resolve(image);
    image.onerror = () => reject(new Error("Failed to load SVG for PNG export"));
    image.src = url;
  });
}

function triggerDownload(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = fileName;
  anchor.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
