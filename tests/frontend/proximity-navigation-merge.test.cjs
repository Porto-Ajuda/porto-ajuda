const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");
const { test } = require("node:test");
const assert = require("node:assert/strict");

const file = relative => readFile(resolve(__dirname, "../..", relative), "utf8");

test("merged proximity map keeps filters and map details while routing through saved navigation preferences", async () => {
  const map = await file("public/components/proximity.js");
  const details = await file("public/components/ongs-painel.js");
  const html = await file("public/pages/proximity.html");
  assert.match(map, /filtrarOngs/);
  assert.match(map, /localizarUsuario/);
  assert.match(map, /calcularDistancia/);
  assert.match(map, /abrirDetalheSeguro/);
  assert.match(details, /openNavigation/);
  assert.match(details, /navigation-preferences\.js/);
  assert.doesNotMatch(details, /maps\.google\.com|google\.com\/maps/);
  assert.match(html, /navigation-preferences\.css/);
  for (const id of ["map", "painel-ongs", "painel-detalhe", "btn-maps", "btn-copiar", "btn-perfil"]) {
    assert.match(html, new RegExp(`id="${id}"`));
  }
});

test("merged detail panel has modal semantics and keyboard close/focus restoration", async () => {
  const html = await file("public/pages/proximity.html");
  const details = await file("public/components/ongs-painel.js");
  assert.match(html, /id="painel-detalhe"[\s\S]*?role="dialog"[\s\S]*?aria-modal="true"/);
  assert.match(details, /event\.key === "Escape"/);
  assert.match(details, /elementoRetornoFoco/);
  assert.match(details, /\.inert = true/);
  assert.match(details, /\.inert = false/);
});
