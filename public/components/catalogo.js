import { getAPI_URL } from "./modoBack.js";
import { corresponderTextoBusca } from "./proximity-filter.js";
import { urlImagemSegura } from "./ong-content.js";
import { fetchAutenticado } from "./api.js";
import { campaignMoney } from "./campaign-money.js";
import { createCampaignDonationDialog } from "./campaign-donation-dialog.js";
import { distanceKm, geocodingFailureMessage, matchesCatalogLocation, parseCatalogLocation, validCatalogCoordinates } from "./catalog-location.js";
import { CAUSE_TAXONOMY, causeCategoriesForNgo, causeLabel } from "./cause-taxonomy.js";
import { ready as personalizationReady, orderNgoRecommendations } from "./recommendation-personalization.js";
import { restoreNgoOrder } from "./recommendation-model.js";
import { createNavigationButton, validNavigationCoordinates } from "./navigation-preferences.js";

function normalizeLegacyDonationUrl() {
  if (location.pathname !== "/doacao-ong") return;
  const legacy = new URLSearchParams(location.search);
  const campaignId = legacy.get("campanha") || legacy.get("campaign") || legacy.get("id");
  const next = new URLSearchParams();
  next.set("categoria", "doacoes");
  if (campaignId) next.set("campanha", campaignId);
  const amount = legacy.get("valor");
  if (amount) next.set("valor", amount);
  const search = legacy.get("q");
  if (search) next.set("q", search);
  history.replaceState({ legacyDonation: true }, "", `/catalogo?${next}`);
}
normalizeLegacyDonationUrl();

const API = getAPI_URL();
let params = new URLSearchParams(location.search);
const category = (params.get("categoria") || "ongs").toLowerCase();
const CONFIG = {
  ongs: { title: "Explorar ONGs", description: "Conheça organizações ativas e publicamente visíveis.", endpoint: "/osc/list", kind: "ongs", items: "content" },
  publicacoes: { title: "Explorar Publicações", description: "Publicações públicas recentes de organizações parceiras.", endpoint: "/post/catalogo/publicacoes", kind: "posts", items: "content" },
  voluntariado: { title: "Explorar Voluntariado", description: "Oportunidades abertas e disponíveis para participar.", endpoint: "/post/catalogo/voluntariados", kind: "volunteer", items: "content" },
  doacoes: { title: "Vaquinhas das ONGs", description: "Acompanhe campanhas públicas e contribua com o valor líquido que deseja destinar à ONG.", endpoint: "/donation-campaigns", kind: "donations" }
};
const config = CONFIG[category] || CONFIG.ongs;
const $ = id => document.getElementById(id);
const PAGE_SIZE = 6;
const API_PAGE_SIZE = 24;
const MAX_RECORDS = 120;
const causes = CAUSE_TAXONOMY;
let sourceItems = [];
let resultItems = [];
let resultPage = 0;
let locationPoint = null;
let locationCity = "";
let locationState = "";
let locationLabel = "";
let locationSource = "";
let requestVersion = 0;
let sourceNextPage = 0;
let sourceTotalPages = 0;
let sourceTotalElements = 0;
const campaignDialog = createCampaignDonationDialog();
const ORDER_KEY_PREFIX = "portoAjudaCatalogoOngOrder:v1:";
let currentRecommendationEntry = null;
const recommendationOrderMemory = new Map();

function createEntryKey() {
  return globalThis.crypto?.randomUUID?.() || `${Date.now()}-${Math.random().toString(36).slice(2)}`;
}
function ensureEntryKey() {
  const current = history.state && typeof history.state === "object" ? history.state : {};
  if (current.paRecommendationKey) return current.paRecommendationKey;
  const key = createEntryKey();
  history.replaceState({ ...current, paRecommendationKey: key }, "", location.href);
  return key;
}
function saveRecommendationOrder(fingerprint, items) {
  if (!currentRecommendationEntry) currentRecommendationEntry = ensureEntryKey();
  const value = { fingerprint, ids: items.map(item => String(item.id)) };
  recommendationOrderMemory.set(currentRecommendationEntry, value);
  try {
    sessionStorage.setItem(`${ORDER_KEY_PREFIX}${currentRecommendationEntry}`, JSON.stringify(value));
    const keys = Object.keys(sessionStorage).filter(key => key.startsWith(ORDER_KEY_PREFIX));
    for (const old of keys.slice(0, Math.max(0, keys.length - 12))) sessionStorage.removeItem(old);
  } catch { /* same-view memory still keeps the order stable */ }
  const state = history.state && typeof history.state === "object" ? history.state : {};
  history.replaceState({ ...state, paRecommendationKey: currentRecommendationEntry }, "", location.href);
}
function readRecommendationOrder(fingerprint) {
  if (!currentRecommendationEntry) currentRecommendationEntry = ensureEntryKey();
  let value = recommendationOrderMemory.get(currentRecommendationEntry) || null;
  if (!value) {
    try { value = JSON.parse(sessionStorage.getItem(`${ORDER_KEY_PREFIX}${currentRecommendationEntry}`) || "null"); } catch { value = null; }
  }
  return value?.fingerprint === fingerprint && Array.isArray(value.ids) ? value.ids : null;
}
if (config.kind === "ongs") currentRecommendationEntry = ensureEntryKey();

