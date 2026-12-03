const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");
const test = require("node:test");
const assert = require("node:assert/strict");

const read = path => readFile(resolve(__dirname, "../..", path), "utf8");
async function importLogic(path) {
  const source = await read(path);
  return import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
}

test("public news accepts only HTTPS publisher links and uses safe fallbacks", async () => {
  const { safeSocialNewsLink } = await importLogic("public/components/noticias-sociais-logic.js");
  assert.equal(safeSocialNewsLink("https://g1.globo.com/noticia"), "https://g1.globo.com/noticia");
  for (const value of ["http://example.org", "javascript:alert(1)", "//example.org", "not a url", null]) {
    assert.equal(safeSocialNewsLink(value), null);
  }
  const component = await read("public/components/noticias-sociais.js");
  assert.match(component, /textContent\s*=/);
  assert.match(component, /noopener noreferrer/);
  assert.match(component, /ong-padrao\.png/);
  assert.doesNotMatch(component, /innerHTML\s*=/);
});

test("public history accepts old articles, rejects invalid or future entries, and caps each page at ten", async () => {
  const { safeSocialNewsItems } = await importLogic("public/components/noticias-sociais-logic.js");
  const now = Date.parse("2026-11-28T12:00:00Z");
  const item = (offset, sourceUrl = "https://g1.globo.com/news") => ({
    sourceUrl, publishedAt: new Date(now + offset).toISOString(), title: "Notícia"
  });
  const result = safeSocialNewsItems([
    item(0), item(-1000), item(-8 * 24 * 60 * 60 * 1000), item(1000),
    { ...item(0), publishedAt: "invalid" }, item(0, "http://g1.globo.com/news"),
    ...Array.from({ length: 12 }, () => item(-2000))
  ], now);
  assert.equal(result.length, 10);
  assert.ok(result.every(entry => entry.sourceUrl.startsWith("https://") && Date.parse(entry.publishedAt) <= now));
  assert.ok(result.some(entry => Date.parse(entry.publishedAt) < now - 7 * 24 * 60 * 60 * 1000));
});

test("public pagination normalizes history metadata and navigation states", async () => {
  const { normalizeSocialNewsPage, socialNewsPaginationState } = await importLogic("public/components/noticias-sociais-logic.js");
  const now = Date.parse("2026-11-28T12:00:00Z");
  const item = { sourceUrl: "https://g1.globo.com/story", publishedAt: "2026-10-01T10:00:00Z", title: "Histórico" };
  const makePage = (page, totalElements, totalPages, hasNext, hasPrevious) => normalizeSocialNewsPage({
    items: [item], page, size: 10, totalElements, totalPages, hasNext, hasPrevious,
    snapshotAt: "2026-11-28T12:00:00Z"
  }, now);
  const first = makePage(0, 25, 3, true, false);
  assert.equal(first.items.length, 1);
  assert.deepEqual(socialNewsPaginationState(first.page, first.totalPages), {
    hidden: false, previousDisabled: true, nextDisabled: false, label: "Página 1 de 3"
  });
  assert.deepEqual(socialNewsPaginationState(1, 3), {
    hidden: false, previousDisabled: false, nextDisabled: false, label: "Página 2 de 3"
  });
  assert.deepEqual(socialNewsPaginationState(2, 3), {
    hidden: false, previousDisabled: false, nextDisabled: true, label: "Página 3 de 3"
  });
  assert.equal(socialNewsPaginationState(0, 1).hidden, true);
  assert.equal(normalizeSocialNewsPage({ items: [], page: -1, size: 10, totalElements: 0, totalPages: 0 }, now), null);
});

