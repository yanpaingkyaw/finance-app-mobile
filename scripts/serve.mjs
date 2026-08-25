#!/usr/bin/env node
/**
 * Minimal, loopback-only server for previewing the generated spec.html.
 *
 * The generated page is self-contained. The server exists only to provide a
 * normal HTTP origin for local previewing; it deliberately exposes no other
 * repository files.
 */

import { createServer } from "node:http";
import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import path from "node:path";

const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");

export const PREVIEW_HOST = "127.0.0.1";
export const DEFAULT_PORT = 4180;

const SECURITY_HEADERS = {
  "cache-control": "no-store",
  "content-security-policy":
    "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src 'self' data:; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
  "cross-origin-resource-policy": "same-origin",
  "referrer-policy": "no-referrer",
  "x-content-type-options": "nosniff"
};

/** Resolve only the generated document, never an arbitrary repository path. */
export function resolveDocumentPath(requestUrl, root = repoRoot) {
  let pathname;
  try {
    pathname = decodeURIComponent(new URL(requestUrl, `http://${PREVIEW_HOST}`).pathname);
  } catch {
    return null;
  }

  if (pathname !== "/" && pathname !== "/spec.html") return null;

  const resolvedRoot = path.resolve(root);
  const target = path.resolve(resolvedRoot, "spec.html");
  const relative = path.relative(resolvedRoot, target);
  if (relative.startsWith("..") || path.isAbsolute(relative)) return null;
  return target;
}

export function createPreviewServer({ root = repoRoot } = {}) {
  return createServer(async (req, res) => {
    if (req.method !== "GET" && req.method !== "HEAD") {
      res.writeHead(405, { ...SECURITY_HEADERS, allow: "GET, HEAD" });
      res.end();
      return;
    }

    const target = resolveDocumentPath(req.url ?? "/", root);
    if (!target) {
      res.writeHead(404, {
        ...SECURITY_HEADERS,
        "content-type": "text/plain; charset=utf-8"
      });
      res.end("Not found");
      return;
    }

    try {
      const body = await readFile(target);
      res.writeHead(200, {
        ...SECURITY_HEADERS,
        "content-type": "text/html; charset=utf-8"
      });
      res.end(req.method === "HEAD" ? undefined : body);
    } catch {
      res.writeHead(404, {
        ...SECURITY_HEADERS,
        "content-type": "text/plain; charset=utf-8"
      });
      res.end("Specification has not been built. Run npm run build:spec first.");
    }
  });
}

export function startPreviewServer({ port = DEFAULT_PORT, root = repoRoot, logger = console } = {}) {
  const server = createPreviewServer({ root });
  server.listen(port, PREVIEW_HOST, () => {
    const address = server.address();
    const boundPort = typeof address === "object" && address ? address.port : port;
    logger.log(`Specification preview: http://${PREVIEW_HOST}:${boundPort}/`);
    logger.log("Press Ctrl+C to stop.");
  });
  return server;
}

const isMainModule =
  process.argv[1] && path.resolve(process.argv[1]) === path.resolve(fileURLToPath(import.meta.url));

if (isMainModule) {
  const configuredPort = Number(process.env.PORT ?? DEFAULT_PORT);
  if (!Number.isInteger(configuredPort) || configuredPort < 1 || configuredPort > 65535) {
    console.error("PORT must be an integer between 1 and 65535.");
    process.exitCode = 1;
  } else {
    startPreviewServer({ port: configuredPort });
  }
}
