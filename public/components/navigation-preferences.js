import { fetchAutenticado } from "./api.js";
import { obterEstadoSessao } from "./auth.js";
import { notificarToast } from "./notificacoes.js";
import { buildNavigationUrl, NAVIGATION_PREFERENCE_KEY, normalizeNavigationPreference, validNavigationCoordinates, validateNavigationDestination } from "./navigation-preferences-logic.js";
export { buildNavigationUrl, NAVIGATION_PREFERENCE_KEY, NAVIGATION_PROVIDERS, normalizeNavigationPreference, validNavigationCoordinates } from "./navigation-preferences-logic.js";
const LABELS = { GOOGLE_MAPS: "Google Maps", WAZE: "Waze", UBER: "Uber" };
const DESCRIPTIONS = {
  GOOGLE_MAPS: "Rotas de carro, a pé ou transporte público.",
  WAZE: "Navegação de carro e informações de trânsito.",
  UBER: "Solicite uma viagem até o destino. Você confirma tudo no Uber."
};
const UBER_CLIENT_ID = String(window.PORTO_AJUDA_UBER_CLIENT_ID || "").trim();
let preference = readLocalPreference();
let activeAccountPreference = false;
let accountPreferenceRequest = null;
let preferenceSessionVersion = 0;
let currentDestination = null;
let returnFocus = null;
let dialog;
let navigationOpening = false;
let navigationConfirmationInProgress = false;

function readLocalPreference() {
  try { return normalizeNavigationPreference(localStorage.getItem(NAVIGATION_PREFERENCE_KEY)); }
  catch { return "ALWAYS_ASK"; }
}
function writeLocalPreference(value) {
  try { localStorage.setItem(NAVIGATION_PREFERENCE_KEY, normalizeNavigationPreference(value)); return true; }
  catch { return false; }
}

function loadAccountPreference() {
  if (obterEstadoSessao() !== "authenticated") return Promise.resolve(false);
  if (accountPreferenceRequest) return accountPreferenceRequest;

  const sessionVersion = preferenceSessionVersion;
  accountPreferenceRequest = (async () => {
    try {
      const response = await fetchAutenticado("/usuario/preferencias", { method: "GET" });
      if (sessionVersion !== preferenceSessionVersion || obterEstadoSessao() !== "authenticated") return false;
      if (!response.ok) {
        preference = "ALWAYS_ASK";
        activeAccountPreference = true;
        updatePreferenceSelect();
        return false;
      }
      const body = await response.json();
      if (sessionVersion !== preferenceSessionVersion || obterEstadoSessao() !== "authenticated") return false;
      preference = normalizeNavigationPreference(body?.aplicativoNavegacao);
      activeAccountPreference = true;
      updatePreferenceSelect();
      return true;
    } catch {
      if (sessionVersion !== preferenceSessionVersion || obterEstadoSessao() !== "authenticated") return false;
      preference = "ALWAYS_ASK";
      activeAccountPreference = true;
      updatePreferenceSelect();
      return false;
    }
  })();

  const request = accountPreferenceRequest;
  return request.finally(() => {
    if (accountPreferenceRequest === request) accountPreferenceRequest = null;
  });
}

export async function saveNavigationPreference(value) {
  const normalized = normalizeNavigationPreference(value);
  const sessionVersion = preferenceSessionVersion;
  const authenticated = obterEstadoSessao() === "authenticated";
  if (authenticated) {
    const response = await fetchAutenticado("/usuario/preferencias/navegacao", {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ aplicativoNavegacao: normalized })
    });
    if (!response.ok) throw new Error("Não foi possível salvar a preferência de navegação na conta.");
    if (sessionVersion === preferenceSessionVersion && obterEstadoSessao() === "authenticated") {
      preference = normalized;
      activeAccountPreference = true;
      updatePreferenceSelect();
    }
  } else {
    if (!writeLocalPreference(normalized)) throw new Error("O armazenamento local não está disponível neste navegador.");
    if (sessionVersion === preferenceSessionVersion && obterEstadoSessao() !== "authenticated") {
      preference = normalized;
      activeAccountPreference = false;
      updatePreferenceSelect();
    }
  }
  return normalized;
}

