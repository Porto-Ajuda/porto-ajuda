const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");
const test = require("node:test");
const assert = require("node:assert/strict");

const read = path => readFile(resolve(__dirname, "../..", path), "utf8");

async function carregarLogica() {
    const durationSource = await read("public/components/volunteer-duration.js");
    const durationUrl = `data:text/javascript;base64,${Buffer.from(durationSource).toString("base64")}`;
    const source = (await read("public/components/perfil-historico-logic.js"))
        .replace('import { formatDurationHours } from "./volunteer-duration.js";',
            `const { formatDurationHours } = await import("${durationUrl}");`);
    return import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
}

test("profile history maps authenticated opportunity records without presenting applications as completed work", async () => {
    const { calcularVisibilidadeHistorico, criarRegistroHistorico, mapearCandidaturaHistorico, normalizarPaginaCandidaturas } = await carregarLogica();
    const page = normalizarPaginaCandidaturas({
        content: [{
            id: 19, postId: 30, oscId: 7, tituloOportunidade: "Mutirão sintético", nomeOsc: "ONG sintética",
            dataCandidatura: "2026-11-01", status: "APROVADA", mensagem: "Não deve ser copiada para o histórico",
            modalidade: "PRESENCIAL", cidade: "Santos", bairro: "Centro", dataInicio: "2026-11-10",
            dataFim: "2026-11-20", oportunidadePublica: true
        }],
        number: 0, totalPages: 1, totalElements: 1
    });

    assert.equal(page.content.length, 1);
    assert.equal(page.content[0].tipo, "voluntariado");
    assert.equal(page.content[0].titulo, "Mutirão sintético");
    assert.equal(page.content[0].statusLabel, "Aprovada");
    assert.equal(page.content[0].modalidadeLabel, "Presencial");
    assert.equal(page.content[0].link, "/?candidaturaPost=30&candidaturaOsc=7");
    assert.deepEqual(page.availableTypes, ["voluntariado"]);
    assert.equal(Object.hasOwn(page.content[0], "mensagem"), false);

    class ElementoFalso {
        constructor(tag) { this.tag = tag; this.children = []; this.dataset = {}; this._textContent = ""; this.attributes = {}; }
        get textContent() { return this._textContent + this.children.map(child => child.textContent || "").join(""); }
        set textContent(value) { this._textContent = value; }
        append(...children) { this.children.push(...children); }
        addEventListener() {}
        setAttribute(name, value) { this.attributes[name] = value; }
        removeAttribute(name) { delete this.attributes[name]; }
    }
    const documentoFalso = {
        createElement: tag => new ElementoFalso(tag),
        createTextNode: textContent => ({ textContent })
    };
    const rendered = criarRegistroHistorico(documentoFalso, page.content[0]);
    assert.equal(rendered.tag, "li");
    assert.equal(rendered.dataset.tipo, "voluntariado");
    assert.equal(rendered.children[0].children[0].textContent, "Mutirão sintético");
    assert.equal(rendered.children[0].children[1].textContent, "Aprovada");
    assert.equal(rendered.children[1].textContent, "ONG: ONG sintética");
    assert.match(rendered.children[2].textContent, /Candidatura enviada em/);
    assert.equal(rendered.children.filter(child => /Candidatura enviada em/.test(child.textContent)).length, 1);
    assert.equal(rendered.children.at(-1).href, "/?candidaturaPost=30&candidaturaOsc=7");

    const closed = mapearCandidaturaHistorico({ id: 20, dataCandidatura: "2026-10-10", status: "DESISTIU", oportunidadePublica: false });
    assert.equal(closed.statusLabel, "Cancelada");
    assert.equal(closed.link, null);

    assert.deepEqual(calcularVisibilidadeHistorico(0, []), {
        hasRecords: false, availableTypes: [], showTypeFilters: false
    });
    assert.deepEqual(calcularVisibilidadeHistorico(4, ["voluntariado"]), {
        hasRecords: true, availableTypes: ["voluntariado"], showTypeFilters: false
    });
    assert.deepEqual(calcularVisibilidadeHistorico(4, ["voluntariado", "doacao", "inventado"]), {
        hasRecords: true, availableTypes: ["voluntariado", "doacao"], showTypeFilters: true
    });
});

