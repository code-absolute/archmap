import ELK from "elkjs/lib/elk.bundled.js";
import type { LayoutGraph } from "./layoutGraph";

type WorkerRequest = { graph: LayoutGraph };
type WorkerResponse = { result?: LayoutGraph; error?: string };

const elk = new ELK();

self.onmessage = async (event: MessageEvent<WorkerRequest>) => {
  try {
    const result = (await elk.layout(event.data.graph as never)) as unknown as LayoutGraph;
    const response: WorkerResponse = { result };
    self.postMessage(response);
  } catch (error) {
    const response: WorkerResponse = { error: error instanceof Error ? error.message : String(error) };
    self.postMessage(response);
  }
};
