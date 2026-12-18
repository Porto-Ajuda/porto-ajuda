export const TOUR_STEP_MODE = Object.freeze({ INFORMATIONAL: "informativo", INTERACTIVE: "interativo" });

export function getTourStepIdentity(step) {
  return String(step?.id || step?.seletor || "").trim();
}

export function getTourStepMode(step) {
  return step?.modo === TOUR_STEP_MODE.INTERACTIVE || step?.interacao === TOUR_STEP_MODE.INTERACTIVE
    ? TOUR_STEP_MODE.INTERACTIVE
    : TOUR_STEP_MODE.INFORMATIONAL;
}

export function isTourTargetVisible(element, view = element?.ownerDocument?.defaultView || globalThis) {
  if (!element || element.isConnected === false || element.disabled === true) return false;
  if (element.getAttribute?.("aria-disabled") === "true") return false;

  for (let ancestor = element; ancestor && ancestor.nodeType === 1; ancestor = ancestor.parentElement) {
    if (ancestor.hidden || ancestor.inert === true || ancestor.hasAttribute?.("inert")) return false;
    if (ancestor.getAttribute?.("aria-hidden")?.toLowerCase() === "true") return false;

    let style;
    try { style = view.getComputedStyle(ancestor); }
    catch { return false; }
    if (!style || style.display === "none" || style.visibility === "hidden" || style.visibility === "collapse") return false;
    if (style.contentVisibility === "hidden" || style.pointerEvents === "none") return false;
    const opacity = Number.parseFloat(style.opacity);
    if (Number.isFinite(opacity) && opacity <= 0.01) return false;
  }

  if (typeof element.getClientRects !== "function" || element.getClientRects().length === 0) return false;
  const rect = element.getBoundingClientRect?.();
  if (!rect || !Number.isFinite(rect.width) || !Number.isFinite(rect.height) || rect.width <= 0 || rect.height <= 0) return false;

  const doc = element.ownerDocument;
  const viewport = view?.innerWidth || doc?.defaultView?.innerWidth;
  if (Number.isFinite(viewport) && (rect.right <= 0 || rect.left >= viewport)) return false;
  const viewportHeight = view?.innerHeight || doc?.defaultView?.innerHeight;
  const centerX = rect.left + rect.width / 2;
  const centerY = rect.top + rect.height / 2;
  let clippedByScrollableAncestor = false;
  for (let ancestor = element.parentElement; ancestor; ancestor = ancestor.parentElement) {
    const style = view.getComputedStyle(ancestor);
    const ancestorRect = ancestor.getBoundingClientRect?.();
    if (!style || !ancestorRect) continue;
    const scrollsX = /auto|scroll|overlay/.test(style.overflowX) && ancestor.scrollWidth > ancestor.clientWidth;
    const scrollsY = /auto|scroll|overlay/.test(style.overflowY) && ancestor.scrollHeight > ancestor.clientHeight;
    if ((scrollsX && (rect.right <= ancestorRect.left || rect.left >= ancestorRect.right)) ||
        (scrollsY && (rect.bottom <= ancestorRect.top || rect.top >= ancestorRect.bottom))) {
      clippedByScrollableAncestor = true;
      break;
    }
  }
  const centerInViewport = (!Number.isFinite(viewport) || (centerX >= 0 && centerX <= viewport)) &&
    (!Number.isFinite(viewportHeight) || (centerY >= 0 && centerY <= viewportHeight));
  if (!centerInViewport || clippedByScrollableAncestor) return true;

  if (typeof doc?.elementsFromPoint === "function") {
    const stack = doc.elementsFromPoint(centerX, centerY);
    const topPageElement = stack.find(node => !node.closest?.("#tour-overlay"));
    if (topPageElement && topPageElement !== element && !element.contains?.(topPageElement)) return false;
  } else if (typeof doc?.elementFromPoint === "function") {
    const hit = doc.elementFromPoint(centerX, centerY);
    if (hit && !hit.closest?.("#tour-overlay") && hit !== element && !element.contains?.(hit)) return false;
  }
  return true;
}

function hasActiveLoadingState(doc) {
  const loading = [...(doc.querySelectorAll?.('[aria-busy="true"], [data-tour-loading="true"], #tela-carregamento, .loading-overlay') || [])];
  if (loading.some(element => isTourTargetVisible(element, doc.defaultView || globalThis))) return true;
  const statusElements = [...(doc.querySelectorAll?.('[role="status"], [aria-live]') || [])];
  return statusElements.some(element => {
    if (!isTourTargetVisible(element, doc.defaultView || globalThis)) return false;
    return /carregando|loading|buscando|consultando|atualizando|aguardando/i.test(element.textContent || "");
  });
}

