const { test } = require("node:test");
const assert = require("node:assert/strict");
const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");

async function loadLogic() {
  const source = await readFile(resolve(__dirname, "../../public/components/tour-engine-logic.js"), "utf8");
  return import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
}

function makeTarget({ parent = null, style = {}, hidden = false, inert = false, ariaHidden = null, rects = [{}], rect = { left: 10, top: 20, width: 100, height: 40, right: 110, bottom: 60 }, connected = true } = {}) {
  const attrs = new Map();
  if (ariaHidden != null) attrs.set("aria-hidden", ariaHidden);
  if (inert) attrs.set("inert", "");
  return {
    nodeType: 1, parentElement: parent, isConnected: connected, hidden, inert,
    disabled: false,
    ownerDocument: { defaultView: { getComputedStyle: node => node.computedStyle || {} } },
    computedStyle: { display: "block", visibility: "visible", opacity: "1", contentVisibility: "visible", pointerEvents: "auto", ...style },
    getAttribute: name => attrs.get(name) ?? null,
    hasAttribute: name => attrs.has(name),
    getClientRects: () => rects,
    getBoundingClientRect: () => rect
  };
}

function makeDocument() {
  const state = { targets: new Map(), loading: false, status: "", observer: null };
  class FakeObserver { constructor(callback) { this.callback = callback; state.observer = this; } observe() {} disconnect() {} }
  const view = { MutationObserver: FakeObserver, getComputedStyle: node => node.computedStyle || {} };
  const doc = {
    defaultView: view,
    documentElement: {},
    querySelector(selector) { return state.targets.get(selector) || null; },
    querySelectorAll(selector) {
      if (selector.startsWith('[aria-busy="true"]')) return state.loading ? [visibleStatus(view)] : [];
      if (selector === '[role="status"], [aria-live]') return state.status ? [{ textContent: state.status, ...visibleStatus(view) }] : [];
      return [];
    }
  };
  return { doc, state };
}

function visibleStatus(view) {
  return { nodeType: 1, isConnected: true, hidden: false, inert: false, parentElement: null,
    getAttribute: () => null, hasAttribute: () => false, getClientRects: () => [{}],
    getBoundingClientRect: () => ({ width: 10, height: 10 }), ownerDocument: { defaultView: view },
    computedStyle: { display: "block", visibility: "visible", opacity: "1", pointerEvents: "auto" } };
}

test("visibility excludes missing, detached, hidden, inert, aria-hidden, occluded and area-less targets", async () => {
  const logic = await loadLogic();
  const hiddenParent = makeTarget({ hidden: true });
  assert.equal(logic.isTourTargetVisible(null), false);
  assert.equal(logic.isTourTargetVisible(makeTarget({ connected: false })), false);
  assert.equal(logic.isTourTargetVisible(makeTarget({ parent: hiddenParent })), false);
  assert.equal(logic.isTourTargetVisible(makeTarget({ inert: true })), false);
  assert.equal(logic.isTourTargetVisible(makeTarget({ ariaHidden: "true" })), false);
  assert.equal(logic.isTourTargetVisible(makeTarget({ style: { display: "none" } })), false);
  assert.equal(logic.isTourTargetVisible(makeTarget({ style: { visibility: "hidden" } })), false);
  assert.equal(logic.isTourTargetVisible(makeTarget({ style: { opacity: "0" } })), false);
  assert.equal(logic.isTourTargetVisible(makeTarget({ rects: [] })), false);
  assert.equal(logic.isTourTargetVisible(makeTarget({ rect: { width: 0, height: 0 } })), false);
  assert.equal(logic.isTourTargetVisible(makeTarget({ rect: { left: -120, right: -20, width: 100, height: 40 } }), { innerWidth: 390, getComputedStyle: node => node.computedStyle }), false);
  const obscured = makeTarget();
  obscured.ownerDocument.elementsFromPoint = () => [{ nodeType: 1, closest: () => null }];
  assert.equal(logic.isTourTargetVisible(obscured), false);
  assert.equal(logic.isTourTargetVisible(makeTarget()), true);
});