function ensureDialog() {
  if (dialog?.isConnected) return dialog;
  dialog = document.createElement("dialog");
  dialog.className = "pa-navigation-dialog";
  dialog.setAttribute("aria-labelledby", "pa-navigation-title");
  dialog.innerHTML = `<form method="dialog" class="pa-navigation-dialog__content">
    <button type="submit" class="pa-navigation-dialog__close" aria-label="Fechar escolha de navegação">×</button>
    <h2 id="pa-navigation-title">Como deseja chegar?</h2>
    <p>Escolha o aplicativo que deseja utilizar.</p>
    <div class="pa-navigation-options" role="radiogroup" aria-label="Aplicativo de navegação">
      ${["GOOGLE_MAPS", "WAZE", "UBER"].map((id, i) => `<label class="pa-navigation-option" data-provider-option="${id}"><input type="radio" name="navigation-provider" value="${id}" ${i === 0 ? "checked" : ""} ${id === "UBER" && !UBER_CLIENT_ID ? "disabled" : ""}><span class="pa-navigation-option__icon" aria-hidden="true">${id === "GOOGLE_MAPS" ? "G" : id === "WAZE" ? "W" : "U"}</span><span><strong>${LABELS[id]}</strong><small>${DESCRIPTIONS[id]}${id === "UBER" && !UBER_CLIENT_ID ? " Integração indisponível até configurar o Client ID oficial." : ""}</small></span><span class="pa-navigation-option__check" aria-hidden="true"></span></label>`).join("")}
    </div>
    <label class="pa-navigation-remember"><input type="checkbox" id="pa-navigation-remember"> Lembrar minha preferência</label>
    <p class="pa-navigation-feedback" role="status" aria-live="polite"></p>
    <div class="pa-navigation-actions"><button type="submit" value="cancel" class="botao botao-secundario">Cancelar</button><button type="button" id="pa-navigation-continue" class="botao botao-primario">Continuar com Google Maps</button></div>
  </form>`;
  document.body.append(dialog);
  dialog.addEventListener("close", () => {
    currentDestination = null;
    const target = returnFocus;
    returnFocus = null;
    if (target?.isConnected && target !== document.body) target.focus?.();
  });
  dialog.addEventListener("keydown", event => {
    if (event.key === "Escape") {
      event.preventDefault();
      dialog.close("escape");
    }
  });
  dialog.addEventListener("change", event => {
    if (event.target.name !== "navigation-provider") return;
    document.getElementById("pa-navigation-continue").textContent = `Continuar com ${LABELS[event.target.value]}`;
  });
  const continueButton = dialog.querySelector("#pa-navigation-continue");
  continueButton.addEventListener("click", async () => {
    const selected = dialog.querySelector('input[name="navigation-provider"]:checked')?.value;
    const feedback = dialog.querySelector(".pa-navigation-feedback");
    if (!selected || (selected === "UBER" && !UBER_CLIENT_ID) || navigationConfirmationInProgress) return;
    navigationConfirmationInProgress = true;
    continueButton.disabled = true;
    try {
      const href = buildNavigationUrl(selected, currentDestination, { uberClientId: UBER_CLIENT_ID });
      const link = document.createElement("a");
      link.href = href; link.target = "_blank"; link.rel = "noopener noreferrer"; link.referrerPolicy = "no-referrer";
      link.click();
      if (dialog.querySelector("#pa-navigation-remember").checked) await saveNavigationPreference(selected);
      dialog.close("continue");
    } catch (error) { feedback.textContent = error.message || "Não foi possível abrir esse aplicativo."; }
    finally {
      navigationConfirmationInProgress = false;
      continueButton.disabled = false;
    }
  });
  return dialog;
}

export async function openNavigation(destination, trigger, { chooseAnother = false } = {}) {
  if (navigationOpening || dialog?.open) return false;
  navigationOpening = true;
  try {
    let normalized;
    try {
      normalized = validateNavigationDestination(destination);
    } catch (error) {
      notificarToast(error.message || "O destino não é válido para navegação.", { tipo: "aviso" });
      return false;
    }

    currentDestination = { ...destination, latitude: normalized.coords?.latitude, longitude: normalized.coords?.longitude };
    let accountPreferenceNotLoaded = false;
    if (obterEstadoSessao() === "authenticated" && !activeAccountPreference) {
      await loadAccountPreference();
      accountPreferenceNotLoaded = true;
    }

    const selected = preference || readLocalPreference();
    if (accountPreferenceNotLoaded) chooseAnother = true;
    if (selected !== "ALWAYS_ASK" && !chooseAnother) {
      if (selected === "UBER" && (!UBER_CLIENT_ID || !normalized.coords)) {
        chooseAnother = true;
      }
      if (!chooseAnother) {
        const href = buildNavigationUrl(selected, currentDestination, { uberClientId: UBER_CLIENT_ID });
        const link = document.createElement("a");
        link.href = href;
        link.target = "_blank";
        link.rel = "noopener noreferrer";
        link.referrerPolicy = "no-referrer";
        link.click();
        return true;
      }
    }
    returnFocus = trigger || document.activeElement;
    const modal = ensureDialog();
    const preferredRadio = modal.querySelector(`input[name="navigation-provider"][value="${selected === "ALWAYS_ASK" ? "GOOGLE_MAPS" : selected}"]`);
    const uberRadio = modal.querySelector('input[name="navigation-provider"][value="UBER"]');
    const uberUnavailableReason = !UBER_CLIENT_ID
      ? "Integração indisponível até configurar o Client ID oficial."
      : !normalized.coords ? "O Uber exige coordenadas verificadas para definir o destino; este local só tem endereço público." : "";
    uberRadio.disabled = Boolean(uberUnavailableReason);
    modal.querySelector('[data-provider-option="UBER"] small').textContent = `${DESCRIPTIONS.UBER}${uberUnavailableReason ? ` ${uberUnavailableReason}` : ""}`;
    if (preferredRadio && !preferredRadio.disabled) preferredRadio.checked = true;
    if (modal.querySelector('input[name="navigation-provider"]:checked')?.disabled) {
      modal.querySelector('input[name="navigation-provider"][value="GOOGLE_MAPS"]').checked = true;
    }
    modal.querySelector("#pa-navigation-continue").textContent = `Continuar com ${LABELS[modal.querySelector('input[name="navigation-provider"]:checked').value]}`;
    modal.querySelector("#pa-navigation-remember").checked = false;
    modal.querySelector(".pa-navigation-feedback").textContent = "";
    if (selected === "UBER" && uberUnavailableReason) modal.querySelector(".pa-navigation-feedback").textContent = `Uber não está disponível para este destino: ${uberUnavailableReason}`;
    modal.showModal();
    modal.querySelector('input[name="navigation-provider"]:checked')?.focus();
    return true;
  } catch (error) {
    notificarToast(error.message || "Não foi possível iniciar a navegação.", { tipo: "erro" });
    return false;
  } finally {
    navigationOpening = false;
  }
}

