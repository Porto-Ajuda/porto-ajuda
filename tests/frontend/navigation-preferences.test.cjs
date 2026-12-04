const { resolve } = require("node:path");
const { test } = require("node:test");
const assert = require("node:assert/strict");

async function loadLogic() {
  const { readFile } = require("node:fs/promises");
  const source = await readFile(resolve(__dirname, "../../public/components/navigation-preferences-logic.js"), "utf8");
  return import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
}

test("preference values are allow-listed and default to ALWAYS_ASK", async () => {
  const logic = await loadLogic();
  assert.equal(logic.normalizeNavigationPreference(null), "ALWAYS_ASK");
  assert.equal(logic.normalizeNavigationPreference("javascript:alert(1)"), "ALWAYS_ASK");
  assert.equal(logic.normalizeNavigationPreference("WAZE"), "WAZE");
});

test("coordinates reject invalid, out-of-range and fabricated zero-zero values", async () => {
  const logic = await loadLogic();
  assert.deepEqual(logic.validNavigationCoordinates(-23.96, -46.33), { latitude: -23.96, longitude: -46.33 });
  for (const coords of [[91, 0], [0, -181], [0, 0], [NaN, 2], ["x", 2], [null, 1], [true, 1], ["1e2", 1], ["1,2", 3]]) {
    assert.equal(logic.validNavigationCoordinates(...coords), null);
  }
});

test("Google Maps and Waze use only official HTTPS universal links and encode the destination", async () => {
  const logic = await loadLogic();
  const destination = { name: "Casa & Apoio", address: "Rua A, 12", latitude: -23.96, longitude: -46.33 };
  const maps = new URL(logic.buildNavigationUrl("GOOGLE_MAPS", destination));
  assert.equal(maps.origin, "https://www.google.com");
  assert.equal(maps.pathname, "/maps/dir/");
  assert.equal(maps.searchParams.get("api"), "1");
  assert.equal(maps.searchParams.get("destination"), "-23.96,-46.33");
  const waze = new URL(logic.buildNavigationUrl("WAZE", destination));
  assert.equal(waze.origin, "https://waze.com");
  assert.equal(waze.searchParams.get("navigate"), "yes");
  assert.equal(waze.searchParams.get("q"), "Casa & Apoio, Rua A, 12");
});

test("address fallback and malformed destination handling are deterministic", async () => {
  const logic = await loadLogic();
  const maps = new URL(logic.buildNavigationUrl("GOOGLE_MAPS", { address: "Rua das Flores 12, Santos" }));
  assert.equal(maps.searchParams.get("destination"), "Rua das Flores 12, Santos");
  assert.throws(() => logic.buildNavigationUrl("WAZE", {}), /Destino inválido|não possui/);
  assert.throws(() => logic.buildNavigationUrl("WAZE", { name: "Nome não verificado" }), /endereço público válido/);
  assert.throws(() => logic.buildNavigationUrl("JS", { address: "Rua A, Santos" }), /não suportado/);
});

