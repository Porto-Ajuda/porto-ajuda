const STATE_NAMES = { AC: "Acre", AL: "Alagoas", AP: "Amapá", AM: "Amazonas", BA: "Bahia", CE: "Ceará", DF: "Distrito Federal", ES: "Espírito Santo", GO: "Goiás", MA: "Maranhão", MT: "Mato Grosso", MS: "Mato Grosso do Sul", MG: "Minas Gerais", PA: "Pará", PB: "Paraíba", PR: "Paraná", PE: "Pernambuco", PI: "Piauí", RJ: "Rio de Janeiro", RN: "Rio Grande do Norte", RS: "Rio Grande do Sul", RO: "Rondônia", RR: "Roraima", SC: "Santa Catarina", SP: "São Paulo", SE: "Sergipe", TO: "Tocantins" };

export const SOCIAL_NEWS_CAUSE_ILLUSTRATIONS = Object.freeze({
  "alimentacao": "../assets/social-news-causes/alimentacao.svg",
  "criancas-adolescentes": "../assets/social-news-causes/criancas-adolescentes.svg",
  "idosos": "../assets/social-news-causes/idosos.svg",
  "saude": "../assets/social-news-causes/saude.svg",
  "educacao": "../assets/social-news-causes/educacao.svg",
  "animais": "../assets/social-news-causes/animais.svg",
  "meio-ambiente": "../assets/social-news-causes/meio-ambiente.svg",
  "moradia": "../assets/social-news-causes/moradia.svg",
  "pessoas-com-deficiencia": "../assets/social-news-causes/pessoas-com-deficiencia.svg",
  "mulheres": "../assets/social-news-causes/mulheres.svg",
  "cultura-esporte": "../assets/social-news-causes/cultura-esporte.svg",
  "emergencias": "../assets/social-news-causes/emergencias.svg",
  "assistencia-social": "../assets/social-news-causes/assistencia-social.svg",
  "direitos-humanos-cidadania": "../assets/social-news-causes/direitos-humanos-cidadania.svg"
});

export const GENERIC_SOCIAL_NEWS_FALLBACK = "../assets/ong-padrao.png";

export function socialNewsFallbackImage(causeId) {
  return SOCIAL_NEWS_CAUSE_ILLUSTRATIONS[String(causeId || "").trim()] || GENERIC_SOCIAL_NEWS_FALLBACK;
}

export function socialNewsFallbackAlt(causeLabel, causeId) {
  const cause = String(causeLabel || causeId || "").trim();
  return cause ? `Imagem ilustrativa: ${cause}` : "Imagem ilustrativa de iniciativa social";
}

export function safeSocialNewsLink(value) {
  try {
    const url = new URL(value);
    return url.protocol === "https:" ? url.href : null;
  } catch {
    return null;
  }
}

export function safeSocialNewsItems(payload, now = Date.now()) {
  const items = Array.isArray(payload) ? payload : payload?.items || payload?.articles;
  if (!Array.isArray(items)) return [];
  return items.filter(article => {
    if (!article || !safeSocialNewsLink(article.sourceUrl)) return false;
    const publishedAt = Date.parse(article.publishedAt);
    return Number.isFinite(publishedAt) && publishedAt <= now;
  }).slice(0, 10);
}

export function normalizeSocialNewsPage(payload, now = Date.now()) {
  if (!payload || !Array.isArray(payload.items)) return null;
  const page = Number(payload.page), size = Number(payload.size);
  const totalElements = Number(payload.totalElements), totalPages = Number(payload.totalPages);
  if (!Number.isInteger(page) || page < 0 || !Number.isInteger(size) || size < 1 || size > 10
      || !Number.isSafeInteger(totalElements) || totalElements < 0
      || !Number.isInteger(totalPages) || totalPages < 0) return null;
  if (payload.snapshotAt != null && !Number.isFinite(Date.parse(payload.snapshotAt))) return null;
  const items = safeSocialNewsItems(payload, now);
  const snapshotAt = payload.snapshotAt == null ? null : new Date(payload.snapshotAt).toISOString();
  return {
    items,
    page,
    size,
    totalElements,
    totalPages,
    hasNext: Boolean(payload.hasNext) && page + 1 < totalPages,
    hasPrevious: Boolean(payload.hasPrevious) && page > 0,
    snapshotAt
  };
}

export function socialNewsPaginationState(page, totalPages) {
  const valid = Number.isInteger(page) && page >= 0 && Number.isInteger(totalPages) && totalPages > 0;
  return {
    hidden: !valid || totalPages <= 1,
    previousDisabled: !valid || page <= 0,
    nextDisabled: !valid || page >= totalPages - 1,
    label: valid ? `Página ${page + 1} de ${totalPages}` : ""
  };
}

export function formatSocialNewsDate(value) {
  const date = new Date(value);
  return Number.isNaN(date.valueOf()) ? "" : new Intl.DateTimeFormat("pt-BR", {
    dateStyle: "long", timeZone: "America/Sao_Paulo"
  }).format(date);
}

export function socialNewsGeographyLabel(article) {
  const scope = String(article?.geographicScope || "").toUpperCase();
  const municipality = String(article?.municipality || "").trim();
  const stateCode = String(article?.stateCode || "").trim().toUpperCase();
  if (scope === "REGIONAL") return municipality ? `${municipality} · Baixada Santista` : "Baixada Santista";
  if (scope === "STATE") return municipality ? `${municipality} · ${STATE_NAMES[stateCode] || stateCode || "Brasil"}` : `${STATE_NAMES[stateCode] || "Estado brasileiro"}${stateCode ? ` (${stateCode})` : ""}`;
  if (scope === "NATIONAL") return municipality ? `${municipality} · Brasil` : "Brasil";
  return municipality || (stateCode ? `Brasil · ${stateCode}` : "Brasil");
}
