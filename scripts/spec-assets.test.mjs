import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import path from "node:path";
import test from "node:test";
import vm from "node:vm";

const scriptPath = path.join(import.meta.dirname, "assets", "spec.js");

test("theme toggle is safe when diagrams are source-only", async () => {
  const script = await readFile(scriptPath, "utf8");
  const handlers = new Map();
  const root = {
    scrollHeight: 100,
    scrollTop: 0,
    setAttribute(name, value) { this[name] = value; },
    getAttribute(name) { return this[name]; }
  };
  const themeButton = {
    addEventListener(name, handler) { handlers.set(name, handler); },
    querySelector() { return { hidden: false }; },
    setAttribute() {}
  };
  const document = {
    body: { classList: { add() {}, remove() {}, toggle() {} } },
    documentElement: root,
    addEventListener() {},
    getElementById(id) { return id === "themeBtn" ? themeButton : null; },
    querySelectorAll() { return []; }
  };
  const window = {
    addEventListener() {},
    innerHeight: 100,
    matchMedia() { return { matches: false }; },
    requestAnimationFrame() {},
    scrollY: 0
  };

  vm.runInNewContext(script, {
    document,
    localStorage: { setItem() {} },
    Map,
    window
  });

  assert.doesNotThrow(() => handlers.get("click")());
  assert.equal(root["data-theme"], "dark");
});