function collectTourTargets(steps, doc) {
  return steps.map((step, index) => {
    const selector = step.destaqueSeletor || step.seletor;
    const target = selector ? doc.querySelector(selector) : null;
    return {
      step,
      index,
      identity: getTourStepIdentity(step),
      target: isTourTargetVisible(target, doc.defaultView || globalThis) ? target : null
    };
  });
}

function areaOf(rect) {
  return Math.max(0, rect.width) * Math.max(0, rect.height);
}

function intersectionArea(a, b) {
  const width = Math.max(0, Math.min(a.left + a.width, b.left + b.width) - Math.max(a.left, b.left));
  const height = Math.max(0, Math.min(a.top + a.height, b.top + b.height) - Math.max(a.top, b.top));
  return width * height;
}

/** Choose an anchored tooltip rectangle that does not intersect its highlighted target when possible. */
export function getTourTooltipPlacement(viewportWidth, viewportHeight, targetRect, tooltipSize, safeInsets = {}, gap = 16) {
  const width = Math.max(0, Number(viewportWidth) || 0);
  const height = Math.max(0, Number(viewportHeight) || 0);
  const safe = {
    top: Math.min(Math.max(8, Number(safeInsets.top) || 0), Math.max(8, height * 0.45)),
    right: Math.min(Math.max(8, Number(safeInsets.right) || 0), Math.max(8, width * 0.45)),
    bottom: Math.min(Math.max(8, Number(safeInsets.bottom) || 0), Math.max(8, height * 0.45)),
    left: Math.min(Math.max(8, Number(safeInsets.left) || 0), Math.max(8, width * 0.45))
  };
  const tooltipWidth = Math.max(1, Math.min(Math.max(1, width - safe.left - safe.right), Math.max(1, Number(tooltipSize.width) || 1)));
  const tooltipHeight = Math.max(1, Math.min(Math.max(1, height - safe.top - safe.bottom), Math.max(1, Number(tooltipSize.height) || 1)));
  const bounds = { left: safe.left, top: safe.top, right: width - safe.right, bottom: height - safe.bottom };
  const centered = {
    left: Math.max(bounds.left, Math.min((width - tooltipWidth) / 2, bounds.right - tooltipWidth)),
    top: Math.max(bounds.top, Math.min((height - tooltipHeight) / 2, bounds.bottom - tooltipHeight)),
    width: tooltipWidth,
    height: tooltipHeight
  };
  if (!targetRect || targetRect.width <= 0 || targetRect.height <= 0) {
    return { ...centered, position: "center", compact: true, overlap: false };
  }

  const target = { left: targetRect.left, top: targetRect.top, width: targetRect.width, height: targetRect.height };
  const centeredLeft = target.left + target.width / 2 - tooltipWidth / 2;
  const centeredTop = target.top + target.height / 2 - tooltipHeight / 2;
  const candidates = [
    { position: "above", left: centeredLeft, top: target.top - tooltipHeight - gap, slack: target.top - bounds.top - tooltipHeight - gap, vertical: true },
    { position: "below", left: centeredLeft, top: target.top + target.height + gap, slack: bounds.bottom - (target.top + target.height) - tooltipHeight - gap, vertical: true },
    { position: "left", left: target.left - tooltipWidth - gap, top: centeredTop, slack: target.left - bounds.left - tooltipWidth - gap, vertical: false },
    { position: "right", left: target.left + target.width + gap, top: centeredTop, slack: bounds.right - (target.left + target.width) - tooltipWidth - gap, vertical: false }
  ].map(candidate => ({
    ...candidate,
    width: tooltipWidth,
    height: tooltipHeight,
    fits: candidate.left >= bounds.left && candidate.top >= bounds.top &&
      candidate.left + tooltipWidth <= bounds.right && candidate.top + tooltipHeight <= bounds.bottom
  }));
  const clearCandidates = candidates.filter(candidate => candidate.fits && intersectionArea(candidate, target) === 0);
  if (clearCandidates.length) {
    clearCandidates.sort((a, b) => (b.slack + (b.vertical ? 12 : 0)) - (a.slack + (a.vertical ? 12 : 0)));
    const { position, left, top } = clearCandidates[0];
    return { left, top, width: tooltipWidth, height: tooltipHeight, position, compact: false, overlap: false };
  }

  // When no full-size side fits (usually a small viewport), place a scrollable dock in the room with most clearance.
  const topSpace = Math.max(0, target.top - bounds.top - gap);
  const bottomSpace = Math.max(0, bounds.bottom - (target.top + target.height) - gap);
  const useTop = topSpace >= bottomSpace;
  const available = Math.max(1, useTop ? topSpace : bottomSpace);
  const dockHeight = Math.min(tooltipHeight, available);
  const dock = {
    left: bounds.left,
    top: useTop ? bounds.top : bounds.bottom - dockHeight,
    width: Math.min(tooltipWidth, bounds.right - bounds.left),
    height: dockHeight
  };
  const overlaps = intersectionArea(dock, target) > 0;
  return {
    ...dock,
    position: useTop ? "compact-above" : "compact-below",
    compact: true,
    overlap: overlaps || areaOf(dock) === 0
  };
}

