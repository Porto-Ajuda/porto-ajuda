const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");
const test = require("node:test");
const assert = require("node:assert/strict");

const read = path => readFile(resolve(__dirname, "../..", path), "utf8");

async function carregarHelper() {
    const source = (await read("public/components/certificado-pdf.js"))
        .replace('import { fetchAutenticado, sessaoInvalidaConfirmada } from "./api.js";',
            "const fetchAutenticado = globalThis.__fetchAutenticado; const sessaoInvalidaConfirmada = () => false;");
    return import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
}

const pdfResponse = (body = "%PDF-1.7\ncertificado", contentType = "application/pdf") => ({
    ok: true,
    status: 200,
    headers: new Headers({ "Content-Type": contentType }),
    blob: async () => new Blob([body], { type: contentType })
});

test("certificate fetch uses stable authenticated endpoint with download response and validates PDF", async () => {
    const { obterCertificadoPdf } = await carregarHelper();
    let request;
    const blob = await obterCertificadoPdf(7, async (path, options) => {
        request = { path, options };
        return pdfResponse();
    });
    assert.equal(request.path, "/usuario/candidaturas/7/certificado?download=true");
    assert.equal(request.options.headers.Accept, "application/pdf");
    assert.equal(blob.type, "application/pdf");
});

test("certificate endpoint errors and HTML responses produce meaningful errors", async t => {
    const { obterCertificadoPdf } = await carregarHelper();
    for (const scenario of [
        { name: "expired session", response: { ok: false, status: 401 }, message: /sessão expirou/i },
        { name: "missing certificate", response: { ok: false, status: 404 }, message: /não está disponível/i },
        { name: "HTML error page", response: pdfResponse("<html>error</html>", "text/html"), message: /PDF válido/i }
    ]) {
        await t.test(scenario.name, async () => {
            await assert.rejects(obterCertificadoPdf(7, async () => scenario.response), scenario.message);
        });
    }
});

test("PDF download removes its anchor and revokes its temporary URL", async () => {
    const { baixarBlobPdf } = await carregarHelper();
    const events = [];
    const anchor = {
        click() { events.push("click"); },
        remove() { events.push("remove"); }
    };
    const documentRef = {
        body: { appendChild(node) { assert.equal(node, anchor); events.push("append"); } },
        createElement() { return anchor; }
    };
    let revoke;
    baixarBlobPdf(new Blob(["%PDF-1.7"]), "certificado.pdf", {
        documentRef,
        urlApi: { createObjectURL() { return "blob:certificate"; }, revokeObjectURL(url) { events.push(`revoke:${url}`); } },
        schedule(callback, delay) { revoke = callback; assert.equal(delay, 1000); }
    });
    assert.equal(anchor.href, "blob:certificate");
    assert.equal(anchor.download, "certificado.pdf");
    assert.deepEqual(events, ["append", "click", "remove"]);
    revoke();
    assert.equal(events.at(-1), "revoke:blob:certificate");
});

test("certificate preview route validates IDs and opens on the frontend origin", async () => {
    const { caminhoVisualizacaoCertificado } = await carregarHelper();
    assert.equal(caminhoVisualizacaoCertificado(42), "/pages/certificado.html?candidaturaId=42");
    assert.throws(() => caminhoVisualizacaoCertificado("42&returnTo=https://evil.test"), /inválido/i);
    assert.throws(() => caminhoVisualizacaoCertificado("2147483648"), /inválido/i);
    assert.throws(() => caminhoVisualizacaoCertificado("../42"), /inválido/i);
});

test("both profile surfaces gate certificates on completed activity and availability", async () => {
    const [historyLogic, profile, candidatures] = await Promise.all([
        read("public/components/perfil-historico-logic.js"),
        read("public/components/perfil-historico.js"),
        read("public/components/minhas-candidaturas.js")
    ]);
    assert.match(historyLogic, /item\.status === "CONCLUIDA" && item\.certificadoDisponivel/);
    assert.match(historyLogic, /Visualizar certificado/);
    assert.match(historyLogic, /Baixar certificado/);
    assert.match(profile, /onVisualizar/);
    assert.match(candidatures, /item\.status === "CONCLUIDA" && item\.certificadoDisponivel/);
    assert.match(candidatures, /window\.open\(caminhoVisualizacaoCertificado\(item\.id\), "_blank", "noopener,noreferrer"\)/);
    assert.match(candidatures, /obterCertificadoPdf\(candidaturaId\)/);
});

test("certificate helper uses API session refresh path without a direct API URL", async () => {
    const [helper, api, source] = await Promise.all([
        read("public/components/certificado-pdf.js"),
        read("public/components/api.js"),
        read("public/components/minhas-candidaturas.js")
    ]);
    assert.match(helper, /fetcher\(caminhoCertificado/);
    assert.match(api, /renovarAccessToken\(\)/);
    assert.doesNotMatch(source, /API\.replace\([^\n]*certificado/);
});

test("frontend certificate page authenticates, validates, renders a Blob and routes expired sessions through login", async () => {
    const [page, viewer, helper] = await Promise.all([
        read("public/pages/certificado.html"),
        read("public/components/certificado-viewer.js"),
        read("public/components/certificado-pdf.js")
    ]);
    assert.match(page, /id="certificado-pdf"[^>]*hidden/);
    assert.match(viewer, /obterCertificadoPdf\(id\)/);
    assert.match(viewer, /viewer\.src = objectUrl/);
    assert.match(viewer, /URL\.revokeObjectURL\(objectUrl\)/);
    assert.match(viewer, /error\?\.status === 401/);
    assert.match(viewer, /pages\/login\.html\?retorno=/);
    assert.match(helper, /fetchAutenticado/);
    assert.match(helper, /response\.status/);
    assert.match(helper, /application\/pdf/);
    assert.match(helper, /%PDF-/);
});

test("login returns only to a valid same-origin certificate destination", async () => {
    const source = await read("public/components/login-redirect.js");
    const url = `data:text/javascript;base64,${Buffer.from(source).toString("base64")}`;
    const { destinoSeguroAposLogin } = await import(url);
    const origin = "https://www.portoajuda.com.br";
    const target = "/pages/certificado.html?candidaturaId=42";
    assert.equal(destinoSeguroAposLogin(`?retorno=${encodeURIComponent(target)}`, origin), target);
    assert.equal(destinoSeguroAposLogin(`?retorno=${encodeURIComponent("/pages/certificado?candidaturaId=42")}`, origin), "/pages/certificado?candidaturaId=42");
    assert.equal(destinoSeguroAposLogin(`?retorno=${encodeURIComponent("//evil.example")}`, origin), "/");
    assert.equal(destinoSeguroAposLogin(`?retorno=${encodeURIComponent("/pages/certificado.html?candidaturaId=4&next=https://evil.example")}`, origin), "/");
    assert.equal(destinoSeguroAposLogin(`?retorno=${encodeURIComponent("/pages/certificado.html?candidaturaId=NaN")}`, origin), "/");
});