test("public news labels regional, state and nationwide geographic scopes", async () => {
  const { socialNewsGeographyLabel } = await importLogic("public/components/noticias-sociais-logic.js");
  assert.equal(socialNewsGeographyLabel({ geographicScope: "REGIONAL", municipality: "Santos" }), "Santos · Baixada Santista");
  assert.equal(socialNewsGeographyLabel({ geographicScope: "STATE", municipality: "Belo Horizonte", stateCode: "MG" }), "Belo Horizonte · Minas Gerais");
  assert.equal(socialNewsGeographyLabel({ geographicScope: "NATIONAL", municipality: null }), "Brasil");
});

test("initiatives page exposes an accessible empty/loading/error state and discloses automated curation", async () => {
  const html = await read("public/pages/iniciativas.html");
  const component = await read("public/components/noticias-sociais.js");
  const styles = await read("public/styles/iniciativas.css");
  assert.match(html, /id="noticias-sociais-status"[^>]*role="status"[^>]*aria-live="polite"/);
  assert.match(html, /curadoria automática ou manual, sempre com link para a publicação original/);
  assert.match(html, /Iniciativas sociais recentes de todo o Brasil, com prioridade para a Baixada Santista/);
  assert.match(component, /Carregando|Nenhuma not[ií]cia social recente e verificada/);
  assert.match(component, /temporariamente indispon[ií]veis/);
  assert.doesNotMatch(html, /href=""/);
  assert.match(styles, /\.introducao_jornal\s*\{[^}]*min-height:\s*clamp\(280px,\s*42dvh,\s*440px\)/s);
  assert.doesNotMatch(styles, /\.introducao_jornal\s*\{[^}]*min-height:\s*100dvh/s);
  assert.match(html, /id="noticias-sociais-anterior"[^>]*aria-label="Notícias anteriores"[^>]*disabled/);
  assert.match(html, /id="noticias-sociais-proxima"[^>]*aria-label="Próximas notícias"[^>]*disabled/);
  assert.match(component, /AbortController/);
  assert.match(component, /scrollIntoView\(\{ behavior: "smooth"/);
  assert.match(styles, /\.noticias-sociais-paginacao__seta:focus-visible/);
  assert.match(styles, /@media \(max-width: 600px\)/);
});

test("RSS discovery is the supported default and does not depend on Gemini", async () => {
  const [properties, env, provider, classifier, scorer, ranking] = await Promise.all([
    read("backend/src/main/resources/application.properties"),
    read(".env.example"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRssDiscoveryProvider.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/DeterministicSocialNewsClassifier.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRelevanceScorer.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRanking.java")
  ]);
  assert.match(properties, /app\.social-news\.discovery-mode=\$\{SOCIAL_NEWS_DISCOVERY_MODE:rss\}/);
  assert.match(env, /SOCIAL_NEWS_DISCOVERY_MODE=rss/);
  assert.match(provider, /SocialNewsEditorialClassifier classifier/);
  assert.doesNotMatch(provider, /GeminiSocialNewsClassifier|GeminiRequestBudget/);
  assert.match(classifier, /SocialNewsRanking\.total/);
  assert.match(properties, /SOCIAL_NEWS_MIN_SOCIAL_RELEVANCE:30/);
  assert.match(scorer, /Cause 20, initiative 15, beneficiary 10, community access\/action 5/);
  assert.match(ranking, /30\.0 \*/);
  assert.doesNotMatch(classifier, /score < 75|minimumRelevance/);
  assert.match(classifier, /COMMERCIAL_CONTENT/);
  assert.match(env, /SOCIAL_NEWS_NONCOMMERCIAL_REUSE_CONFIRMED=false/);
  assert.doesNotMatch(env, /SOCIAL_NEWS_GEMINI_TERMS_APPROVED|SOCIAL_NEWS_GEMINI_MODEL/);
});

test("manual editorial reference form is permission-gated and never fetches the supplied source URL", async () => {
  const [html, component, controller, service, repository] = await Promise.all([
    read("public/admin/index.html"),
    read("public/components/admin-social-news.js"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/controller/AdminSocialNewsController.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsEditorialReferenceService.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRepository.java")
  ]);
  for (const id of ["referencia-fonte-admin", "referencia-url-admin", "referencia-titulo-admin", "referencia-descricao-admin",
    "referencia-data-admin", "referencia-municipio-admin", "referencia-causa-admin",
    "referencia-imagem-admin", "referencia-termos-permitem-admin"]) assert.match(html, new RegExp(`id="${id}"`));
  assert.match(controller, /SOCIAL_NEWS_CURATE/);
  assert.match(component, /\/admin\/social-news\/references/);
  assert.match(service, /canonicalizeReferenceUrl/);
  assert.doesNotMatch(service, /fetcher\.fetch|feedFetcher\.fetch|RestClient/);
  assert.match(repository, /MANUAL_EDITORIAL/);
});

test("admin social news section has accessible tabs, separate dialogs, and clean UTF-8 markup", async () => {
  const [html, component, styles] = await Promise.all([
    read("public/admin/index.html"),
    read("public/components/admin-social-news.js"),
    read("public/styles/admin.css")
  ]);
  const socialSection = html.slice(html.indexOf('id="noticias-sociais-admin"'), html.indexOf('id="dialogo-atribuicao-admin"'));
  assert.match(html, /<meta charset="utf-8">/i);
  assert.doesNotMatch(socialSection, /(?:Ã.|Â.|�|Ãƒ)/);
  assert.doesNotMatch(component, /(?:Ã.|Â.|�|Ãƒ)/);
  for (const tab of ["overview", "articles", "history"]) assert.match(socialSection, new RegExp(`data-social-tab="${tab}"`));
  assert.match(socialSection, /id="dialogo-coleta-social-admin"/);
  assert.match(socialSection, /id="feedback-refresh-noticias-admin"[^>]*hidden/);
  assert.match(socialSection, /id="cancelar-coleta-social-admin"[^]*id="solicitar-refresh-noticias-admin"[^]*class="admin-primary-button"/);
  assert.match(socialSection, /id="dialogo-referencia-social-admin"/);
  assert.match(socialSection, /id="referencia-conferencia-original-admin"[^>]*required/);
  assert.match(socialSection, /id="referencia-termos-permitem-admin"[^>]*required/);
  assert.match(component, /ArrowLeft.*ArrowRight.*Home.*End/);
  assert.match(component, /showModal\(\)/);
  assert.match(component, /Solicita\\u00e7\\u00e3o aceita e na fila/);
  assert.match(component, /result\?\.status === "QUEUED"/);
  assert.match(component, /refreshRunning/);
  assert.match(component, /collectionPending/);
  assert.match(component, /refreshButton\.hidden = !authorized/);
  assert.match(component, /!sourceReady \|\| collectionPending \|\| !validReason/);
  assert.match(component, /refreshForm\.addEventListener\("input"/);
  assert.match(component, /SOCIAL_NEWS_MODERATE/);
  assert.match(styles, /@media \(max-width:700px\)/);
  assert.match(styles, /social-news-dialog__card/);
});

test("admin social news overview reports per-publisher configuration and only configured metrics", async () => {
  const [html, component, controller, refreshService, registry, styles] = await Promise.all([
    read("public/admin/index.html"), read("public/components/admin-social-news.js"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/controller/AdminSocialNewsController.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRefreshService.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsPublisherRegistry.java"),
    read("public/styles/admin.css")
  ]);
  assert.match(html, /id="social-news-source-list"/);
  assert.match(html, /id="social-news-source-limits"/);
  assert.match(html, /id="social-news-live-progress"/);
  assert.match(html, /id="social-news-completion-summary"/);
  assert.match(html, /<details class="social-news-disabled-sources"><summary/);
  assert.match(component, /admin\/social-news\/publishers/);
  assert.match(component, /function renderProgress\(refresh\)/);
  assert.match(component, /PROGRESS__FEEDS_SUCCEEDED/);
  assert.match(component, /m\\u00e9tricas detalhadas ainda n\\u00e3o dispon\\u00edveis para a execu\\u00e7\\u00e3o atual/);
  assert.match(component, /Contadores detalhados n/);
  assert.match(component, /function startPolling\(/);
  assert.match(component, /pollController\?\.abort\(\)/);
  assert.match(component, /awaitingRun/);
  assert.match(component, /Tempo limite da coleta atingido/);
  assert.match(component, /nenhuma not\u00edcia in\u00e9dita encontrada/);
  assert.match(component, /METRIC__/);
  assert.match(component, /publisher\.disabledReason/);
  assert.match(controller, /@GetMapping\("\/publishers"\)/);
  assert.match(controller, /publishers\(\)/);
  assert.match(refreshService, /maxExecutionSeconds/);
  assert.match(refreshService, /publisherMonitor\(\)/);
  assert.match(registry, /agencia-brasil/);
  assert.match(registry, /agencia-camara/);
  assert.match(styles, /social-news-source-monitor/);
});

test("manual refresh submit is restored after permissions load and tracks justification validity", async () => {
  const [html, component, catalog, controller] = await Promise.all([
    read("public/admin/index.html"),
    read("public/components/admin-social-news.js"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/admin/AdminPermissionCatalog.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/controller/AdminSocialNewsController.java")
  ]);
  assert.match(component, /refreshButton\.hidden = !authorized/);
  assert.match(component, /refreshButton\.disabled = !authorized \|\| !sourceReady \|\| collectionPending \|\| !validReason/);
  assert.match(component, /refreshForm\.addEventListener\("input"/);
  assert.match(component, /Informe uma justificativa com pelo menos oito caracteres/);
  assert.match(html, /id="feedback-refresh-noticias-admin"[^>]*hidden/);
  assert.match(html, /id="cancelar-coleta-social-admin"[^]*id="solicitar-refresh-noticias-admin"[^]*class="admin-primary-button"/);
  assert.match(catalog, /AdminPermission\.SOCIAL_NEWS_REFRESH/);
  assert.match(controller, /SOCIAL_NEWS_REFRESH/);
  assert.match(controller, /public ResponseEntity<RefreshAccepted> refresh/);
});

test("manual collection queues independently from the periodic worker and preserves editorial declarations", async () => {
  const [component, launcher, service, html] = await Promise.all([
    read("public/components/admin-social-news.js"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsManualRefreshLauncher.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRefreshService.java"),
    read("public/admin/index.html")
  ]);
  assert.match(launcher, /refreshService\.refresh\(true\)/);
  assert.doesNotMatch(service.match(/public RefreshResult refresh\(boolean manual\)[\s\S]*?\n    }/)?.[0] || "", /workerEnabled/);
  assert.match(component, /Solicita\\u00e7\\u00e3o aceita e na fila/);
  assert.match(component, /Coleta em execu\\u00e7\\u00e3o/);
  assert.match(component, /Coleta conclu\\u00edda:.*not\\u00edcias publicadas/);
  assert.match(component, /Nenhuma not\\u00edcia in\\u00e9dita foi encontrada/);
  assert.match(component, /A coleta falhou/);
  for (const declaration of [
    "referencia-conferencia-original-admin", "referencia-termos-permitem-admin",
    "referencia-conferencia-data-admin", "referencia-conferencia-texto-admin",
    "referencia-conferencia-social-admin", "referencia-participacao-admin",
    "referencia-imagem-autorizada-admin"
  ]) assert.match(html, new RegExp(`id="${declaration}"`));
});

test("social news cards use a vertical hierarchy and moderation actions are modal-confirmed", async () => {
  const [component, styles, controller, service, repository] = await Promise.all([
    read("public/components/admin-social-news.js"),
    read("public/styles/admin.css"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/controller/AdminSocialNewsController.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRefreshService.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRepository.java")
  ]);
  const cardRenderer = component.slice(component.indexOf("function renderArticle("), component.indexOf("async function loadArticles("));
  assert.match(cardRenderer, /social-news-card__header/);
  assert.match(cardRenderer, /social-news-card__main/);
  assert.match(cardRenderer, /social-news-card__footer/);
  assert.doesNotMatch(cardRenderer, /createElement\("textarea"\)/);
  assert.match(cardRenderer, /openArticleDetails/);
  assert.match(component, /Evid\\u00eancia de autoriza\\u00e7\\u00e3o da imagem/);
  assert.match(cardRenderer, /article\.status === "HIDDEN".*restore/);
  assert.match(component, /Justificativa obrigat\\u00f3ria/);
  assert.match(controller, /@PatchMapping\("\/articles\/\{id\}\/restore"\)/);
  assert.match(controller, /SOCIAL_NEWS_RESTORED/);
  assert.match(service, /repository\.restoreHiddenArticle\(id\)/);
  assert.match(repository, /WHERE id = \? AND status = 'HIDDEN'/);
  assert.match(styles, /\.admin-report-list \.social-news-admin-card \{ display:grid/);
  assert.match(styles, /social-news-details-list/);
  assert.match(cardRenderer, /fa-arrow-up-right-from-square/);
  assert.match(cardRenderer, /fa-circle-info/);
  assert.match(cardRenderer, /fa-eye-slash/);
  assert.match(cardRenderer, /fa-ban/);
  assert.match(styles, /social-news-card__footer \{ display:flex;[^}]*justify-content:space-between/);
  assert.match(styles, /social-news-card__footer \{[^}]*min-height:0[^}]*padding:10px 0 0/);
  assert.match(styles, /social-news-action--block \{ color:var\(--admin-danger\)/);
  assert.match(styles, /\.social-news-card__footer \.social-news-card__links,.social-news-card__footer \.social-news-card__actions \{[^}]*background:transparent/);
});

test("original photography displays licensed credit and falls back without repeating requests", async () => {
  const [component, styles, item, repository, migration] = await Promise.all([
    read("public/components/noticias-sociais.js"),
    read("public/styles/iniciativas.css"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/PublicSocialNewsItem.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRepository.java"),
    read("backend/src/main/resources/db/manual/20261201_social_news_image_attribution.sql")
  ]);
  assert.match(component, /imageCredit \|\| article\.imageAuthor/);
  assert.match(component, /image\.onerror = null/);
  assert.match(component, /loading = "lazy"/);
  assert.match(component, /noticia-imagem__credito/);
  assert.match(styles, /noticia-imagem figcaption/);
  assert.match(item, /imageAuthor\(\), article\.imageCredit\(\), article\.imageCaption\(\)/);
  assert.match(repository, /status = 'PUBLISHED'.*image_url IS NULL/s);
  assert.match(repository, /SET image_url = \?, image_author = \?, image_credit = \?, image_caption = \?,\s+image_authorization_evidence = \?/);
  assert.match(migration, /ADD COLUMN IF NOT EXISTS image_authorization_evidence/);
});

test("all social causes have lightweight local SVG fallback illustrations", async () => {
  const logic = await importLogic("public/components/noticias-sociais-logic.js");
  const expected = ["alimentacao", "criancas-adolescentes", "idosos", "saude", "educacao", "animais",
    "meio-ambiente", "moradia", "pessoas-com-deficiencia", "mulheres", "cultura-esporte", "emergencias",
    "assistencia-social", "direitos-humanos-cidadania"];
  assert.deepEqual(Object.keys(logic.SOCIAL_NEWS_CAUSE_ILLUSTRATIONS), expected);
  for (const causeId of expected) {
    const asset = await read(`public/assets/social-news-causes/${causeId}.svg`);
    assert.equal(logic.socialNewsFallbackImage(causeId), `../assets/social-news-causes/${causeId}.svg`);
    assert.match(asset, /viewBox="0 0 320 200"/);
    assert.match(asset, /color="#EFBB48"/);
    assert.match(asset, /<rect x="0" y="0" width="320" height="200" fill="#281447"/);
    assert.match(asset, /<circle cx="160" cy="100" r="44" fill="none" stroke="#EFBB48" stroke-width="2\.5"/);
    assert.match(asset, /transform="translate\(136 76\) scale\(2\)" fill="none" stroke="#EFBB48" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/);
    assert.match(asset, /Lucide Icons and Contributors; ISC License/);
    assert.doesNotMatch(asset, /<text\b|(?:href|src)=/i);
  }
  assert.equal(logic.socialNewsFallbackImage("causa-desconhecida"), "../assets/ong-padrao.png");
  assert.equal(logic.socialNewsFallbackAlt("Saúde", "saude"), "Imagem ilustrativa: Saúde");
  assert.match(await read("public/assets/social-news-causes/LICENSE-LUCIDE.txt"), /ISC License/);
  const sheet = await read("docs/maintenance/social-news-causes-contact-sheet.html");
  assert.equal((sheet.match(/<article>/g) || []).length, 14);
  assert.match(sheet, /LICENSE-LUCIDE\.txt/);
  for (const icon of ["utensils", "baby", "heart-handshake", "heart-pulse", "graduation-cap", "paw-print",
    "leaf", "house", "accessibility → person-wheelchair-mobility", "users", "palette", "shield-plus", "hand-heart", "scale"]) {
    assert.ok(sheet.includes(`<p>${icon}</p>`), `contact sheet missing ${icon}`);
  }
  const vectorSheet = await read("docs/maintenance/social-news-causes-contact-sheet.svg");
  assert.equal((vectorSheet.match(/<svg\b/g) || []).length, 15);
  assert.match(vectorSheet, /Lucide icon geometry/);
  assert.match(vectorSheet, /License\./);
});

test("photographic attribution is compact and exposes an accessible dismissible caption popover", async () => {
  const [component, styles] = await Promise.all([
    read("public/components/noticias-sociais.js"),
    read("public/styles/iniciativas.css")
  ]);
  assert.match(component, /noticia-imagem__credito/);
  assert.match(component, /data-photography-popover-trigger/);
  assert.match(component, /aria-haspopup", "dialog"/);
  assert.match(component, /aria-expanded/);
  assert.match(component, /role", "dialog"/);
  assert.match(component, /Legenda original/);
  assert.match(component, /Atribuição fotográfica/);
  assert.match(component, /Fonte original/);
  assert.match(component, /event\.key === "Escape"/);
  assert.match(component, /!openPhotographyPopover\.popover\.contains\(event\.target\)/);
  assert.match(component, /PHOTOGRAPHY_CLOSE_MS = 200/);
  assert.match(component, /PHOTOGRAPHY_HOVER_DELAY_MS = 150/);
  assert.match(component, /setTimeout\(\(\) => finishPhotographyPopoverClose\(state\), reducedMotion\(\) \? 0 : PHOTOGRAPHY_CLOSE_MS\)/);
  assert.match(component, /pendingPhotographyPopover\.mode = "click"/);
  assert.match(component, /document\.addEventListener\("pointerover"/);
  assert.match(component, /document\.addEventListener\("pointerout"/);
  assert.match(component, /prefers-reduced-motion: reduce/);
  assert.match(component, /label\.textContent = "Imagem ilustrativa"/);
  assert.match(component, /figure\.querySelector\("figcaption"\)\?\.remove\(\)/);
  assert.match(styles, /noticia-imagem__popover\[hidden\] \{ display: none; \}/);
  assert.match(styles, /noticia-imagem__popover \{ position: absolute/);
  assert.match(styles, /noticia-imagem__popover \{ position: absolute; z-index: 1;/);
  assert.match(styles, /noticia-imagem img\.noticia-imagem__illustration \{ object-fit: cover; object-position: center;/);
  assert.match(styles, /noticia-imagem__popover \{[^}]*opacity: 0[^}]*transform: translateY\(6px\)[^}]*transition: opacity 200ms ease-in/);
  assert.match(styles, /noticia-imagem__popover\[data-open="true"\][^}]*opacity: 1[^}]*transition: opacity 250ms ease-out/);
  assert.match(styles, /@media \(prefers-reduced-motion: reduce\)[^}]*transition: none/);
  assert.match(styles, /\.noticia-imagem \{ position: relative; overflow: visible; \}/);
  assert.doesNotMatch(styles, /\.noticia-imagem \{ position: relative; z-index: 2/);
  assert.match(styles, /noticia-imagem__detalhes:focus-visible/);
  assert.match(styles, /body\.modo-claro \.noticias-sociais-lista \.noticia-imagem__popover/);
  assert.match(styles, /body\.alto-contraste \.noticias-sociais-lista \.noticia-imagem__popover/);
});

test("public article link uses a steady label and opens a restricted reader with an honest summary fallback", async () => {
  const [component, styles] = await Promise.all([
    read("public/components/noticias-sociais.js"),
    read("public/styles/iniciativas.css")
  ]);
  assert.match(component, /anchor\.textContent = "Leia mais →"/);
  assert.match(component, /anchor\.addEventListener\("click"/);
  assert.match(component, /function isCanonicalAgenciaBrasilArticle/);
  assert.match(component, /function socialNewsTouchProbeMode/);
  assert.match(component, /\["direct", "dialog", "overlay", "locked"\]/);
  assert.match(component, /function openInlineTouchProbe/);
  assert.match(component, /dialog\.dataset\.touchProbe = probeMode/);
  assert.match(component, /const fixedOverlay = probeMode === "overlay" \|\| probeMode === "locked" \|\| \(!probeMode && isTouchReaderDevice\(\)\)/);
  assert.match(component, /const lockBackground = probeMode !== "overlay"/);
  assert.match(component, /bodyStyle\.position = "fixed"/);
  assert.match(component, /dialog\.setAttribute\("aria-modal", String\(lockBackground\)\)/);
  assert.match(component, /url\.hostname === "agenciabrasil\.ebc\.com\.br"/);
  assert.match(component, /frame\.setAttribute\("sandbox", "allow-scripts allow-forms allow-same-origin"\)/);
  assert.match(component, /frame\.setAttribute\("scrolling", "yes"\)/);
  assert.match(component, /Este é um resumo da notícia; o texto completo está no site da fonte\./);
  assert.match(component, /Abrir publicação original/);
  assert.match(component, /Porto Ajuda · Conteúdo externo/);
  assert.match(component, /Carregando publicação\.\.\./);
  assert.match(component, /Expandir leitor/);
  assert.match(component, /Restaurar tamanho/);
  assert.match(component, /Conteúdo fornecido pela fonte original; a disponibilidade depende do site\./);
  assert.match(component, /fa-newspaper/);
  assert.match(component, /fa-lock/);
  assert.match(component, /fa-circle-info/);
  assert.match(component, /loading\.hidden = true/);
  assert.match(component, /event\.preventDefault\(\); closeDialog\(\)/);
  assert.match(component, /bodyStyle\.position = "fixed"/);
  assert.match(component, /bodyStyle\.overflow = "hidden"/);
  assert.match(component, /bodyStyle\.overscrollBehavior = "none"/);
  assert.match(component, /rootStyle\.overflow = "hidden"/);
  assert.match(component, /restoreProperties\(bodyStyle, previousBodyStyle\)/);
  assert.match(component, /restoreProperties\(rootStyle, previousRootStyle\)/);
  assert.match(component, /window\.scrollTo\(lockedScroll\.x, lockedScroll\.y\)/);
  assert.match(component, /trigger\.focus\(\{ preventScroll: true \}\)/);
  assert.match(component, /removeEventListener\("keydown", handleReaderKeydown, true\)/);
  assert.match(component, /content\.querySelector\("iframe"\)\?\.remove\(\)/);
  assert.match(styles, /\.noticias-sociais-lista \.noticia-original-link:hover[^}]*color: var\(--gold-dark\)[^}]*transform: none/);
  assert.match(styles, /\.noticia-original-link \{[^}]*white-space: nowrap[^}]*transition: color 200ms ease/);
  assert.match(styles, /\.noticia-leitor \{[^}]*width: 92vw[^}]*height: 90dvh[^}]*border-radius: 16px/);
  assert.match(styles, /\.noticia-leitor::backdrop[^}]*backdrop-filter: blur\(6px\)/);
  assert.match(styles, /\.noticia-leitor__loading \{[^}]*pointer-events: none[^}]*touch-action: none/);
  assert.match(styles, /\.noticia-leitor__frame \{[^}]*pointer-events: auto[^}]*touch-action: auto/);
  assert.match(styles, /\.noticia-leitor--fixed \{[^}]*position: fixed[^}]*inset: 0[^}]*display: flex[^}]*width: 100%[^}]*height: 100dvh[^}]*flex-direction: column/);
  assert.match(styles, /\.noticia-leitor--fixed\.is-opening \{ animation: noticia-reader-mobile-open 250ms ease-out both/);
  assert.match(styles, /\.noticia-leitor--fixed\.is-closing \{ animation: noticia-reader-mobile-close 200ms ease-in both/);
  assert.match(styles, /\.noticia-leitor--fixed\[data-touch-probe="overlay"\] \{[^}]*pointer-events: none/);
  assert.match(styles, /\.noticia-leitor--fixed\[data-touch-probe="overlay"\] \.noticia-leitor__card \{ pointer-events: auto; \}/);
  assert.match(styles, /\.noticia-leitor\.is-expanded \{ width: 96vw; height: 96dvh/);
  assert.match(styles, /@media \(max-width: 600px\)[^}]*\.noticia-leitor, \.noticia-leitor\.is-expanded \{ width: 100vw; height: 100dvh/);
  assert.match(styles, /@media \(prefers-reduced-motion: reduce\)[^}]*\.noticia-leitor/);
});

test("administrative social-news footer uses compact two-group layout and sidebar gap is targeted", async () => {
  const styles = await read("public/styles/admin.css");
  assert.match(styles, /\.admin-nav \{ display: grid; gap: 7px; margin-top: 28px; \}/);
  assert.match(styles, /social-news-card__footer \{ display:flex;[^}]*justify-content:space-between/);
  assert.match(styles, /@media \(max-width:700px\)[\s\S]*?\.social-news-card__links,.social-news-card__actions \{ flex:1 1 100%; \}/);
});

test("social scheduler uses the configured cron in Sao Paulo time and stays opt-in", async () => {
  const [properties, worker, service] = await Promise.all([
    read("backend/src/main/resources/application.properties"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRefreshWorker.java"),
    read("backend/src/main/java/com/portoajuda/aplicacao_osc/socialnews/SocialNewsRefreshService.java")
  ]);
  assert.match(properties, /app\.social-news\.worker\.enabled=\$\{SOCIAL_NEWS_WORKER_ENABLED:false\}/);
  assert.match(properties, /app\.social-news\.refresh-cron=\$\{SOCIAL_NEWS_REFRESH_CRON:0 0 6,18 \* \* \*\}/);
  assert.match(worker, /@ConditionalOnProperty\(prefix = "app\.social-news\.worker", name = "enabled", havingValue = "true"\)/);
  assert.match(worker, /@Scheduled\(cron = "\$\{app\.social-news\.refresh-cron:[^}]+\}", zone = "America\/Sao_Paulo"\)/);
  assert.match(service, /CronExpression\.isValidExpression\(refreshCron\)/);
  assert.match(service, /public static final ZoneId SCHEDULE_ZONE = ZoneId\.of\("America\/Sao_Paulo"\)/);
});
