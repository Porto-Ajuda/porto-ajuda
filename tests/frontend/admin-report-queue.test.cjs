const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");
const test = require("node:test");
const assert = require("node:assert/strict");

const read = path => readFile(resolve(__dirname, "../..", path), "utf8");

async function loadQueue() {
    const source = await read("public/components/admin-report-queue.js");
    return import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
}

function response(payload, status = 200) {
    return { status, ok: status >= 200 && status < 300, json: async () => payload };
}

const payload = (items, totalItens, deslocamento = 0, limite = 25) => ({
    limite, deslocamento, totalItens, itens: items
});

const item = { tipo: "POST", alvoId: 12, titulo: "Publicação", nomeResponsavel: "ONG", pendentes: 1,
    qualificadasNaJanela: 1, protecaoAutomaticaAtiva: false, restricaoAdministrativaAtiva: false,
    denunciaMaisAntiga: "2026-11-24T12:00:00Z" };

test("queue requests keep the separate administrative cookie and send all filters and pagination", async () => {
    const { fetchAdminReportQueuePage } = await loadQueue();
    let call;
    const page = await fetchAdminReportQueuePage({
        apiUrl: "https://api.portoajuda.com.br", offset: 25, limit: 25, tipo: "POST", estado: "PENDING",
        fetcher: async (...args) => { call = args; return response(payload([item], 26, 25)); }
    });
    const url = new URL(call[0]);
    assert.equal(url.pathname, "/admin/denuncias");
    assert.equal(url.searchParams.get("tipo"), "POST");
    assert.equal(url.searchParams.get("estado"), "PENDING");
    assert.equal(url.searchParams.get("offset"), "25");
    assert.equal(url.searchParams.get("limit"), "25");
    assert.equal(call[1].credentials, "include");
    assert.equal(page.itens[0].alvoId, 12);
    assert.equal(page.temProximaPagina, false);
});

test("pending general queue includes unassigned targets and marks pagination from total count", async () => {
    const { fetchAdminReportQueuePage } = await loadQueue();
    const page = await fetchAdminReportQueuePage({
        apiUrl: "http://localhost:8080", fetcher: async () => response(payload([item], 26))
    });
    assert.equal(page.temProximaPagina, true);
    assert.equal(page.totalItens, 26);
});

test("a genuine empty queue is distinct from an inconsistent empty page", async () => {
    const { fetchAdminReportQueuePage } = await loadQueue();
    const empty = await fetchAdminReportQueuePage({
        apiUrl: "http://localhost:8080", fetcher: async () => response(payload([], 0))
    });
    assert.deepEqual(empty.itens, []);
    assert.equal(empty.temProximaPagina, false);
    await assert.rejects(fetchAdminReportQueuePage({
        apiUrl: "http://localhost:8080", fetcher: async () => response(payload([], 8))
    }), error => error.kind === "shape");
});

test("administrative queue preserves API status errors instead of returning an empty page", async t => {
    const { fetchAdminReportQueuePage } = await loadQueue();
    for (const [status, kind] of [[401, "session"], [403, "forbidden"], [500, "request"]]) {
        await t.test(`HTTP ${status}`, async () => {
            await assert.rejects(fetchAdminReportQueuePage({
                apiUrl: "http://localhost:8080", fetcher: async () => response({}, status)
            }), error => error.status === status && error.kind === kind);
        });
    }
});

test("queue refuses malformed backend responses and invalid filters", async () => {
    const { fetchAdminReportQueuePage } = await loadQueue();
    await assert.rejects(fetchAdminReportQueuePage({
        apiUrl: "http://localhost:8080", fetcher: async () => response({ items: [item], totalItems: 1 })
    }), error => error.kind === "shape");
    await assert.rejects(fetchAdminReportQueuePage({
        apiUrl: "http://localhost:8080", tipo: "OTHER", fetcher: async () => response(payload([], 0))
    }), error => error.kind === "request");
});

test("admin screen parses the queue DTO, uses aggregate total for next-page state, and has a retry error state", async () => {
    const source = await read("public/components/admin.js");
    const module = await read("public/components/admin-report-queue.js");
    assert.match(source, /fetchAdminReportQueuePage\(/);
    assert.match(source, /reportNext\.disabled = !page\.temProximaPagina/);
    assert.match(source, /Atualize para tentar novamente/i);
    assert.match(source, /Nenhuma denúncia|Não há denúncias nesta fila/);
    assert.match(module, /credentials: "include"/);
});
