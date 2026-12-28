import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { viteSingleFile } from "vite-plugin-singlefile";
import type { Plugin } from "vite";

function inlineElkWorker(): Plugin {
  return {
    name: "inline-elk-worker",
    apply: "build",
    enforce: "post",
    generateBundle(_options, bundle) {
      const htmlEntry = Object.values(bundle).find((chunk) => chunk.type === "asset" && /\.html$/.test(chunk.fileName));
      if (!htmlEntry) return;
      for (const [fileName, chunk] of Object.entries(bundle)) {
        if (chunk.type === "asset" && /^elkWorker-.*\.js$/.test(fileName)) {
          const code = String(chunk.source).replace(/<\/script/g, "<\\/script");
          (htmlEntry as { source: string }).source += `\n<script id="archmap-elk-worker" type="text/javascript">${code}</script>`;
          delete bundle[fileName];
        }
      }
    },
  };
}

export default defineConfig({
  plugins: [react(), viteSingleFile(), inlineElkWorker()],
  build: {
    outDir: "dist",
    emptyOutDir: true,
    worker: { format: "iife" },
  },
});
