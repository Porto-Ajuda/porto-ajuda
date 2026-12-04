const fs = require("node:fs");
const path = require("node:path");

const ROOT = path.resolve(__dirname, "..");
const VARIABLE = "PORTO_AJUDA_UBER_CLIENT_ID";
const CLIENT_ID_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;

function readDotEnvValue(source, key = VARIABLE) {
  const line = String(source || "").split(/\r?\n/).find(entry => {
    const match = entry.match(/^\s*(?:export\s+)?([A-Za-z_][A-Za-z0-9_]*)\s*=/);
    return match?.[1] === key;
  });
  if (!line) return "";
  let value = line.slice(line.indexOf("=") + 1).trim();
  if ((value.startsWith('"') && value.endsWith('"')) || (value.startsWith("'") && value.endsWith("'"))) {
    value = value.slice(1, -1);
  }
  return value.trim();
}

function resolveClientId({ env = process.env, dotEnv = "", production = env.NODE_ENV === "production" } = {}) {
  const configured = Object.prototype.hasOwnProperty.call(env, VARIABLE)
    ? String(env[VARIABLE] || "").trim()
    : production ? "" : readDotEnvValue(dotEnv);
  if (!configured) return "";
  if (!CLIENT_ID_PATTERN.test(configured)) {
    throw new Error(`${VARIABLE} deve conter somente letras, números, hífen ou sublinhado.`);
  }
  return configured;
}

function buildPublicConfig(clientId) {
  return `/* Configuração pública gerada no build. Não inclua segredos neste arquivo. */\nwindow.PORTO_AJUDA_UBER_CLIENT_ID = ${JSON.stringify(clientId)};\n`;
}

function generatePublicConfig({ env = process.env, root = ROOT } = {}) {
  let dotEnv = "";
  if (env.NODE_ENV !== "production") {
    try { dotEnv = fs.readFileSync(path.join(root, ".env"), "utf8"); }
    catch (error) { if (error.code !== "ENOENT") throw error; }
  }
  const clientId = resolveClientId({ env, dotEnv, production: env.NODE_ENV === "production" });
  const output = path.join(root, "public", "runtime-config.js");
  fs.writeFileSync(output, buildPublicConfig(clientId), "utf8");
  console.log(clientId ? "Configuração pública do Uber gerada." : "Configuração pública gerada; Uber permanece indisponível sem Client ID.");
  return output;
}

if (require.main === module) generatePublicConfig();

module.exports = { VARIABLE, readDotEnvValue, resolveClientId, buildPublicConfig, generatePublicConfig };