function text(value) { return String(value ?? "").trim(); }
function norm(value) { return text(value).normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLocaleLowerCase("pt-BR"); }
function itemDate(item) { return new Date(item.dataCriacao || item.dataAtualizacao || 0).getTime() || 0; }
function periodDate(item) { return config.kind === "volunteer" ? new Date(item.vaga?.dataInicio || item.vaga?.dataFim || item.dataCriacao || 0).getTime() || 0 : itemDate(item); }
function formatarLocal(city, state) { return [city, state].filter(Boolean).join(", "); }
function atualizarIndicadorLocal() {
  const indicator = $("catalogo-local-indicador");
  indicator.textContent = locationLabel ? `${locationLabel}${locationPoint && config.kind !== "volunteer" ? ` · ${$("catalogo-distancia").value} km` : ""}` : "Qualquer lugar";
  indicator.classList.toggle("catalogo-local-indicator-active", Boolean(locationLabel));
  $("catalogo-remover-localizacao").hidden = !locationLabel;
}
function setUpPage() {
  document.title = `${config.title} | Porto Ajuda`;
  $("catalogo-titulo").textContent = config.title;
  $("catalogo-descricao").textContent = config.description;
  if (config.kind === "donations") {
    $("catalogo-filter-row").hidden = true;
    $("catalogo-descobertas").hidden = true;
    $("catalogo-doacoes-vazio").hidden = true;
    $("catalogo-doacoes-vazio").querySelector("h2").textContent = "Ainda não há vaquinhas ativas";
    $("catalogo-doacoes-vazio").querySelector("p").textContent = "As campanhas aparecerão aqui quando estiverem ativas e disponíveis para o público.";
    $("catalogo-resultados-titulo").textContent = "Vaquinhas ativas";
    hydrateFiltersFromUrl();
    return;
  }
  $("catalogo-filtro-a-label").firstChild.textContent = config.kind === "ongs" ? "Causa social" : config.kind === "volunteer" ? "Modalidade" : "Causa social";
  const filter = $("catalogo-filtro-a");
  filter.replaceChildren(new Option(config.kind === "volunteer" ? "Todas as modalidades" : "Todas as causas", ""));
  const choices = config.kind === "volunteer" ? [["PRESENCIAL", "Presencial"], ["REMOTO", "Remoto"], ["HIBRIDO", "Híbrido"]] : causes.map(item => [item.id, item.label]);
  choices.forEach(([value, label]) => filter.add(new Option(label, value)));
  if (config.kind === "posts" || config.kind === "volunteer") {
    $("catalogo-ong-label").hidden = false;
    $("catalogo-data-inicio-label").hidden = false;
    $("catalogo-data-fim-label").hidden = false;
  }
  if (config.kind === "ongs") {
    $("catalogo-ods-label").hidden = false;
    $("catalogo-ordem").add(new Option("Para você", "para-voce"));
  }
  if (config.kind === "volunteer") $("catalogo-vagas-label").hidden = false;
  const stateSelect = $("catalogo-estado");
  for (const [uf, name] of [["AC","Acre"],["AL","Alagoas"],["AP","Amapá"],["AM","Amazonas"],["BA","Bahia"],["CE","Ceará"],["DF","Distrito Federal"],["ES","Espírito Santo"],["GO","Goiás"],["MA","Maranhão"],["MT","Mato Grosso"],["MS","Mato Grosso do Sul"],["MG","Minas Gerais"],["PA","Pará"],["PB","Paraíba"],["PR","Paraná"],["PE","Pernambuco"],["PI","Piauí"],["RJ","Rio de Janeiro"],["RN","Rio Grande do Norte"],["RS","Rio Grande do Sul"],["RO","Rondônia"],["RR","Roraima"],["SC","Santa Catarina"],["SP","São Paulo"],["SE","Sergipe"],["TO","Tocantins"]]) stateSelect.add(new Option(`${name} (${uf})`, uf));
  if (config.kind === "volunteer") {
    $("catalogo-usar-localizacao").hidden = true;
    $("catalogo-distancia-label").hidden = true;
    $("catalogo-estado-label").hidden = true;
  }
  if (config.kind === "ongs") $("catalogo-ordem").add(new Option("Nome", "nome"));
  hydrateFiltersFromUrl();
}
function hydrateFiltersFromUrl() {
  $("catalogo-termo").value = params.get("q") || "";
  $("catalogo-filtro-a").value = params.get("filtro") || "";
  $("catalogo-local").value = params.get("local") || "";
  $("catalogo-estado").value = params.get("estado") || "";
  $("catalogo-distancia").value = params.get("distancia") || "10";
  $("catalogo-ordem").value = params.get("ordem") || "recentes";
  if (config.kind === "ongs" && !["recentes", "relevancia", "nome", "para-voce"].includes($("catalogo-ordem").value)) $("catalogo-ordem").value = "recentes";
  $("catalogo-data-inicio").value = params.get("de") || "";
  $("catalogo-data-fim").value = params.get("ate") || "";
  $("catalogo-ods").value = params.get("ods") || "";
  $("catalogo-vagas").value = params.get("vagas") || "0";
  resultPage = Math.max(0, Number.parseInt(params.get("page") || "0", 10) || 0);
}
function apiPage(page) {
  const url = new URL(config.endpoint, API);
  url.searchParams.set("page", String(page));
  url.searchParams.set("size", String(API_PAGE_SIZE));
  return fetch(url, { headers: { Accept: "application/json" }, cache: "no-store" }).then(async response => {
    if (!response.ok) throw new Error("N?o foi poss?vel carregar este cat?logo. Tente novamente.");
    return response.json();
  });
}
async function loadBounded() {
  const version = ++requestVersion;
  sourceItems = [];
  sourceNextPage = 0;
  sourceTotalPages = 0;
  sourceTotalElements = 0;
  const fullRecommendationPool = config.kind === "ongs" && $("catalogo-ordem").value === "para-voce";
  if (fullRecommendationPool) {
    $("catalogo-grade").replaceChildren();
    $("catalogo-resultados").hidden = true;
    $("catalogo-descobertas").hidden = true;
  }
  setStatus(fullRecommendationPool ? "Carregando todas as ONGs públicas para ordenar suas sugestões…" : "Carregando conteúdo público…");
  $("catalogo-repetir").hidden = true;
  $("catalogo-carregar-mais").hidden = true;
  try {
    if (config.kind === "donations") {
      const response = await fetch(new URL(config.endpoint, API), { headers:{Accept:"application/json"}, cache:"no-store" });
      if (!response.ok) throw new Error(`Campaign list unavailable (${response.status})`);
      const campaigns = await response.json();
      if (version !== requestVersion) return;
      sourceItems = Array.isArray(campaigns) ? campaigns.filter(item => item?.state === "ACTIVE") : [];
      sourceTotalElements = sourceItems.length;
      sourceTotalPages = 1;
      sourceNextPage = 1;
      applyFilters(false);
      return;
    }
    const first = await apiPage(0);
    const all = [...(first.content || [])];
    sourceTotalPages = Number(first.totalPages) || 1;
    sourceTotalElements = Number(first.totalElements) || all.length;
    sourceNextPage = 1;
    const batchLimit = fullRecommendationPool ? sourceTotalPages : Math.ceil(MAX_RECORDS / API_PAGE_SIZE);
    for (let page = 1; page < Math.min(sourceTotalPages, batchLimit); page += 1) {
      const next = await apiPage(page);
      all.push(...(next.content || []));
      sourceNextPage = page + 1;
      if ((!fullRecommendationPool && all.length >= MAX_RECORDS) || !(next.content || []).length) break;
    }
    if (version !== requestVersion) return;
    if (fullRecommendationPool) {
      sourceItems = [...new Map(all.filter(item => item?.status === "ATIVA" && item.arquivada !== true && item.id != null)
        .map(item => [String(item.id), item])).values()];
      if (sourceItems.length !== sourceTotalElements) throw new Error("A lista pública mudou enquanto era carregada; recarregue antes de personalizar a ordenação.");
      sourceNextPage = sourceTotalPages;
      $("catalogo-carregar-mais").hidden = true;
      await personalizationReady();
    } else {
      sourceItems = [...new Map(all.slice(0, MAX_RECORDS).map(item => [String(item?.id ?? item?.idPost ?? JSON.stringify(item)), item])).values()];
      $("catalogo-carregar-mais").hidden = sourceNextPage >= sourceTotalPages || sourceItems.length >= sourceTotalElements;
    }
    if (config.kind === "posts") {
      $("catalogo-filtro-a").value = params.get("filtro") || "";
      const select = $("catalogo-ong");
      select.replaceChildren(new Option("Todas as ONGs", ""));
      [...new Set(sourceItems.map(item => text(item.nomeOsc)).filter(Boolean))].sort((a, b) => a.localeCompare(b, "pt-BR")).forEach(name => select.add(new Option(name, name)));
      select.value = params.get("ong") || "";
    } else if (config.kind === "volunteer") {
      const select = $("catalogo-ong");
      select.replaceChildren(new Option("Todas as ONGs", ""));
      [...new Set(sourceItems.map(item => text(item.nomeOsc)).filter(Boolean))].sort((a, b) => a.localeCompare(b, "pt-BR")).forEach(name => select.add(new Option(name, name)));
      select.value = params.get("ong") || "";
    }
    if (config.kind === "ongs") {
      const ods = $("catalogo-ods");
      const selectedOds = params.get("ods") || "";
      ods.replaceChildren(new Option("Todas as ODS", ""));
      [...new Set(sourceItems.flatMap(item => item.ods || []).map(String))].sort((a, b) => Number(a) - Number(b)).forEach(value => ods.add(new Option(`ODS ${value}`, value)));
      ods.value = selectedOds;
    }
    await restaurarLocalizacaoDaUrl();
  } catch (error) {
    if (version !== requestVersion) return;
    setStatus("Não foi possível carregar o catálogo agora.");
    $("catalogo-repetir").hidden = false;
  }
}
async function loadMoreBounded() {
  const button = $("catalogo-carregar-mais");
  if (button.disabled || sourceNextPage >= sourceTotalPages) return;
  button.disabled = true;
  button.textContent = "Carregando…";
  try {
    const stopAt = Math.min(sourceTotalPages, sourceNextPage + Math.ceil(MAX_RECORDS / API_PAGE_SIZE));
    while (sourceNextPage < stopAt && sourceItems.length < sourceTotalElements) {
      const page = await apiPage(sourceNextPage);
      sourceItems.push(...(page.content || []));
      sourceNextPage += 1;
      if (!(page.content || []).length) break;
    }
    sourceItems = sourceItems.slice(0, sourceTotalElements);
    button.hidden = sourceNextPage >= sourceTotalPages || sourceItems.length >= sourceTotalElements;
    applyFilters(false);
  } catch {
    setStatus("Não foi possível carregar mais resultados.");
  } finally {
    button.disabled = false;
    button.textContent = "Carregar mais resultados";
  }
}
function setStatus(value) { $("catalogo-status").textContent = value; }
function searchable(item) {
  if (config.kind === "donations") return [item.title,item.description,item.ngoName];
  return config.kind === "ongs"
    ? [item.nome, item.cidade, item.estado, ...causeCategoriesForNgo(item).map(causeLabel), ...(item.ods || []).map(String)]
    : [item.titulo, item.conteudo, item.nomeOsc, ...causeCategoriesForNgo({ causaPrincipal: item.causaPrincipalOsc }).map(causeLabel), item.cidadeOsc, item.estadoOsc, item.tipo, item.vaga?.cidade, item.vaga?.bairro, item.vaga?.modalidadeVoluntariado, item.vaga?.requisitos];
}
function matchesFilter(item, term, selected, local) {
  if (term && !corresponderTextoBusca(searchable(item), term)) return false;
  if (config.kind === "donations") return item.state === "ACTIVE";
  if (selected) {
    if (config.kind === "volunteer" && item.vaga?.modalidadeVoluntariado !== selected) return false;
    if (config.kind === "ongs" && !causeCategoriesForNgo(item).includes(selected)) return false;
    if (config.kind === "posts" && !causeCategoriesForNgo({ causaPrincipal: item.causaPrincipalOsc }).includes(selected)) return false;
  }
  if ($("catalogo-ong").value && item.nomeOsc !== $("catalogo-ong").value) return false;
  if (config.kind === "ongs" && $("catalogo-ods").value && !(item.ods || []).includes(Number($("catalogo-ods").value))) return false;
  if (config.kind === "volunteer" && Number(item.vaga?.quantidadeVagas || 0) < Number($("catalogo-vagas").value || 0)) return false;
  const date = periodDate(item);
  if ($("catalogo-data-inicio").value && date < new Date(`${$("catalogo-data-inicio").value}T00:00:00`).getTime()) return false;
  if ($("catalogo-data-fim").value && date > new Date(`${$("catalogo-data-fim").value}T23:59:59`).getTime()) return false;
  const place = config.kind === "ongs"
    ? [item.cidade, item.estado, item.pais].join(" ")
    : [item.vaga?.cidade || item.cidadeOsc, item.vaga?.bairro, item.estadoOsc].join(" ");
  if (!matchesCatalogLocation({
    kind: config.kind,
    local,
    place: norm(place),
    remote: config.kind === "volunteer" && item.vaga?.modalidadeVoluntariado === "REMOTO",
    origin: locationPoint,
    latitude: config.kind === "ongs" ? item.latitude : item.latitudeOsc,
    longitude: config.kind === "ongs" ? item.longitude : item.longitudeOsc,
    radiusKm: $("catalogo-distancia").value
  })) return false;
  return true;
}
function salvarFiltrosNaHistorico(order = $("catalogo-ordem").value) {
  const url = new URL(location.href);
  for (const [key, value] of [["q", $("catalogo-termo").value.trim()], ["filtro", $("catalogo-filtro-a").value], ["ong", $("catalogo-ong").value], ["ods", $("catalogo-ods").value], ["vagas", $("catalogo-vagas").value === "0" ? "" : $("catalogo-vagas").value], ["local", locationSource.startsWith("current") ? "atual" : locationLabel], ["estado", locationSource.startsWith("current") ? "" : locationState], ["distancia", locationSource.startsWith("current") || (locationSource === "manual" && locationPoint && config.kind !== "volunteer") ? $("catalogo-distancia").value : ""], ["ordem", order], ["de", $("catalogo-data-inicio").value], ["ate", $("catalogo-data-fim").value]]) value ? url.searchParams.set(key, value) : url.searchParams.delete(key);
  url.searchParams.delete("page");
  currentRecommendationEntry = config.kind === "ongs" ? createEntryKey() : currentRecommendationEntry;
  history.pushState({ paRecommendationKey: currentRecommendationEntry }, "", url);
  params = new URLSearchParams(url.search);
  return url;
}
function applyFilters(updateUrl = true) {
  const term = text($("catalogo-termo").value);
  const selected = $("catalogo-filtro-a").value;
  const local = norm([locationCity, locationState].filter(Boolean).join(" "));
  resultItems = sourceItems.filter(item => matchesFilter(item, term, selected, local));
  const order = $("catalogo-ordem").value;
  let recommendationFingerprint = null;
  if (config.kind === "ongs" && order === "para-voce") {
    recommendationFingerprint = JSON.stringify({
      ids: resultItems.map(item => String(item.id)).sort(), term: norm(term), selected,
      ngo: $("catalogo-ong").value, ods: $("catalogo-ods").value, local,
      from: $("catalogo-data-inicio").value, to: $("catalogo-data-fim").value
    });
    const savedIds = updateUrl ? null : readRecommendationOrder(recommendationFingerprint);
    if (savedIds) {
      resultItems = restoreNgoOrder(resultItems, savedIds);
    } else {
      resultItems = orderNgoRecommendations(resultItems);
      if (!updateUrl) saveRecommendationOrder(recommendationFingerprint, resultItems);
    }
  } else if (config.kind !== "donations") resultItems.sort((a, b) => {
    if (order === "nome") return text(a.nome).localeCompare(text(b.nome), "pt-BR");
    if (order === "relevancia" && term) {
      const titleA = norm(a.nome || a.titulo), titleB = norm(b.nome || b.titulo);
      const scoreA = titleA.startsWith(term) ? 2 : titleA.includes(term) ? 1 : 0;
      const scoreB = titleB.startsWith(term) ? 2 : titleB.includes(term) ? 1 : 0;
      if (scoreA !== scoreB) return scoreB - scoreA;
    }
    if (locationPoint && (config.kind === "ongs" || config.kind === "posts")) {
      const ca = validCatalogCoordinates(config.kind === "ongs" ? a.latitude : a.latitudeOsc, config.kind === "ongs" ? a.longitude : a.longitudeOsc);
      const cb = validCatalogCoordinates(config.kind === "ongs" ? b.latitude : b.latitudeOsc, config.kind === "ongs" ? b.longitude : b.longitudeOsc);
      const da = ca ? distanceKm(locationPoint, ca) : Number.POSITIVE_INFINITY;
      const db = cb ? distanceKm(locationPoint, cb) : Number.POSITIVE_INFINITY;
      if (da !== db) return da - db;
    }
    return itemDate(b) - itemDate(a);
  });
  resultPage = updateUrl ? 0 : Math.max(0, Number.parseInt(params.get("page") || "0", 10) || 0);
  if (updateUrl) {
    if (config.kind === "donations") {
      const url = new URL(location.href);
      const campaignId = url.searchParams.get("campanha");
      const amount = url.searchParams.get("valorCentavos");
      url.search = "";
      url.searchParams.set("categoria", "doacoes");
      if ($("catalogo-termo").value.trim()) url.searchParams.set("q", $("catalogo-termo").value.trim());
      if (campaignId) url.searchParams.set("campanha", campaignId);
      if (amount) url.searchParams.set("valorCentavos", amount);
      history.pushState({}, "", url);
      params = new URLSearchParams(url.search);
      renderResultPage();
      atualizarIndicadorLocal();
      return;
    }
    salvarFiltrosNaHistorico(order);
    if (recommendationFingerprint) saveRecommendationOrder(recommendationFingerprint, resultItems);
  }
  renderResultPage();
  renderDiscoveryRows();
  atualizarIndicadorLocal();
}
function safeImage(src) { return src && urlImagemSegura(src) ? src : ""; }
function createDonationCard(item) {
  const card = document.createElement("button"); card.type = "button"; card.className = "catalogo-card catalogo-doacao-card";
  card.setAttribute("role", "listitem"); card.setAttribute("aria-haspopup", "dialog");
  card.setAttribute("aria-label", `Abrir vaquinha ${text(item.title)} da ONG ${text(item.ngoName)}`);
  const media = document.createElement("div"); media.className = "catalogo-card-media";
  const imageUrl = safeImage(item.imageUrl);
  if (imageUrl) { const image = document.createElement("img"); image.src = imageUrl; image.alt = ""; image.loading = "lazy"; image.referrerPolicy = "no-referrer"; media.append(image); }
  else { const fallback = document.createElement("span"); fallback.className = "catalogo-card-fallback"; fallback.textContent = "Vaquinha da ONG"; media.append(fallback); }
  const info = document.createElement("div"); info.className = "catalogo-card-info";
  const ngo = document.createElement("span"); ngo.className = "catalogo-doacao-ong"; ngo.textContent = text(item.ngoName) || "ONG";
  const title = document.createElement("strong"); title.textContent = text(item.title) || "Vaquinha";
  const raised = document.createElement("span"); raised.className = "catalogo-doacao-raised"; raised.textContent = `${campaignMoney(item.raisedNetCents)} arrecadados de ${campaignMoney(item.goalNetCents)} líquidos`;
  const progress = document.createElement("progress"); progress.max = 100; progress.value = Math.min(100, Math.floor(100 * Number(item.raisedNetCents || 0) / Math.max(1,Number(item.goalNetCents || 1)))); progress.setAttribute("aria-label", `${progress.value}% da meta líquida`);
  const action = document.createElement("span"); action.className = "catalogo-doacao-cta"; action.textContent = "Conhecer e contribuir";
  info.append(ngo,title,raised,progress,action); card.append(media,info);
  card.addEventListener("click", () => campaignDialog.open(item, card));
  return card;
}
function createCard(item) {
  if (config.kind === "donations") return createDonationCard(item);
  const isNgo = config.kind === "ongs";
  const volunteerAddress = [item.vaga?.rua, item.vaga?.numero, item.vaga?.bairro,
    item.vaga?.cidade || item.cidadeOsc, item.estadoOsc].filter(Boolean).join(", ");
  const hasNavigationAction = isNgo || (config.kind === "volunteer"
    && ["PRESENCIAL", "HIBRIDO"].includes(String(item.vaga?.modalidadeVoluntariado || "").toUpperCase())
    && Boolean(item.vaga?.rua || item.vaga?.bairro)
    && Boolean(item.vaga?.cidade || item.cidadeOsc)
    && Boolean(volunteerAddress));
  const card = document.createElement(hasNavigationAction ? "article" : (isNgo ? "a" : "button"));
  if (isNgo && !hasNavigationAction) card.href = `/ong-profile?id=${encodeURIComponent(item.id)}`;
  else if (!isNgo && !hasNavigationAction) { card.type = "button"; card.setAttribute("aria-haspopup", "dialog"); }
  card.className = "catalogo-card";
  card.setAttribute("role", "listitem");
  const media = document.createElement("div"); media.className = "catalogo-card-media";
  const imageUrl = safeImage(isNgo ? item.logo : item.imagemUrl);
  if (imageUrl) { const image = document.createElement("img"); image.src = imageUrl; image.alt = ""; image.loading = "lazy"; image.referrerPolicy = "no-referrer"; media.append(image); }
  else { const fallback = document.createElement("span"); fallback.className = "catalogo-card-fallback"; fallback.textContent = isNgo ? "ONG parceira" : text(item.titulo) || "Conteúdo público"; media.append(fallback); }
  const info = document.createElement("div"); info.className = "catalogo-card-info";
  const title = document.createElement("strong"); title.textContent = isNgo ? text(item.nome) : text(item.titulo) || "Conteúdo público"; info.append(title);
  const itemCause = causeCategoriesForNgo(isNgo ? item : { causaPrincipal: item.causaPrincipalOsc })[0];
  const sub = document.createElement("span"); sub.textContent = isNgo ? [itemCause ? causeLabel(itemCause) : "", item.cidade, item.estado].filter(Boolean).join(" · ") : [item.nomeOsc, config.kind === "posts" && itemCause ? causeLabel(itemCause) : ""].filter(Boolean).join(" · "); info.append(sub);
  if (config.kind === "volunteer" && item.vaga) {
    const details = document.createElement("span"); details.textContent = [item.vaga.modalidadeVoluntariado?.replaceAll("_", " "), item.vaga.cidade || item.cidadeOsc, item.vaga.quantidadeVagas > 0 ? `${item.vaga.quantidadeVagas} vagas` : "", item.vaga.dataFim ? `até ${new Date(`${item.vaga.dataFim}T00:00:00`).toLocaleDateString("pt-BR")}` : ""].filter(Boolean).join(" · "); info.append(details);
  } else if (!isNgo && item.dataCriacao) { const date = document.createElement("time"); date.dateTime = item.dataCriacao; date.textContent = new Date(item.dataCriacao).toLocaleDateString("pt-BR"); info.append(date); }
  if (hasNavigationAction) {
    if (isNgo) {
      const profileLink = document.createElement("a");
      profileLink.className = "catalogo-card-primary";
      profileLink.href = `/ong-profile?id=${encodeURIComponent(item.id)}`;
      profileLink.append(media, info);
      card.append(profileLink);
    } else {
      card.append(media, info);
      const details = document.createElement("button");
      details.type = "button"; details.className = "catalogo-card-primary catalogo-card-open";
      details.textContent = "Ver oportunidade";
      details.addEventListener("click", () => window.abrirModalConteudoPublico?.(item, "voluntariado", details));
      card.append(details);
    }
    const navigation = createNavigationButton({
      name: isNgo ? item.nome : item.nomeOsc,
      latitude: isNgo ? item.latitude : null,
      longitude: isNgo ? item.longitude : null,
      address: isNgo
        ? [item.rua, item.numero, item.bairro, item.cidade, item.estado, item.pais].filter(Boolean).join(", ")
        : volunteerAddress
    });
    if (navigation) card.append(navigation);
  } else {
    card.append(media, info);
    if (!isNgo) card.addEventListener("click", () => window.abrirModalConteudoPublico?.(item, config.kind === "volunteer" ? "voluntariado" : "publicacao", card));
  }
  return card;
}
function renderResultPage() {
  const start = resultPage * PAGE_SIZE;
  const items = resultItems.slice(start, start + PAGE_SIZE);
  const section = $("catalogo-resultados"); section.hidden = config.kind === "donations" && resultItems.length === 0;
  const grid = $("catalogo-grade"); grid.replaceChildren(...items.map(createCard));
  const locationApplied = Boolean(locationPoint || (locationSource === "manual" && config.kind === "volunteer"));
  const filtered = Boolean($("catalogo-termo").value || $("catalogo-filtro-a").value || $("catalogo-ong").value || $("catalogo-ods").value || Number($("catalogo-vagas").value) || locationApplied || $("catalogo-data-inicio").value || $("catalogo-data-fim").value);
  $("catalogo-resultados-titulo").textContent = config.kind === "donations"
    ? (filtered ? `Vaquinhas encontradas (${resultItems.length})` : "Vaquinhas ativas")
    : filtered ? `Resultados (${resultItems.length})` : "Conteúdo recente";
  const totalPages = Math.ceil(resultItems.length / PAGE_SIZE);
  if (totalPages > 0 && resultPage >= totalPages) resultPage = totalPages - 1;
  $("catalogo-pagina").textContent = totalPages ? `Página ${resultPage + 1} de ${totalPages}` : "";
  $("catalogo-anterior").disabled = resultPage <= 0;
  $("catalogo-proximo").disabled = resultPage + 1 >= totalPages;
  if (config.kind === "donations") {
    $("catalogo-doacoes-vazio").hidden = resultItems.length > 0;
    if (resultItems.length === 0) {
      const title = $("catalogo-doacoes-vazio").querySelector("h2");
      const description = $("catalogo-doacoes-vazio").querySelector("p");
      title.textContent = $("catalogo-termo").value.trim() ? "Nenhuma vaquinha corresponde à busca" : "Ainda não há vaquinhas ativas";
      description.textContent = $("catalogo-termo").value.trim() ? "Tente outro termo para encontrar uma campanha." : "As campanhas aparecerão aqui quando estiverem ativas e disponíveis para o público.";
    }
    setStatus("");
  } else if (config.kind === "ongs" && $("catalogo-ordem").value === "para-voce") {
    setStatus(resultItems.length ? `Sugestões personalizadas entre todas as ${sourceItems.length} ONGs públicas carregadas.` : "Nenhuma ONG pública corresponde às causas e filtros escolhidos.");
  } else setStatus(resultItems.length ? `Exibindo ${resultItems.length} resultados entre ${sourceItems.length} itens públicos carregados de ${sourceTotalElements}.` : "Nenhum resultado corresponde aos filtros escolhidos.");
}

