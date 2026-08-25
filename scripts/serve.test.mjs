import assert from "node:assert/strict";
import { once } from "node:events";
import { mkdtemp, writeFile } from "node:fs/promises";
import { request } from "node:http";
import { tmpdir } from "node:os";
import path from "node:path";
import test from "node:test";

import { PREVIEW_HOST, startPreviewServer } from "./serve.mjs";

function fetchPreview(port, requestPath, method = "GET") {
  return new Promise((resolve, reject) => {
    const req = request(
      { hostname: PREVIEW_HOST, port, path: requestPath, method },
      (res) => {
        const chunks = [];
        res.on("data", (chunk) => chunks.push(chunk));
        res.on("end", () =>
          resolve({ status: res.statusCode, headers: res.headers, body: Buffer.concat(chunks).toString() })
        );
      }
    );
    req.on("error", reject);
    req.end();
  });
}

test("preview server binds to loopback and serves only spec.html", async (t) => {
  const root = await mkdtemp(path.join(tmpdir(), "finance-spec-preview-"));
  await writeFile(path.join(root, "spec.html"), "<!doctype html><title>Safe preview</title>");
  await writeFile(path.join(root, "secret.txt"), "must not be served");

  const server = startPreviewServer({ port: 0, root, logger: { log() {} } });
  t.after(() => server.close());
  await once(server, "listening");

  const address = server.address();
  assert.equal(typeof address, "object");
  assert.equal(address.address, PREVIEW_HOST);

  const rootResponse = await fetchPreview(address.port, "/");
  assert.equal(rootResponse.status, 200);
  assert.match(rootResponse.body, /Safe preview/);
  assert.equal(rootResponse.headers["x-content-type-options"], "nosniff");
  assert.match(rootResponse.headers["content-security-policy"], /default-src 'none'/);

  assert.equal((await fetchPreview(address.port, "/spec.html")).status, 200);
  assert.equal((await fetchPreview(address.port, "/secret.txt")).status, 404);
  assert.equal((await fetchPreview(address.port, "/../secret.txt")).status, 404);
  assert.equal((await fetchPreview(address.port, "/%2e%2e/secret.txt")).status, 404);
  assert.equal((await fetchPreview(address.port, "/%E0%A4%A")).status, 404);
  assert.equal((await fetchPreview(address.port, "/", "POST")).status, 405);
});
