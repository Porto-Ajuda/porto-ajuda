import { getAPI_URL } from "./modoBack.js";
import { safeSocialNewsLink, normalizeSocialNewsPage, socialNewsPaginationState, formatSocialNewsDate, socialNewsGeographyLabel, socialNewsFallbackImage, socialNewsFallbackAlt } from "./noticias-sociais-logic.js";

const status = document.getElementById("noticias-sociais-status");
const list = document.getElementById("noticias-sociais-lista");
const section = document.querySelector(".noticias-sociais");
const pagination = document.getElementById("noticias-sociais-paginacao");
const previousButton = document.getElementById("noticias-sociais-anterior");
const nextButton = document.getElementById("noticias-sociais-proxima");
const pageLabel = document.getElementById("noticias-sociais-pagina");
const API = getAPI_URL().replace(/\/+$/, "");
const fallbackImage = "../assets/ong-padrao.png";
const PAGE_SIZE = 10;
let currentPage = 0;
let totalPages = 0;
let snapshotAt = null;
let loadedPage = null;
let activeRequest = null;
let requestSequence = 0;
let openPhotographyPopover = null;
let photographyPopoverSequence = 0;
let pendingPhotographyPopover = null;
let photographyCloseTimer = null;
let photographyHoverTimer = null;

const PHOTOGRAPHY_CLOSE_MS = 200;
const PHOTOGRAPHY_HOVER_DELAY_MS = 150;

function reducedMotion() {
  return window.matchMedia?.("(prefers-reduced-motion: reduce)").matches === true;
}

function positionPhotographyPopover(button, popover) {
  popover.dataset.placement = "bottom";
  popover.style.left = "0px";
  const anchor = button.closest(".noticia-imagem__attribution");
  if (!anchor) return;
  const anchorRect = anchor.getBoundingClientRect();
  const rect = popover.getBoundingClientRect();
  const margin = 12;
  if (rect.right > window.innerWidth - margin) {
    popover.style.left = `${Math.max(0, window.innerWidth - margin - anchorRect.left - rect.width)}px`;
  }
  if (rect.bottom > window.innerHeight - margin && rect.top > rect.height + margin) {
    popover.dataset.placement = "top";
  }
}

function openPhotographyPopoverNow(target) {
  const { button, popover, mode, keyboard } = target;
  const state = { ...target, mode, closing: false };
  openPhotographyPopover = state;
  popover.hidden = false;
  popover.setAttribute("aria-hidden", "false");
  button.setAttribute("aria-expanded", "true");
  popover.dataset.open = "false";
  positionPhotographyPopover(button, popover);
  requestAnimationFrame(() => {
    if (openPhotographyPopover !== state || state.closing) return;
    popover.dataset.open = "true";
    if (keyboard) popover.querySelector("h3")?.focus();
  });
}

function finishPhotographyPopoverClose(state) {
  if (openPhotographyPopover !== state) return;
  state.popover.hidden = true;
  state.popover.dataset.open = "false";
  openPhotographyPopover = null;
  photographyCloseTimer = null;
  if (pendingPhotographyPopover) {
    const next = pendingPhotographyPopover;
    pendingPhotographyPopover = null;
    openPhotographyPopoverNow(next);
  }
}

function closePhotographyPopover({ restoreFocus = false, cancelPending = false } = {}) {
  const state = openPhotographyPopover;
  if (cancelPending) pendingPhotographyPopover = null;
  if (!state) return;
  if (state.closing) {
    if (restoreFocus) state.button.focus();
    return;
  }
  clearTimeout(photographyHoverTimer);
  photographyHoverTimer = null;
  state.closing = true;
  if (state.popover.contains(document.activeElement)) state.button.focus();
  state.popover.dataset.open = "false";
  state.popover.setAttribute("aria-hidden", "true");
  state.button.setAttribute("aria-expanded", "false");
  if (restoreFocus) state.button.focus();
  clearTimeout(photographyCloseTimer);
  photographyCloseTimer = setTimeout(() => finishPhotographyPopoverClose(state), reducedMotion() ? 0 : PHOTOGRAPHY_CLOSE_MS);
}