function row(title, records) {
  if (!records.length) return null;
  const section = document.createElement("section"); section.className = "catalogo-discovery-row";
  const heading = document.createElement("h2"); heading.textContent = title;
  const controls = document.createElement("div"); controls.className = "catalogo-row-controls";
  const previous = document.createElement("button"); previous.type = "button"; previous.textContent = "‹"; previous.setAttribute("aria-label", `Itens anteriores: ${title}`);
  const next = document.createElement("button"); next.type = "button"; next.textContent = "›"; next.setAttribute("aria-label", `Próximos itens: ${title}`);
  const track = document.createElement("div"); track.className = "catalogo-row-track"; track.setAttribute("role", "list");
  const count = Math.ceil(records.length / PAGE_SIZE); let page = 0;
  const render = () => { track.replaceChildren(...records.slice(page * PAGE_SIZE, page * PAGE_SIZE + PAGE_SIZE).map(createCard)); previous.disabled = page === 0; next.disabled = page + 1 >= count; };
  previous.addEventListener("click", () => { if (page > 0) { page -= 1; render(); } });
  next.addEventListener("click", () => { if (page + 1 < count) { page += 1; render(); } });
  controls.append(previous, next); section.append(heading, controls, track); render(); return section;
}
function renderDiscoveryRows() {
  const root = $("catalogo-descobertas"); root.replaceChildren();
  if (config.kind === "donations" || (config.kind === "ongs" && $("catalogo-ordem").value === "para-voce")) { root.hidden = true; return; }
  if ($("catalogo-termo").value || $("catalogo-filtro-a").value || $("catalogo-ong").value || $("catalogo-ods").value || Number($("catalogo-vagas").value) || locationPoint || (locationSource === "manual" && config.kind === "volunteer") || $("catalogo-data-inicio").value || $("catalogo-data-fim").value) { root.hidden = true; return; }
  root.hidden = false;
  const recent = [...sourceItems].sort((a, b) => itemDate(b) - itemDate(a));
  const rows = [row("Mais recentes", recent)];
  if (config.kind === "ongs") {
    for (const cause of CAUSE_TAXONOMY) {
      const matches = sourceItems.filter(item => causeCategoriesForNgo(item).includes(cause.id));
      if (matches.length) rows.push(row(`Por causa · ${cause.label}`, matches));
    }
    if (locationPoint) rows.push(row("Perto de você", resultItems));
  } else if (config.kind === "volunteer") {
    for (const modality of ["PRESENCIAL", "HIBRIDO", "REMOTO"]) rows.push(row(`Por modalidade · ${modality.toLocaleLowerCase("pt-BR")}`, sourceItems.filter(item => item.vaga?.modalidadeVoluntariado === modality)));
  } else if (config.kind === "posts") {
    for (const cause of CAUSE_TAXONOMY) {
      const matches = sourceItems.filter(item => causeCategoriesForNgo({ causaPrincipal: item.causaPrincipalOsc }).includes(cause.id));
      if (matches.length) rows.push(row(`Por causa · ${cause.label}`, matches));
    }
  }
  rows.filter(Boolean).forEach(section => root.append(section));
}

