const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");
const { test } = require("node:test");
const assert = require("node:assert/strict");

async function loadModule(relativePath) {
    const source = await readFile(resolve(__dirname, "../../public/components", relativePath), "utf8");
    return import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
}

test("catalog search normalizes accents, case, punctuation and whitespace for every feed type", async () => {
    const { corresponderTextoBusca } = await loadModule("proximity-filter.js");
    const records = {
        ongs: ["Casa da Esperança", "Santos", "Saúde"],
        publicacoes: ["Histórias da Casa da Esperança", "Notícias da ONG"],
        voluntariado: ["Apoie a Casa da Esperança", "Vagas abertas"],
        doacoes: ["Campanha da Casa da Esperança", "Meta de arrecadação"]
    };
    const variations = [
        "Casa da Esperança",
        "casa da esperanca",
        "CASA DA ESPERANÇA",
        "Casa-da,Esperança",
        "Casa   da   Esperança",
        "  Casa da Esperança  ",
        "CÁSÁDÃÉSPÉRÃNÇÃ",
        "casadaesperanca"
    ];

    for (const [kind, fields] of Object.entries(records)) {
        for (const query of variations) {
            assert.equal(corresponderTextoBusca(fields, query), true, `${kind}: ${query}`);
        }
    }
});

test("unspaced fallback does not match a query assembled from separate fields or unrelated words", async () => {
    const { corresponderTextoBusca } = await loadModule("proximity-filter.js");

    assert.equal(corresponderTextoBusca(["Casa", "da", "Esperança"], "casadaesperanca"), false);
    assert.equal(corresponderTextoBusca(["Casa da Escola"], "Casa-da,Esperança"), false);
});

test("the catalog routes all four content kinds through the shared search matcher", async () => {
    const source = await readFile(resolve(__dirname, "../../public/components/catalogo.js"), "utf8");

    assert.match(source, /import \{ corresponderTextoBusca \} from "\.\/proximity-filter\.js"/);
    assert.match(source, /if \(term && !corresponderTextoBusca\(searchable\(item\), term\)\) return false/);
    assert.match(source, /ongs: \{[^\n]+kind: "ongs"/);
    assert.match(source, /publicacoes: \{[^\n]+kind: "posts"/);
    assert.match(source, /voluntariado: \{[^\n]+kind: "volunteer"/);
    assert.match(source, /doacoes: \{[^\n]+kind: "donations"/);
});
