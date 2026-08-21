/* Specification reader behaviour: theme, navigation, scroll-spy, diagrams. */
(function () {
  "use strict";

  var doc = document;
  var root = doc.documentElement;

  /* ------------------------------------------------------------------ theme */

  var THEME_KEY = "spec-theme";

  function systemTheme() {
    return window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches
      ? "dark"
      : "light";
  }

  function applyTheme(theme) {
    root.setAttribute("data-theme", theme);
    var btn = doc.getElementById("themeBtn");
    if (btn) {
      btn.setAttribute("aria-label", theme === "dark" ? "Switch to light theme" : "Switch to dark theme");
      btn.querySelector(".icon-sun").hidden = theme === "dark";
      btn.querySelector(".icon-moon").hidden = theme !== "dark";
    }
  }

  function currentTheme() {
    return root.getAttribute("data-theme") || systemTheme();
  }

  applyTheme(currentTheme());

  var themeBtn = doc.getElementById("themeBtn");
  if (themeBtn) {
    themeBtn.addEventListener("click", function () {
      var next = currentTheme() === "dark" ? "light" : "dark";
      try { localStorage.setItem(THEME_KEY, next); } catch (e) { /* private mode */ }
      applyTheme(next);
      renderDiagrams(true);
    });
  }

  /* ------------------------------------------------------- mobile navigation */

  var body = doc.body;
  var menuBtn = doc.getElementById("menuBtn");
  var scrim = doc.getElementById("scrim");

  function closeNav() { body.classList.remove("nav-open"); }

  if (menuBtn) {
    menuBtn.addEventListener("click", function () { body.classList.toggle("nav-open"); });
  }
  if (scrim) scrim.addEventListener("click", closeNav);

  doc.addEventListener("keydown", function (event) {
    if (event.key === "Escape") closeNav();
  });

  /* ----------------------------------------------------------- table of contents */

  var toc = doc.getElementById("toc");
  var tocLinks = toc ? Array.prototype.slice.call(toc.querySelectorAll("a")) : [];
  var groups = toc ? Array.prototype.slice.call(toc.querySelectorAll(".toc__group")) : [];

  tocLinks.forEach(function (link) {
    link.addEventListener("click", function () {
      if (window.matchMedia("(max-width: 1000px)").matches) closeNav();
    });
  });

  function openGroupFor(link) {
    if (!link) return;
    var group = link.closest(".toc__group");
    groups.forEach(function (candidate) {
      candidate.classList.toggle("is-open", candidate === group);
    });
  }

  function setActive(id) {
    var matched = null;
    tocLinks.forEach(function (link) {
      var isActive = link.getAttribute("href") === "#" + id;
      link.classList.toggle("is-active", isActive);
      if (isActive) matched = link;
    });
    if (matched) {
      openGroupFor(matched);
      // Keep the active entry in view without hijacking the page scroll.
      var sidebar = doc.getElementById("sidebar");
      if (sidebar) {
        var top = matched.offsetTop;
        if (top < sidebar.scrollTop || top > sidebar.scrollTop + sidebar.clientHeight - 60) {
          sidebar.scrollTop = Math.max(0, top - sidebar.clientHeight / 2);
        }
      }
    }
  }

  /* ---------------------------------------------------------------- scroll spy */

  var headings = Array.prototype.slice.call(
    doc.querySelectorAll(".prose h2[id], .prose h3[id]")
  );

  if (headings.length) {
    var visible = new Map();

    var observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) visible.set(entry.target.id, entry.target);
          else visible.delete(entry.target.id);
        });

        if (visible.size) {
          // Highest heading currently on screen wins.
          var best = null;
          visible.forEach(function (el) {
            if (!best || el.offsetTop < best.offsetTop) best = el;
          });
          if (best) setActive(best.id);
        }
      },
      { rootMargin: "-" + (56 + 20) + "px 0px -70% 0px", threshold: 0 }
    );

    headings.forEach(function (heading) { observer.observe(heading); });
  }

  /* ------------------------------------------------------------ reading progress */

  var progress = doc.getElementById("progress");
  var totop = doc.getElementById("totop");

  function onScroll() {
    var scrollTop = window.scrollY || doc.documentElement.scrollTop;
    var height = doc.documentElement.scrollHeight - window.innerHeight;
    var ratio = height > 0 ? Math.min(1, Math.max(0, scrollTop / height)) : 0;
    if (progress) progress.style.width = (ratio * 100).toFixed(2) + "%";
    if (totop) totop.classList.toggle("is-visible", scrollTop > 600);
  }

  var scrollQueued = false;
  window.addEventListener(
    "scroll",
    function () {
      if (scrollQueued) return;
      scrollQueued = true;
      window.requestAnimationFrame(function () {
        scrollQueued = false;
        onScroll();
      });
    },
    { passive: true }
  );
  onScroll();

  if (totop) {
    totop.addEventListener("click", function () {
      window.scrollTo({ top: 0, behavior: "smooth" });
    });
  }

  /* --------------------------------------------------------------- toc filter */

  var filter = doc.getElementById("tocFilter");

  if (filter && toc) {
    filter.addEventListener("input", function () {
      var query = filter.value.trim().toLowerCase();
      toc.classList.toggle("is-filtering", query.length > 0);

      if (!query) {
        groups.forEach(function (group) {
          group.classList.remove("is-filtered-out");
          Array.prototype.forEach.call(group.querySelectorAll("li"), function (li) {
            li.classList.remove("is-filtered-out");
          });
        });
        toc.classList.remove("is-empty");
        var active = toc.querySelector("a.is-active");
        if (active) openGroupFor(active);
        return;
      }

      var anyVisible = false;

      groups.forEach(function (group) {
        var groupLink = group.querySelector(":scope > a");
        var groupHit = groupLink.textContent.toLowerCase().indexOf(query) !== -1;
        var childHit = false;

        Array.prototype.forEach.call(group.querySelectorAll(".toc__sub li"), function (li) {
          var hit = li.textContent.toLowerCase().indexOf(query) !== -1;
          li.classList.toggle("is-filtered-out", !(hit || groupHit));
          if (hit) childHit = true;
        });

        var show = groupHit || childHit;
        group.classList.toggle("is-filtered-out", !show);
        if (show) anyVisible = true;
      });

      toc.classList.toggle("is-empty", !anyVisible);
    });

    // "/" focuses the filter, matching common documentation shortcuts.
    doc.addEventListener("keydown", function (event) {
      if (event.key !== "/" || event.metaKey || event.ctrlKey || event.altKey) return;
      var tag = (event.target.tagName || "").toLowerCase();
      if (tag === "input" || tag === "textarea" || event.target.isContentEditable) return;
      event.preventDefault();
      body.classList.add("nav-open");
      filter.focus();
      filter.select();
    });
  }

  /* -------------------------------------------------------- copy code buttons */

  Array.prototype.forEach.call(doc.querySelectorAll(".copybtn"), function (btn) {
    btn.addEventListener("click", function () {
      var block = btn.closest(".codeblock");
      var code = block && block.querySelector("code");
      if (!code) return;

      var done = function () {
        var previous = btn.textContent;
        btn.textContent = "Copied";
        btn.classList.add("is-done");
        window.setTimeout(function () {
          btn.textContent = previous;
          btn.classList.remove("is-done");
        }, 1400);
      };

      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(code.textContent).then(done, function () { /* ignore */ });
      } else {
        var area = doc.createElement("textarea");
        area.value = code.textContent;
        doc.body.appendChild(area);
        area.select();
        try { doc.execCommand("copy"); done(); } catch (e) { /* ignore */ }
        doc.body.removeChild(area);
      }
    });
  });

  /* --------------------------------------------------------------- anchor copy */

  Array.prototype.forEach.call(doc.querySelectorAll(".prose .anchor"), function (anchor) {
    anchor.addEventListener("click", function () {
      if (!navigator.clipboard) return;
      var url = location.href.split("#")[0] + anchor.getAttribute("href");
      navigator.clipboard.writeText(url).then(null, function () { /* ignore */ });
    });
  });

  /* ------------------------------------------------------------------ diagrams */

  var dataNode = doc.getElementById("diagram-data");
  var diagrams = [];
  try {
    diagrams = dataNode ? JSON.parse(dataNode.textContent) : [];
  } catch (e) {
    diagrams = [];
  }

  var mermaidLib = null;
  var mermaidFailed = false;

  function markOffline() {
    mermaidFailed = true;
    Array.prototype.forEach.call(doc.querySelectorAll(".diagram"), function (figure) {
      figure.classList.add("is-offline");
      var details = figure.querySelector(".diagram__source");
      if (details) details.open = true;
    });
  }

  function renderDiagrams(isRerender) {
    if (!diagrams.length || mermaidFailed) return;
    if (!mermaidLib) return;

    var theme = currentTheme() === "dark" ? "dark" : "default";
    mermaidLib.initialize({
      startOnLoad: false,
      theme: theme,
      securityLevel: "strict",
      fontFamily: getComputedStyle(root).getPropertyValue("--font-sans") || "sans-serif",
      flowchart: { curve: "basis", useMaxWidth: true },
      er: { useMaxWidth: true },
      sequence: { useMaxWidth: true },
      gantt: { useMaxWidth: true }
    });

    diagrams.forEach(function (source, index) {
      var target = doc.getElementById("diagram-canvas-" + index);
      if (!target) return;
      if (isRerender) target.innerHTML = "";

      mermaidLib
        .render("mermaid-svg-" + index + "-" + (isRerender ? Date.now() : "0"), source)
        .then(function (result) {
          target.innerHTML = result.svg;
        })
        .catch(function () {
          var figure = target.closest(".diagram");
          if (figure) {
            figure.classList.add("is-offline");
            var details = figure.querySelector(".diagram__source");
            if (details) details.open = true;
          }
        });
    });
  }

  if (diagrams.length) {
    import("https://cdn.jsdelivr.net/npm/mermaid@11/dist/mermaid.esm.min.mjs")
      .then(function (module) {
        mermaidLib = module.default;
        renderDiagrams(false);
      })
      .catch(markOffline);
  }
})();
