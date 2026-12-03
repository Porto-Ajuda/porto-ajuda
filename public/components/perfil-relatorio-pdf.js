export const RELATORIO_PDF_NOME_ARQUIVO = "porto-ajuda-relatorio.pdf";
export const RELATORIO_PDF_ENDPOINT = "/usuario/relatorios/registro/pdf";

const TIPOS_ATIVIDADE = new Set(["tudo", "voluntariado", "doacao"]);

function validarInteiroOpcional(valor, nome, minimo, maximo, larguraMinima = 1) {
    if (valor == null || valor === "") return "";
    const texto = String(valor).trim();
    if (!new RegExp(`^\\d{${larguraMinima},4}$`).test(texto)) {
        throw new Error(`O filtro de ${nome} está inválido.`);
    }
    const numero = Number(texto);
    if (!Number.isInteger(numero) || numero < minimo || numero > maximo) {
        throw new Error(`O filtro de ${nome} está inválido.`);
    }
    return texto;
}

export function serializarFiltrosRelatorioPdf(filtros = {}) {
    const activityType = String(filtros.activityType || "tudo");
    if (!TIPOS_ATIVIDADE.has(activityType)) throw new Error("O tipo de atividade selecionado está inválido.");

    const params = new URLSearchParams();
    params.set("activityType", activityType);
    const year = validarInteiroOpcional(filtros.year, "ano", 1900, 9999, 4);
    const month = validarInteiroOpcional(filtros.month, "mês", 1, 12);
    const day = validarInteiroOpcional(filtros.day, "dia", 1, 31);
    if (year) params.set("year", year);
    if (month) params.set("month", month);
    if (day) params.set("day", day);

    if (filtros.timeZone != null && String(filtros.timeZone).trim()) {
        const timeZone = String(filtros.timeZone).trim();
        try {
            new Intl.DateTimeFormat("pt-BR", { timeZone }).format(0);
        } catch {
            throw new Error("O fuso horário do filtro está inválido.");
        }
        params.set("timeZone", timeZone);
    }
    return params.toString();
}

function mensagemHttp(response, sessaoInvalidaConfirmada) {
    switch (response.status) {
        case 400:
            return "Os filtros selecionados são inválidos. Revise o período e tente novamente.";
        case 401:
            return sessaoInvalidaConfirmada?.(response)
                ? "Sua sessão expirou. Entre novamente para baixar o relatório."
                : "Não foi possível autenticar sua sessão. Entre novamente e tente outra vez.";
        case 403:
            return "Sua conta não tem permissão para baixar este relatório.";
        case 413:
            return "O relatório excede o limite de atividades. Aplique filtros mais específicos e tente novamente.";
        case 503:
            return "O serviço de relatórios está temporariamente indisponível. Tente novamente mais tarde.";
        case 500:
            return "Não foi possível gerar o relatório agora. Tente novamente mais tarde.";
        default:
            return "Não foi possível baixar o relatório. Tente novamente.";
    }
}

function anunciar(statusElement, mensagem, estado) {
    if (!statusElement) return;
    statusElement.textContent = mensagem;
    statusElement.dataset.estado = estado;
    statusElement.hidden = !mensagem;
}

/** Downloads the full backend report. Dependencies are passed in for isolated testing. */
export async function baixarRelatorioPdf({
    button,
    statusElement,
    filtros,
    fetcher,
    sessaoInvalidaConfirmada,
    documentRef = globalThis.document,
    urlApi = globalThis.URL,
    schedule = globalThis.setTimeout,
    notify = () => {}
} = {}) {
    if (!button || button.disabled) return false;

    const label = button.querySelector?.("[data-pdf-download-label]");
    const labelOriginal = label?.textContent;
    let objectUrl = null;
    let anchor = null;
    button.disabled = true;
    button.setAttribute("aria-busy", "true");
    button.dataset.carregando = "true";
    if (label) label.textContent = "Gerando PDF…";
    anunciar(statusElement, "Preparando o relatório com os filtros selecionados…", "carregando");

    try {
        const query = serializarFiltrosRelatorioPdf(filtros);
        if (typeof fetcher !== "function") throw new Error("A solicitação autenticada não está disponível.");
        const response = await fetcher(`${RELATORIO_PDF_ENDPOINT}?${query}`, {
            method: "GET",
            headers: { Accept: "application/pdf" }
        });
        if (!response?.ok) throw new Error(mensagemHttp(response || { status: 0 }, sessaoInvalidaConfirmada));

        const contentType = response.headers?.get?.("Content-Type") || "";
        if (contentType.split(";", 1)[0].trim().toLowerCase() !== "application/pdf") {
            throw new Error("O servidor não retornou um arquivo PDF válido. Tente novamente mais tarde.");
        }

        const blob = await response.blob();
        if (!blob || blob.size === 0) throw new Error("O arquivo PDF recebido está vazio.");
        const signature = await blob.slice(0, 5).text();
        if (!signature.startsWith("%PDF-")) {
            throw new Error("O arquivo recebido não parece ser um PDF válido.");
        }
        if (!documentRef?.body || !urlApi?.createObjectURL || !urlApi?.revokeObjectURL) {
            throw new Error("Este navegador não oferece suporte ao download do relatório.");
        }

        objectUrl = urlApi.createObjectURL(blob);
        anchor = documentRef.createElement("a");
        anchor.href = objectUrl;
        anchor.download = RELATORIO_PDF_NOME_ARQUIVO;
        anchor.hidden = true;
        anchor.setAttribute("aria-hidden", "true");
        documentRef.body.appendChild(anchor);
        anchor.click();

        const sucesso = "O download do relatório em PDF foi iniciado.";
        anunciar(statusElement, sucesso, "sucesso");
        notify(sucesso, { tipo: "sucesso" });
        return true;
    } catch (error) {
        const mensagem = error instanceof TypeError
            ? "Não foi possível conectar ao serviço de relatórios. Verifique sua conexão e tente novamente."
            : error?.message || "Não foi possível baixar o relatório. Tente novamente.";
        anunciar(statusElement, mensagem, "erro");
        notify(mensagem, { tipo: "erro" });
        return false;
    } finally {
        anchor?.remove?.();
        if (objectUrl) {
            const revoke = () => urlApi.revokeObjectURL(objectUrl);
            if (typeof schedule === "function") schedule(revoke, 1000);
            else revoke();
        }
        button.disabled = false;
        button.removeAttribute("aria-busy");
        delete button.dataset.carregando;
        if (label) label.textContent = labelOriginal;
    }
}
