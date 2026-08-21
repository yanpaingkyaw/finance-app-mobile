#!/usr/bin/env node
/**
 * Renders SPEC.md into a single self-contained HTML file (spec.html).
 *
 * SPEC.md stays the source of truth; this script is the only thing that
 * produces HTML, so the two can never drift apart. Run `npm run build:spec`
 * after editing the specification.
 *
 * The output has no local dependencies: CSS and JS are inlined, so the file
 * can be opened directly, emailed, or committed as a build artifact. Mermaid
 * is the one exception and is loaded from a CDN with a readable fallback.
 */

import { readFile, writeFile, stat } from "node:fs/promises";
import { watch } from "node:fs";
import { fileURLToPath } from "node:url";
import path from "node:path";
import { Marked } from "marked";

const here = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(here, "..");

const SOURCE = path.join(repoRoot, "SPEC.md");
const OUTPUT = path.join(repoRoot, "spec.html");
const CSS = path.join(here, "assets", "spec.css");
const JS = path.join(here, "assets", "spec.js");

/* -------------------------------------------------------------- utilities */

const escapeHtml = (value) =>
  value
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");

const stripTags = (value) =>
  value
    .replace(/<[^>]*>/g, "")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&amp;/g, "&");

/**
 * GitHub-compatible heading slugs, so anchor links already written inside
 * SPEC.md keep working in both GitHub's renderer and this page.
 */
function createSlugger() {
  const used = new Map();
  return (text) => {
    const base = text
      .trim()
      .toLowerCase()
      .replace(/[^\p{L}\p{N}\p{M}\s_-]/gu, "")
      .replace(/\s/g, "-");
    const seen = used.get(base) ?? 0;
    used.set(base, seen + 1);
    return seen === 0 ? base : `${base}-${seen}`;
  };
}

const alignAttr = (align) => (align ? ` style="text-align:${align}"` : "");

/* ------------------------------------------------------------- conversion */

function convert(markdown) {
  const slug = createSlugger();
  const headings = [];
  const diagrams = [];
  let documentTitle = "Specification";

  const md = new Marked({ gfm: true, breaks: true });

  md.use({
    renderer: {
      heading(token) {
        const depth = token.depth;
        const inline = this.parser.parseInline(token.tokens);
        const plain = stripTags(inline);

        if (depth === 1) {
          if (documentTitle === "Specification") documentTitle = plain;
          return `<h1 id="${slug(plain)}">${inline}</h1>\n`;
        }

        const id = slug(plain);
        if (depth === 2 || depth === 3) {
          headings.push({ depth, id, text: plain });
        }

        const anchor = `<a class="anchor" href="#${id}" aria-label="Copy link to this section">#</a>`;
        return `<h${depth} id="${id}">${inline}${anchor}</h${depth}>\n`;
      },

      code(token) {
        const lang = (token.lang || "").trim().split(/\s+/)[0];

        if (lang === "mermaid") {
          const index = diagrams.length;
          diagrams.push(token.text);
          return [
            `<figure class="diagram">`,
            `<div class="diagram__canvas" id="diagram-canvas-${index}">`,
            `<p class="diagram__pending">Rendering diagram…</p>`,
            `</div>`,
            `<p class="diagram__note">Diagram rendering needs the Mermaid library, which could not be loaded. `,
            `The diagram source is shown below. Run <code>npm run serve:spec</code> and open the page over `,
            `<code>http://localhost</code> to render it visually.</p>`,
            `<details class="diagram__source">`,
            `<summary>Diagram source</summary>`,
            codeBlock(token.text, "mermaid"),
            `</details>`,
            `</figure>\n`
          ].join("");
        }

        return codeBlock(token.text, lang);
      },

      table(token) {
        const head = token.header
          .map((cell) => `<th${alignAttr(cell.align)}>${this.parser.parseInline(cell.tokens)}</th>`)
          .join("");
        const body = token.rows
          .map(
            (row) =>
              `<tr>${row
                .map((cell) => `<td${alignAttr(cell.align)}>${this.parser.parseInline(cell.tokens)}</td>`)
                .join("")}</tr>`
          )
          .join("\n");

        return `<div class="table-scroll"><table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table></div>\n`;
      },

      link(token) {
        const href = token.href || "";
        const inline = this.parser.parseInline(token.tokens);
        const title = token.title ? ` title="${escapeHtml(token.title)}"` : "";
        const external = /^https?:\/\//i.test(href);
        const extra = external ? ` target="_blank" rel="noopener noreferrer"` : "";
        return `<a href="${escapeHtml(href)}"${title}${extra}>${inline}</a>`;
      }
    }
  });

  const html = decorate(md.parse(markdown));
  return { html, headings, diagrams, documentTitle };
}