function resumePhotographyPopover(state) {
  if (openPhotographyPopover !== state || !state.closing) return;
  clearTimeout(photographyCloseTimer);
  photographyCloseTimer = null;
  state.closing = false;
  state.popover.setAttribute("aria-hidden", "false");
  state.popover.dataset.open = "true";
  state.button.setAttribute("aria-expanded", "true");
  if (pendingPhotographyPopover?.button === state.button) pendingPhotographyPopover = null;
}

function requestPhotographyPopoverOpen(button, mode, keyboard = false) {
  const popover = document.getElementById(button.getAttribute("aria-controls"));
  if (!popover) return;
  const target = { button, popover, wrapper: button.closest(".noticia-imagem__attribution"), mode, keyboard };
  if (openPhotographyPopover?.button === button) {
    if (openPhotographyPopover.closing) {
      resumePhotographyPopover(openPhotographyPopover);
      openPhotographyPopover.mode = mode === "click" ? "click" : openPhotographyPopover.mode;
      return;
    }
    if (mode === "click" && openPhotographyPopover.mode === "hover") {
      openPhotographyPopover.mode = "click";
      return;
    }
    if (mode === "click" && openPhotographyPopover.mode === "click") closePhotographyPopover({ cancelPending: true });
    return;
  }
  if (openPhotographyPopover) {
    if (pendingPhotographyPopover?.button === button && mode === "click") {
      if (pendingPhotographyPopover.mode === "hover") {
        pendingPhotographyPopover.mode = "click";
        pendingPhotographyPopover.keyboard = keyboard;
        return;
      }
      pendingPhotographyPopover = null;
      return;
    }
    pendingPhotographyPopover = target;
    closePhotographyPopover();
    return;
  }
  openPhotographyPopoverNow(target);
}

function schedulePhotographyHoverClose(state) {
  if (!state || state.mode !== "hover" || state.closing) return;
  clearTimeout(photographyHoverTimer);
  photographyHoverTimer = setTimeout(() => {
    photographyHoverTimer = null;
    if (openPhotographyPopover === state && !state.wrapper?.matches(":hover")) closePhotographyPopover();
  }, PHOTOGRAPHY_HOVER_DELAY_MS);
}

document.addEventListener("pointerover", event => {
  if (!(event.target instanceof Element)) return;
  const wrapper = event.target.closest(".noticia-imagem__attribution");
  if (openPhotographyPopover && wrapper === openPhotographyPopover.wrapper) {
    clearTimeout(photographyHoverTimer);
    photographyHoverTimer = null;
    if (openPhotographyPopover.mode === "hover") resumePhotographyPopover(openPhotographyPopover);
  }
  const button = event.target.closest("[data-photography-popover-trigger]");
  if (button && event.pointerType === "mouse") requestPhotographyPopoverOpen(button, "hover");
});

document.addEventListener("pointerout", event => {
  if (!(event.target instanceof Element)) return;
  if (pendingPhotographyPopover?.mode === "hover") {
    const pending = pendingPhotographyPopover;
    if (pending.wrapper?.contains(event.target) && !pending.wrapper.contains(event.relatedTarget)) {
      setTimeout(() => {
        if (pendingPhotographyPopover === pending && !pending.wrapper.matches(":hover")) pendingPhotographyPopover = null;
      }, PHOTOGRAPHY_HOVER_DELAY_MS);
    }
  }
  if (!openPhotographyPopover || openPhotographyPopover.mode !== "hover") return;
  const wrapper = openPhotographyPopover.wrapper;
  if (wrapper?.contains(event.target) && !wrapper.contains(event.relatedTarget)) schedulePhotographyHoverClose(openPhotographyPopover);
});

document.addEventListener("click", event => {
  const button = event.target instanceof Element ? event.target.closest("[data-photography-popover-trigger]") : null;
  if (button) {
    requestPhotographyPopoverOpen(button, "click", event.detail === 0);
    return;
  }
  if (openPhotographyPopover && !openPhotographyPopover.popover.contains(event.target)) {
    closePhotographyPopover({ cancelPending: true });
  }
});

window.addEventListener("resize", () => {
  if (openPhotographyPopover) positionPhotographyPopover(openPhotographyPopover.button, openPhotographyPopover.popover);
});

