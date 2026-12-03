const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");
const test = require("node:test");
const assert = require("node:assert/strict");

const read = path => readFile(resolve(__dirname, "../..", path), "utf8");

async function carregarDownloader() {
    const source = await read("public/components/perfil-relatorio-pdf.js");
    return import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
}

function criarBotao() {
    const label = { textContent: "Baixar relatório em PDF" };
    const attributes = new Map();
    return {
        disabled: false,
        dataset: {},
        label,
        attributes,
        setAttribute(name, value) { attributes.set(name, value); },
        removeAttribute(name) { attributes.delete(name); },
        querySelector(selector) { return selector === "[data-pdf-download-label]" ? label : null; }
    };
}

function criarStatus() {
    return { textContent: "", hidden: true, dataset: {} };
}

function criarDocumentoFake() {
    const anchors = [];
    return {
        anchors,
        body: {
            appendChild(anchor) { anchors.push(anchor); anchor.attached = true; }
        },
        createElement(tag) {
            assert.equal(tag, "a");
            const anchor = {
                style: {},
                clicked: false,
                removed: false,
                setAttribute() {},
                click() { this.clicked = true; },
                remove() { this.removed = true; this.attached = false; }
            };
            return anchor;
        }
    };
}

function respostaPdf(body = "%PDF-1.7\nconteudo sintetico", contentType = "application/pdf") {
    const blob = new Blob([body], { type: contentType });
    return {
        ok: true,
        status: 200,
        headers: new Headers({ "Content-Type": contentType }),
        blob: async () => blob
    };
}

