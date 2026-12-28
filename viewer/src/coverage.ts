import type { Coverage } from "./model";

export type CoverageBucket = "low" | "medium" | "high" | "excellent" | "neutral";

export function lineCoveragePercent(coverage: Coverage | null): number | null {
  if (!coverage || coverage.lines.total <= 0) return null;
  return (coverage.lines.covered / coverage.lines.total) * 100;
}

export function coverageBucket(percent: number | null): CoverageBucket {
  if (percent === null) return "neutral";
  if (percent < 40) return "low";
  if (percent < 70) return "medium";
  if (percent < 90) return "high";
  return "excellent";
}

export function coverageLabel(percent: number | null): string {
  return percent === null ? "No match" : `${Math.round(percent)}%`;
}
