export const TOUR_PROGRESS_KEY = "portoAjudaTourCompleto";
export const TOUR_PROGRESS_VERSION = 1;

/** One registry defines canonical pages, supported aliases, and sequence membership. */
function pageRoute(pagina, url, aliases = [], sequencia = false) {
  return Object.freeze({ pagina, url, aliases: Object.freeze(aliases), sequencia });
}

export const TOUR_PAGE_ROUTES = Object.freeze([
  pageRoute("home", "/", ["/pages/porto-ajuda", "/pages/porto-ajuda.html"], true),
  pageRoute("sobre", "/sobre", ["/pages/sobre", "/pages/sobre.html"], true),
  pageRoute("iniciativas", "/iniciativas", ["/pages/iniciativas", "/pages/iniciativas.html"], true),
  pageRoute("apoie", "/apoie", ["/apoio", "/pages/apoie", "/pages/apoie.html"], true),
  pageRoute("mapa", "/proximidade", ["/pages/proximity", "/pages/proximity.html"], true),
  pageRoute("catalogo", "/catalogo", ["/doacao-ong", "/pages/catalogo", "/pages/catalogo.html"], true),
  pageRoute("cadastro", "/login", ["/pages/login", "/pages/login.html"]),
  pageRoute("perfil", "/perfil", ["/pages/perfil", "/pages/perfil.html"]),
  pageRoute("ongPerfil", "/ong-profile", ["/pages/ong-profile", "/pages/ong-profile.html"]),
  pageRoute("contato", "/contato", ["/pages/contato", "/pages/contato.html"]),
  pageRoute(null, "/cadastro-osc", ["/pages/cadastro-osc", "/pages/cadastro-osc.html"]),
  pageRoute(null, "/login-osc", ["/pages/login-osc", "/pages/login-osc.html"]),
  pageRoute(null, "/admin", ["/admin/index", "/admin/index.html"])
]);

export const TOUR_ROUTE_SEQUENCE = Object.freeze(TOUR_PAGE_ROUTES.filter(route => route.sequencia));

const ROUTE_BY_PATH = new Map();
for (const route of TOUR_PAGE_ROUTES) {
  for (const path of [route.url, ...route.aliases]) ROUTE_BY_PATH.set(normalizeTourPath(path), route);
}

export function normalizeTourPath(pathname) {
  let path = String(pathname || "/").split(/[?#]/, 1)[0].trim().toLowerCase();
  if (!path.startsWith("/")) path = `/${path}`;
  path = path.replace(/\/{2,}/g, "/");
  if (path.length > 1) path = path.replace(/\/+$/, "");
  return path || "/";
}

export function identifyTourPage(pathname, hasSelector = () => false) {
  const path = normalizeTourPath(pathname);
  const route = ROUTE_BY_PATH.get(path);
  if (route) return route.pagina;

  // Compatibility fallback for older direct HTML paths that have no canonical alias.
  if (hasSelector("#map")) return "mapa";
  if (hasSelector(".primeira_tela")) return "apoie";
  if (hasSelector("#form-contato")) return "contato";
  if (hasSelector(".noticias") && hasSelector(".manchete")) return "iniciativas";
  if (hasSelector("#form-cadastro")) return "cadastro";
  if (hasSelector(".painel-perfil") || hasSelector("#titulo-perfil")) return "perfil";
  if (hasSelector(".infos-ong") || hasSelector("#descricao-ong")) return "ongPerfil";
  if (hasSelector(".catalogo-shell")) return "catalogo";
  if (hasSelector(".sobre-hero") || hasSelector(".missao-card")) return "sobre";
  if (hasSelector(".hero") || hasSelector("#cards-osc") || hasSelector("#cards-doacao")) return "home";
  return null;
}

export function getTourRouteIndex(page) {
  return TOUR_ROUTE_SEQUENCE.findIndex(route => route.pagina === page);
}

export function getNextTourRoute(index) {
  return Number.isInteger(index) ? TOUR_ROUTE_SEQUENCE[index + 1] || null : null;
}

export function getPreviousTourRoute(index) {
  return Number.isInteger(index) && index > 0 ? TOUR_ROUTE_SEQUENCE[index - 1] || null : null;
}

function isValidStep(step) {
  return step === "last" || (Number.isInteger(step) && step >= 0 && step <= 100) ||
    (typeof step === "string" && step.trim().length > 0 && step.length <= 240);
}

function normalizeProgress(value, { allowLegacy = false } = {}) {
  if (!value || typeof value !== "object" || Array.isArray(value) || value.ativo !== true) return null;
  const legacy = value.versao === undefined && allowLegacy;
  if (!legacy && value.versao !== TOUR_PROGRESS_VERSION) return null;
  if (!Number.isInteger(value.indice) || value.indice < 0 || value.indice >= TOUR_ROUTE_SEQUENCE.length) return null;

  const etapa = legacy
    ? value.comecarNaUltimaEtapa === true ? "last" : 0
    : value.etapa;
  if (!isValidStep(etapa)) return null;

  return { versao: TOUR_PROGRESS_VERSION, ativo: true, indice: value.indice, etapa };
}

export function createTourProgress(index, step = 0) {
  return normalizeProgress({ versao: TOUR_PROGRESS_VERSION, ativo: true, indice: index, etapa: step });
}

export function parseTourProgress(raw) {
  if (raw == null || raw === "") return null;
  try {
    return normalizeProgress(JSON.parse(raw), { allowLegacy: true });
  } catch {
    return null;
  }
}

export function loadTourProgress(storage, key = TOUR_PROGRESS_KEY) {
  let raw;
  try { raw = storage.getItem(key); }
  catch { return null; }
  if (raw == null || raw === "") return null;

  const progress = parseTourProgress(raw);
  if (!progress) clearTourProgress(storage, key);
  else if (raw !== JSON.stringify(progress)) saveTourProgress(storage, progress, key);
  return progress;
}

export function saveTourProgress(storage, progress, key = TOUR_PROGRESS_KEY) {
  const normalized = normalizeProgress(progress);
  if (!normalized) {
    clearTourProgress(storage, key);
    return false;
  }
  try {
    storage.setItem(key, JSON.stringify(normalized));
    return true;
  } catch {
    return false;
  }
}

export function clearTourProgress(storage, key = TOUR_PROGRESS_KEY) {
  try { storage.removeItem(key); } catch { /* Storage may be blocked. */ }
}

/** Reconcile a saved route with direct loads, refreshes, and browser history traversal. */
export function reconcileTourProgress(progress, currentPage) {
  const normalized = normalizeProgress(progress, { allowLegacy: true });
  const currentIndex = getTourRouteIndex(currentPage);
  if (!normalized || currentIndex < 0) return { action: "clear", progress: null };

  if (currentIndex === normalized.indice) return { action: "resume", progress: normalized };
  if (currentIndex === normalized.indice - 1) {
    return { action: "resume", progress: { ...normalized, indice: currentIndex, etapa: "last" } };
  }
  if (currentIndex === normalized.indice + 1) {
    return { action: "resume", progress: { ...normalized, indice: currentIndex, etapa: 0 } };
  }
  return { action: "clear", progress: null };
}
