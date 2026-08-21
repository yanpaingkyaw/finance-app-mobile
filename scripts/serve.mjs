#!/usr/bin/env node
/**
 * Minimal static server for previewing spec.html.
 *
 * Browsers restrict loading ES modules into pages opened from the file://
 * protocol, which is what Mermaid needs. Serving over http://localhost lets
 * the diagrams render. No dependencies; Node's built-in http module only.
 */

import { createServer } from "node:http";
import { readFile, stat } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import path from "node:path";

const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const port = Number(process.env.PORT ?? 4180);

const TYPES = {
  ".html": "text/html; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".mjs": "text/javascript; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".md": "text/markdown; charset=utf-8",
  ".svg": "image/svg+xml"
};

const server = createServer(async (req, res) => {
  const requested = decodeURIComponent(new URL(req.url, "http://localhost").pathname);
  const relative = requested === "/" ? "spec.html" : requested.replace(/^\/+/, "");
  const target = path.resolve(repoRoot, relative);

  // Refuse anything that escapes the repository directory.
  if (!target.startsWith(repoRoot)) {
    res.writeHead(403).end("Forbidden");
    return;
  }

  try {
    const info = await stat(target);
    if (!info.isFile()) throw new Error("not a file");

    const body = await readFile(target);
    res.writeHead(200, {
      "content-type": TYPES[path.extname(target).toLowerCase()] ?? "application/octet-stream",
      "cache-control": "no-store"
    });
    res.end(body);
  } catch {
    res.writeHead(404, { "content-type": "text/plain; charset=utf-8" });
    res.end(`Not found: ${relative}`);
  }
});

server.listen(port, () => {
  console.log(`Specification preview: http://localhost:${port}/`);
  console.log("Press Ctrl+C to stop.");
});
