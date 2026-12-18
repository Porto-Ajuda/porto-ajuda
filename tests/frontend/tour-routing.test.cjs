const { test } = require("node:test");
const assert = require("node:assert/strict");
const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");

async function loadLogic() {
  const source = await readFile(resolve(__dirname, "../../public/components/tour-routing-logic.js"), "utf8");
  return import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
}

class MemoryStorage {
  #values = new Map();
  getItem(key) { return this.#values.get(key) ?? null; }
  setItem(key, value) { this.#values.set(key, String(value)); }
  removeItem(key) { this.#values.delete(key); }
}

test("the five cross-page transitions use the same canonical routes in every environment", async () => {
  const logic = await loadLogic();
  const expected = ["/sobre", "/iniciativas", "/apoie", "/proximidade", "/catalogo"];
  assert.deepEqual(logic.TOUR_ROUTE_SEQUENCE.slice(1).map(route => route.url), expected);
  assert.deepEqual(logic.TOUR_ROUTE_SEQUENCE.map(route => route.url), ["/", ...expected]);
  assert.ok(logic.TOUR_ROUTE_SEQUENCE.every(route => route.url.startsWith("/")));
  for (let index = 0; index < expected.length; index++) {
    assert.equal(logic.getNextTourRoute(index).url, expected[index]);
  }
  assert.equal(logic.getNextTourRoute(logic.TOUR_ROUTE_SEQUENCE.length - 1), null);
  assert.equal(logic.getPreviousTourRoute(0), null);
});

test("canonical tour routes are served by both Vercel rewrites and Spring PageController", async () => {
  const logic = await loadLogic();
  const root = resolve(__dirname, "../..");
  const vercel = JSON.parse(await readFile(resolve(root, "vercel.json"), "utf8"));
  const controller = await readFile(resolve(root, "backend/src/main/java/com/portoajuda/aplicacao_osc/controller/PageController.java"), "utf8");
  const rewritten = new Set(vercel.rewrites.map(rule => rule.source));
  const springPaths = new Set([...controller.matchAll(/@GetMapping\("([^"]+)"\)/g)].map(match => match[1]));
  for (const route of logic.TOUR_ROUTE_SEQUENCE) {
    assert.ok(rewritten.has(route.url), `Vercel rewrite missing ${route.url}`);
    assert.ok(springPaths.has(route.url), `Spring PageController missing ${route.url}`);
  }
});

test("canonical paths and supported Spring/Vercel aliases identify tours before DOM content exists", async () => {
  const logic = await loadLogic();
  const noDynamicTargets = () => false;
  for (const [path, page] of [
    ["/", "home"], ["/pages/Porto-Ajuda.html", "home"],
    ["/sobre", "sobre"], ["/pages/sobre", "sobre"],
    ["/iniciativas", "iniciativas"], ["/pages/iniciativas.html", "iniciativas"],
    ["/apoie", "apoie"], ["/apoio/", "apoie"],
    ["/proximidade", "mapa"], ["/pages/proximity.html", "mapa"],
    ["/catalogo?categoria=doacoes", "catalogo"], ["/doacao-ong", "catalogo"],
    ["/login", "cadastro"], ["/pages/login.html", "cadastro"],
    ["/perfil", "perfil"], ["/pages/perfil.html", "perfil"],
    ["/ong-profile?id=586", "ongPerfil"], ["/pages/ong-profile.html", "ongPerfil"],
    ["/contato", "contato"], ["/pages/contato.html", "contato"]
  ]) {
    assert.equal(logic.identifyTourPage(path, noDynamicTargets), page, path);
  }
  assert.deepEqual(logic.TOUR_ROUTE_SEQUENCE.map(route => route.url), ["/", "/sobre", "/iniciativas", "/apoie", "/proximidade", "/catalogo"]);
});

test("ordinary NGO registration is not misidentified as user registration by generic DOM wrappers", async () => {
  const logic = await loadLogic();
  const loginTargetsExist = selector => ["#frame", "#form-cadastro"].includes(selector);
  assert.equal(logic.identifyTourPage("/cadastro-osc", () => true), null);
  assert.equal(logic.identifyTourPage("/pages/cadastro-osc.html", () => true), null);
  assert.equal(logic.identifyTourPage("/login-osc", () => true), null);
  assert.equal(logic.identifyTourPage("/admin", () => true), null);
  assert.equal(logic.identifyTourPage("/login", loginTargetsExist), "cadastro");
});

test("a page refresh restores the saved page and step; legacy active progress is migrated", async () => {
  const logic = await loadLogic();
  const storage = new MemoryStorage();
  const current = logic.createTourProgress(2, 1);
  assert.equal(logic.saveTourProgress(storage, current), true);
  assert.deepEqual(logic.reconcileTourProgress(logic.loadTourProgress(storage), "iniciativas"), {
    action: "resume", progress: current
  });

  storage.setItem(logic.TOUR_PROGRESS_KEY, JSON.stringify({ ativo: true, indice: 2, comecarNaUltimaEtapa: true }));
  const migrated = logic.loadTourProgress(storage);
  assert.deepEqual(migrated, { versao: 1, ativo: true, indice: 2, etapa: "last" });
});

test("stable selector identities can be persisted and restored across dynamic article changes", async () => {
  const logic = await loadLogic();
  const storage = new MemoryStorage();
  const progress = logic.createTourProgress(2, "#news-feed");
  assert.equal(logic.saveTourProgress(storage, progress), true);
  assert.deepEqual(logic.loadTourProgress(storage), progress);
  assert.deepEqual(logic.reconcileTourProgress(progress, "iniciativas"), { action: "resume", progress });
});

test("browser back resumes at the previous page's final step and forward resumes the next page", async () => {
  const logic = await loadLogic();
  const afterNext = logic.createTourProgress(4, 2);
  const back = logic.reconcileTourProgress(afterNext, "apoie");
  assert.deepEqual(back, { action: "resume", progress: logic.createTourProgress(3, "last") });

  const forward = logic.reconcileTourProgress(back.progress, "mapa");
  assert.deepEqual(forward, { action: "resume", progress: logic.createTourProgress(4, 0) });
});

test("malformed, obsolete, out-of-range, unrelated, and non-sequential states are safely cleared", async () => {
  const logic = await loadLogic();
  const storage = new MemoryStorage();
  for (const raw of [
    "{bad json",
    JSON.stringify({ versao: 99, ativo: true, indice: 0, etapa: 0 }),
    JSON.stringify({ versao: 1, ativo: true, indice: 99, etapa: 0 }),
    JSON.stringify({ versao: 1, ativo: true, indice: 1, etapa: -4 })
  ]) {
    storage.setItem(logic.TOUR_PROGRESS_KEY, raw);
    assert.equal(logic.loadTourProgress(storage), null);
    assert.equal(storage.getItem(logic.TOUR_PROGRESS_KEY), null);
  }
  assert.deepEqual(logic.reconcileTourProgress(logic.createTourProgress(1), "contato"), {
    action: "clear", progress: null
  });
  assert.equal(logic.reconcileTourProgress(null, "home").action, "clear");
});

test("completion and cancellation both remove active cross-page state", async () => {
  const logic = await loadLogic();
  const source = await readFile(resolve(__dirname, "../../public/components/tour.js"), "utf8");
  const storage = new MemoryStorage();
  logic.saveTourProgress(storage, logic.createTourProgress(0, 2));
  logic.clearTourProgress(storage);
  assert.equal(logic.loadTourProgress(storage), null);

  logic.saveTourProgress(storage, logic.createTourProgress(5, 0));
  logic.clearTourProgress(storage);
  assert.equal(storage.getItem(logic.TOUR_PROGRESS_KEY), null);
  assert.match(source, /getElementById\("tour-fechar"\)[\s\S]*?finalizarTour/);
  assert.match(source, /getElementById\("tour-pular"\)[\s\S]*?finalizarTour/);
  assert.match(source, /limparEstadoTourCompleto\(\)/);
  assert.match(source, /finalizarTour\(\);\s*\n\s*}\s*\n\s*\n\s*}/);
});

test("canonical destinations are unique and navigation only advances to adjacent tour pages", async () => {
  const logic = await loadLogic();
  const paths = logic.TOUR_ROUTE_SEQUENCE.map(route => route.url);
  const pages = logic.TOUR_ROUTE_SEQUENCE.map(route => route.pagina);
  assert.equal(new Set(paths).size, paths.length);
  assert.equal(new Set(pages).size, pages.length);
  assert.deepEqual(logic.TOUR_ROUTE_SEQUENCE, logic.TOUR_PAGE_ROUTES.filter(route => route.sequencia));
  for (const protectedPath of ["/login", "/perfil", "/ong-profile", "/admin"]) {
    assert.equal(paths.includes(protectedPath), false, `${protectedPath} must not enter the automatic sequence`);
  }
  for (let index = 0; index < paths.length - 1; index++) {
    const next = logic.getNextTourRoute(index);
    assert.equal(logic.getTourRouteIndex(logic.identifyTourPage(next.url)), index + 1);
  }
});

test("tour module no longer branches on API_URL and active refresh never skips a page with no targets", async () => {
  const source = await readFile(resolve(__dirname, "../../public/components/tour.js"), "utf8");
  assert.doesNotMatch(source, /getAPI_URL|API_URL ===/);
  assert.doesNotMatch(source, /avancarTourCompletoSemEtapas/);
  assert.match(source, /pageshow/);
  assert.match(source, /reconcileTourProgress/);
});