test("completed volunteer history uses recorded dates and hours and exposes only the authenticated certificate route", async () => {
    const { criarRegistroHistorico, mapearCandidaturaHistorico } = await carregarLogica();
    const item = mapearCandidaturaHistorico({
        id: 29, tituloOportunidade: "Atividade concluída", nomeOsc: "ONG", status: "CONCLUIDA",
        dataCandidatura: "2026-10-01", dataConclusao: "2026-10-18", horasRealizadas: 4.5,
        certificadoDisponivel: true, oportunidadePublica: false
    });
    assert.equal(item.statusLabel, "Concluída");
    assert.equal(item.dataConclusao, "18 de out. de 2026");
    assert.equal(item.horasRealizadas, 4.5);
    assert.equal(item.link, null);

    class ElementoFalso {
        constructor(tag) { this.tag = tag; this.children = []; this.dataset = {}; this._textContent = ""; this.attributes = {}; }
        get textContent() { return this._textContent + this.children.map(child => child.textContent || "").join(""); }
        set textContent(value) { this._textContent = value; }
        append(...children) { this.children.push(...children); }
        addEventListener() {}
        setAttribute(name, value) { this.attributes[name] = value; }
        removeAttribute(name) { delete this.attributes[name]; }
    }
    const documentFake = { createElement: tag => new ElementoFalso(tag), createTextNode: textContent => ({ textContent }) };
    const record = criarRegistroHistorico(documentFake, item);
    assert.ok(record.children.some(child => child.textContent.includes("04:30 realizadas")));
    const botoes = record.children.filter(child => child.tag === "button");
    assert.equal(botoes.length, 2);
    const textos = botoes.map(b => b.textContent);
    assert.ok(textos.includes("Baixar certificado"));
    assert.ok(textos.includes("Visualizar certificado"));
});