window.addEventListener("scroll", () => {
  if (openPhotographyPopover) positionPhotographyPopover(openPhotographyPopover.button, openPhotographyPopover.popover);
}, { capture: true, passive: true });

document.addEventListener("keydown", event => {
  if (event.key === "Escape" && openPhotographyPopover) {
    event.preventDefault();
    closePhotographyPopover({ restoreFocus: true, cancelPending: true });
  }
});

function appendIllustrativeFallback(figure, image, article, generic = false) {
  const categoryFallback = socialNewsFallbackImage(article.causeId || article.cause);
  const target = generic ? fallbackImage : categoryFallback;
  image.onerror = null;
  image.dataset.fallbackState = generic || target === fallbackImage ? "generic" : "category";
  image.src = target;
  image.alt = socialNewsFallbackAlt(article.causeLabel, article.causeId || article.cause);
  image.classList.add("noticia-imagem__illustration");
  image.onerror = () => {
    image.onerror = null;
    if (image.src !== new URL(fallbackImage, document.baseURI).href) {
      appendIllustrativeFallback(figure, image, article, true);
      return;
    }
  };
  figure.querySelector("figcaption")?.remove();
  const label = document.createElement("figcaption");
  label.className = "noticia-imagem__fallback-label";
  label.textContent = "Imagem ilustrativa";
  figure.append(label);
}

function isCanonicalAgenciaBrasilArticle(value) {
  try {
    const url = new URL(value);
    return url.protocol === "https:" && url.hostname === "agenciabrasil.ebc.com.br" &&
      /^\/(?:[a-z0-9-]+\/)*noticia\/\d{4}-\d{2}\/[a-z0-9-]+\/?$/i.test(url.pathname) &&
      !url.username && !url.password;
  } catch { return false; }
}

function socialNewsTouchProbeMode() {
  const host = location.hostname;
  const localOrPrivateHost = host === "localhost" || host === "127.0.0.1" || host.endsWith(".local") ||
    /^(10|192\.168|172\.(1[6-9]|2\d|3[01]))\./.test(host);
  if (!localOrPrivateHost) return null;
  const mode = new URLSearchParams(location.search).get("socialNewsTouchProbe");
  return ["direct", "dialog", "overlay", "locked"].includes(mode) ? mode : null;
}

function isTouchReaderDevice() {
  return navigator.maxTouchPoints > 0 || matchMedia("(pointer: coarse)").matches || matchMedia("(max-width: 700px)").matches;
}

function openInlineTouchProbe(article, sourceUrl, trigger) {
  const panel = document.createElement("section");
  panel.className = "noticia-leitor__probe-inline";
  panel.setAttribute("aria-label", "Diagnóstico A: iframe externo sem modal");
  const heading = document.createElement("h3");
  heading.textContent = "Diagnóstico A — iframe sem modal";
  const close = document.createElement("button");
  close.type = "button";
  close.className = "noticia-leitor__probe-close";
  close.textContent = "Fechar teste";
  const frame = document.createElement("iframe");
  frame.className = "noticia-leitor__probe-frame";
  frame.title = `Teste móvel sem modal: ${article.title || "notícia social"}`;
  frame.loading = "eager";
  frame.referrerPolicy = "no-referrer";
  frame.setAttribute("scrolling", "yes");
  frame.setAttribute("sandbox", "allow-scripts allow-forms allow-same-origin");
  frame.src = sourceUrl;
  close.addEventListener("click", () => { panel.remove(); trigger.focus({ preventScroll: true }); });
  panel.append(heading, close, frame);
  trigger.closest(".noticia_informacao")?.append(panel);
  panel.scrollIntoView({ block: "start", behavior: "smooth" });
}

function readerIcon(name) {
  const icon = document.createElement("i");
  icon.className = `fa-solid ${name}`;
  icon.setAttribute("aria-hidden", "true");
  return icon;
}