/**
 * Resolve dynamic targets while the page reports loading. Waits are bounded;
 * absent/hidden targets are returned with target:null for the engine fallback.
 */
export function resolveTourSteps(steps, doc, { timeoutMs = 2600, settleMs = 180, signal } = {}) {
  const requested = Array.isArray(steps) ? steps : [];
  if (!requested.length) return Promise.resolve([]);

  const collect = () => collectTourTargets(requested, doc);
  const initial = collect();
  if (initial.every(entry => entry.target)) return Promise.resolve(initial);

  return new Promise(resolve => {
    let finished = false;
    let settleTimer = null;
    let timeoutTimer = null;
    let observer = null;

    const finish = () => {
      if (finished) return;
      finished = true;
      clearTimeout(settleTimer);
      clearTimeout(timeoutTimer);
      observer?.disconnect();
      signal?.removeEventListener?.("abort", finish);
      resolve(collect());
    };

    const check = () => {
      if (finished) return;
      const current = collect();
      if (current.every(entry => entry.target)) {
        finish();
        return;
      }

      if (hasActiveLoadingState(doc)) {
        clearTimeout(settleTimer);
        settleTimer = null;
        return;
      }

      clearTimeout(settleTimer);
      settleTimer = setTimeout(finish, settleMs);
    };

    const Observer = doc.defaultView?.MutationObserver || globalThis.MutationObserver;
    if (Observer && doc.documentElement) {
      observer = new Observer(check);
      observer.observe(doc.documentElement, {
        subtree: true,
        childList: true,
        characterData: true,
        attributes: true,
        attributeFilter: ["aria-busy", "aria-expanded", "aria-hidden", "class", "data-state", "data-tour-loading", "hidden", "inert", "open", "style"]
      });
    }

    timeoutTimer = setTimeout(finish, Math.max(0, timeoutMs));
    if (signal?.aborted) finish();
    else signal?.addEventListener?.("abort", finish, { once: true });
    check();
  });
}

/** Areas that remain shielded around a target; an informational step also shields its target. */
export function getTourShieldLayout(viewportWidth, viewportHeight, rect, mode, margin = 8) {
  const width = Math.max(0, Number(viewportWidth) || 0);
  const height = Math.max(0, Number(viewportHeight) || 0);
  const full = { left: 0, top: 0, width, height };
  const empty = { left: 0, top: 0, width: 0, height: 0 };
  const emptyLayout = { top: full, left: empty, right: empty, bottom: empty, target: empty };
  if (!rect || !Number.isFinite(rect.left) || !Number.isFinite(rect.top) || rect.width <= 0 || rect.height <= 0) {
    return emptyLayout;
  }

  const left = Math.max(0, rect.left - margin);
  const top = Math.max(0, rect.top - margin);
  const right = Math.min(width, (rect.right ?? rect.left + rect.width) + margin);
  const bottom = Math.min(height, (rect.bottom ?? rect.top + rect.height) + margin);
  const target = { left, top, width: Math.max(0, right - left), height: Math.max(0, bottom - top) };
  return {
    top: { left: 0, top: 0, width, height: top },
    left: { left: 0, top, width: left, height: target.height },
    right: { left: right, top, width: Math.max(0, width - right), height: target.height },
    bottom: { left: 0, top: bottom, width, height: Math.max(0, height - bottom) },
    target: mode === TOUR_STEP_MODE.INTERACTIVE ? empty : target
  };
}
