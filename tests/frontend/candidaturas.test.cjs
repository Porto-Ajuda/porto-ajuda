const { readFile } = require("node:fs/promises");
const { resolve } = require("node:path");
const test = require("node:test");
const assert = require("node:assert/strict");

const ler = path => readFile(resolve(__dirname, "../..", path), "utf8");

test("public volunteer viewer exposes participation only for available vacancy records", async () => {
    const script = await ler("public/components/conteudo-publico-modal.js");
    const html = await ler("public/pages/Porto-Ajuda.html");
    assert.match(script, /vaga\.status === "ABERTA"/);
    assert.match(script, /Number\(item\.vaga\.quantidadeVagas\) > 0/);
    assert.match(script, /encerramentoLocal >= hojeLocal/);
    assert.match(script, /window\.conteudoVoluntariadoAtual/);
    assert.match(script, /botaoCandidatar\.hidden = true/);
    assert.match(script, /porto:volunteer-viewer-open/);
    assert.match(await ler("public/components/candidaturas.js"), /\/voluntariado\/vagas\/\$\{encodeURIComponent\(item\.vaga\.id\)\}\/disponibilidade/);
    assert.match(html, /id="btn-modal-candidatar"[^>]+hidden/);
    assert.match(html, /id="dialogo-candidatura"/);
});

