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
