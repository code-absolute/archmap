import type { LayoutGraph } from "./layoutGraph";

type WorkerRequest = { graph: LayoutGraph };
type WorkerResponse = { result?: LayoutGraph; error?: string };

function startWorker(): Worker {
  const source = document.getElementById("archmap-elk-worker")?.textContent ?? "";
  if (source) {
    const blob = new Blob([source], { type: "text/javascript" });
    return new Worker(URL.createObjectURL(blob));
  }
  return new Worker(new URL("./elkWorker.ts", import.meta.url), { type: "module" });
}

export function runElkLayoutInWorker(graph: LayoutGraph): Promise<LayoutGraph> {
  return new Promise((resolve, reject) => {
    const worker = startWorker();
    worker.onmessage = (event: MessageEvent<WorkerResponse>) => {
      worker.terminate();
      if (event.data.error) {
        reject(new Error(event.data.error));
      } else if (event.data.result) {
        resolve(event.data.result);
      } else {
        reject(new Error("ELK worker returned no layout"));
      }
    };
    worker.onerror = (event) => {
      worker.terminate();
      reject(new Error(event.message || "ELK worker failed"));
    };
    worker.postMessage({ graph } satisfies WorkerRequest);
  });
}