function openArticleReader(article, sourceUrl, trigger, probeMode = null) {
  const fixedOverlay = probeMode === "overlay" || probeMode === "locked" || (!probeMode && isTouchReaderDevice());
  const nativeDialog = !fixedOverlay;
  const lockBackground = probeMode !== "overlay";
  const dialog = document.createElement(nativeDialog ? "dialog" : "div");
  dialog.className = "noticia-leitor";
  if (fixedOverlay) dialog.classList.add("noticia-leitor--fixed");
  if (probeMode) dialog.dataset.touchProbe = probeMode;
  if (!nativeDialog) {
    dialog.setAttribute("role", "dialog");
    dialog.setAttribute("aria-modal", String(lockBackground));
    dialog.setAttribute("tabindex", "-1");
  }
  dialog.setAttribute("aria-labelledby", "noticia-leitor-titulo");
  const sourceHost = new URL(sourceUrl).hostname;
  const card = document.createElement("div");
  card.className = "noticia-leitor__card";

  const header = document.createElement("header");
  header.className = "noticia-leitor__header";
  const identity = document.createElement("div");
  identity.className = "noticia-leitor__identity";
  const newspaper = document.createElement("span");
  newspaper.className = "noticia-leitor__newspaper-icon";
  newspaper.append(readerIcon("fa-newspaper"));
  const headingGroup = document.createElement("div");
  headingGroup.className = "noticia-leitor__heading-group";
  const heading = document.createElement("h2");
  heading.id = "noticia-leitor-titulo";
  heading.textContent = "Leitura da notícia";
  const subtitle = document.createElement("span");
  subtitle.className = "noticia-leitor__subtitle";
  subtitle.textContent = "Porto Ajuda · Conteúdo externo";
  headingGroup.append(heading, subtitle);
  identity.append(newspaper, headingGroup);

  const actions = document.createElement("div");
  actions.className = "noticia-leitor__actions";
  const original = document.createElement("a");
  original.className = "noticia-leitor__icon-button";
  original.href = sourceUrl;
  original.target = "_blank";
  original.rel = "noopener noreferrer";
  original.referrerPolicy = "no-referrer";
  original.title = "Abrir publicação original";
  original.setAttribute("aria-label", original.title);
  original.append(readerIcon("fa-up-right-from-square"));
  const expand = document.createElement("button");
  expand.className = "noticia-leitor__icon-button";
  expand.type = "button";
  expand.title = "Expandir leitor";
  expand.setAttribute("aria-label", expand.title);
  expand.setAttribute("aria-pressed", "false");
  expand.append(readerIcon("fa-expand"));
  const close = document.createElement("button");
  close.className = "noticia-leitor__icon-button noticia-leitor__close";
  close.type = "button";
  close.title = "Fechar leitor";
  close.setAttribute("aria-label", close.title);
  close.append(readerIcon("fa-xmark"));
  actions.append(original, expand, close);
  header.append(identity, actions);

  const sourceBar = document.createElement("div");
  sourceBar.className = "noticia-leitor__source-bar";
  sourceBar.append(readerIcon("fa-lock"));
  const hostname = document.createElement("span");
  hostname.className = "noticia-leitor__hostname";
  hostname.textContent = sourceHost;
  const sourceLabel = document.createElement("span");
  sourceLabel.className = "noticia-leitor__source-label";
  sourceLabel.textContent = "Fonte original";
  sourceBar.append(hostname, sourceLabel);

  const content = document.createElement("div");
  content.className = "noticia-leitor__content";
  const loading = document.createElement("div");
  loading.className = "noticia-leitor__loading";
  loading.setAttribute("role", "status");
  const spinner = document.createElement("span");
  spinner.className = "noticia-leitor__spinner";
  spinner.setAttribute("aria-hidden", "true");
  const loadingText = document.createElement("span");
  loadingText.textContent = "Carregando publicação...";
  const loadingSource = document.createElement("small");
  loadingSource.textContent = sourceHost;
  loading.append(spinner, loadingText, loadingSource);

  const summary = document.createElement("section");
  summary.className = "noticia-leitor__summary";
  summary.hidden = true;
  const photo = document.createElement("img");
  const imageUrl = safeSocialNewsLink(article.imageUrl);
  photo.className = "noticia-leitor__image";
  photo.src = imageUrl || socialNewsFallbackImage(article.causeId || article.cause);
  photo.alt = imageUrl ? (article.imageCaption || article.title || "Fotografia da notícia") : socialNewsFallbackAlt(article.causeLabel, article.causeId || article.cause);
  photo.loading = "lazy";
  photo.referrerPolicy = "no-referrer";
  if (!imageUrl) photo.classList.add("noticia-leitor__illustration");
  const credit = document.createElement("p");
  credit.className = "noticia-leitor__credit";
  credit.textContent = imageUrl ? (article.imageCredit || article.imageAuthor || "") : "Imagem ilustrativa";
  if (imageUrl) photo.addEventListener("error", () => {
    photo.onerror = null;
    photo.src = socialNewsFallbackImage(article.causeId || article.cause);
    photo.alt = socialNewsFallbackAlt(article.causeLabel, article.causeId || article.cause);
    photo.classList.add("noticia-leitor__illustration");
    credit.hidden = true;
  }, { once: true });
  credit.hidden = !credit.textContent;
  const title = document.createElement("h3");
  title.textContent = article.title || article.headline || "Notícia social";
  const description = document.createElement("p");
  description.textContent = article.summary || "Resumo indisponível.";
  const date = document.createElement("p");
  date.textContent = [article.sourceName, formatSocialNewsDate(article.publishedAt)].filter(Boolean).join(" · ");
  const note = document.createElement("p");
  note.className = "noticia-leitor__note";
  note.textContent = "Este é um resumo da notícia; o texto completo está no site da fonte.";
  summary.append(photo, credit, title, description, date, note);

  const footer = document.createElement("footer");
  footer.className = "noticia-leitor__footer";
  footer.append(readerIcon("fa-circle-info"));
  const footerText = document.createElement("span");
  footerText.textContent = "Conteúdo fornecido pela fonte original; a disponibilidade depende do site.";
  footer.append(footerText);

  content.append(loading, summary);
  const showSummaryFallback = () => {
    content.querySelector("iframe")?.remove();
    loading.hidden = true;
    summary.hidden = false;
    footerText.textContent = "Resumo disponível; publicação completa no site original.";
  };
  let frameLoaded = false;
  if (isCanonicalAgenciaBrasilArticle(sourceUrl)) {
    const frame = document.createElement("iframe");
    frame.className = "noticia-leitor__frame";
    frame.title = `Publicação original: ${article.title || "notícia social"}`;
    frame.loading = "eager";
    frame.referrerPolicy = "no-referrer";
    frame.setAttribute("scrolling", "yes");
    frame.setAttribute("sandbox", "allow-scripts allow-forms allow-same-origin");
    frame.src = sourceUrl;
    frame.addEventListener("load", () => { frameLoaded = true; loading.hidden = true; }, { once: true });
    frame.addEventListener("error", showSummaryFallback, { once: true });
    content.prepend(frame);
    setTimeout(() => {
      if (dialog.isConnected && (!nativeDialog || dialog.open) && !frameLoaded && frame.isConnected) showSummaryFallback();
    }, 12000);
  } else {
    showSummaryFallback();
  }

  expand.addEventListener("click", () => {
    const expanded = dialog.classList.toggle("is-expanded");
    expand.title = expanded ? "Restaurar tamanho" : "Expandir leitor";
    expand.setAttribute("aria-label", expand.title);
    expand.setAttribute("aria-pressed", String(expanded));
    expand.replaceChildren(readerIcon(expanded ? "fa-compress" : "fa-expand"));
  });
  card.append(header, sourceBar, content, footer);
  dialog.append(card);
  document.body.append(dialog);
  const lockedScroll = { x: window.scrollX, y: window.scrollY };
  const bodyStyle = document.body.style;
  const rootStyle = document.documentElement.style;
  const lockProperties = (style, properties) => Object.fromEntries(properties.map(property => [property, {
    value: style.getPropertyValue(property), priority: style.getPropertyPriority(property)
  }]));
  const restoreProperties = (style, snapshot) => Object.entries(snapshot).forEach(([property, saved]) => {
    if (saved.value) style.setProperty(property, saved.value, saved.priority);
    else style.removeProperty(property);
  });
  const previousBodyStyle = lockBackground ? lockProperties(bodyStyle, ["position", "top", "left", "width", "overflow", "overscroll-behavior"]) : null;
  const previousRootStyle = lockBackground ? lockProperties(rootStyle, ["overflow", "overscroll-behavior"]) : null;
  const inertStates = [];
  if (lockBackground) {
    for (const child of document.body.children) {
      if (child === dialog || !(child instanceof HTMLElement)) continue;
      inertStates.push([child, child.inert]);
      child.inert = true;
    }
    bodyStyle.position = "fixed";
    bodyStyle.top = `${-lockedScroll.y}px`;
    bodyStyle.left = `${-lockedScroll.x}px`;
    bodyStyle.width = "100%";
    bodyStyle.overflow = "hidden";
    bodyStyle.overscrollBehavior = "none";
    rootStyle.overflow = "hidden";
    rootStyle.overscrollBehavior = "none";
  }
  let closeTimer;
  const closeDialog = () => {
    if (closeTimer) return;
    dialog.dataset.open = "false";
    if (fixedOverlay) dialog.classList.add("is-closing");
    closeTimer = setTimeout(() => {
      if (nativeDialog) { if (dialog.open) dialog.close(); }
      else cleanupReader();
    }, matchMedia("(prefers-reduced-motion: reduce)").matches ? 0 : 200);
  };
  const handleReaderKeydown = event => {
    if (event.key === "Escape" && dialog.open) { event.preventDefault(); closeDialog(); }
    if (event.key === "Escape" && fixedOverlay) { event.preventDefault(); closeDialog(); return; }
    if (!fixedOverlay || event.key !== "Tab") return;
    const focusable = [...dialog.querySelectorAll('a[href],button:not([disabled]),iframe,[tabindex]:not([tabindex="-1"])')]
      .filter(element => element.getClientRects().length > 0);
    if (!focusable.length) { event.preventDefault(); dialog.focus(); return; }
    const first = focusable[0];
    const last = focusable.at(-1);
    if (event.shiftKey && (document.activeElement === first || !dialog.contains(document.activeElement))) {
      event.preventDefault(); last.focus();
    } else if (!event.shiftKey && (document.activeElement === last || !dialog.contains(document.activeElement))) {
      event.preventDefault(); first.focus();
    }
  };
  document.addEventListener("keydown", handleReaderKeydown, true);
  close.addEventListener("click", closeDialog);
  if (nativeDialog) dialog.addEventListener("cancel", event => { event.preventDefault(); closeDialog(); });
  dialog.addEventListener("click", event => { if (event.target === dialog) closeDialog(); });
  const cleanupReader = () => {
    clearTimeout(closeTimer);
    document.removeEventListener("keydown", handleReaderKeydown, true);
    dialog.remove();
    for (const [element, wasInert] of inertStates) element.inert = wasInert;
    if (lockBackground) {
      restoreProperties(bodyStyle, previousBodyStyle);
      restoreProperties(rootStyle, previousRootStyle);
      trigger.focus({ preventScroll: true });
      requestAnimationFrame(() => requestAnimationFrame(() => {
        const previousScrollBehavior = rootStyle.getPropertyValue("scroll-behavior");
        const previousScrollBehaviorPriority = rootStyle.getPropertyPriority("scroll-behavior");
        rootStyle.setProperty("scroll-behavior", "auto", "important");
        window.scrollTo(lockedScroll.x, lockedScroll.y);
        if (previousScrollBehavior) rootStyle.setProperty("scroll-behavior", previousScrollBehavior, previousScrollBehaviorPriority);
        else rootStyle.removeProperty("scroll-behavior");
      }));
    } else trigger.focus({ preventScroll: true });
  };
  if (nativeDialog) {
    dialog.addEventListener("close", cleanupReader, { once: true });
    dialog.showModal();
  }
  dialog.dataset.open = "false";
  if (fixedOverlay) dialog.classList.add("is-opening");
  requestAnimationFrame(() => {
    if (!dialog.isConnected) return;
    dialog.dataset.open = "true";
    close.focus();
    if (fixedOverlay) setTimeout(() => dialog.classList.remove("is-opening"), 260);
  });
}