test("application submission confirms session and sends one CSRF-protected request without automatic retry", async () => {
    const source = await ler("public/components/candidaturas.js");
    assert.match(source, /fetchAutenticado\("\/usuario\/perfil"/);
    assert.match(source, /obterTokenCSRF\(\)/);
    assert.match(source, /method: "POST"/);
    assert.match(source, /\/voluntariado\/vagas\/\$\{encodeURIComponent\(oportunidadeConfirmada\.vaga\.id\)\}\/candidaturas/);
    assert.match(source, /if \(emEnvio \|\| !oportunidadeConfirmada/);
    assert.match(source, /window\.location\.assign\(`\/login\?retorno=/);
    assert.match(source, /\/minha-candidatura/);
    assert.match(source, /body: JSON\.stringify\(\{ mensagem: null \}\)/);
});

test("my applications UI requests the authenticated user's page and lets pending or accepted applicants cancel", async () => {
    const source = await ler("public/components/minhas-candidaturas.js");
    const profile = await ler("public/pages/perfil.html");
    assert.match(profile, /id="aba-candidaturas"/);
    assert.match(profile, /id="painel-candidaturas"/);
    assert.match(source, /fetchAutenticado\(`\/usuario\/candidaturas\?page=/);
    assert.match(source, /item\.status === "PENDENTE"/);
    assert.match(source, /item\.status === "PENDENTE" \|\| item\.status === "APROVADA"/);
    assert.match(source, /Desistir da vaga/);
    assert.match(source, /open and eligible|aberta e elegível/i);
    assert.match(source, /\/usuario\/candidaturas\/\$\{encodeURIComponent\(id\)\}\/cancelar/);
    assert.match(source, /item\.oportunidadePublica/);
});

test("application decisions and cancellation use the shared styled confirmation modal", async () => {
    const manager = await ler("public/components/candidaturas-ong.js");
    const mine = await ler("public/components/minhas-candidaturas.js");
    const modal = await ler("public/components/confirm-modal.js");
    const css = await ler("public/styles/candidaturas.css");
    assert.match(manager, /import \{ confirmarAcao \} from "\.\/confirm-modal\.js"/);
    assert.match(manager, /textoConfirmar: aprovado \? "Aprovar" : "Rejeitar"/);
    assert.match(mine, /textoConfirmar: participanteAceito \? "Desistir da vaga" : "Cancelar candidatura"/);
    assert.doesNotMatch(manager, /window\.confirm/);
    assert.doesNotMatch(mine, /window\.confirm/);
    assert.match(modal, /export function confirmarAcao/);
    assert.match(modal, /modal\.showModal\(\)/);
    assert.match(modal, /evento\.key !== "Escape"/);
    assert.match(css, /\.modal-confirmacao-osc::backdrop/);
    assert.match(css, /\.modal-confirmacao-acoes \.btn-modal-confirmar/);
});

test("my application metadata is labeled and keeps the existing card and status badge", async () => {
    const source = await ler("public/components/minhas-candidaturas.js");
    const css = await ler("public/styles/candidaturas.css");
    const html = await ler("public/pages/perfil.html");
    assert.match(source, /linhaMeta\("Modalidade"/);
    assert.match(source, /linhaMeta\("Cidade"/);
    assert.match(source, /linhaMeta\("Bairro"/);
    assert.match(source, /item\.dataInicio\) details\.append\(linhaMeta/);
    assert.match(source, /item\.dataFim\) details\.append\(linhaMeta/);
    assert.match(source, /candidatura-usuario-card__data/);
    assert.match(source, /candidatura-status/);
    assert.match(css, /\.candidatura-usuario-card__metadados/);
    assert.match(html, /class="candidaturas-usuario__titulo"/);
});

test("donation amount buttons have styles in the stylesheet loaded by their page", async () => {
    const html = await ler("public/pages/apoie.html");
    const css = await ler("public/styles/apoie.css");
    assert.match(html, /href="\.\.\/styles\/apoie\.css"/);
    assert.match(css, /\.valor-pix,\s*#botao-outro/);
    assert.match(css, /\.valor-pix\.ativo/);
});

test("NGO applicant management reflects backend decision permission and uses specific NGO-scoped APIs", async () => {
    const source = await ler("public/components/candidaturas-ong.js");
    assert.match(source, /\/osc\/\$\{section\.dataset\.oscId \|\| getOscId\(\)\}\/candidaturas/);
    assert.match(source, /item\.status === "PENDENTE" && item\.podeDecidir/);
    assert.match(source, /body: JSON\.stringify\(\{ status \}\)/);
    assert.match(source, /response\.status === 409/);
    assert.match(source, /Atualize a lista para confirmar o estado antes de repetir/);
    assert.match(source, /\[401, 403, 404, 409\]\.includes\(response\.status\)/);
    assert.match(source, /await load\(button\.closest\("\[data-candidaturas-ong\]"\)\)/);
});

test("management can filter existing candidate flow by opportunity and records actual completion", async () => {
    const manager = await ler("public/components/candidaturas-ong.js");
    const profile = await ler("public/components/ong-profile.js");
    const html = await ler("public/pages/ong-profile.html");
    const migration = await ler("backend/src/main/resources/db/manual/20261121_volunteer_completion_dashboard.sql");
    assert.match(profile, /openOpportunityCandidates\(/);
    assert.match(manager, /query\.set\("vagaId", section\.dataset\.vagaId\)/);
    assert.match(manager, /CANCELADA_PELA_ONG/);
    assert.match(html, /id="aba-dashboard"[^>]+hidden/);
    assert.match(html, /id="dialogo-conclusao-voluntariado"/);
    assert.match(profile, /dataInicioReal: start, dataFimReal: end, participantes/);
    assert.match(profile, /canceledPendingCount/);
    assert.match(profile, /fetchAutenticado\(`\/osc\/\$\{oscAtual\.id\}\/candidaturas\/\$\{row\.dataset\.conclusaoApplication\}\/certificado`/);
    assert.match(migration, /certificado_object_key/);
    assert.match(migration, /CANCELADA_PELA_ONG/);
});

test("candidate management opens a filtered accessible modal in-place and refreshes slot counts", async () => {
    const manager = await ler("public/components/candidaturas-ong.js");
    const profile = await ler("public/components/ong-profile.js");
    const css = await ler("public/styles/candidaturas.css");
    assert.match(manager, /export function openOpportunityCandidates/);
    assert.match(manager, /dialog\.showModal\(\)/);
    assert.match(manager, /data-resumo-aceitos/);
    assert.match(manager, /data-resumo-disponiveis/);
    assert.match(manager, /data-resumo-pendentes/);
    assert.match(manager, /fetchAvailability/);
    assert.match(manager, /availability\.aceitaCandidaturas === true/);
    assert.match(manager, /dialog\.close\(\)/);
    assert.match(manager, /opener\.focus\(\)/);
    assert.match(manager, /requestedVacancy !== section\.dataset\.vagaId/);
    assert.match(manager, /const requestIsCurrent = \(\) => requestedVacancy === section\.dataset\.vagaId/);
    assert.match(manager, /if \(!requestIsCurrent\(\)\) void load\(section\)/);
    assert.match(manager, /requestedGeneration !== section\.dataset\.requestGeneration/);
    assert.match(manager, /onChanged\(\{ accepted, pending, available/);
    assert.match(manager, /candidateDialog\.close\("confirmation"\)/);
    assert.match(manager, /candidateDialog\.showModal\(\)/);
    assert.match(manager, /porto:volunteer-capacity-changed/);
    assert.match(profile, /onFinalize: \(\) => abrirDialogoConclusao\(item\)/);
    assert.match(profile, /data-vagas-disponiveis/);
    assert.match(css, /\.dialogo-candidatos-oportunidade::backdrop/);
    assert.match(css, /\.candidatos-modal-resumo/);
});

test("candidate dialog close listener targets the generated button and can be reopened", async () => {
    const manager = await ler("public/components/candidaturas-ong.js");
    const template = manager.match(/dialog\.innerHTML = `([\s\S]*?)`;/)?.[1] || "";
    const closeSelector = manager.match(/dialog\.querySelector\("(\[data-[^"]+\])"\)\.addEventListener\("click", \(\) => dialog\.close\(\)\)/)?.[1];

    assert.match(template, /data-candidatos-fechar/);
    assert.equal(closeSelector, "[data-candidatos-fechar]");
    assert.match(manager, /if \(!dialog\) \{[\s\S]*dialog\.addEventListener\("click"/);
    assert.match(manager, /dialog\.removeEventListener\("close", handler\)/);
});

test("completion request serializes the declared participant list using the API field", async () => {
    const profile = await ler("public/components/ong-profile.js");

    assert.match(profile, /const participants = rows\.map\(/);
    assert.match(profile, /JSON\.stringify\(\{\s*dataInicioReal: start,\s*dataFimReal: end,\s*participantes: participants\s*\}\)/);
    assert.match(profile, /durationMinutesToHours\(minutes\)/);
    assert.match(profile, /input\.setCustomValidity\(durationValidationMessage\(input\.value\)\)/);
    assert.match(profile, /save\.disabled = true; cancel\.disabled = true/);
    assert.match(profile, /catch \{\s*uploadFailures\.push/);
    assert.match(profile, /hours\.type = "text"/);
    assert.doesNotMatch(profile, /hours\.type = "number"/);
});

test("HH:mm durations parse, round-trip through the decimal API contract, and reject invalid input", async () => {
    const source = await ler("public/components/volunteer-duration.js");
    const duration = await import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
    const cases = [
        ["00:01", 1], ["00:30", 30], ["00:59", 59], ["01:00", 60],
        ["06:01", 361], ["12:30", 750], ["23:59", 1439], ["24:00", 1440],
        ["25:45", 1545], ["36:00", 2160], ["36:45", 2205]
    ];
    for (const [value, minutes] of cases) {
        assert.equal(duration.parseDurationMinutes(value), minutes, value);
        const apiHours = duration.durationMinutesToHours(minutes);
        assert.equal(duration.durationHoursToMinutes(apiHours), minutes, value);
        assert.equal(duration.formatDurationHours(apiHours), value, value);
    }
    for (const value of ["", "06:60", "-01:00", "6:01", "6,01", "6.01", "ab:cd", "1000000:00"]) {
        assert.equal(duration.parseDurationMinutes(value), null, value);
    }
    assert.equal(duration.parseDurationMinutes("00:00"), 0);
    assert.equal(duration.parseDurationMinutes("999999:59"), 59_999_999);
    assert.equal(duration.formatDurationMinutes(60_000_000), "1000000:00");
    assert.equal(duration.durationHoursToMinutes(""), null);
    assert.equal(duration.durationValidationMessage("00:00"), "Informe pelo menos um minuto trabalhado.");
    assert.equal(duration.durationValidationMessage(""), "Informe as horas realizadas no formato HH:mm.");
});

test("completion form validates on submit and aggregate decimal durations display as HH:mm", async () => {
    const profile = await ler("public/components/ong-profile.js");
    const history = await ler("public/components/perfil-historico-logic.js");
    const dashboard = await ler("public/components/ong-dashboard.js");
    const durationSource = await ler("public/components/volunteer-duration.js");
    const duration = await import(`data:text/javascript;base64,${Buffer.from(durationSource).toString("base64")}`);
    assert.match(profile, /form\.reportValidity\(\)/);
    assert.match(history, /formatDurationHours\(item\.horasRealizadas\)/);
    assert.match(dashboard, /formatDurationMinutes\(Number\(applications\.completedMinutes\)\)/);
    assert.equal(duration.durationMinutesToHours(5), 0.08);
    assert.equal(duration.formatDurationHours("0.08"), "00:05");
});

test("completed candidates receive their persisted hours and private certificate link in their own history", async () => {
    const source = await ler("public/components/minhas-candidaturas.js");
    assert.match(source, /CONCLUIDA: "Concluída"/);
    assert.match(source, /Horas efetivamente realizadas/);
    assert.match(source, /formatDurationHours\(item\.horasRealizadas\)/);
    assert.match(source, /item\.status === "CONCLUIDA" && item\.certificadoDisponivel/);
    assert.match(source, /baixarCertificado\(item\.id\)/);
});

test("applicant cancellation refreshes stale state after a 404 or 409 conflict", async () => {
    const source = await ler("public/components/minhas-candidaturas.js");
    assert.match(source, /response\.status === 404 \|\| response\.status === 409\) await carregar\(pagina\)/);
    assert.match(source, /A candidatura ou participa/);
});

test("my applications certificate offers download without navigation and preview in new tab", async () => {
    const source = await ler("public/components/minhas-candidaturas.js");
    assert.match(source, /Baixar certificado/);
    assert.match(source, /Visualizar certificado/);
    assert.match(await ler("public/components/certificado-pdf.js"), /\?download=true/);
    assert.match(source, /window\.open\(caminhoVisualizacaoCertificado\(item\.id\), "_blank", "noopener,noreferrer"\)/);
    assert.match(await ler("public/components/certificado-pdf.js"), /anchor\.download = nomeArquivo/);
    assert.doesNotMatch(source, /certificado.*href.*certificado/);
});

test("my applications certificate download button uses primary style with download icon", async () => {
    const source = await ler("public/components/minhas-candidaturas.js");
    assert.match(source, /certificado-botao-baixar/);
    assert.match(source, /fa-download/);
});

test("my applications certificate preview button uses secondary style with eye icon", async () => {
    const source = await ler("public/components/minhas-candidaturas.js");
    assert.match(source, /certificado-botao-visualizar/);
    assert.match(source, /fa-eye/);
});