test("Uber refuses to build without its official client ID and uses the documented destination contract", async () => {
  const logic = await loadLogic();
  const destination = { name: "ONG Esperança", address: "Santos, SP", latitude: -23.96, longitude: -46.33 };
  assert.throws(() => logic.buildNavigationUrl("UBER", destination), /Client ID oficial/);
  const source = await require("node:fs/promises").readFile(resolve(__dirname, "../../public/components/navigation-preferences-logic.js"), "utf8");
  assert.match(source, /https:\/\/m\.uber\.com\/looking/);
  assert.match(source, /searchParams\.set\("pickup", "my_location"\)/);
  assert.match(source, /searchParams\.set\("drop\[0\]"/);
  assert.match(source, /A integração com Uber requer o Client ID oficial/);
});

test("Uber delegates pickup to its app and keeps NGO coordinates, name and address only as destination", async () => {
  const logic = await loadLogic();
  const destination = {
    latitude: -23.9612,
    longitude: -46.3321,
    name: "Instituto Porto Ajuda",
    address: "Rua São Bento, 12, Santos/SP"
  };
  const url = new URL(logic.buildNavigationUrl("UBER", destination, {
    uberClientId: "public-client-id"
  }));

  assert.equal(url.searchParams.get("pickup"), "my_location");
  assert.notEqual(url.searchParams.get("pickup"), `${destination.latitude},${destination.longitude}`);
  assert.deepEqual(JSON.parse(url.searchParams.get("drop[0]")), {
    latitude: destination.latitude,
    longitude: destination.longitude,
    addressLine1: destination.name,
    addressLine2: destination.address
  });

  const navigationModule = await require("node:fs/promises").readFile(
    resolve(__dirname, "../../public/components/navigation-preferences.js"), "utf8");
  assert.doesNotMatch(navigationModule, /navigator\.geolocation/);
});

test("navigation implementation avoids exposing user/session identifiers and uses dedicated account preference endpoint", async () => {
  const { readFile } = require("node:fs/promises");
  const source = await readFile(resolve(__dirname, "../../public/components/navigation-preferences.js"), "utf8");
  assert.match(source, /\/usuario\/preferencias\/navegacao/);
  assert.match(source, /credentials|fetchAutenticado/);
  assert.match(source, /noopener noreferrer/);
  assert.match(source, /portoajuda:sessao-anonima/);
  assert.match(source, /remember|pa-navigation-remember/);
  assert.doesNotMatch(source, /userId|cpf|email|authorizationToken/i);
});

test("navigation modal preserves explicit confirmation, accessible choice, remembered preference, and responsive CSS", async () => {
  const { readFile } = require("node:fs/promises");
  const source = await readFile(resolve(__dirname, "../../public/components/navigation-preferences.js"), "utf8");
  const css = await readFile(resolve(__dirname, "../../public/styles/navigation-preferences.css"), "utf8");
  assert.match(source, /setAttribute\("aria-labelledby", "pa-navigation-title"\)/);
  assert.match(source, /role="radiogroup"/);
  assert.match(source, /Lembrar minha preferência/);
  assert.match(source, /showModal\(\)/);
  assert.match(source, /dialog\.close\("continue"\)/);
  assert.match(source, /chooseAnother/);
  assert.match(css, /@media\(max-width:480px\)/);
  assert.match(css, /:focus-visible/);
});

test("Waze uses encoded address-only navigation when verified coordinates are unavailable", async () => {
  const logic = await loadLogic();
  const address = "Av. S\u00e3o Jo\u00e3o, n\u00ba 45, ap. 3 \u2014 Centro & fundos, S\u00e3o Vicente/SP";
  const maps = new URL(logic.buildNavigationUrl("GOOGLE_MAPS", { address }));
  assert.equal(maps.origin, "https://www.google.com");
  assert.equal(maps.searchParams.get("api"), "1");
  assert.equal(maps.searchParams.get("destination"), address);
  const url = new URL(logic.buildNavigationUrl("WAZE", { address }));
  assert.equal(url.origin, "https://waze.com");
  assert.equal(url.pathname, "/ul");
  assert.equal(url.searchParams.get("q"), address);
  assert.equal(url.searchParams.get("navigate"), "yes");
  assert.equal(url.searchParams.has("ll"), false);
});

test("account and anonymous preferences remain isolated and account settings expose ALWAYS_ASK", async () => {
  const { readFile } = require("node:fs/promises");
  const source = await readFile(resolve(__dirname, "../../public/components/navigation-preferences.js"), "utf8");
  const settings = await readFile(resolve(__dirname, "../../public/pages/perfil.html"), "utf8");
  assert.match(source, /const authenticated = obterEstadoSessao\(\) === "authenticated"/);
  assert.match(source, /fetchAutenticado\("\/usuario\/preferencias\/navegacao"/);
  assert.match(source, /writeLocalPreference\(normalized\)/);
  assert.match(source, /sessionVersion !== preferenceSessionVersion/);
  assert.match(source, /portoajuda:sessao-autenticada/);
  assert.match(source, /portoajuda:sessao-anonima/);
  assert.match(settings, /<option value="ALWAYS_ASK">Perguntar sempre<\/option>/);
  assert.match(settings, /id="pa-navigation-save"/);
});

test("modal cancellation, provider selection, and explicit remember behavior remain separate", async () => {
  const { readFile } = require("node:fs/promises");
  const source = await readFile(resolve(__dirname, "../../public/components/navigation-preferences.js"), "utf8");
  assert.match(source, /<form method="dialog"/);
  assert.match(source, /type="submit" value="cancel"/);
  assert.match(source, /dialog\.addEventListener\("change"/);
  assert.match(source, /modal\.querySelector\("#pa-navigation-remember"\)\.checked = false/);
  assert.match(source, /if \(dialog\.querySelector\("#pa-navigation-remember"\)\.checked\) await saveNavigationPreference\(selected\)/);
  assert.match(source, /event\.key === "Escape"/);
  assert.match(source, /target\?\.isConnected/);
  assert.match(source, /navigationOpening \|\| dialog\?\.open/);
  assert.match(source, /navigationConfirmationInProgress/);
});

test("invalid navigation destinations are reported through the site notification system", async () => {
  const { readFile } = require("node:fs/promises");
  const source = await readFile(resolve(__dirname, "../../public/components/navigation-preferences.js"), "utf8");
  assert.match(source, /validateNavigationDestination\(destination\)/);
  assert.match(source, /notificarToast\(error\.message \|\| "O destino n\u00e3o \u00e9 v\u00e1lido para navega\u00e7\u00e3o\."\s*,\s*\{ tipo: "aviso" \}\)/);
});