test("export action is at the bottom of Registro and has accessible, themed copy", async () => {
    const [page, history, css] = await Promise.all([
        read("public/pages/perfil.html"),
        read("public/components/perfil-historico.js"),
        read("public/styles/perfil.css")
    ]);
    const buttonIndex = page.indexOf('id="registro-baixar-relatorio-pdf"');
    const timelineIndex = page.indexOf('id="linha-tempo-registros"');
    const loadMoreIndex = page.indexOf('id="registro-carregar-mais"');
    const historyCloseIndex = page.indexOf('id="registro-sem-atividades"');
    const historyIndex = page.indexOf('<section id="area-historico-atividades"');
    const innerHistoryClose = page.indexOf("</section>", historyIndex);
    const areaHistoryClose = page.indexOf("</section>", innerHistoryClose + "</section>".length);
    assert.ok(buttonIndex > timelineIndex && buttonIndex > loadMoreIndex && buttonIndex > historyCloseIndex);
    assert.ok(areaHistoryClose < buttonIndex, "report control stays outside the conditionally hidden activity list");
    assert.match(page, /Baixar relatório em PDF/);
    assert.match(page, /Inclui as atividades filtradas, gráficos e certificados disponíveis/);
    assert.match(page, /fa-file-arrow-down/);
    assert.match(page, /id="registro-relatorio-status"[^>]*role="status"[^>]*aria-live="polite"/);
    assert.match(history, /obterFiltrosRegistro\(\)/);
    assert.match(history, /baixarRelatorioPdf\(/);
    assert.match(history, /definirAbaDisponivel\("aba-registro", true\)/);
    assert.match(css, /\.registro-exportar-relatorio__botao:focus-visible/);
    assert.match(css, /\.registro-exportar-relatorio__botao:disabled/);
    assert.match(css, /@media \(max-width: 650px\)/);
});

test("serializes all activity types and date filter combinations without pagination", async () => {
    const { serializarFiltrosRelatorioPdf } = await carregarDownloader();
    assert.equal(serializarFiltrosRelatorioPdf({
        activityType: "tudo", timeZone: "America/Sao_Paulo"
    }), "activityType=tudo&timeZone=America%2FSao_Paulo");

    const volunteering = new URLSearchParams(serializarFiltrosRelatorioPdf({
        activityType: "voluntariado", year: "2026", month: "04", day: "09", timeZone: "America/Sao_Paulo"
    }));
    assert.deepEqual([...volunteering.entries()], [
        ["activityType", "voluntariado"], ["year", "2026"], ["month", "04"],
        ["day", "09"], ["timeZone", "America/Sao_Paulo"]
    ]);

    const donations = new URLSearchParams(serializarFiltrosRelatorioPdf({
        activityType: "doacao", year: "2025", month: "11", timeZone: "UTC"
    }));
    assert.equal(donations.get("activityType"), "doacao");
    assert.equal(donations.get("year"), "2025");
    assert.equal(donations.get("month"), "11");
    assert.equal(donations.has("day"), false);
    assert.equal(donations.get("timeZone"), "UTC");
    assert.throws(() => serializarFiltrosRelatorioPdf({ activityType: "outro" }), /tipo de atividade/i);
});

test("active type and date filters are exposed from the filter controller state, not rendered cards", async () => {
    const originalDocument = globalThis.document;
    const originalOption = globalThis.Option;

    class FakeElement {
        constructor({ dataset = {}, value = "", options = null } = {}) {
            this.dataset = dataset;
            this.value = value;
            this.options = options || [];
            this.attributes = new Map();
            this.listeners = {};
            this.children = [];
            this.hidden = false;
            this.textContent = "";
            this.classList = { toggle() {} };
            this.inert = false;
        }
        addEventListener(type, callback) { this.listeners[type] = callback; }
        setAttribute(name, value) { this.attributes.set(name, value); }
        getAttribute(name) { return this.attributes.get(name) || null; }
        remove(index) { this.options.splice(index, 1); }
        append(child) { this.options.push(child); }
        querySelectorAll(selector) { return selector === ".registro" ? (this.records || []) : []; }
        querySelector() { return null; }
    }

    const typeGroup = new FakeElement();
    const typeButtons = ["tudo", "doacao", "voluntariado"].map(type => {
        const button = new FakeElement({ dataset: { filtro: type } });
        button.parentElement = typeGroup;
        return button;
    });
    const record = new FakeElement({ dataset: { tipo: "voluntariado", data: "2026-04-09" } });
    const list = new FakeElement({ dataset: {
        availableTypes: JSON.stringify(["voluntariado", "doacao"]), ready: "true", loading: "false",
        error: "false", hasMore: "true", totalRecords: "23"
    } });
    list.records = [record];
    const makeSelect = () => new FakeElement({ options: [{ value: "", textContent: "Todos" }] });
    const elements = {
        "linha-tempo-registros": list,
        "registro-vazio": new FakeElement(),
        "botao-filtro-data": new FakeElement(),
        "painel-filtro-data": new FakeElement(),
        "filtro-ano": makeSelect(),
        "filtro-mes": makeSelect(),
        "filtro-dia": makeSelect(),
        "limpar-filtro-data": new FakeElement(),
        "filtro-badge": new FakeElement(),
        "contador-registros": new FakeElement(),
        "registro-limpar-filtros": new FakeElement(),
        "registro-doacoes-indisponivel": new FakeElement()
    };
    globalThis.Option = class FakeOption {
        constructor(text, value) { this.textContent = text; this.value = String(value); }
    };
    globalThis.document = {
        readyState: "complete",
        querySelectorAll: selector => selector === ".filtro" ? typeButtons : [],
        querySelector: () => new FakeElement(),
        getElementById: id => elements[id] || null,
        addEventListener() {},
        dispatchEvent() {}
    };

    try {
        const source = await read("public/components/filtros-perfil.js");
        const module = await import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
        typeButtons.find(button => button.dataset.filtro === "voluntariado").listeners.click();
        elements["filtro-ano"].value = "2026";
        elements["filtro-mes"].value = "04";
        elements["filtro-dia"].value = "09";
        elements["filtro-dia"].listeners.change();
        const active = module.obterFiltrosRegistro();
        assert.equal(active.activityType, "voluntariado");
        assert.equal(active.year, "2026");
        assert.equal(active.month, "04");
        assert.equal(active.day, "09");
        assert.ok(active.timeZone);
        assert.equal(list.dataset.hasMore, "true", "Filter state is independent from current pagination");
    } finally {
        globalThis.document = originalDocument;
        globalThis.Option = originalOption;
    }
});

test("authenticated downloader requests the complete PDF endpoint and cleans up the object URL", async () => {
    const { baixarRelatorioPdf } = await carregarDownloader();
    const button = criarBotao();
    const status = criarStatus();
    const document = criarDocumentoFake();
    const urls = { created: [], revoked: [], createObjectURL(blob) { this.created.push(blob); return "blob:report-1"; }, revokeObjectURL(url) { this.revoked.push(url); } };
    const callbacks = [];
    let request;
    const success = await baixarRelatorioPdf({
        button, statusElement: status,
        filtros: { activityType: "voluntariado", year: "2026", month: "04", day: "09", timeZone: "America/Sao_Paulo" },
        fetcher: async (path, options) => { request = { path, options }; return respostaPdf(); },
        sessaoInvalidaConfirmada: () => false,
        documentRef: document,
        urlApi: urls,
        schedule: callback => callbacks.push(callback)
    });
    assert.equal(success, true);
    assert.match(request.path, /^\/usuario\/relatorios\/registro\/pdf\?/);
    const params = new URLSearchParams(request.path.split("?")[1]);
    assert.equal(params.get("activityType"), "voluntariado");
    assert.equal(params.get("year"), "2026");
    assert.equal(params.get("month"), "04");
    assert.equal(params.get("day"), "09");
    assert.equal(params.get("timeZone"), "America/Sao_Paulo");
    assert.equal(params.has("page"), false);
    assert.equal(params.has("size"), false);
    assert.equal(request.options.method, "GET");
    assert.equal(request.options.headers.Accept, "application/pdf");
    assert.equal(document.anchors[0].download, "porto-ajuda-relatorio.pdf");
    assert.equal(document.anchors[0].clicked, true);
    assert.equal(document.anchors[0].removed, true);
    assert.equal(button.disabled, false);
    assert.equal(button.label.textContent, "Baixar relatório em PDF");
    assert.equal(status.dataset.estado, "sucesso");
    assert.deepEqual(urls.revoked, []);
    callbacks.forEach(callback => callback());
    assert.deepEqual(urls.revoked, ["blob:report-1"]);
});

test("duplicate clicks are ignored while the authenticated PDF request is pending", async () => {
    const { baixarRelatorioPdf } = await carregarDownloader();
    const button = criarBotao();
    let release;
    let requests = 0;
    const pending = baixarRelatorioPdf({
        button,
        statusElement: criarStatus(),
        filtros: { activityType: "tudo" },
        fetcher: () => { requests++; return new Promise(resolve => { release = resolve; }); },
        documentRef: criarDocumentoFake(),
        urlApi: { createObjectURL: () => "blob:unique", revokeObjectURL() {} },
        schedule() {}
    });
    assert.equal(button.disabled, true);
    assert.equal(await baixarRelatorioPdf({ button, filtros: { activityType: "doacao" } }), false);
    assert.equal(requests, 1);
    release(respostaPdf());
    assert.equal(await pending, true);
});

test("server errors map to safe user messages and restore button state", async t => {
    const { baixarRelatorioPdf } = await carregarDownloader();
    const cases = [
        [400, /filtros selecionados/i], [401, /sess/i], [403, /permiss/i], [413, /limite/i],
        [500, /gerar o relat/i], [503, /temporariamente indispon/i]
    ];
    for (const [statusCode, expected] of cases) {
        await t.test(`HTTP ${statusCode}`, async () => {
            const button = criarBotao();
            const status = criarStatus();
            const notices = [];
            const result = await baixarRelatorioPdf({
                button, statusElement: status, filtros: { activityType: "tudo" },
                fetcher: async () => ({ ok: false, status: statusCode }),
                sessaoInvalidaConfirmada: () => true,
                documentRef: criarDocumentoFake(),
                urlApi: { createObjectURL() { throw new Error("Unexpected object URL"); }, revokeObjectURL() {} },
                notify: (message, options) => notices.push({ message, options })
            });
            assert.equal(result, false);
            assert.match(status.textContent, expected);
            assert.equal(status.dataset.estado, "erro");
            assert.equal(button.disabled, false);
            assert.equal(button.attributes.has("aria-busy"), false);
            assert.equal(notices[0].options.tipo, "erro");
        });
    }
});

test("network failures and invalid PDF responses are reported and never downloaded", async t => {
    const { baixarRelatorioPdf } = await carregarDownloader();
    const scenarios = [
        { name: "network", fetcher: async () => { throw new TypeError("private network detail"); }, message: /conectar/i },
        { name: "content type", fetcher: async () => ({ ok: true, status: 200, headers: new Headers({ "Content-Type": "text/html" }), blob: async () => new Blob(["html"]) }), message: /PDF válido/i },
        { name: "signature", fetcher: async () => respostaPdf("not a pdf"), message: /não parece ser um PDF/i }
    ];
    for (const scenario of scenarios) {
        await t.test(scenario.name, async () => {
            const button = criarBotao();
            const status = criarStatus();
            const document = criarDocumentoFake();
            const result = await baixarRelatorioPdf({
                button, statusElement: status, filtros: { activityType: "tudo" }, fetcher: scenario.fetcher,
                documentRef: document,
                urlApi: { createObjectURL() { throw new Error("Unexpected object URL"); }, revokeObjectURL() {} }
            });
            assert.equal(result, false);
            assert.match(status.textContent, scenario.message);
            assert.equal(document.anchors.length, 0);
            assert.equal(button.disabled, false);
        });
    }
});

test("certificate preview opens the frontend route and certificate download stays on the authenticated API helper", async () => {
    const history = await read("public/components/perfil-historico.js");
    const logic = await read("public/components/perfil-historico-logic.js");
    const helper = await read("public/components/certificado-pdf.js");
    assert.match(history, /baixarCertificado/);
    assert.match(history, /visualizarCertificado/);
    assert.match(history, /obterCertificadoPdf\(candidaturaId\)/);
    assert.match(history, /window\.open\(caminhoVisualizacaoCertificado\(candidaturaId\), "_blank", "noopener,noreferrer"\)/);
    assert.match(helper, /\?download=true/);
    assert.match(logic, /Visualizar certificado/);
    assert.match(logic, /Baixar certificado/);
});

test("report certificate destination uses separate local frontend and production API origins", async () => {
    const [service, properties, apiSelector] = await Promise.all([
        read("backend/src/main/java/com/portoajuda/aplicacao_osc/service/ProfileActivityReportService.java"),
        read("backend/src/main/resources/application.properties"),
        read("public/components/modoBack.js")
    ]);
    assert.match(service, /\/pages\/certificado\.html\?candidaturaId=/);
    assert.match(properties, /app\.frontend-url=\$\{APP_FRONTEND_URL\}/);
    assert.match(properties, /app\.backend-url=\$\{APP_BACKEND_URL\}/);
    assert.match(properties, /app\.public-base-url=\$\{APP_FRONTEND_URL:/);
    assert.match(apiSelector, /hostname === "localhost"/);
    assert.match(apiSelector, /https:\/\/api\.portoajuda\.com\.br/);
});

test("authenticated API keeps credentials and respects an explicit PDF Accept header", async () => {
    const api = await read("public/components/api.js");
    assert.match(api, /if\s*\(!headers\.has\("Accept"\)\)\s*headers\.set\("Accept",\s*"application\/json"\)/);
    assert.match(api, /credentials:\s*"include"/);
    assert.match(api, /renovarAccessToken\(\)/);
});
