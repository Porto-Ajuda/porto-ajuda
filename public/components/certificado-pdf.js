import { fetchAutenticado, sessaoInvalidaConfirmada } from "./api.js";

function idCertificadoValido(candidaturaId) {
    const texto = String(candidaturaId ?? "");
    if (!/^\d{1,10}$/.test(texto)) return false;
    const id = Number(texto);
    return Number.isSafeInteger(id) && id > 0 && id <= 2147483647;
}

export function caminhoVisualizacaoCertificado(candidaturaId) {
    if (!idCertificadoValido(candidaturaId)) throw new Error("O identificador do certificado é inválido.");
    return `/pages/certificado.html?candidaturaId=${encodeURIComponent(String(candidaturaId))}`;
}

export function caminhoCertificado(candidaturaId) {
    if (!idCertificadoValido(candidaturaId)) throw new Error("O identificador do certificado é inválido.");
    return `/usuario/candidaturas/${encodeURIComponent(String(candidaturaId))}/certificado?download=true`;
}

export async function obterCertificadoPdf(candidaturaId, fetcher = fetchAutenticado) {
    const response = await fetcher(caminhoCertificado(candidaturaId), {
        method: "GET",
        headers: { Accept: "application/pdf" }
    });
    if (!response.ok) {
        const mensagens = {
            401: "Sua sessão expirou. Entre novamente para acessar o certificado.",
            403: "Sua conta não tem permissão para acessar este certificado.",
            404: "Este certificado não está disponível.",
            503: "O armazenamento de certificados está temporariamente indisponível."
        };
        const error = new Error(mensagens[response.status] || "Não foi possível acessar o certificado. Tente novamente.");
        error.status = response.status;
        error.sessaoInvalida = response.status === 401 && sessaoInvalidaConfirmada(response);
        throw error;
    }
    const contentType = response.headers?.get?.("Content-Type") || "";
    if (contentType.split(";", 1)[0].trim().toLowerCase() !== "application/pdf") {
        throw new Error("O servidor não retornou um arquivo PDF válido.");
    }
    const blob = await response.blob();
    if (!blob.size || !(await blob.slice(0, 5).text()).startsWith("%PDF-")) {
        throw new Error("O certificado recebido está vazio ou inválido.");
    }
    return blob;
}

export function baixarBlobPdf(blob, nomeArquivo, {
    documentRef = globalThis.document,
    urlApi = globalThis.URL,
    schedule = globalThis.setTimeout
} = {}) {
    const url = urlApi.createObjectURL(blob);
    const anchor = documentRef.createElement("a");
    anchor.href = url;
    anchor.download = nomeArquivo;
    anchor.hidden = true;
    documentRef.body.appendChild(anchor);
    try {
        anchor.click();
    } finally {
        anchor.remove();
        schedule(() => urlApi.revokeObjectURL(url), 1000);
    }
}

