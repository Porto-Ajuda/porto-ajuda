import { fetchAutenticado } from "./api.js";
import { obterEstadoSessao } from "./auth.js";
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
let currentDestination = null;
let returnFocus = null;
let dialog;

function readLocalPreference() {
  try { return normalizeNavigationPreference(localStorage.getItem(NAVIGATION_PREFERENCE_KEY)); }
  catch { return "ALWAYS_ASK"; }
}
function writeLocalPreference(value) {
  try { localStorage.setItem(NAVIGATION_PREFERENCE_KEY, normalizeNavigationPreference(value)); return true; }
  catch { return false; }
}

async function loadAccountPreference() {
  if (obterEstadoSessao() !== "authenticated") return false;
  try {
    const response = await fetchAutenticado("/usuario/preferencias", { method: "GET" });
    if (!response.ok) { preference = "ALWAYS_ASK"; activeAccountPreference = true; updatePreferenceSelect(); return false; }
    const body = await response.json();
    preference = normalizeNavigationPreference(body?.aplicativoNavegacao);
    activeAccountPreference = true;
    updatePreferenceSelect();
    return true;
  } catch { preference = "ALWAYS_ASK"; activeAccountPreference = true; updatePreferenceSelect(); return false; }
}

export async function saveNavigationPreference(value) {
  const normalized = normalizeNavigationPreference(value);
  if (obterEstadoSessao() === "authenticated") {
    const response = await fetchAutenticado("/usuario/preferencias/navegacao", {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ aplicativoNavegacao: normalized })
    });
    if (!response.ok) throw new Error("Não foi possível salvar a preferência de navegação na conta.");
    preference = normalized;
    activeAccountPreference = true;
  } else {
    if (!writeLocalPreference(normalized)) throw new Error("O armazenamento local não está disponível neste navegador.");
    preference = normalized;
    activeAccountPreference = false;
  }
  updatePreferenceSelect();
  return preference;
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
    target?.focus?.();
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
  dialog.querySelector("#pa-navigation-continue").addEventListener("click", async () => {
    const selected = dialog.querySelector('input[name="navigation-provider"]:checked')?.value;
    const feedback = dialog.querySelector(".pa-navigation-feedback");
    if (!selected || (selected === "UBER" && !UBER_CLIENT_ID)) return;
    try {
      const href = buildNavigationUrl(selected, currentDestination, { uberClientId: UBER_CLIENT_ID });
      const link = document.createElement("a");
      link.href = href; link.target = "_blank"; link.rel = "noopener noreferrer"; link.referrerPolicy = "no-referrer";
      link.click();
      if (dialog.querySelector("#pa-navigation-remember").checked) await saveNavigationPreference(selected);
      dialog.close("continue");
    } catch (error) { feedback.textContent = error.message || "Não foi possível abrir esse aplicativo."; }
  });
  return dialog;
}

export async function openNavigation(destination, trigger, { chooseAnother = false } = {}) {
  const normalized = validateNavigationDestination(destination);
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
      const link = document.createElement("a"); link.href = href; link.target = "_blank"; link.rel = "noopener noreferrer"; link.referrerPolicy = "no-referrer"; link.click();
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
  select.value = readLocalPreference();
  if (obterEstadoSessao() === "authenticated") void loadAccountPreference();
  save.addEventListener("click", async () => {
    save.disabled = true;
    try {
      await saveNavigationPreference(select.value);
      if (status) status.textContent = "Preferência de navegação salva.";
    } catch (error) { if (status) status.textContent = error.message; }
    finally { save.disabled = false; }
  });
}

window.addEventListener("portoajuda:sessao-autenticada", () => { activeAccountPreference = false; void loadAccountPreference(); });
window.addEventListener("portoajuda:sessao-anonima", () => { activeAccountPreference = false; preference = readLocalPreference(); updatePreferenceSelect(); });
window.addEventListener("storage", event => {
  if (event.key === NAVIGATION_PREFERENCE_KEY && !activeAccountPreference) preference = readLocalPreference();
});
window.addEventListener("DOMContentLoaded", initializePreferenceSettings, { once: true });
if (obterEstadoSessao() === "authenticated") void loadAccountPreference();