test("informational steps shield their target while interactive steps let the target receive clicks", async () => {
  const logic = await loadLogic();
  const rect = { left: 50, top: 60, width: 100, height: 40, right: 150, bottom: 100 };
  const info = logic.getTourShieldLayout(400, 800, rect, logic.TOUR_STEP_MODE.INFORMATIONAL, 8);
  const interactive = logic.getTourShieldLayout(400, 800, rect, logic.TOUR_STEP_MODE.INTERACTIVE, 8);
  assert.ok(info.target.width > 0 && info.target.height > 0);
  assert.equal(interactive.target.width, 0);
  assert.equal(info.top.height, 52);
  assert.equal(info.left.width, 42);
  const missing = logic.getTourShieldLayout(400, 800, null, logic.TOUR_STEP_MODE.INTERACTIVE);
  assert.equal(missing.top.width, 400);
  assert.equal(missing.top.height, 800);
});

test("tooltip placement chooses clear top, bottom, left and right rectangles before compact overlap fallback", async () => {
  const logic = await loadLogic();
  const below = logic.getTourTooltipPlacement(800, 700,
    { left: 350, top: 90, width: 100, height: 40 }, { width: 300, height: 220 });
  assert.equal(below.position, "below");
  assert.equal(below.overlap, false);

  const above = logic.getTourTooltipPlacement(800, 700,
    { left: 350, top: 500, width: 100, height: 40 }, { width: 300, height: 220 });
  assert.equal(above.position, "above");
  assert.equal(above.overlap, false);

  const right = logic.getTourTooltipPlacement(1000, 700,
    { left: 200, top: 250, width: 100, height: 260 }, { width: 280, height: 220 });
  assert.equal(right.position, "right");
  assert.equal(right.overlap, false);

  const left = logic.getTourTooltipPlacement(1000, 700,
    { left: 700, top: 250, width: 100, height: 260 }, { width: 280, height: 220 });
  assert.equal(left.position, "left");
  assert.equal(left.overlap, false);

  const compact = logic.getTourTooltipPlacement(320, 568,
    { left: 0, top: 0, width: 320, height: 568 }, { width: 296, height: 350 });
  assert.equal(compact.compact, true);
  assert.equal(compact.position.startsWith("compact-"), true);

  const malformedInsets = logic.getTourTooltipPlacement(390, 844,
    { left: 140, top: 350, width: 80, height: 50 }, { width: 410, height: 220 },
    { left: 1400, right: 1400, top: 0, bottom: 0 });
  assert.ok(malformedInsets.left >= 0);
  assert.ok(malformedInsets.left + malformedInsets.width <= 390);
});

test("asynchronous targets resolve after DOM mutations without reindexing step identities", async () => {
  const logic = await loadLogic();
  const { doc, state } = makeDocument();
  const steps = [{ id: "stable-catalog-filter", seletor: "#filters" }, { seletor: ".late-card" }];
  const pending = logic.resolveTourSteps(steps, doc, { timeoutMs: 200, settleMs: 35 });
  setTimeout(() => {
    state.targets.set("#filters", makeTarget());
    state.targets.set(".late-card", makeTarget());
    state.observer.callback();
  }, 10);
  const entries = await pending;
  assert.deepEqual(entries.map(entry => entry.identity), ["stable-catalog-filter", ".late-card"]);
  assert.ok(entries.every(entry => entry.target));
});

test("an aria-busy page can finish loading and resolve its target before the bounded timeout", async () => {
  const logic = await loadLogic();
  const { doc, state } = makeDocument();
  state.loading = true;
  const pending = logic.resolveTourSteps([{ seletor: ".loaded-news" }], doc, { timeoutMs: 250, settleMs: 15 });
  setTimeout(() => {
    state.loading = false;
    state.targets.set(".loaded-news", makeTarget());
    state.observer.callback();
  }, 20);
  const result = await pending;
  assert.ok(result[0].target);
});

test("empty and failed loading states resolve to safe missing-target entries after a bounded wait", async () => {
  const logic = await loadLogic();
  for (const stateName of ["empty", "api-error"]) {
    const { doc } = makeDocument();
    const entries = await logic.resolveTourSteps([{ seletor: ".news-item" }], doc, { timeoutMs: 100, settleMs: 10 });
    assert.equal(entries.length, 1, stateName);
    assert.equal(entries[0].target, null, stateName);
    assert.equal(entries[0].identity, ".news-item", stateName);
  }
});