export function createNavigationButton(destination, label = "Como chegar") {
  try { validateNavigationDestination(destination); } catch { return null; }
  const control = document.createElement("div");
  control.className = "pa-navigation-control";
  const button = document.createElement("button");
  button.type = "button"; button.className = "pa-navigation-trigger"; button.textContent = label;
  button.addEventListener("click", event => { event.stopPropagation(); void openNavigation(destination, button); });
  const alternate = document.createElement("button");
  alternate.type = "button"; alternate.className = "pa-navigation-alternate"; alternate.textContent = "Escolher outro aplicativo";
  alternate.addEventListener("click", event => { event.stopPropagation(); void openNavigation(destination, alternate, { chooseAnother: true }); });
  control.append(button, alternate);
  return control;
}

function updatePreferenceSelect() {
  const select = document.getElementById("pa-navigation-preference");
  if (select) select.value = preference;
}

function setPreferenceSettingsLoading(loading) {
  const select = document.getElementById("pa-navigation-preference");
  const save = document.getElementById("pa-navigation-save");
  if (select) select.disabled = loading;
  if (save) save.disabled = loading;
}

function initializePreferenceSettings() {
  const select = document.getElementById("pa-navigation-preference");
  const save = document.getElementById("pa-navigation-save");
  const status = document.getElementById("pa-navigation-preference-status");
  if (!select || !save || select.dataset.initialized) return;
  select.dataset.initialized = "true";
  const uberPreferenceOption = select.querySelector('option[value="UBER"]');
  if (uberPreferenceOption) {
    uberPreferenceOption.disabled = !UBER_CLIENT_ID;
    uberPreferenceOption.textContent = UBER_CLIENT_ID ? "Uber" : "Uber (integração não configurada)";
  }
  select.value = preference;
  if (obterEstadoSessao() === "authenticated" && !activeAccountPreference) {
    setPreferenceSettingsLoading(true);
    void loadAccountPreference().finally(() => {
      if (obterEstadoSessao() === "authenticated") setPreferenceSettingsLoading(false);
    });
  }
  save.addEventListener("click", async () => {
    save.disabled = true;
    try {
      await saveNavigationPreference(select.value);
      if (status) status.textContent = "Preferência de navegação salva.";
    } catch (error) { if (status) status.textContent = error.message; }
    finally { save.disabled = false; }
  });
}

window.addEventListener("portoajuda:sessao-autenticada", () => {
  preferenceSessionVersion += 1;
  activeAccountPreference = false;
  accountPreferenceRequest = null;
  setPreferenceSettingsLoading(true);
  void loadAccountPreference().finally(() => {
    if (obterEstadoSessao() === "authenticated") setPreferenceSettingsLoading(false);
  });
});
window.addEventListener("portoajuda:sessao-anonima", () => {
  preferenceSessionVersion += 1;
  activeAccountPreference = false;
  accountPreferenceRequest = null;
  preference = readLocalPreference();
  setPreferenceSettingsLoading(false);
  updatePreferenceSelect();
});
window.addEventListener("storage", event => {
  if (event.key === NAVIGATION_PREFERENCE_KEY
      && obterEstadoSessao() !== "authenticated"
      && !activeAccountPreference) {
    preference = readLocalPreference();
  }
});
function initializeNavigationPreferences() {
  initializePreferenceSettings();
  if (obterEstadoSessao() === "authenticated" && !activeAccountPreference) {
    void loadAccountPreference();
  }
}

if (document.readyState === "loading") {
  window.addEventListener("DOMContentLoaded", initializeNavigationPreferences, { once: true });
} else {
  initializeNavigationPreferences();
}
