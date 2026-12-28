import type { LayoutGraph } from "./layoutGraph";

export function runElkLayoutInWorker(graph: LayoutGraph): Promise<LayoutGraph> {
  return new Promise((resolve, reject) => {
    const worker = new Worker(new URL("./elkWorker.ts", import.meta.url), { type: "module" });
    worker.onmessage = (event: MessageEvent<{ result?: LayoutGraph; error?: string }>) => {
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
    worker.postMessage({ graph });
  });
}
