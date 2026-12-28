import ELK from "elkjs/lib/elk.bundled.js";
import { describe, expect, it } from "vitest";
import { renderSvg } from "./export";
import {
  buildElkInputGraph,
  buildFlowGraph,
  flattenLayoutGraph,
  packageNodes,
  precomputedAsLayoutGraph,
  visibleLeafCount,
  type GraphOptions,
} from "./layoutGraph";
import { COLLAPSE_DEFAULT_THRESHOLD, ELK_LAYOUT_OPTIONS } from "./layoutOptions";
import { isDiagram, type ArchitectureDiagram } from "./model";
import minimalFixture from "./fixtures/minimal-no-coverage.json";
import coverageFixture from "./fixtures/small-with-coverage-and-patterns.json";
import rokucastFixture from "./fixtures/rokucast.json";

const baseOptions: GraphOptions = {
  collapsedPackages: new Set(),
  showTests: true,
  search: "",
  layerFilter: null,
  kindFilter: null,
  patternFilter: null,
  coverageFilter: null,
  hoveredType: null,
  selectedType: null,
  selectedPattern: null,
};

const noop = () => {};

describe("golden fixtures", () => {
  it("loads minimal no-coverage fixture", () => {
    expect(isDiagram(minimalFixture)).toBe(true);
  });

  it("loads coverage and patterns fixture", () => {
    expect(isDiagram(coverageFixture)).toBe(true);
  });

  it("loads real RokuCast output", () => {
    expect(isDiagram(rokucastFixture)).toBe(true);
  });
});

describe("precomputed layout", () => {
  const diagram = rokucastFixture as unknown as ArchitectureDiagram;
  const layout = flattenLayoutGraph(precomputedAsLayoutGraph(diagram));

  it("positions every RokuCast type", () => {
    expect(Object.keys(layout.typeBoxes)).toHaveLength(diagram.types.length);
  });

  it("routes every RokuCast edge", () => {
    expect(Object.keys(layout.edgeRoutes)).toHaveLength(diagram.edges.length);
  });

  it("converts nested relative positions to absolute coordinates", () => {
    const edge = diagram.edges.find((item) => item.source.endsWith("ScreenState.Error"));
    const route = layout.edgeRoutes[edge!.id][0];
    const source = layout.typeBoxes[edge!.source];
    expect(route.startX).toBeGreaterThanOrEqual(source.x);
    expect(route.startX).toBeLessThanOrEqual(source.x + source.width);
  });

  it("builds flow nodes for all types and layers", () => {
    const { nodes } = buildFlowGraph(diagram, layout, baseOptions, noop);
    expect(nodes.filter((node) => node.type === "typeCard")).toHaveLength(diagram.types.length);
  });

  it("renders SVG with layer bands and edges", () => {
    const { nodes, edges } = buildFlowGraph(diagram, layout, baseOptions, noop);
    const svg = renderSvg(nodes, edges);
    expect(svg).toContain("<svg");
    expect(svg).toContain("UI");
    expect(svg).toContain("<path");
  });
});

describe("ELK.js relayout", () => {
  const diagram = rokucastFixture as unknown as ArchitectureDiagram;

  it("uses the shared ELK options", () => {
    const graph = buildElkInputGraph(diagram, new Set());
    expect(graph.layoutOptions).toEqual(ELK_LAYOUT_OPTIONS);
  });

  it("lays out all types in expanded RokuCast graph", async () => {
    const result = await new ELK().layout(buildElkInputGraph(diagram, new Set()) as never);
    const layout = flattenLayoutGraph(result as unknown as Parameters<typeof flattenLayoutGraph>[0]);
    expect(Object.keys(layout.typeBoxes)).toHaveLength(diagram.types.length);
  });

  it("lays out collapsed package chips", async () => {
    const collapsed = new Set(packageNodes(diagram).keys());
    const result = await new ELK().layout(buildElkInputGraph(diagram, collapsed) as never);
    const layout = flattenLayoutGraph(result as unknown as Parameters<typeof flattenLayoutGraph>[0]);
    expect(Object.keys(layout.chipBoxes)).toHaveLength(collapsed.size);
    expect(Object.keys(layout.edgeRoutes).length).toBeGreaterThan(0);
  });

  it("flattens ELK.js edge section coordinates", async () => {
    const minimal = minimalFixture as unknown as ArchitectureDiagram;
    const result = await new ELK().layout(buildElkInputGraph(minimal, new Set()) as never);
    const layout = flattenLayoutGraph(result as unknown as Parameters<typeof flattenLayoutGraph>[0]);
    const section = Object.values(layout.edgeRoutes)[0][0];
    expect(Number.isFinite(section.startX)).toBe(true);
    expect(Number.isFinite(section.endY)).toBe(true);
  });
});

describe("viewer defaults and filters", () => {
  const diagram = rokucastFixture as unknown as ArchitectureDiagram;
  const layout = flattenLayoutGraph(precomputedAsLayoutGraph(diagram));
  const allPackages = new Set(packageNodes(diagram).keys());

  it("keeps RokuCast below the collapse default threshold", () => {
    expect(diagram.types.length).toBeLessThan(COLLAPSE_DEFAULT_THRESHOLD);
  });

  it("collapses every package when all packages are collapsed", () => {
    expect(visibleLeafCount(diagram, allPackages, true)).toBe(allPackages.size);
  });

  it("dims non-matching types on search", () => {
    const { nodes } = buildFlowGraph(diagram, layout, { ...baseOptions, search: "RokuCastScreen" }, noop);
    expect(nodes.some((node) => node.type === "typeCard" && node.data.dimmed)).toBe(true);
  });

  it("shows coverage bars only for covered fixtures", async () => {
    const covered = coverageFixture as unknown as ArchitectureDiagram;
    const elkResult = await new ELK().layout(buildElkInputGraph(covered, new Set()) as never);
    const coveredLayout = flattenLayoutGraph(elkResult as unknown as Parameters<typeof flattenLayoutGraph>[0]);
    const { nodes } = buildFlowGraph(covered, coveredLayout, baseOptions, noop);
    expect(nodes.some((node) => node.type === "typeCard" && node.data.coverageProvided)).toBe(true);
  });
});