function codeBlock(text, lang) {
  const label = lang ? escapeHtml(lang) : "text";
  return [
    `<div class="codeblock">`,
    `<div class="codeblock__bar"><span>${label}</span>`,
    `<button class="copybtn" type="button">Copy</button></div>`,
    `<pre><code>${escapeHtml(text)}</code></pre>`,
    `</div>`
  ].join("");
}

/**
 * Post-render polish that is far easier to express against HTML than against
 * markdown tokens: identifier chips, parity badges, and task field labels.
 */
function decorate(html) {
  return (
    html
      // **[parity]** -> pill badge
      .replace(/<strong>\[parity\]<\/strong>/g, '<span class="badge-parity">parity</span>')
      // **T-101 — Create the Gradle project** -> chip + title
      .replace(
        /<strong>(T-\d+)\s+—\s+([^<]+)<\/strong>/g,
        '<span class="req-id">$1</span> <span class="task-title">$2</span>'
      )
      // **FR-M-1**, **AC-12**, **Q-3**, ... -> chip
      .replace(
        /<strong>((?:FR|NFR|US|AC|SEC|ADR|Q|T)-[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*)<\/strong>/g,
        '<span class="req-id">$1</span>'
      )
      // Task metadata lines -> labelled fields
      .replace(
        /(<p>|<br>)(\s*)(Files|Dependencies|Acceptance|Verify):/g,
        '$1$2<span class="field-label">$3:</span>'
      )
  );
}

/* ------------------------------------------------------------------- TOC */

function buildToc(headings) {
  const groups = [];

  for (const heading of headings) {
    if (heading.depth === 2) {
      groups.push({ ...heading, children: [] });
    } else if (groups.length) {
      groups[groups.length - 1].children.push(heading);
    }
  }

  const items = groups
    .map((group) => {
      const sub = group.children.length
        ? `<ul class="toc__sub">${group.children
            .map((child) => `<li><a href="#${child.id}">${escapeHtml(child.text)}</a></li>`)
            .join("")}</ul>`
        : "";
      return `<li class="toc__group"><a href="#${group.id}">${escapeHtml(group.text)}</a>${sub}</li>`;
    })
    .join("");

  return { markup: `<ul class="toc" id="toc">${items}</ul>`, groupCount: groups.length };
}

/* ------------------------------------------------------- anchor validation */

function validateAnchors(html) {
  const ids = new Set();
  for (const match of html.matchAll(/\sid="([^"]+)"/g)) ids.add(match[1]);

  const broken = new Set();
  for (const match of html.matchAll(/href="#([^"]+)"/g)) {
    if (!ids.has(match[1])) broken.add(match[1]);
  }
  return [...broken];
}

/* ----------------------------------------------------------------- render */

const ICONS = {
  menu: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M4 7h16M4 12h16M4 17h16"/></svg>',
  search:
    '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="11" cy="11" r="6.5"/><path d="m16 16 4.5 4.5"/></svg>',
  sun: '<svg class="icon-sun" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4"/><path d="M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M18.4 5.6 17 7M7 17l-1.4 1.4"/></svg>',
  moon: '<svg class="icon-moon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5Z"/></svg>',
  print:
    '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M7 9V4h10v5"/><rect x="4" y="9" width="16" height="7" rx="1.5"/><path d="M7 16h10v4H7z"/></svg>',
  up: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M12 19V6M6 12l6-6 6 6"/></svg>'
};

