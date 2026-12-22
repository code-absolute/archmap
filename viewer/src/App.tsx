import { useEffect, useState } from "react";
import devModel from "./dev-model.json";
import type { ArchitectureDiagram } from "./model";

function isDiagram(value: unknown): value is ArchitectureDiagram {
  if (!value || typeof value !== "object") {
    return false;
  }
  const record = value as Record<string, unknown>;
  return (
    record.kind === "architecture-diagram" &&
    typeof record.schemaVersion === "string" &&
    typeof record.project === "object" &&
    record.project !== null &&
    typeof (record.project as Record<string, unknown>).name === "string" &&
    Array.isArray(record.types) &&
    Array.isArray(record.edges)
  );
}

function loadEmbeddedDiagram(): ArchitectureDiagram | null {
  const element = document.getElementById("archmap-data");
  const content = element?.textContent?.trim();
  if (!content || content === "__ARCHMAP_DATA__") {
    return null;
  }
  try {
    const parsed: unknown = JSON.parse(content);
    return isDiagram(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

function loadDiagram(): ArchitectureDiagram {
  const embedded = loadEmbeddedDiagram();
  if (embedded) {
    return embedded;
  }
  if (isDiagram(devModel)) {
    return devModel;
  }
  throw new Error("No valid architecture diagram available.");
}

export function App() {
  const [diagram, setDiagram] = useState<ArchitectureDiagram | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    try {
      setDiagram(loadDiagram());
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  }, []);

  if (error) {
    return (
      <main>
        <h1>archmap</h1>
        <p>Failed to load model: {error}</p>
      </main>
    );
  }

  if (!diagram) {
    return (
      <main>
        <h1>archmap</h1>
        <p>Loading model...</p>
      </main>
    );
  }

  return (
    <main>
      <h1>archmap</h1>
      <p>Project: {diagram.project.name}</p>
      <p>Schema: {diagram.schemaVersion}</p>
      <p>Types: {diagram.types.length}</p>
      <p>Edges: {diagram.edges.length}</p>
      <p>Coverage reports: {diagram.coverageReports.provided}</p>
    </main>
  );
}