function navegarPaginaResultados(nextPage) {
  const totalPages = Math.ceil(resultItems.length / PAGE_SIZE);
  if (!Number.isInteger(nextPage) || nextPage < 0 || nextPage >= totalPages || nextPage === resultPage) return;
  resultPage = nextPage;
  const url = new URL(location.href);
  url.searchParams.set("page", String(resultPage));
  history.pushState({ ...(history.state || {}), paRecommendationKey: currentRecommendationEntry }, "", url);
  params = new URLSearchParams(url.search);
  renderResultPage();
}
async function resolveLocation(raw, chosenState = "") {
  let parsed = parseCatalogLocation(raw, chosenState);
  if (!parsed.ok) return parsed;
  if (parsed.type === "cep") {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 7000);
    try {
      const response = await fetch(`https://viacep.com.br/ws/${parsed.cep}/json/`, {
        headers: { Accept: "application/json" }, signal: controller.signal
      });
      if (!response.ok) return { ok: false, error: response.status === 404 ? "CEP não encontrado. Confira os números." : "Não foi possível consultar esse CEP agora." };
      const address = await response.json();
      if (address.erro || !address.localidade || !address.uf) return { ok: false, error: "CEP não encontrado. Confira os números." };
      parsed = { ...parsed, city: text(address.localidade), state: text(address.uf).toUpperCase() };
    } catch (error) {
      return { ok: false, error: error.name === "AbortError" ? "A consulta do CEP expirou. Tente novamente." : "Não foi possível consultar o CEP. Confira sua conexão." };
    } finally { clearTimeout(timeout); }
  }
  if (config.kind === "volunteer") return { ...parsed, ok: true, coordinates: null, label: formatarLocal(parsed.city, parsed.state) };
  const url = new URL("/geocoding/location", API);
  url.searchParams.set("cidade", parsed.city);
  if (parsed.state) url.searchParams.set("estado", parsed.state);
  if (parsed.cep) url.searchParams.set("cep", parsed.cep);
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 9000);
  try {
    const response = await fetch(url, { headers: { Accept: "application/json" }, cache: "no-store", signal: controller.signal });
    if (!response.ok) {
      let detail = "";
      try { detail = (await response.json()).detail || ""; } catch { /* resposta sem corpo JSON */ }
      return { ok: false, error: geocodingFailureMessage(response.status, detail) };
    }
    const result = await response.json();
    const coordinates = validCatalogCoordinates(result.latitude, result.longitude);
    if (!coordinates) return { ok: false, error: "O serviço retornou coordenadas inválidas. Nenhum filtro de distância foi aplicado." };
    return { ...parsed, ok: true, coordinates, label: formatarLocal(parsed.city, parsed.state) };
  } catch (error) {
    return { ok: false, error: error.name === "AbortError" ? "A consulta expirou. Seus resultados atuais foram mantidos." : "Não foi possível conectar ao serviço. Seus resultados atuais foram mantidos." };
  } finally { clearTimeout(timeout); }
}