function renderArticle(article) {
  const link = safeSocialNewsLink(article.sourceUrl);
  if (!link) return null;
  const card = document.createElement("article");
  card.className = "noticia";
  const figure = document.createElement("figure");
  figure.className = "noticia-imagem";
  const image = document.createElement("img");
  const authorizedImage = safeSocialNewsLink(article.imageUrl);
  if (!authorizedImage) image.classList.add("noticia-imagem__illustration");
  image.src = authorizedImage || socialNewsFallbackImage(article.causeId || article.cause);
  image.alt = authorizedImage ? (article.imageCaption || article.title || "Fotografia da notícia") : socialNewsFallbackAlt(article.causeLabel, article.causeId || article.cause);
  image.loading = "lazy";
  image.referrerPolicy = "no-referrer";
  if (authorizedImage) image.addEventListener("error", () => appendIllustrativeFallback(figure, image, article), { once: true });
  else image.addEventListener("error", () => appendIllustrativeFallback(figure, image, article, true), { once: true });
  figure.append(image);
  const photoCredit = article.imageCredit || article.imageAuthor;
  if (authorizedImage && (photoCredit || article.imageCaption || article.imageAuthor)) {
    const caption = document.createElement("figcaption");
    caption.className = "noticia-imagem__caption";
    const attribution = document.createElement("div");
    attribution.className = "noticia-imagem__attribution";
    if (photoCredit) {
      const credit = document.createElement("span");
      credit.className = "noticia-imagem__credito";
      credit.textContent = photoCredit;
      attribution.append(credit);
    }
    if (article.imageCaption || article.imageAuthor || article.sourceUrl) {
      const popoverId = `noticia-foto-detalhes-${++photographyPopoverSequence}`;
      const button = document.createElement("button");
      button.className = "noticia-imagem__detalhes";
      button.type = "button";
      button.setAttribute("aria-label", "Ver legenda e atribuição da fotografia");
      button.setAttribute("aria-haspopup", "dialog");
      button.setAttribute("aria-expanded", "false");
      button.setAttribute("aria-controls", popoverId);
      button.dataset.photographyPopoverTrigger = "true";
      button.textContent = "?";
      attribution.append(button);

      const popover = document.createElement("div");
      popover.id = popoverId;
      popover.className = "noticia-imagem__popover";
      popover.setAttribute("role", "dialog");
      popover.setAttribute("aria-labelledby", `${popoverId}-titulo`);
      popover.hidden = true;
      const heading = document.createElement("h3");
      heading.id = `${popoverId}-titulo`;
      heading.tabIndex = -1;
      heading.textContent = "Detalhes da fotografia";
      popover.append(heading);
      if (article.imageCaption) {
        const captionLabel = document.createElement("p");
        const label = document.createElement("strong");
        label.textContent = "Legenda original: ";
        captionLabel.append(label, document.createTextNode(article.imageCaption));
        popover.append(captionLabel);
      }
      const photographer = article.imageAuthor || photoCredit;
      if (photographer) {
        const author = document.createElement("p");
        const label = document.createElement("strong");
        label.textContent = "Atribuição fotográfica: ";
        author.append(label, document.createTextNode(photographer));
        popover.append(author);
      }
      const sourceUrl = safeSocialNewsLink(article.sourceUrl);
      if (sourceUrl) {
        const source = document.createElement("p");
        const label = document.createElement("strong");
        label.textContent = "Fonte original: ";
        const sourceLink = document.createElement("a");
        sourceLink.href = sourceUrl;
        sourceLink.target = "_blank";
        sourceLink.rel = "noopener noreferrer";
        sourceLink.referrerPolicy = "no-referrer";
        sourceLink.textContent = article.sourceName || "Publicação original";
        source.append(label, sourceLink);
        popover.append(source);
      }
      attribution.append(popover);
    }
    caption.append(attribution);
    figure.append(caption);
  } else if (!authorizedImage) {
    appendIllustrativeFallback(figure, image, article);
  }
  const info = document.createElement("div");
  info.className = "noticia_informacao";
  const category = document.createElement("p");
  category.className = "noticia_categoria";
  category.textContent = [article.causeLabel || article.cause, socialNewsGeographyLabel(article)].filter(Boolean).join(" · ");
  const title = document.createElement("h2");
  title.className = "manchete";
  title.textContent = article.title || article.headline || "Notícia social";
  const summary = document.createElement("p");
  summary.className = "noticia_subtitulo";
  summary.textContent = article.summary || "";
  const attribution = document.createElement("p");
  attribution.className = "noticia-fonte";
  const date = formatSocialNewsDate(article.publishedAt);
  attribution.textContent = [article.sourceName, date, article.referenceOnly ? "Referência editorial; leia na fonte original" : ""].filter(Boolean).join(" · ");
  const anchor = document.createElement("a");
  anchor.className = "acessar_noticia noticia-original-link";
  anchor.href = link;
  anchor.textContent = "Leia mais →";
  anchor.addEventListener("click", event => {
    event.preventDefault();
    const probeMode = socialNewsTouchProbeMode();
    if (probeMode === "direct") openInlineTouchProbe(article, link, anchor);
    else openArticleReader(article, link, anchor, probeMode);
  });
  anchor.referrerPolicy = "no-referrer";
  info.append(category, title, summary, attribution, anchor);
  card.append(figure, info);
  return card;
}

