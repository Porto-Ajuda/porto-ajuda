import { AdminRequestError, fetchAdminModuleRequest } from "./admin-rbac.js";

const TEXT = Object.freeze({
  session: "Sua sess\u00e3o administrativa expirou.",
  forbidden: "Seu perfil n\u00e3o tem permiss\u00e3o para esta opera\u00e7\u00e3o.",
  unavailable: "Curadoria temporariamente indispon\u00edvel nesta inst\u00e2ncia.",
  generic: "N\u00e3o foi poss\u00edvel consultar not\u00edcias sociais.",
  loading: "Carregando not\u00edcias...",
  empty: "Nenhuma not\u00edcia encontrada para estes filtros."
});

const DISABLED_SOURCE_COPY = Object.freeze({
  "g1-nacional": "Feed oficial nacional e permiss\u00e3o de reutiliza\u00e7\u00e3o n\u00e3o confirmados.",
  "g1-santos": "Feed oficial da edi\u00e7\u00e3o regional e permiss\u00e3o de reutiliza\u00e7\u00e3o n\u00e3o confirmados.",
  "a-tribuna": "Os termos exigem autoriza\u00e7\u00e3o expressa para reproduzir conte\u00fado.",
  uol: "Os termos vedam coleta automatizada e exigem autoriza\u00e7\u00e3o escrita para redistribui\u00e7\u00e3o.",
  "cnn-brasil": "A reprodu\u00e7\u00e3o depende de autoriza\u00e7\u00e3o expressa pr\u00e9via.",
  r7: "A coleta automatizada e a reutiliza\u00e7\u00e3o dependem de consentimento escrito pr\u00e9vio.",
  "bbc-brasil": "A licen\u00e7a de distribui\u00e7\u00e3o para uso institucional n\u00e3o foi confirmada.",
  folha: "A reutiliza\u00e7\u00e3o depende de autoriza\u00e7\u00e3o escrita; RSS n\u00e3o verificado.",
  estadao: "N\u00e3o h\u00e1 licen\u00e7a de distribui\u00e7\u00e3o confirmada para esta finalidade."
});

const REJECTION_COPY = Object.freeze({
  RSS_SOURCES_UNAVAILABLE: "Nenhum feed autorizado respondeu com conte\u00fado v\u00e1lido",
  FEED_HTTP_STATUS: "A fonte retornou erro HTTP", FEED_FETCH_FAILED: "N\u00e3o foi poss\u00edvel consultar o feed",
  FEED_REDIRECT_REJECTED: "Redirecionamento recusado pela pol\u00edtica de seguran\u00e7a",
  FEED_CONTENT_TYPE: "A resposta n\u00e3o era RSS ou Atom", EXECUTION_BUDGET_EXCEEDED: "Tempo m\u00e1ximo atingido",
  EXECUTION_INTERRUPTED: "Execu\u00e7\u00e3o interrompida", DUPLICATE_CANONICAL_URL: "URL j\u00e1 presente no hist\u00f3rico",
  DUPLICATE_STORY: "Not\u00edcia duplicada por conte\u00fado", DUPLICATE_FEED_ENTRY: "Item repetido entre feeds",
  DUPLICATE_OR_ADMIN_BLOCKED: "Duplicata ou artigo bloqueado pela administra\u00e7\u00e3o",
  EXECUTION_LEASE_EXPIRED: "A concess\u00e3o de execu\u00e7\u00e3o expirou sem finaliza\u00e7\u00e3o",
  ARTICLE_EXPIRED: "Publica\u00e7\u00e3o fora da janela de descoberta", PUBLICATION_DATE_UNVERIFIED: "Data n\u00e3o confirmada",
  GEOGRAPHY_NOT_CONFIRMED: "Abrang\u00eancia geogr\u00e1fica n\u00e3o confirmada",
  SOCIAL_RELEVANCE_NOT_CONFIRMED: "Relev\u00e2ncia social insuficiente", SOURCE_REUSE_NOT_AUTHORIZED: "Reutiliza\u00e7\u00e3o da fonte n\u00e3o autorizada"
});