function mostrarPopoverLocal(open) {
  const panel = $("catalogo-localizacao");
  const toggle = $("catalogo-local-toggle");
  const estavaAberto = !panel.hidden;
  panel.hidden = !open;
  toggle.setAttribute("aria-expanded", String(open));
  if (!open && estavaAberto && panel.contains(document.activeElement)) toggle.focus();
  if (open) $("catalogo-local").focus();
}

async function aplicarLocalizacao({ updateUrl = true, close = true, raw = $("catalogo-local").value } = {}) {
  const button = $("catalogo-local-aplicar");
  button.disabled = true;
  button.textContent = "Verificando…";
  $("catalogo-local-status").textContent = "Validando local; os resultados atuais permanecem disponíveis.";
  try {
    const resolved = await resolveLocation(raw, $("catalogo-estado").value);
    if (!resolved.ok) {
      $("catalogo-local-status").textContent = resolved.error;
      return false;
    }
    locationPoint = resolved.coordinates;
    locationCity = resolved.city;
    locationState = resolved.state;
    locationLabel = resolved.label;
    locationSource = "manual";
    $("catalogo-local").value = locationLabel;
    $("catalogo-estado").value = locationState;
    $("catalogo-local-status").textContent = locationPoint
      ? `Local aproximado verificado. Filtro de até ${$("catalogo-distancia").value} km; posição não armazenada.`
      : "Localidade aplicada por cidade. Esta categoria não tem coordenadas da atividade para calcular distância.";
    if (close) mostrarPopoverLocal(false);
    applyFilters(updateUrl);
    return true;
  } finally {
    button.disabled = false;
    button.textContent = "Aplicar localização";
  }
}

