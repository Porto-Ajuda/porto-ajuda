import { obterCertificadoPdf } from "./certificado-pdf.js";

const status = document.getElementById("certificado-status");
const viewer = document.getElementById("certificado-pdf");
const params = new URLSearchParams(window.location.search);
const ids = params.getAll("candidaturaId");
const id = ids.length === 1 ? ids[0] : "";
let objectUrl = null;

function informar(mensagem, erro = false) {
    status.textContent = mensagem;
    status.setAttribute("role", erro ? "alert" : "status");
}

function liberarUrl() {
    if (!objectUrl) return;
    URL.revokeObjectURL(objectUrl);
    objectUrl = null;
}

viewer.addEventListener("load", () => {
    if (!objectUrl) return;
    status.hidden = true;
    viewer.hidden = false;
});
window.addEventListener("pagehide", liberarUrl, { once: true });

async function carregarCertificado() {
    if (!/^\d{1,10}$/.test(id) || Number(id) < 1 || Number(id) > 2147483647) {
        informar("O endereço deste certificado é inválido.", true);
        return;
    }

    informar("Validando sua sessão e carregando o PDF…");
    try {
        const blob = await obterCertificadoPdf(id);
        objectUrl = URL.createObjectURL(blob);
        viewer.hidden = false;
        viewer.src = objectUrl;
        informar("Abrindo certificado…");
    } catch (error) {
        if (error?.status === 401) {
            informar("Sua sessão expirou. Redirecionando para entrar…");
            const destino = `${window.location.pathname}${window.location.search}`;
            window.location.replace(`/pages/login.html?retorno=${encodeURIComponent(destino)}`);
            return;
        }
        informar(error?.message || "Não foi possível abrir este certificado.", true);
    }
}

void carregarCertificado();