test("a loading state is allowed to settle but the resolver never waits indefinitely", async () => {
  const logic = await loadLogic();
  const { doc, state } = makeDocument();
  state.loading = true;
  const start = Date.now();
  const entries = await logic.resolveTourSteps([{ seletor: ".loading-card" }], doc, { timeoutMs: 30, settleMs: 10 });
  assert.equal(entries[0].target, null);
  assert.ok(Date.now() - start < 150);
});

test("superseded asynchronous target resolution can be canceled cleanly", async () => {
  const logic = await loadLogic();
  const { doc } = makeDocument();
  const controller = new AbortController();
  const pending = logic.resolveTourSteps([{ seletor: ".late" }], doc, { timeoutMs: 500, signal: controller.signal });
  controller.abort();
  const start = Date.now();
  const result = await pending;
  assert.equal(result[0].target, null);
  assert.ok(Date.now() - start < 80);
});

test("stable step identity and mode are kept separate from order and missing target state", async () => {
  const logic = await loadLogic();
  const step = { id: "news-main-list", seletor: ".news", modo: "interativo" };
  assert.equal(logic.getTourStepIdentity(step), "news-main-list");
  assert.equal(logic.getTourStepMode(step), logic.TOUR_STEP_MODE.INTERACTIVE);
  assert.equal(logic.getTourStepIdentity({ seletor: "#map" }), "#map");
  assert.equal(logic.getTourStepMode({ seletor: "#map" }), logic.TOUR_STEP_MODE.INFORMATIONAL);
});

test("a focused subsection is preferred over a large page container", async () => {
  const logic = await loadLogic();
  const { doc, state } = makeDocument();
  const section = makeTarget();
  const heading = makeTarget();
  state.targets.set(".large-section", section);
  state.targets.set(".large-section h2", heading);
  const entries = await logic.resolveTourSteps([{ seletor: ".large-section", destaqueSeletor: ".large-section h2" }], doc);
  assert.equal(entries[0].target, heading);
});

test("tour engine keeps unavailable steps in place, traps keyboard focus, restores focus, and never triggers Pix", async () => {
  const source = await readFile(resolve(__dirname, "../../public/components/tour.js"), "utf8");
  const css = await readFile(resolve(__dirname, "../../public/styles/tour.css"), "utf8");
  const tourConfiguration = source.split("const TOURS = {")[1]?.split("\n    };", 1)[0] || "";
  assert.equal((tourConfiguration.match(/\btitulo:/g) || []).length, 48);
  assert.match(source, /Este elemento está indisponível no momento/);
  assert.match(source, /function tratarTeclasTour/);
  assert.match(source, /focoAnterior\?\.focus/);
  assert.match(source, /data-tour-mode/);
  assert.doesNotMatch(source, /gerarPixDemo|garantirPixGerado|executarAcaoEtapa/);
  assert.match(source, /PORTO-AJUDA-DEMO-NAO-PAGAVEL/);
  assert.match(source, /new GeradorQR\(host/);
  assert.doesNotMatch(source, /BR\.GOV\.BCB\.PIX|chavePix|gerarPix\(/);
  assert.match(source, /Feche o tour, responda ao aviso e depois reabra o tour/);
  assert.match(source, /esperarRolagemEstabilizar/);
  assert.match(source, /prepararInterfaceDeEtapa/);
  assert.match(source, /Durante o tour, esses controles ficam protegidos: ele não escolhe quantias nem cria cobranças/);
  assert.match(source, /Demonstração visual do QR Code/);
  assert.match(source, /QR Code.*n[aã]o é um Pix e não pode ser pago/s);
  assert.match(source, /containersRolagemTour/);
  assert.match(source, /addEventListener\("scroll", atualizarPosicao/);
  assert.match(source, /pageTargetWaitUntil = Date\.now\(\) \+ 11000/);
  assert.match(source, /O mapa ainda está carregando/);
  assert.match(css, /\.tour-acoes button:focus-visible/);
  assert.match(css, /prefers-reduced-motion/);
  assert.match(css, /\.tour-compacto/);
  assert.match(css, /#tour-overlay\s*\{[^}]*display:\s*contents/s);
  assert.doesNotMatch(css, /#tour-overlay\s*\{[^}]*pointer-events:\s*none/s);
  assert.match(source, /texto\.textContent = elemento \? etapa\.texto :/);
});