async function usarCepCadastrado() {
  const status = $("catalogo-local-status");
  status.textContent = "Consultando o CEP do seu perfil…";
  try {
    const response = await fetchAutenticado("/usuario/perfil");
    if (response.status === 401 || response.status === 403) { status.textContent = "Entre na sua conta para usar o CEP cadastrado."; return; }
    if (!response.ok) { status.textContent = "Não foi possível ler o CEP do perfil."; return; }
    const cep = text((await response.json()).cep).replace(/\D/g, "");
    if (!/^\d{8}$/.test(cep)) { status.textContent = "Seu perfil não tem CEP válido. Informe uma cidade ou CEP."; return; }
    $("catalogo-local").value = cep;
    await aplicarLocalizacao({ raw: cep });
  } catch { status.textContent = "Não foi possível consultar sua sessão. Você ainda pode informar uma cidade ou CEP."; }
}

function limparLocalizacao({ updateUrl = true } = {}) {
  locationPoint = null;
  locationCity = "";
  locationState = "";
  locationLabel = "";
  locationSource = "";
  $("catalogo-local").value = "";
  $("catalogo-estado").value = "";
  $("catalogo-local-status").textContent = "Localização removida.";
  applyFilters(updateUrl);
}

async function restaurarLocalizacaoDaUrl() {
  const local = params.get("local") || "";
  if (!local) { applyFilters(false); return; }
  if (local === "atual") {
    locationPoint = null;
    locationCity = "";
    locationState = "";
    locationLabel = "Minha localização";
    locationSource = "current-pending";
    $("catalogo-local-status").textContent = "Para proteger sua privacidade, confirme novamente sua localização para recalcular a distância.";
    applyFilters(false);
    return;
  }
  $("catalogo-local").value = local;
  $("catalogo-estado").value = params.get("estado") || "";
  $("catalogo-distancia").value = params.get("distancia") || "10";
  await aplicarLocalizacao({ updateUrl: false, close: false, raw: local });
}