function page({ title, facts, tocMarkup, body, diagrams, css, js }) {
  const diagramJson = JSON.stringify(diagrams).replace(/</g, "\\u003c");

  return `<!DOCTYPE html>
<html lang="en" data-theme="light">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="color-scheme" content="light dark">
<meta name="description" content="${escapeHtml(title)}">
<title>${escapeHtml(title)}</title>
<style>
${css}
.field-label { font-weight: 650; color: var(--text-muted); }
</style>
<script>
/* Resolve the theme before first paint to avoid a flash of the wrong colours. */
(function () {
  try {
    var stored = localStorage.getItem("spec-theme");
    var dark = window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches;
    document.documentElement.setAttribute("data-theme", stored || (dark ? "dark" : "light"));
  } catch (e) {}
})();
</script>
</head>
<body>

<header class="topbar">
  <div class="progress" id="progress"></div>
  <button class="iconbtn" id="menuBtn" type="button" aria-label="Toggle contents">${ICONS.menu}</button>
  <div class="topbar__brand">
    <span class="mark" aria-hidden="true">FT</span>
    <span class="topbar__title">${escapeHtml(title)}</span>
  </div>
  <div class="topbar__spacer"></div>
  <button class="iconbtn" id="printBtn" type="button" aria-label="Print or save as PDF"
          onclick="window.print()">${ICONS.print}</button>
  <button class="iconbtn" id="themeBtn" type="button" aria-label="Toggle theme">${ICONS.sun}${ICONS.moon}</button>
</header>

<div class="layout">
  <nav class="sidebar" id="sidebar" aria-label="Table of contents">
    <div class="sidebar__search">
      ${ICONS.search}
      <input id="tocFilter" type="search" placeholder="Filter sections  ( / )" aria-label="Filter sections"
             autocomplete="off" spellcheck="false">
    </div>
    ${tocMarkup}
    <p class="sidebar__empty">No matching section.</p>
  </nav>

  <main class="main">
    <div class="doc">
      ${facts}
      <article class="prose">
        ${body}
      </article>
    </div>
  </main>
</div>

<div class="scrim" id="scrim"></div>
<button class="totop" id="totop" type="button" aria-label="Back to top">${ICONS.up}</button>

<script id="diagram-data" type="application/json">${diagramJson}</script>
<script>
${js}
</script>
</body>
</html>
`;
}

function factsStrip({ words, minutes, sections, diagrams, tables, updated }) {
  const cell = (label, value) => `<span>${label} <b>${value}</b></span>`;
  return `<div class="facts">
        ${cell("Sections", sections)}
        ${cell("Words", words.toLocaleString("en-US"))}
        ${cell("Reading time", `${minutes} min`)}
        ${cell("Diagrams", diagrams)}
        ${cell("Tables", tables)}
        ${cell("Source updated", updated)}
      </div>`;
}

/* ------------------------------------------------------------------- main */

async function build() {
  const [markdown, css, js, sourceStat] = await Promise.all([
    readFile(SOURCE, "utf8"),
    readFile(CSS, "utf8"),
    readFile(JS, "utf8"),
    stat(SOURCE)
  ]);

  const { html, headings, diagrams, documentTitle } = convert(markdown);
  const { markup: tocMarkup, groupCount } = buildToc(headings);

  const broken = validateAnchors(html);
  const words = markdown.split(/\s+/).filter(Boolean).length;
  const tables = (html.match(/<table>/g) || []).length;

  const output = page({
    title: documentTitle,
    facts: factsStrip({
      words,
      minutes: Math.max(1, Math.round(words / 220)),
      sections: groupCount,
      diagrams: diagrams.length,
      tables,
      updated: sourceStat.mtime.toISOString().slice(0, 10)
    }),
    tocMarkup,
    body: html,
    diagrams,
    css,
    js
  });

  await writeFile(OUTPUT, output, "utf8");

  const kb = (Buffer.byteLength(output, "utf8") / 1024).toFixed(0);
  console.log(`spec.html written  ${kb} KB`);
  console.log(
    `  ${groupCount} sections, ${headings.length} nav entries, ${diagrams.length} diagrams, ${tables} tables, ~${words.toLocaleString("en-US")} words`
  );

  if (broken.length) {
    console.warn(`  warning: ${broken.length} unresolved internal link(s): ${broken.join(", ")}`);
    return false;
  }
  console.log("  all internal links resolve");
  return true;
}

const ok = await build();

if (process.argv.includes("--watch")) {
  console.log("\nwatching SPEC.md and assets for changes; press Ctrl+C to stop");
  let pending = null;
  const rebuild = () => {
    clearTimeout(pending);
    pending = setTimeout(() => {
      build().catch((error) => console.error(error.message));
    }, 120);
  };
  for (const target of [SOURCE, CSS, JS]) watch(target, rebuild);
} else if (!ok) {
  process.exitCode = 1;
}
