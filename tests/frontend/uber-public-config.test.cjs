const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs/promises");
const path = require("node:path");
const config = require("../../scripts/generate-public-config.cjs");

const clientId = "kSml0a-TQaep5H-9sB6WTLkIgvADmVRA";

test("public Uber configuration resolves the build environment before local dotenv", () => {
  assert.equal(config.resolveClientId({
    env: { PORTO_AJUDA_UBER_CLIENT_ID: clientId },
    dotEnv: "PORTO_AJUDA_UBER_CLIENT_ID=local-value",
    production: true
  }), clientId);
});

test("production build does not silently use a local dotenv value", () => {
  assert.equal(config.resolveClientId({ env: { NODE_ENV: "production" }, dotEnv: `PORTO_AJUDA_UBER_CLIENT_ID=${clientId}`, production: true }), "");
});

test("local public config reads the configured dotenv key and emits only the public ID", () => {
  const resolved = config.resolveClientId({ env: {}, dotEnv: `DB_PASSWORD=must-not-leak\nPORTO_AJUDA_UBER_CLIENT_ID=${clientId}`, production: false });
  const generated = config.buildPublicConfig(resolved);
  assert.match(generated, new RegExp(clientId));
  assert.doesNotMatch(generated, /DB_PASSWORD|must-not-leak|CLIENT_SECRET|ACCESS_TOKEN/);
});

test("invalid public client ID is rejected instead of emitted as JavaScript", () => {
  assert.throws(() => config.resolveClientId({ env: { PORTO_AJUDA_UBER_CLIENT_ID: "bad\";alert(1)//" }, production: true }), /deve conter somente/);
});

test("Uber Application ID is passed through the existing Universal Deep Link contract", async () => {
  const source = await fs.readFile(path.resolve(__dirname, "../../public/components/navigation-preferences-logic.js"), "utf8");
  const logic = await import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
  const destination = { latitude: -23.96, longitude: -46.33, name: "Instituto Porto Ajuda", address: "Rua São Bento, 12, Santos/SP" };
  const url = new URL(logic.buildNavigationUrl("UBER", destination, { uberClientId: clientId }));
  assert.equal(url.href.startsWith("https://m.uber.com/looking?"), true);
  assert.equal(url.searchParams.get("client_id"), clientId);
  assert.equal(url.searchParams.get("pickup"), "my_location");
  assert.deepEqual(JSON.parse(url.searchParams.get("drop[0]")), {
    latitude: -23.96,
    longitude: -46.33,
    addressLine1: "Instituto Porto Ajuda",
    addressLine2: "Rua São Bento, 12, Santos/SP"
  });
});

test("navigation selector enables Uber only when its public ID and verified coordinates are available", async () => {
  const source = await fs.readFile(path.resolve(__dirname, "../../public/components/navigation-preferences.js"), "utf8");
  assert.match(source, /const UBER_CLIENT_ID = String\(window\.PORTO_AJUDA_UBER_CLIENT_ID \|\| ""\)\.trim\(\)/);
  assert.match(source, /!normalized\.coords \? "O Uber exige coordenadas verificadas/);
  assert.match(source, /uberRadio\.disabled = Boolean\(uberUnavailableReason\)/);
});

test("all navigation entry pages load runtime config before navigation modules", async () => {
  const root = path.resolve(__dirname, "../../public/pages");
  for (const file of ["catalogo.html", "ong-profile.html", "proximity.html", "perfil.html"]) {
    const html = await fs.readFile(path.join(root, file), "utf8");
    const runtime = html.indexOf("../runtime-config.js");
    assert.notEqual(runtime, -1, `${file} must load generated public config`);
    const entryModule = {
      "catalogo.html": "catalogo.js",
      "ong-profile.html": "ong-profile.js",
      "proximity.html": "proximity.js",
      "perfil.html": "navigation-preferences.js"
    }[file];
    const navigationModule = html.indexOf(entryModule);
    assert.ok(runtime < navigationModule, `${file} must load config before navigation code`);
  }
});