function bind() {
  $("catalogo-filtros").addEventListener("submit", event => {
    event.preventDefault();
    if (!$("catalogo-localizacao").hidden && $("catalogo-local").value.trim()) void aplicarLocalizacao();
    else applyFilters();
  });
  $("catalogo-limpar").addEventListener("click", () => {
    $("catalogo-filtros").reset();
    $("catalogo-avancados").open = false;
    mostrarPopoverLocal(false);
    limparLocalizacao({ updateUrl: false });
    applyFilters();
  });
  $("catalogo-local-toggle").addEventListener("click", () => mostrarPopoverLocal($("catalogo-localizacao").hidden));
  $("catalogo-local-fechar").addEventListener("click", () => mostrarPopoverLocal(false));
  $("catalogo-local-aplicar").addEventListener("click", () => void aplicarLocalizacao());
  $("catalogo-local").addEventListener("keydown", event => {
    if (event.key === "Escape") { mostrarPopoverLocal(false); $("catalogo-local-toggle").focus(); }
    if (event.key === "Enter") { event.preventDefault(); void aplicarLocalizacao(); }
  });
  document.addEventListener("keydown", event => {
    if (event.key === "Escape" && !$("catalogo-localizacao").hidden) mostrarPopoverLocal(false);
  });
  $("catalogo-repetir").addEventListener("click", () => void loadBounded());
  $("catalogo-carregar-mais").addEventListener("click", () => void loadMoreBounded());
  $("catalogo-anterior").addEventListener("click", () => navegarPaginaResultados(resultPage - 1));
  $("catalogo-proximo").addEventListener("click", () => navegarPaginaResultados(resultPage + 1));
  $("catalogo-ordem").addEventListener("change", () => {
    if (config.kind === "ongs" && $("catalogo-ordem").value === "para-voce") {
      resultPage = 0;
      salvarFiltrosNaHistorico("para-voce");
      void loadBounded();
    } else applyFilters(true);
  });
  $("catalogo-distancia").addEventListener("change", () => applyFilters());
  $("catalogo-usar-localizacao").addEventListener("click", () => {
    if (!navigator.geolocation) { $("catalogo-local-status").textContent = "Este navegador não oferece localização."; return; }
    $("catalogo-local-status").textContent = "Aguardando sua autorização…";
    navigator.geolocation.getCurrentPosition(position => {
      const coordinates = validCatalogCoordinates(position.coords.latitude, position.coords.longitude);
      if (!coordinates) { $("catalogo-local-status").textContent = "Coordenadas inválidas. Resultados mantidos."; return; }
      locationPoint = coordinates;
      locationCity = "";
      locationState = "";
      locationLabel = "Minha localização";
      locationSource = "current";
      $("catalogo-local").value = "";
      $("catalogo-estado").value = "";
      $("catalogo-local-status").textContent = `Distância calculada até ${$("catalogo-distancia").value} km. Coordenadas mantidas apenas nesta página.`;
      mostrarPopoverLocal(false);
      applyFilters(true);
    }, error => {
      $("catalogo-local-status").textContent = error.code === 1 ? "Localização recusada. Resultados mantidos; tente cidade ou CEP." : "Não foi possível obter localização. Resultados mantidos.";
    }, { enableHighAccuracy: false, timeout: 10000, maximumAge: 300000 });
  });
  $("catalogo-remover-localizacao").addEventListener("click", () => limparLocalizacao());
  $("catalogo-usar-cep").addEventListener("click", () => void usarCepCadastrado());
  window.addEventListener("popstate", event => {
    if (config.kind === "donations") return;
    const current = new URLSearchParams(location.search);
    params = current;
    currentRecommendationEntry = config.kind === "ongs"
      ? event.state?.paRecommendationKey || history.state?.paRecommendationKey || createEntryKey()
      : currentRecommendationEntry;
    $("catalogo-termo").value = current.get("q") || "";
    $("catalogo-filtro-a").value = current.get("filtro") || "";
    $("catalogo-ong").value = current.get("ong") || "";
    $("catalogo-ods").value = current.get("ods") || "";
    $("catalogo-vagas").value = current.get("vagas") || "0";
    $("catalogo-ordem").value = current.get("ordem") || "recentes";
    $("catalogo-data-inicio").value = current.get("de") || "";
    $("catalogo-data-fim").value = current.get("ate") || "";
    $("catalogo-distancia").value = current.get("distancia") || "10";
    resultPage = Math.max(0, Number.parseInt(current.get("page") || "0", 10) || 0);
    if (current.get("local") === "atual") {
      locationPoint = null;
      locationCity = "";
      locationState = "";
      locationLabel = "Minha localização";
      locationSource = "current-pending";
      $("catalogo-local-status").textContent = "Para proteger sua privacidade, confirme novamente sua localização para recalcular a distância.";
      applyFilters(false);
    } else if (current.get("local")) {
      $("catalogo-local").value = current.get("local");
      $("catalogo-estado").value = current.get("estado") || "";
      void aplicarLocalizacao({ updateUrl: false, close: false, raw: current.get("local") });
    }
    else { limparLocalizacao({ updateUrl: false }); applyFilters(false); }
  });
}

setUpPage();
bind();
void loadBounded();