export function initializeAdminSocialNews({ apiUrl, authorization, onUnauthorized }) {
  const byId = id => document.getElementById(id);
  const status = byId("status-noticias-sociais-admin");
  const listStatus = byId("status-lista-noticias-sociais-admin");
  const historyStatus = byId("status-historico-noticias-social-admin");
  const sourceList = byId("social-news-source-list");
  const disabledSourceList = byId("social-news-disabled-list");
  const disabledSourceHeading = byId("social-news-disabled-heading");
  const progressBox = byId("social-news-live-progress");
  const progressStage = byId("social-news-progress-stage");
  const progressElapsed = byId("social-news-progress-elapsed");
  const progressMeter = byId("social-news-progress-meter");
  const progressSummary = byId("social-news-progress-summary");
  const completionSummary = byId("social-news-completion-summary");
  const sourceLimits = byId("social-news-source-limits");
  const runs = byId("execucoes-noticias-sociais-admin");
  const feedback = byId("feedback-refresh-noticias-admin");
  const referenceFeedback = byId("feedback-referencia-social-admin");
  const list = byId("lista-noticias-sociais-admin");
  const filter = byId("filtro-noticias-sociais-admin");
  const search = byId("busca-noticias-sociais-admin");
  const previous = byId("noticias-sociais-anterior");
  const next = byId("noticias-sociais-proxima");
  const pagination = byId("paginacao-noticias-sociais-admin");
  const pageLabel = byId("noticias-sociais-pagina");
  const referenceForm = byId("form-referencia-social-admin");
  const referenceSource = byId("referencia-fonte-admin");
  const createReferenceButton = byId("criar-referencia-social-admin");
  const refreshForm = byId("formulario-coleta-social-admin");
  const refreshButton = byId("solicitar-refresh-noticias-admin");
  const openRefreshButton = byId("abrir-coleta-social-admin");
  const openReferenceButton = byId("abrir-referencia-social-admin");
  const refreshDialog = byId("dialogo-coleta-social-admin");
  const referenceDialog = byId("dialogo-referencia-social-admin");
  const tabs = [...document.querySelectorAll("[data-social-tab]")];
  const panels = [...document.querySelectorAll("[data-social-panel]")];
  let page = 0;
  let mutationBusy = false;
  let active = false;
  let articleController = null;
  let requestSequence = 0;
  let searchTimer = null;
  let collectionPending = false;
  let currentStatus = null;
  let modalTrigger = null;
  let pollTimer = null;
  let pollController = null;
  let polling = false;
  let awaitingRun = false;
  let pollStartedAt = 0;
  let pollDelay = 2000;

  openRefreshButton.hidden = !authorization.hasPermission("SOCIAL_NEWS_REFRESH");
  openReferenceButton.hidden = !authorization.hasPermission("SOCIAL_NEWS_CURATE");
  refreshButton.hidden = !authorization.hasPermission("SOCIAL_NEWS_REFRESH");
  createReferenceButton.hidden = !authorization.hasPermission("SOCIAL_NEWS_CURATE");

  const requestMessage = error => {
    if (error instanceof AdminRequestError && error.kind === "unauthorized") {
      onUnauthorized?.();
      return TEXT.session;
    }
    if (error instanceof AdminRequestError && error.kind === "forbidden") return TEXT.forbidden;
    if (error instanceof AdminRequestError && error.kind === "unavailable") return TEXT.unavailable;
    if (error instanceof AdminRequestError && error.status === 429) return "J\u00e1 existe uma coleta na fila ou o limite di\u00e1rio foi atingido.";
    if (error instanceof AdminRequestError && error.status === 400) return "Revise os campos e tente novamente.";
    return TEXT.generic;
  };

  const api = (path, options = {}, signal) => fetchAdminModuleRequest(apiUrl, path, options, fetch, signal);
  const safeDate = value => {
    const date = value ? new Date(value) : null;
    return date && Number.isFinite(date.valueOf())
      ? new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short", timeZone: "America/Sao_Paulo" }).format(date)
      : "N\u00e3o informado";
  };
  const setText = (id, value) => { const element = byId(id); if (element) element.textContent = value; };
  const portuguese = value => String(value || "").replaceAll("\u00c3\u00a3", "\u00e3").replaceAll("\u00c3\u00a1", "\u00e1")
    .replaceAll("\u00c3\u00a9", "\u00e9").replaceAll("\u00c3\u00aa", "\u00ea").replaceAll("\u00c3\u00ad", "\u00ed")
    .replaceAll("\u00c3\u00b3", "\u00f3").replaceAll("\u00c3\u00b4", "\u00f4").replaceAll("\u00c3\u00ba", "\u00fa")
    .replaceAll("\u00c3\u00a7", "\u00e7").replaceAll("\u00c3\u0081", "\u00c1").replaceAll("\u00c3\u0089", "\u00c9")
    .replaceAll("\u00c3\u008d", "\u00cd").replaceAll("\u00c3\u0093", "\u00d3").replaceAll("\u00c3\u009a", "\u00da")
    .replaceAll("\u00c3\u0087", "\u00c7").replaceAll("\u00c2\u00b7", "\u00b7");
  const reasonLabel = code => REJECTION_COPY[code] || `Outro motivo: ${code.toLowerCase().replaceAll("_", " ")}`;

  function setRefreshFeedback(message, kind = "") {
    feedback.textContent = message || "";
    feedback.hidden = !message;
    feedback.dataset.kind = message ? kind : "";
  }

  function updateRefreshAction() {
    const authorized = authorization.hasPermission("SOCIAL_NEWS_REFRESH");
    const sourceReady = currentStatus?.sourceReady === true;
    const validReason = refreshForm.checkValidity();
    refreshButton.hidden = !authorized;
    refreshButton.disabled = !authorized || !sourceReady || collectionPending || !validReason;
    if (!refreshDialog.open) return;
    if (!authorized) setRefreshFeedback("Seu perfil n\u00e3o possui a permiss\u00e3o SOCIAL_NEWS_REFRESH.", "availability");
    else if (!sourceReady) setRefreshFeedback("A coleta est\u00e1 indispon\u00edvel porque n\u00e3o h\u00e1 uma fonte autorizada pronta.", "availability");
    else if (collectionPending && (!feedback.textContent || feedback.dataset.kind === "validation")) setRefreshFeedback("J\u00e1 existe uma coleta solicitada ou em execu\u00e7\u00e3o.", "queued");
    else if (!validReason && ["", "validation"].includes(feedback.dataset.kind)) setRefreshFeedback("Informe uma justificativa com pelo menos oito caracteres.", "validation");
    else if (validReason && ["validation", "availability"].includes(feedback.dataset.kind)) setRefreshFeedback("");
  }

  function activateTab(name, focus = false) {
    tabs.forEach(tab => {
      const selected = tab.dataset.socialTab === name;
      tab.setAttribute("aria-selected", String(selected));
      tab.tabIndex = selected ? 0 : -1;
    });
    panels.forEach(panel => { panel.hidden = panel.dataset.socialPanel !== name; });
    const activeTab = tabs.find(tab => tab.dataset.socialTab === name);
    if (focus) activeTab?.focus();
    if (name === "articles") void loadArticles(0);
    if (name === "history") void loadHistory();
  }

  function openDialog(dialog, trigger, firstControl) {
    if (mutationBusy || dialog.open) return;
    modalTrigger = trigger;
    dialog.showModal();
    firstControl?.focus();
    if (dialog === refreshDialog) updateRefreshAction();
  }

  function closeDialog(dialog) {
    if (dialog.open) dialog.close();
  }

  function statusLabel(value) {
    if (value?.lastErrorCode === "EXECUTION_BUDGET_EXCEEDED") return "Tempo limite atingido";
    if (value?.lastErrorCode === "EXECUTION_LEASE_EXPIRED") return "Execu\u00e7\u00e3o interrompida";
    const labels = {
      IDLE: "Ociosa", RUNNING: "Em execu\u00e7\u00e3o", SUCCEEDED: "Conclu\u00edda",
      PARTIAL: "Conclu\u00edda com fontes indispon\u00edveis", FAILED: "Falhou",
      QUEUED: "Na fila", FEATURE_DISABLED: "Desabilitada", INTERRUPTED: "Execu\u00e7\u00e3o interrompida"
    };
    if (value?.refreshRunning) return "Em execu\u00e7\u00e3o";
    return labels[value?.lastAttemptStatus] || "Sem execu\u00e7\u00e3o registrada";
  }

  function renderProgress(refresh) {
    const value = refresh?.progress;
    const running = refresh?.refreshRunning === true;
    progressBox.hidden = !running || !value;
    if (!running || !value) return;
    const stageLabels = {
      CONSULTING_SOURCES: "Consultando fontes", IDENTIFYING_NEWS: "Identificando not\u00edcias",
      CLASSIFYING_RELEVANCE: "Classificando relev\u00e2ncia social", DEDUPLICATING: "Eliminando duplicidades",
      VERIFYING_PUBLICATIONS: "Validando publica\u00e7\u00f5es originais", VERIFYING_IMAGES: "Verificando imagens",
      PUBLISHING: "Publicando not\u00edcias", FINALIZING: "Finalizando coleta"
    };
    progressStage.textContent = stageLabels[value.stage] || "Coleta em andamento";
    const elapsed = Math.max(0, Number(value.elapsedSeconds) || 0);
    const maximum = Math.max(1, Number(value.maxExecutionSeconds) || 240);
    progressElapsed.textContent = `${safeDate(value.startedAt)} \u00b7 ${elapsed}s de ${maximum}s`;
    const feeds = Math.max(0, Number(value.configuredFeeds) || 0);
    const processed = Math.max(0, Number(value.feedsProcessed) || 0);
    progressMeter.max = Math.max(1, feeds);
    progressMeter.value = Math.min(processed, progressMeter.max);
    progressSummary.textContent = `${processed}/${feeds} feeds processados · ${Number(value.feedsSucceeded) || 0} acessados · ${Number(value.feedsFailed) || 0} falhas · ${Number(value.feedItemsDiscovered) || 0} itens encontrados · ${Number(value.candidatesAnalyzed) || 0} analisados · ${Number(value.previouslyPublishedRejected) || 0} j\u00e1 publicados · ${Number(value.crossPublisherDuplicates) || 0} duplicadas entre fontes · ${Number(value.eligibleArticles) || 0} eleg\u00edveis · ${Number(value.imagesVerified) || 0} imagens verificadas · ${Number(value.newlyPublishedArticles) || 0} publicadas nesta execu\u00e7\u00e3o.`;
  }

  function renderOverview(value) {
    currentStatus = value;
    const refresh = value.refresh || {};
    collectionPending = refresh.refreshRunning === true || awaitingRun;
    renderProgress(refresh);
    const terminal = ["SUCCEEDED", "PARTIAL", "FAILED", "INTERRUPTED"].includes(refresh.lastAttemptStatus);
    completionSummary.hidden = !terminal || !refresh.lastAttemptAt;
    if (!completionSummary.hidden) {
      const result = refresh.lastErrorCode === "EXECUTION_BUDGET_EXCEEDED" ? "Tempo limite atingido"
        : refresh.lastAttemptStatus === "SUCCEEDED" && !refresh.lastAccepted ? "Coleta concluída; nenhuma notícia inédita encontrada"
          : refresh.lastAttemptStatus === "SUCCEEDED" ? "Coleta concluída"
            : refresh.lastAttemptStatus === "PARTIAL" ? "Coleta concluída parcialmente"
              : refresh.lastAttemptStatus === "INTERRUPTED" ? "Execução interrompida" : "Falha na coleta";
      const progress = refresh.progress;
      completionSummary.textContent = !progress
        ? `${result}. Os contadores detalhados não foram registrados para esta execução histórica.`
        : `${result}. Duração: ${Number(progress.elapsedSeconds) || 0}s. Fontes: ${Number(progress.feedsSucceeded) || 0} acessadas, ${Number(progress.feedsFailed) || 0} com falha, ${Number(progress.feedsPending) || 0} pendentes. Itens de feed: ${Number(progress.feedItemsDiscovered) || 0}; candidatas analisadas: ${Number(progress.candidatesAnalyzed) || 0}; ${Number(refresh.lastDuplicateCount) || 0} duplicadas; ${Number(refresh.lastRejectedCount) || 0} rejeitadas; ${Number(progress.eligibleArticles) || 0} elegíveis; ${Number(refresh.lastAccepted) || 0} novas publicadas. Imagens: ${Number(progress.imagesVerified) || 0} verificadas e ${Number(progress.imageFallbacks) || 0} com ilustração de fallback.`;
    }
    setText("social-news-published-count", Number.isSafeInteger(value.publishedArticles) ? String(value.publishedArticles) : "—");
    setText("social-news-last-success", refresh.lastSuccessAt ? safeDate(refresh.lastSuccessAt) : "Ainda n\u00e3o executada");
    setText("social-news-current-status", statusLabel(refresh));
    setText("social-news-scheduler-status", value.schedulerEnabled ? "Ativo" : "Desativado");
    setText("social-news-scheduler-next", value.schedulerEnabled && value.nextScheduledExecution
      ? `Pr\u00f3xima execu\u00e7\u00e3o: ${safeDate(value.nextScheduledExecution)}`
      : value.schedulerEnabled ? "Pr\u00f3xima execu\u00e7\u00e3o n\u00e3o informada" : "A coleta manual continua dispon\u00edvel.");
    const config = [
      `Fontes autorizadas: ${value.sourceReady ? "dispon\u00edveis" : "indispon\u00edveis"}.`,
      `Feeds configurados: ${Number(value.configuredFeeds) || 0}; ${refresh.progress ? `na \u00faltima execu\u00e7\u00e3o: ${Number(refresh.progress.feedsProcessed) || 0} processados, ${Number(refresh.progress.feedsSucceeded) || 0} acessados e ${Number(refresh.progress.feedsFailed) || 0} com falha.` : "m\u00e9tricas detalhadas ainda n\u00e3o dispon\u00edveis para a execu\u00e7\u00e3o atual."}`,
      refresh.progress ? `Candidatas: ${Number(refresh.lastDiscovered) || 0}; aceitas: ${Number(refresh.lastAccepted) || 0}.`
        : "Contagens desta execu\u00e7\u00e3o ainda n\u00e3o dispon\u00edveis."
    ];
    if (refresh.lastErrorCode) config.push(`Motivo da \u00faltima execu\u00e7\u00e3o: ${reasonLabel(refresh.lastErrorCode)}.`);
    const canRefresh = authorization.hasPermission("SOCIAL_NEWS_REFRESH");
    if (!canRefresh) config.push("Coleta manual indispon\u00edvel para este perfil: requer SOCIAL_NEWS_REFRESH.");
    else if (collectionPending) config.push("Uma coleta manual j\u00e1 foi solicitada ou est\u00e1 em execu\u00e7\u00e3o.");
    status.textContent = config.join(" ");
    openRefreshButton.disabled = !canRefresh || value.sourceReady !== true || collectionPending;
    openRefreshButton.title = !canRefresh ? "Seu perfil n\u00e3o possui SOCIAL_NEWS_REFRESH."
      : value.sourceReady !== true ? "Nenhuma fonte autorizada pronta para coleta."
        : collectionPending ? "J\u00e1 existe uma coleta solicitada ou em execu\u00e7\u00e3o." : "";
    openRefreshButton.hidden = !canRefresh;
    openReferenceButton.hidden = !authorization.hasPermission("SOCIAL_NEWS_CURATE");
    updateRefreshAction();
  }

  function renderSourceMonitor(value, refresh) {
    if (!sourceList || !sourceLimits) return;
    sourceList.replaceChildren();
    disabledSourceList?.replaceChildren();
    const publishers = Array.isArray(value.publishers) ? value.publishers : [];
    const active = publishers.filter(item => item.active);
    const enabled = publishers.filter(item => item.publisher?.enabled);
    const feedCount = active.reduce((count, item) => count + (Number(item.configuredFeedCount) || 0), 0);
    const progress = refresh?.rejectionCounts || {};
    const successfulFeeds = Number(progress.PROGRESS__FEEDS_SUCCEEDED) || 0;
    const failedFeeds = Number(progress.PROGRESS__FEEDS_FAILED) || 0;
    sourceLimits.textContent = `${active.length} de ${enabled.length} fontes aprovadas configuradas (${feedCount} feeds); ${publishers.length - enabled.length} fontes desativadas. `
      + `Na última coleta: ${successfulFeeds} feeds acessados com sucesso e ${failedFeeds} falhas. `
      + `Limites efetivos: até ${value.maxNewArticles} novas notícias, ${value.maxCandidates} candidatas analisadas, `
      + `${value.maxAgeDays} dias de idade e ${value.maxExecutionSeconds}s por execução. `
      + `Agenda ${value.refreshCron} (${value.timezone}); ${value.schedulerEnabled ? "ativa" : "desativada"}.`
      + (value.rejectedConfigurationFeeds ? ` ${value.rejectedConfigurationFeeds} feed(s) de configuração foram recusados por não constarem do registro autorizado.` : "")
      + (value.reuseNotConfirmedFeeds ? ` ${value.reuseNotConfirmedFeeds} feed(s) aguardam confirmação de reutilização não comercial.` : "");
    sourceLimits.textContent = portuguese(sourceLimits.textContent);
    if (!Object.hasOwn(progress, "PROGRESS__FEEDS_CONFIGURED")) {
      sourceLimits.textContent = sourceLimits.textContent.replace(/Na .+?\. /,
        "M\u00e9tricas por feed n\u00e3o registradas na execu\u00e7\u00e3o anterior. ");
    }
    const metrics = refresh?.rejectionCounts || {};
    for (const item of publishers) {
      const publisher = item.publisher || {};
      const line = document.createElement("li");
      line.className = publisher.enabled ? "is-active" : "is-disabled";
      const name = createText("strong", "", portuguese(publisher.displayName || publisher.id || "Fonte"));
      const status = item.active ? `Ativa · ${item.configuredFeedCount} feed(s) configurado(s)`
        : publisher.enabled ? "Aprovada, ainda não configurada" : `Desativada · ${publisher.disabledReason || "aguardando revisão"}`;
      const statsPrefix = `METRIC__${String(publisher.id || "").toUpperCase().replaceAll("-", "_")}__`;
      const stat = suffix => Number(metrics[statsPrefix + suffix]) || 0;
      const activity = item.active
        ? Object.hasOwn(progress, "PROGRESS__FEEDS_CONFIGURED")
          ? `${Number(item.configuredFeedCount) || 0} feeds configurados · ${stat("FEEDS_SUCCESS")} acessados · ${stat("FEEDS_FAILED")} falhas · ${stat("FEED_ITEMS")} itens · ${stat("ARTICLES_ACCEPTED")} aceitas.`
          : "Contadores detalhados não registrados para esta execução histórica."
        : publisher.disabledReason || publisher.articleReusePolicy || "Sem coleta automática.";
      line.append(name, createText("span", "", portuguese(status)),
        createText("small", "", DISABLED_SOURCE_COPY[publisher.id] || portuguese(activity)));
      (publisher.enabled ? sourceList : disabledSourceList)?.append(line);
    }
    if (disabledSourceHeading) disabledSourceHeading.textContent = `Fontes desativadas (${publishers.length - enabled.length})`;
  }

  async function loadOverview() {
    const canRefresh = authorization.hasPermission("SOCIAL_NEWS_REFRESH");
    openRefreshButton.hidden = !canRefresh;
    openRefreshButton.disabled = true;
    openRefreshButton.title = canRefresh ? "Consultando disponibilidade da fonte..." : "";
    refreshButton.hidden = !canRefresh;
    refreshButton.disabled = true;
    status.textContent = "Atualizando informa\u00e7\u00f5es...";
    try {
      const value = await api("/admin/social-news/status");
      renderOverview(value);
      if (value.refresh?.refreshRunning) startPolling(Date.parse(value.refresh.lastAttemptAt || "") || Date.now());
      try {
        const sourceData = await api("/admin/social-news/publishers");
        renderSourceMonitor(sourceData, value.refresh);
      } catch (error) {
        if (sourceLimits) sourceLimits.textContent = requestMessage(error);
        sourceList?.replaceChildren();
      }
    } catch (error) {
      const message = requestMessage(error);
      status.textContent = message;
      if (canRefresh) openRefreshButton.title = message;
    }
  }

  function createText(tag, className, value) {
    const element = document.createElement(tag);
    if (className) element.className = className;
    element.textContent = value == null ? "" : String(value);
    return element;
  }

  function safeLink(value) {
    try { const url = new URL(value); return url.protocol === "https:" ? url.href : null; }
    catch { return null; }
  }

  let nextDialogId = 0;

  function makeSocialDialog({ title, description, trigger, content, confirmButton = null, onConfirm = null }) {
    const id = `social-news-dialog-${++nextDialogId}`;
    const dialog = createText("dialog", "admin-dialog social-news-dialog", "");
    dialog.setAttribute("aria-labelledby", `${id}-title`);
    dialog.setAttribute("aria-describedby", `${id}-description`);
    const form = createText("form", "admin-dialog__card social-news-dialog__card", "");
    const eyebrow = createText("p", "eyebrow", "CURADORIA EDITORIAL");
    const heading = createText("h2", "", title); heading.id = `${id}-title`;
    const intro = createText("p", "admin-dialog__description", description); intro.id = `${id}-description`;
    const message = createText("p", "admin-inline-status", "");
    message.setAttribute("role", "status"); message.setAttribute("aria-live", "polite"); message.hidden = true;
    const footer = createText("div", "admin-dialog__actions", "");
    const cancel = createText("button", "admin-secondary-button", "Cancelar"); cancel.type = "button";
    cancel.addEventListener("click", () => dialog.close()); footer.append(cancel);
    if (confirmButton) footer.append(confirmButton);
    form.append(eyebrow, heading, intro, content, message, footer); dialog.append(form); document.body.append(dialog);
    dialog.addEventListener("close", () => { dialog.remove(); if (trigger?.isConnected) trigger.focus(); }, { once: true });
    if (onConfirm) form.addEventListener("submit", onConfirm);
    dialog.showModal();
    return { dialog, form, message };
  }

  function appendDetailRow(list, label, value, isLink = false) {
    if (value == null || value === "") return false;
    const term = createText("dt", "", label);
    const definition = document.createElement("dd");
    if (isLink) {
      const href = safeLink(value); if (!href) return false;
      const anchor = createText("a", "", href); anchor.href = href; anchor.target = "_blank"; anchor.rel = "noopener noreferrer";
      definition.append(anchor);
    } else definition.textContent = String(value);
    list.append(term, definition); return true;
  }

  function openArticleDetails(article, trigger) {
    const content = createText("div", "social-news-detail-content", "");
    content.append(createText("h3", "social-news-detail-title", article.headline));
    const details = createText("dl", "social-news-details-list", "");
    const scopes = { REGIONAL: "Regional - Baixada Santista", STATE: "Estadual", NATIONAL: "Nacional" };
    const sourceClasses = { OFFICIAL_INSTITUTIONAL: "Institucional oficial", LICENSED_JOURNALISTIC: "Jornal\u00edstica autorizada", MANUAL_EDITORIAL: "Refer\u00eancia editorial manual" };
    const publicationModes = { REFERENCE_ONLY: "Somente refer\u00eancia", LICENSED_REPRODUCTION: "Reprodu\u00e7\u00e3o autorizada" };
    const submissionMethods = { MANUAL_EDITORIAL: "Cadastro editorial manual", RSS_ATOM: "Feed RSS/Atom" };
    const locality = [article.municipality, article.stateCode].filter(Boolean).join(" / ");
    let rows = 0;
    rows += Number(appendDetailRow(details, "Justificativa da classifica\u00e7\u00e3o", article.classificationJustification));
    rows += Number(appendDetailRow(details, "Relev\u00e2ncia social", article.socialRelevanceScore == null ? null : `${article.socialRelevanceScore}/50`));
    rows += Number(appendDetailRow(details, "Relev\u00e2ncia geral", article.relevanceScore == null ? null : `${article.relevanceScore}/100`));
    rows += Number(appendDetailRow(details, "Classifica\u00e7\u00e3o geogr\u00e1fica", scopes[article.geographicScope] || article.geographicScope));
    rows += Number(appendDetailRow(details, "Localiza\u00e7\u00e3o", locality || null));
    rows += Number(appendDetailRow(details, "Evid\u00eancia geogr\u00e1fica", article.geographicEvidence));
    rows += Number(appendDetailRow(details, "Fonte", article.sourceName));
    rows += Number(appendDetailRow(details, "Classe da fonte", sourceClasses[article.sourceClass] || article.sourceClass));
    rows += Number(appendDetailRow(details, "Modo de publica\u00e7\u00e3o", publicationModes[article.publicationMode] || article.publicationMode));
    rows += Number(appendDetailRow(details, "M\u00e9todo de cadastro", submissionMethods[article.submissionMethod] || article.submissionMethod));
    rows += Number(appendDetailRow(details, "Causa social", article.causeId));
    rows += Number(appendDetailRow(details, "Publicado em", article.publishedAt ? safeDate(article.publishedAt) : null));
    rows += Number(appendDetailRow(details, "Verificado em", article.verifiedAt ? safeDate(article.verifiedAt) : null));
    rows += Number(appendDetailRow(details, "Expira em", article.expiresAt ? safeDate(article.expiresAt) : null));
    rows += Number(appendDetailRow(details, "Status editorial", article.status));
    rows += Number(appendDetailRow(details, "Motivo de modera\u00e7\u00e3o", article.moderationReason));
    rows += Number(appendDetailRow(details, "URL da imagem autorizada", article.imageUrl, true));
    rows += Number(appendDetailRow(details, "Autoria da imagem", article.imageAuthor));
    rows += Number(appendDetailRow(details, "Cr\u00e9dito fotogr\u00e1fico", article.imageCredit));
    rows += Number(appendDetailRow(details, "Legenda original da imagem", article.imageCaption));
    rows += Number(appendDetailRow(details, "Evid\u00eancia de autoriza\u00e7\u00e3o da imagem", article.imageAuthorizationEvidence));
    rows += Number(appendDetailRow(details, "URL original", article.canonicalUrl, true));
    if (rows) content.append(details);
    else content.append(createText("p", "admin-inline-status", "Esta not\u00edcia n\u00e3o possui outros metadados editoriais dispon\u00edveis."));
    const close = createText("button", "admin-primary-button", "Fechar"); close.type = "button";
    const modal = makeSocialDialog({ title: "Detalhes da not\u00edcia", description: "Informa\u00e7\u00f5es editoriais e t\u00e9cnicas dispon\u00edveis para este artigo.", trigger, content, confirmButton: close });
    close.addEventListener("click", () => modal.dialog.close());
  }

  async function moderate(article, action, trigger) {
    if (mutationBusy) return;
    const actionText = action === "hide" ? "Ocultar not\u00edcia" : action === "block" ? "Bloquear republica\u00e7\u00e3o" : "Restaurar not\u00edcia";
    const explanation = action === "hide"
      ? "A not\u00edcia sair\u00e1 do feed p\u00fablico e permanecer\u00e1 no hist\u00f3rico administrativo. Ela poder\u00e1 ser restaurada depois."
      : action === "block"
        ? "A not\u00edcia ser\u00e1 bloqueada contra republica\u00e7\u00e3o autom\u00e1tica e permanecer\u00e1 no hist\u00f3rico administrativo."
        : "A not\u00edcia voltar\u00e1 ao estado publicado. Confirme que sua autoriza\u00e7\u00e3o editorial continua v\u00e1lida.";
    const field = createText("div", "admin-dialog__field", "");
    const reason = document.createElement("textarea"); reason.maxLength = 2000; reason.required = true; reason.rows = 4;
    reason.placeholder = "Informe o motivo desta altera\u00e7\u00e3o editorial.";
    const label = createText("label", "", "Justificativa obrigat\u00f3ria"); label.htmlFor = `reason-${action}-${article.id}`; reason.id = label.htmlFor;
    field.append(label, reason);
    const confirm = createText("button", "admin-primary-button", actionText); confirm.type = "submit";
    const modal = makeSocialDialog({
      title: actionText, description: `${explanation} Artigo: ${article.headline}`, trigger, content: field, confirmButton: confirm,
      onConfirm: async event => {
        event.preventDefault();
        if (mutationBusy || !modal.form.reportValidity()) return;
        mutationBusy = true; confirm.disabled = true; modal.message.hidden = false; modal.message.textContent = `${actionText}...`;
        try {
          await api(`/admin/social-news/articles/${encodeURIComponent(article.id)}/${action}`, {
            method: "PATCH", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ reason: reason.value.trim() })
          });
          listStatus.textContent = action === "hide" ? "Not\u00edcia ocultada do feed p\u00fablico."
            : action === "block" ? "Artigo bloqueado contra republica\u00e7\u00e3o autom\u00e1tica." : "Not\u00edcia restaurada ao feed p\u00fablico.";
          modal.dialog.close(); await loadArticles(page);
        } catch (error) { modal.message.hidden = false; modal.message.textContent = requestMessage(error); confirm.disabled = false; }
        finally { mutationBusy = false; }
      }
    });
    reason.focus();
  }

  function renderArticle(article) {
    const card = createText("article", "admin-report-card social-news-admin-card", "");
    const geographic = article.geographicScope === "NATIONAL" ? "Brasil"
      : article.geographicScope === "STATE" ? `Estado${article.stateCode ? ` ${article.stateCode}` : " brasileiro"}${article.municipality ? ` - ${article.municipality}` : ""}`
        : `Baixada Santista${article.municipality ? ` - ${article.municipality}` : ""}`;
    const causeLabels = {
      alimentacao: "Combate \u00e0 fome", "criancas-adolescentes": "Crian\u00e7as e adolescentes",
      idosos: "Pessoas idosas", saude: "Sa\u00fade", educacao: "Educa\u00e7\u00e3o", animais: "Prote\u00e7\u00e3o animal",
      "meio-ambiente": "Meio ambiente", moradia: "Moradia", "pessoas-com-deficiencia": "Pessoas com defici\u00eancia",
      mulheres: "Apoio \u00e0s mulheres", "cultura-esporte": "Cultura e esporte",
      emergencias: "Ajuda humanit\u00e1ria e emerg\u00eancias", "assistencia-social": "Assist\u00eancia social",
      "direitos-humanos-cidadania": "Direitos humanos e cidadania"
    };
    const cause = causeLabels[article.causeId] || String(article.causeId || "").replaceAll("-", " ").replace(/^./, value => value.toLocaleUpperCase("pt-BR"));
    const labels = { PUBLISHED: "Publicada", HIDDEN: "Ocultada", BLOCKED: "Bloqueada" };
    const header = createText("header", "social-news-card__header", "");
    header.append(createText("span", `social-news-status-badge social-news-status-badge--${String(article.status || "unknown").toLowerCase()}`, labels[article.status] || article.status || "Status desconhecido"));
    header.append(createText("span", "social-news-cause", cause || "Causa n\u00e3o informada"));
    header.append(createText("span", "social-news-geography", geographic));
    const main = createText("div", "social-news-card__main", "");
    main.append(createText("h2", "social-news-card__title", article.headline));
    if (article.summary) main.append(createText("p", "social-news-card__description", article.summary));
    const metadata = createText("div", "social-news-card__metadata", "");
    metadata.append(createText("span", "", `Publicado em ${safeDate(article.publishedAt)}`));
    metadata.append(createText("span", "", article.sourceName || "Fonte n\u00e3o informada")); main.append(metadata);
    const footer = createText("footer", "social-news-card__footer", "");
    const links = createText("div", "social-news-card__links", "");
    const withIcon = (element, iconClass) => {
      const icon = document.createElement("i");
      icon.className = iconClass;
      icon.setAttribute("aria-hidden", "true");
      element.prepend(icon);
      return element;
    };
    const url = safeLink(article.canonicalUrl);
    if (url) {
      const link = document.createElement("a"); link.href = url; link.target = "_blank"; link.rel = "noopener noreferrer";
      link.className = "social-news-card__source-link"; link.textContent = "Publica\u00e7\u00e3o original";
      links.append(withIcon(link, "fa-solid fa-arrow-up-right-from-square"));
    }
    const detailsButton = withIcon(createText("button", "admin-secondary-button", "Detalhes"), "fa-solid fa-circle-info"); detailsButton.type = "button";
    detailsButton.addEventListener("click", () => openArticleDetails(article, detailsButton)); links.append(detailsButton); footer.append(links);
    if (authorization.hasPermission("SOCIAL_NEWS_MODERATE")) {
      const actions = createText("div", "social-news-card__actions", "");
      const addAction = (label, action, iconClass, className = "admin-secondary-button") => {
        const button = withIcon(createText("button", `${className} social-news-action social-news-action--${action}`, label), iconClass); button.type = "button";
        button.addEventListener("click", () => void moderate(article, action, button)); actions.append(button);
      };
      if (article.status === "PUBLISHED") addAction("Ocultar", "hide", "fa-solid fa-eye-slash");
      if (article.status !== "BLOCKED") addAction("Bloquear", "block", "fa-solid fa-ban", "admin-secondary-button");
      if (article.status === "HIDDEN") addAction("Restaurar", "restore", "fa-solid fa-rotate-left", "admin-primary-button");
      if (actions.children.length) footer.append(actions);
    }
    card.append(header, main, footer); return card;
  }
  async function loadArticles(requestedPage = 0) {
    if (!active) return;
    page = Math.max(0, requestedPage);
    const sequence = ++requestSequence;
    articleController?.abort(); articleController = new AbortController();
    const signal = articleController.signal;
    list.replaceChildren(); list.setAttribute("aria-busy", "true");
    listStatus.textContent = TEXT.loading; pagination.hidden = true; previous.disabled = true; next.disabled = true;
    try {
      const params = new URLSearchParams({ page: String(page), size: "20" });
      if (filter.value) params.set("status", filter.value);
      if (search.value.trim()) params.set("q", search.value.trim());
      const result = await api(`/admin/social-news/articles?${params}`, {}, signal);
      if (signal.aborted || sequence !== requestSequence) return;
      if (!Array.isArray(result.items)) throw new Error("invalid response");
      for (const article of result.items) list.append(renderArticle(article));
      if (!result.items.length) {
        list.append(createText("p", "admin-inline-status", TEXT.empty));
        listStatus.textContent = "";
      } else {
        listStatus.textContent = `${result.items.length} not\u00edcia(s) nesta p\u00e1gina.`;
      }
      pageLabel.textContent = `P\u00e1gina ${page + 1}`;
      previous.disabled = page === 0;
      next.disabled = result.hasNext !== true;
      pagination.hidden = result.items.length === 0 || (page === 0 && result.hasNext !== true);
    } catch (error) {
      if (error?.name === "AbortError" || signal.aborted || sequence !== requestSequence) return;
      list.replaceChildren(); listStatus.textContent = requestMessage(error);
      pagination.hidden = true;
    } finally {
      if (!signal.aborted && sequence === requestSequence) list.setAttribute("aria-busy", "false");
    }
  }

  function renderRuns(items) {
    runs.replaceChildren();
    if (!items.length) { historyStatus.textContent = "Nenhuma execu\u00e7\u00e3o registrada."; return; }
    historyStatus.textContent = `${items.length} execu\u00e7\u00e3o(\u00f5es) recentes.`;
    items.forEach(run => {
      const row = createText("li", "social-news-history-item", "");
      const summary = createText("div", "social-news-history-summary", "");
      const runStatusLabels = { RUNNING: "Em execu\u00e7\u00e3o", SUCCEEDED: "Conclu\u00edda", PARTIAL: "Conclu\u00edda parcialmente", FAILED: "Falhou", INTERRUPTED: "Interrompida" };
      summary.append(createText("strong", "", runStatusLabels[run.status] || "Status indispon\u00edvel"));
      const time = document.createElement("time"); time.dateTime = run.startedAt || ""; time.textContent = safeDate(run.startedAt); summary.append(time);
      const progress = run.rejectionCounts || {};
      const feedLabel = Object.hasOwn(progress, "PROGRESS__FEEDS_CONFIGURED")
        ? `${Number(progress.PROGRESS__FEEDS_CONFIGURED) || 0} feeds configurados · ${Number(progress.PROGRESS__FEEDS_SUCCEEDED) || 0} acessados · ${Number(progress.PROGRESS__FEEDS_FAILED) || 0} falhas`
        : `${Number(run.feedRequests) || 0} requisições registradas (histórico sem separação por feed)`;
      summary.append(createText("span", "", feedLabel));
      summary.append(createText("span", "", `${Number(run.discovered) || 0} candidatas`));
      summary.append(createText("span", "", `${Number(run.accepted) || 0} aceitas`));
      row.append(summary);
      const details = createText("details", "social-news-history-details", "");
      details.append(createText("summary", "", "Detalhes t\u00e9cnicos"));
      const lines = [
        `In\u00edcio: ${safeDate(run.startedAt)} · Fim: ${safeDate(run.finishedAt)}`,
        `Provedores externos: ${Number(run.providerRequests) || 0} · Duplicadas: ${Number(run.duplicateCount) || 0} · Rejeitadas: ${Number(run.rejectedCount) || 0}`
      ];
      if (run.errorCode) lines.push(`C\u00f3digo de erro: ${String(run.errorCode).slice(0, 64)}`);
      if (run.rejectionCounts && Object.keys(run.rejectionCounts).length) {
        const reasons = Object.entries(run.rejectionCounts)
          .filter(([code]) => !code.startsWith("METRIC__") && !code.startsWith("PROGRESS__"))
          .map(([code, count]) => `${reasonLabel(code)}: ${count}`);
        if (reasons.length) lines.push(`Motivos: ${reasons.join("; ")}`);
      }
      details.append(createText("pre", "", lines.join("\n"))); row.append(details); runs.append(row);
    });
  }

  async function loadHistory() {
    historyStatus.textContent = "Carregando hist\u00f3rico...";
    try { renderRuns(await api("/admin/social-news/runs?limit=50")); }
    catch (error) { runs.replaceChildren(); historyStatus.textContent = requestMessage(error); }
  }

  async function loadReferenceSources() {
    referenceSource.replaceChildren(createText("option", "", "Selecione um dom\u00ednio institucional"));
    const sources = await api("/admin/social-news/reference-sources");
    for (const source of (Array.isArray(sources) ? sources : [])) {
      const option = document.createElement("option"); option.value = source.host;
      option.textContent = `${source.sourceName} (${source.host}) · termos devem ser confirmados`;
      referenceSource.append(option);
    }
  }

  async function pollRefresh() {
    if (!active || polling) return;
    polling = true;
    pollController = new AbortController();
    try {
      const wasAwaitingRun = awaitingRun;
      const value = await api("/admin/social-news/status", {}, pollController.signal);
      renderOverview(value);
      const refresh = value.refresh || {};
      const attemptedAt = Date.parse(refresh.lastAttemptAt || "");
      const isThisRun = Number.isFinite(attemptedAt) && attemptedAt >= pollStartedAt - 1000;
      if (wasAwaitingRun && !isThisRun && !refresh.refreshRunning) collectionPending = true;
      if (refresh.refreshRunning) {
        awaitingRun = false;
        setRefreshFeedback("Coleta em execu\u00e7\u00e3o...", "running");
        pollDelay = 2000;
      } else if (isThisRun && ["SUCCEEDED", "PARTIAL", "FAILED", "INTERRUPTED"].includes(refresh.lastAttemptStatus)) {
        const messages = {
          SUCCEEDED: refresh.lastAccepted > 0 ? `Coleta conclu\u00edda: ${refresh.lastAccepted} novas not\u00edcias publicadas.` : "Coleta conclu\u00edda. Nenhuma not\u00edcia in\u00e9dita foi encontrada.",
          PARTIAL: "Coleta conclu\u00edda parcialmente; algumas fontes falharam.",
          FAILED: "A coleta falhou. Consulte os detalhes no Hist\u00f3rico.",
          INTERRUPTED: "A execu\u00e7\u00e3o anterior foi interrompida ou excedeu a concess\u00e3o. Consulte o hist\u00f3rico antes de solicitar outra coleta."
        };
        const completionMessage = refresh.lastErrorCode === "EXECUTION_BUDGET_EXCEEDED"
          ? "Tempo limite da coleta atingido. O resultado parcial foi finalizado e o bloqueio liberado."
          : messages[refresh.lastAttemptStatus];
        setRefreshFeedback(completionMessage, "result");
        awaitingRun = false;
        collectionPending = false;
        renderOverview(value);
        await loadHistory();
        return;
      } else {
        setRefreshFeedback("Solicita\u00e7\u00e3o aceita e na fila. A resposta ainda n\u00e3o confirma conclus\u00e3o.", "queued");
      }
    } catch (error) {
      if (error?.name !== "AbortError" && active) {
        setRefreshFeedback("Solicita\u00e7\u00e3o aceita; consulta temporariamente indispon\u00edvel. O estado n\u00e3o foi marcado como conclu\u00eddo.", "queued");
        pollDelay = Math.min(15000, pollDelay * 2);
      }
    } finally {
      polling = false;
      pollController = null;
      if (active && collectionPending) pollTimer = window.setTimeout(() => { pollTimer = null; void pollRefresh(); }, pollDelay);
    }
  }

  function startPolling(startedAt = Date.now()) {
    if (pollTimer != null || polling) return;
    pollStartedAt = startedAt;
    collectionPending = true;
    pollDelay = 2000;
    pollTimer = window.setTimeout(() => { pollTimer = null; void pollRefresh(); }, 0);
  }

  async function requestRefresh(event) {
    event.preventDefault();
    if (mutationBusy || collectionPending || !authorization.hasPermission("SOCIAL_NEWS_REFRESH")) return;
    if (!refreshForm.reportValidity()) return;
    mutationBusy = true; refreshButton.disabled = true;
    setRefreshFeedback("Enviando solicita\u00e7\u00e3o...", "running");
    const queuedAt = Date.now();
    try {
      const result = await api("/admin/social-news/refresh", {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ reason: byId("justificativa-refresh-noticias-admin").value.trim() })
      });
      byId("justificativa-refresh-noticias-admin").value = "";
      setRefreshFeedback(result?.status === "QUEUED"
        ? "Solicita\u00e7\u00e3o aceita e na fila. A resposta ainda n\u00e3o confirma conclus\u00e3o."
        : "Solicita\u00e7\u00e3o recebida; aguardando confirma\u00e7\u00e3o do estado.", "queued");
      mutationBusy = false; collectionPending = true; refreshButton.disabled = true; openRefreshButton.disabled = true;
      awaitingRun = true;
      startPolling(queuedAt);
    } catch (error) {
      setRefreshFeedback(requestMessage(error), "result");
      mutationBusy = false; collectionPending = false; refreshButton.disabled = false;
    }
  }

  async function createReference(event) {
    event.preventDefault();
    if (mutationBusy || !authorization.hasPermission("SOCIAL_NEWS_CURATE") || !referenceForm.reportValidity()) return;
    mutationBusy = true; createReferenceButton.disabled = true;
    referenceFeedback.textContent = "Registrando refer\u00eancia editorial...";
    const value = id => byId(id).value;
    const checked = id => byId(id).checked;
    try {
      await api("/admin/social-news/references", {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          sourceUrl: value("referencia-url-admin"), sourceHost: referenceSource.value,
          headline: value("referencia-titulo-admin"), summary: value("referencia-descricao-admin"),
          publicationDate: value("referencia-data-admin"), municipality: value("referencia-municipio-admin"),
          geographicScope: value("referencia-escopo-admin"), stateCode: value("referencia-estado-admin").toUpperCase(),
          causeId: value("referencia-causa-admin"), geographicEvidence: value("referencia-evidencia-admin"),
          editorialReason: value("referencia-justificativa-admin"), imageUrl: value("referencia-imagem-admin"),
          originalPublicationReviewed: checked("referencia-conferencia-original-admin"),
          sourceTermsPermitReference: checked("referencia-termos-permitem-admin"),
          dateAndMunicipalityVerified: checked("referencia-conferencia-data-admin"),
          independentEditorialText: checked("referencia-conferencia-texto-admin"),
          nonCommercialSocialInitiative: checked("referencia-conferencia-social-admin"),
          communityParticipationOpportunity: checked("referencia-participacao-admin"),
          imageReuseAuthorized: checked("referencia-imagem-autorizada-admin")
        })
      });
      referenceFeedback.textContent = "Refer\u00eancia registrada e auditada.";
      referenceForm.reset(); closeDialog(referenceDialog); await loadOverview();
      status.textContent = "Refer\u00eancia registrada e auditada.";
    } catch (error) { referenceFeedback.textContent = requestMessage(error); }
    finally { mutationBusy = false; createReferenceButton.disabled = false; }
  }

  tabs.forEach((tab, index) => {
    tab.addEventListener("click", () => activateTab(tab.dataset.socialTab));
    tab.addEventListener("keydown", event => {
      if (!["ArrowLeft", "ArrowRight", "Home", "End"].includes(event.key)) return;
      event.preventDefault();
      const nextIndex = event.key === "Home" ? 0 : event.key === "End" ? tabs.length - 1
        : (index + (event.key === "ArrowRight" ? 1 : tabs.length - 1)) % tabs.length;
      activateTab(tabs[nextIndex].dataset.socialTab, true);
    });
  });
  openRefreshButton.addEventListener("click", () => openDialog(refreshDialog, openRefreshButton, byId("justificativa-refresh-noticias-admin")));
  openReferenceButton.addEventListener("click", async () => {
    if (!authorization.hasPermission("SOCIAL_NEWS_CURATE")) return;
    try { await loadReferenceSources(); openDialog(referenceDialog, openReferenceButton, referenceSource); }
    catch (error) { referenceFeedback.textContent = requestMessage(error); status.textContent = requestMessage(error); }
  });
  byId("cancelar-coleta-social-admin").addEventListener("click", () => closeDialog(refreshDialog));
  byId("cancelar-referencia-social-admin").addEventListener("click", () => closeDialog(referenceDialog));
  for (const dialog of [refreshDialog, referenceDialog]) {
    dialog.addEventListener("close", () => { if (modalTrigger?.isConnected) modalTrigger.focus(); modalTrigger = null; });
  }
  refreshForm.addEventListener("submit", event => void requestRefresh(event));
  refreshForm.addEventListener("input", () => updateRefreshAction());
  byId("justificativa-refresh-noticias-admin").addEventListener("input", () => {
    if (feedback.dataset.kind === "result") setRefreshFeedback("");
    updateRefreshAction();
  });
  referenceForm.addEventListener("submit", event => void createReference(event));
  byId("atualizar-noticias-sociais-admin").addEventListener("click", () => void loadOverview());
  byId("atualizar-lista-noticias-sociais-admin").addEventListener("click", () => void loadArticles(page));
  filter.addEventListener("change", () => void loadArticles(0));
  search.addEventListener("input", () => { window.clearTimeout(searchTimer); searchTimer = window.setTimeout(() => void loadArticles(0), 300); });
  previous.addEventListener("click", () => void loadArticles(Math.max(0, page - 1)));
  next.addEventListener("click", () => void loadArticles(page + 1));

  return {
    load() { active = true; return loadOverview(); },
    isMutating: () => mutationBusy,
    clear() {
      active = false; mutationBusy = false; collectionPending = false; awaitingRun = false; requestSequence += 1; articleController?.abort(); articleController = null;
      window.clearTimeout(searchTimer); window.clearTimeout(pollTimer); pollTimer = null; pollController?.abort(); pollController = null; polling = false;
      list.replaceChildren(); runs.replaceChildren();
      status.textContent = ""; listStatus.textContent = ""; historyStatus.textContent = "";
      setRefreshFeedback(""); referenceFeedback.textContent = ""; referenceForm.reset();
      list.setAttribute("aria-busy", "false"); pagination.hidden = true; previous.disabled = true; next.disabled = true;
      closeDialog(refreshDialog); closeDialog(referenceDialog); refreshButton.disabled = false; createReferenceButton.disabled = false;
    }
  };
}