test("profile history keeps real filters, uses the owner-scoped paged API and exposes explicit loading/error/unavailable states", async () => {
    const [history, filters, page, controller, service] = await Promise.all([
        read("public/components/perfil-historico.js"),
        read("public/components/filtros-perfil.js"),
        read("public/pages/perfil.html"),
        read("backend/src/main/java/com/portoajuda/aplicacao_osc/controller/CandidaturaVoluntariadoController.java"),
        read("backend/src/main/java/com/portoajuda/aplicacao_osc/service/CandidaturaVoluntariadoService.java")
    ]);

    assert.match(history, /fetchAutenticado\(`\/usuario\/candidaturas\?page=\$\{page\}&size=\$\{PAGE_SIZE\}`,/);
    assert.match(page, /Carregar mais candidaturas/);
    assert.match(filters, /porto:historico-perfil-atualizado/);
    assert.match(page, /data-filtro="tudo"/);
    assert.match(page, /data-filtro="doacao"/);
    assert.match(page, /data-filtro="voluntariado"/);
    assert.match(page, /id="registro-carregando"/);
    assert.match(page, /id="registro-erro"/);
    assert.match(page, /id="registro-doacoes-indisponivel"/);
    assert.match(page, /data-activity-history-content/);
    assert.match(page, /id="registro-sem-atividades"/);
    assert.match(page, /id="registro-total-horas-concluidas"/);
    assert.match(page, /id="registro-total-doacoes-vaquinha"/);
    assert.match(page, /Doações diretas ainda não são conciliadas/);
    assert.doesNotMatch(page, /ainda não disponibiliza horas concluídas/);
    assert.doesNotMatch(page, /baixar-registro|Baixar Registro/);
    assert.match(await read("public/styles/perfil.css"), /repeat\(3, minmax\(0, 1fr\)\)/);
    assert.match(history, /if \(areaHistorico\) areaHistorico\.hidden = !visibility\.hasRecords/);
    assert.match(filters, /grupoFiltrosTipo\.hidden = tiposDisponiveis\.length <= 1/);
    assert.doesNotMatch(page, /Instituto Esperança|Campanha do Agasalho|R\$ 1\.800|12 horas/);
    assert.match(controller, /@AuthenticationPrincipal Usuario usuario/);
    assert.match(controller, /candidaturaService\.listarMinhas\(usuario, pageable\)/);
    assert.match(service, /findAllByUsuario_IdOrderByDataCandidaturaDesc\(usuario\.getId\(\), paginacao\)/);
    assert.doesNotMatch(history, /usuarioId|userId/);
});

test("history creates download and preview buttons for available certificates instead of navigating links", async () => {
    const history = await read("public/components/perfil-historico-logic.js");
    const controller = await read("public/components/perfil-historico.js");

    assert.match(history, /Baixar certificado/);
    assert.match(history, /Visualizar certificado/);
    assert.match(controller, /window\.open\(caminhoVisualizacaoCertificado\(candidaturaId\), "_blank", "noopener,noreferrer"\)/);
    assert.match(await read("public/components/certificado-pdf.js"), /\?download=true/);
    assert.match(controller, /certificado-voluntariado-\$\{candidaturaId\}\.pdf/);
});

test("history certificate buttons are buttons not anchor tags that navigate away", async () => {
    const { criarRegistroHistorico, mapearCandidaturaHistorico } = await carregarLogica();
    const item = mapearCandidaturaHistorico({
        id: 7, dataCandidatura: "2026-10-01", status: "CONCLUIDA",
        certificadoDisponivel: true, oportunidadePublica: false
    });

    class ElementoFalso {
        constructor(tag) { this.tag = tag; this.children = []; this.dataset = {}; this._textContent = ""; this.attributes = {}; }
        get textContent() { return this._textContent + this.children.map(child => child.textContent || "").join(""); }
        set textContent(value) { this._textContent = value; }
        append(...children) { this.children.push(...children); }
        addEventListener() {}
        setAttribute(name, value) { this.attributes[name] = value; }
        removeAttribute(name) { delete this.attributes[name]; }
    }
    const documentoFalso = {
        createElement: tag => new ElementoFalso(tag),
        createTextNode: textContent => ({ textContent }),
        body: { appendChild: () => {}, removeChild: () => {} }
    };
    const rendered = criarRegistroHistorico(documentoFalso, item);

    const botoes = rendered.children.filter(child => child.tag === "button");
    assert.equal(botoes.length, 2);
    const textos = botoes.map(b => b.textContent);
    assert.ok(textos.includes("Baixar certificado"));
    assert.ok(textos.includes("Visualizar certificado"));

    const links = rendered.children.filter(child => child.tag === "a" && child.textContent.includes("certificado"));
    assert.equal(links.length, 0);

    const baixar = botoes.find(b => b.textContent.includes("Baixar"));
    const visualizar = botoes.find(b => b.textContent.includes("Visualizar"));
    assert.ok(baixar.className.includes("certificado-botao-baixar"));
    assert.ok(visualizar.className.includes("certificado-botao-visualizar"));
    assert.equal(baixar.dataset.candidaturaId, "7");
    assert.equal(visualizar.dataset.candidaturaId, "7");
});

test("logic module does not reference undefined $ or fetchAutenticado", async () => {
    const history = await read("public/components/perfil-historico-logic.js");
    assert.doesNotMatch(history, /\$\b/);
    assert.doesNotMatch(history, /fetchAutenticado/);
});

test("certificate download callback is wired in perfil-historico", async () => {
    const history = await read("public/components/perfil-historico.js");
    assert.match(history, /onBaixar/);
    assert.match(history, /onVisualizar/);
    assert.match(history, /baixarCertificado/);
    assert.match(history, /visualizarCertificado/);
    assert.match(history, /downloadEmAndamento/);
    assert.match(history, /certificado-voluntariado-\$\{candidaturaId\}\.pdf/);
});

test("certificate preview opens the authenticated frontend route in a new tab", async () => {
    const history = await read("public/components/perfil-historico.js");
    assert.match(history, /window\.open\(caminhoVisualizacaoCertificado\(candidaturaId\), "_blank", "noopener,noreferrer"\)/);
    assert.doesNotMatch(history, /window\.open\("about:blank"/);
});

test("ordenarPorDataEventoDesc coloca registros mais novos primeiro", async () => {
    const { ordenarPorDataEventoDesc } = await carregarLogica();

    const itens = [
        { dataEvento: "2026-10-01", id: 1, tipo: "voluntariado" },
        { dataEvento: "2026-11-15", id: 2, tipo: "voluntariado" },
        { dataEvento: "2026-11-01", id: 3, tipo: "doacao" },
        { dataEvento: "2026-09-20", id: 4, tipo: "voluntariado" },
    ];

    const ordenados = ordenarPorDataEventoDesc(itens);

    assert.equal(ordenados[0].id, 2);
    assert.equal(ordenados[0].dataEvento, "2026-11-15");
    assert.equal(ordenados[1].id, 3);
    assert.equal(ordenados[1].dataEvento, "2026-11-01");
    assert.equal(ordenados[2].id, 1);
    assert.equal(ordenados[2].dataEvento, "2026-10-01");
    assert.equal(ordenados[3].id, 4);
    assert.equal(ordenados[3].dataEvento, "2026-09-20");
});

test("ordenarPorDataEventoDesc mescla candidaturas e doacoes por cronologia", async () => {
    const { ordenarPorDataEventoDesc } = await carregarLogica();

    const itens = [
        { dataEvento: "2026-10-10", id: 10, tipo: "voluntariado" },
        { dataEvento: "2026-11-05", id: 20, tipo: "doacao" },
        { dataEvento: "2026-10-25", id: 30, tipo: "voluntariado" },
        { dataEvento: "2026-11-20", id: 40, tipo: "doacao" },
    ];

    const ordenados = ordenarPorDataEventoDesc(itens);

    assert.equal(ordenados[0].id, 40);
    assert.equal(ordenados[0].tipo, "doacao");
    assert.equal(ordenados[1].id, 20);
    assert.equal(ordenados[1].tipo, "doacao");
    assert.equal(ordenados[2].id, 30);
    assert.equal(ordenados[2].tipo, "voluntariado");
    assert.equal(ordenados[3].id, 10);
    assert.equal(ordenados[3].tipo, "voluntariado");
});

test("ordenarPorDataEventoDesc usa id como desempate deterministico para datas iguais", async () => {
    const { ordenarPorDataEventoDesc } = await carregarLogica();

    const itens = [
        { dataEvento: "2026-11-01", id: 5, tipo: "voluntariado" },
        { dataEvento: "2026-11-01", id: 1, tipo: "doacao" },
        { dataEvento: "2026-11-01", id: 9, tipo: "voluntariado" },
    ];

    const ordenados = ordenarPorDataEventoDesc(itens);

    assert.equal(ordenados[0].id, 9);
    assert.equal(ordenados[1].id, 5);
    assert.equal(ordenados[2].id, 1);
});

test("ordenarPorDataEventoDesc trata datas ausentes e invalidas com seguranca", async () => {
    const { ordenarPorDataEventoDesc } = await carregarLogica();

    const itens = [
        { dataEvento: null, id: 1, tipo: "voluntariado" },
        { dataEvento: "2026-11-01", id: 2, tipo: "voluntariado" },
        { dataEvento: "", id: 3, tipo: "doacao" },
        { dataEvento: "data-invalida", id: 4, tipo: "doacao" },
        { dataEvento: "2026-10-15", id: 5, tipo: "voluntariado" },
    ];

    const ordenados = ordenarPorDataEventoDesc(itens);

    assert.equal(ordenados[0].id, 2);
    assert.equal(ordenados[1].id, 5);
    assert.equal(ordenados[2].id, 4);
    assert.equal(ordenados[3].id, 3);
    assert.equal(ordenados[4].id, 1);
});

test("mapearCandidaturaHistorico nao usa dataConclusao ou periodo planejado como criterio de ordenacao", async () => {
    const { mapearCandidaturaHistorico } = await carregarLogica();

    const item = mapearCandidaturaHistorico({
        id: 50,
        dataCandidatura: "2026-10-01",
        dataConclusao: "2026-12-01",
        dataInicio: "2026-11-01",
        dataFim: "2026-11-30",
        status: "CONCLUIDA",
        oportunidadePublica: false,
    });

    assert.equal(item.data, "2026-10-01");
    assert.equal(item.dataConclusao, "01 de dez. de 2026");
    assert.equal(item.inicio, "01 de nov. de 2026");
    assert.equal(item.encerramento, "30 de nov. de 2026");
});