function updatePagination(isLoading = false) {
  list.setAttribute("aria-busy", String(isLoading));
  if (!pagination) return;
  const state = socialNewsPaginationState(currentPage, totalPages);
  pagination.hidden = state.hidden;
  pagination.setAttribute("aria-busy", String(isLoading));
  previousButton.disabled = isLoading || state.previousDisabled;
  nextButton.disabled = isLoading || state.nextDisabled;
  pageLabel.textContent = state.label;
}

async function loadNews(requestedPage = currentPage, scrollAfterLoad = false) {
  if (loadedPage === requestedPage && requestedPage === currentPage) return;
  activeRequest?.abort();
  const controller = new AbortController();
  activeRequest = controller;
  const requestId = ++requestSequence;
  const timeout = setTimeout(() => controller.abort(), 8000);
  status.textContent = "Carregando notícias sociais…";
  updatePagination(true);
  try {
    const url = new URL(`${API}/noticias-sociais`);
    url.searchParams.set("page", String(requestedPage));
    url.searchParams.set("size", String(PAGE_SIZE));
    if (snapshotAt) url.searchParams.set("snapshotAt", snapshotAt);
    const response = await fetch(url, {
      headers: { Accept: "application/json" }, signal: controller.signal
    });
    if (!response.ok) throw new Error("feed indisponível");
    const result = normalizeSocialNewsPage(await response.json());
    if (!result) throw new Error("resposta de paginação inválida");
    if (requestId !== requestSequence) return;
    currentPage = result.page;
    totalPages = result.totalPages;
    snapshotAt = result.snapshotAt;
    const cards = result.items.map(renderArticle).filter(Boolean);
    list.replaceChildren(...cards);
    loadedPage = result.page;
    updatePagination(false);
    if (cards.length === 0) {
      status.textContent = "Nenhuma notícia social verificada está disponível nesta página.";
      if (totalPages === 0) status.textContent = "Nenhuma notícia social verificada está disponível agora.";
      return;
    }
    status.textContent = `${cards.length} notícias sociais — página ${currentPage + 1} de ${totalPages}.`;
    if (scrollAfterLoad) section?.scrollIntoView({ behavior: "smooth", block: "start" });
  } catch (error) {
    if (requestId !== requestSequence || controller.signal.aborted && activeRequest !== controller) return;
    status.textContent = "As notícias sociais estão temporariamente indisponíveis. Tente novamente mais tarde.";
  } finally {
    clearTimeout(timeout);
    if (requestId === requestSequence) {
      activeRequest = null;
      updatePagination(false);
    }
  }
}

previousButton?.addEventListener("click", () => {
  if (currentPage > 0) loadNews(currentPage - 1, true);
});
nextButton?.addEventListener("click", () => {
  if (currentPage + 1 < totalPages) loadNews(currentPage + 1, true);
});

updatePagination(true);
loadNews(0);
