
import { openNavigation, validNavigationCoordinates } from "./navigation-preferences.js";

/*
 * ongs-painel.js
 *
 * Responsável por:
 * - Abrir o painel de detalhes da OSC
 * - Exibir logo, nome, descrição e endereço
 * - Copiar o endereço
 * - Abrir o endereço no Google Maps
 * - Fechar o painel de detalhes
 */

const painelDetalhe = document.querySelector("#painel-detalhe");
const overlayDetalhe = document.querySelector("#overlay-detalhe");

const nomeDetalhe = document.querySelector("#detalhe-nome");
const descricaoDetalhe = document.querySelector("#detalhe-desc");
const enderecoDetalhe = document.querySelector("#detalhe-endereco");
const containerLogo = document.querySelector("#detalhe-logo");

const botaoCopiar = document.querySelector("#btn-copiar");
const mensagemCopiado = document.querySelector("#msg-copiado");
const botaoMaps = document.querySelector("#btn-maps");
const botaoFechar = document.querySelector("#detalhe-fechar");
const botaoPerfil = document.querySelector("#btn-perfil");

let ongAberta = null;
let timerCopiado = null;
let elementoRetornoFoco = null;
const elementosFundo = [
    document.querySelector(".navbar"),
    document.querySelector("#map"),
    document.querySelector("#painel-ongs"),
    document.querySelector("#botao-abrir-ongs")
].filter(Boolean);


/* =========================
   ATUALIZAR LOGO DA OSC
========================= */

function atualizarLogo(ong) {
    if (!containerLogo) return;

    const imagemLogo = document.createElement("img");

    imagemLogo.alt = `Logo da ${ong.nome || "organização"}`;

    /*
     * O objeto da ONG pode conter a imagem
     * nas propriedades imagem ou logo.
     */
    const caminhoLogo =
        ong.imagem ||
        ong.logo ||
        "../assets/ong-padrao.png";

    imagemLogo.src = caminhoLogo;

    /*
     * Se a imagem não carregar,
     * utiliza a logo padrão.
     */
    imagemLogo.onerror = () => {
        imagemLogo.onerror = null;
        imagemLogo.src = "../assets/ong-padrao.png";
    };

    /*
     * Substitui a imagem anterior
     * pela logo da ONG selecionada.
     */
    containerLogo.replaceChildren(imagemLogo);
}


/* =========================
   ABRIR PAINEL DE DETALHES
========================= */

export function abrirDetalhe(ong) {
    if (!painelDetalhe || !ong) {
        console.warn(
            "Painel de detalhes ou dados da OSC não encontrados."
        );

        return;
    }

    ongAberta = ong;
    elementoRetornoFoco = document.activeElement;

    const endereco =
        ong.endereco || "Endereço não informado";

    const destinoDisponivel = Boolean(ong.endereco && ong.endereco.trim())
        || Boolean(validNavigationCoordinates(ong.latitude, ong.longitude));


    /* Logo da OSC */

    atualizarLogo(ong);


    /* Nome da OSC */

    if (nomeDetalhe) {
        nomeDetalhe.textContent =
            ong.nome || "Organização social";
    }


    /* Descrição da OSC */

    if (descricaoDetalhe) {
        descricaoDetalhe.textContent =
            ong.descricao || "Descrição não informada.";
    }


    /* Informações complementares */

    const subtituloDetalhe =
        document.querySelector("#detalhe-sub");

    if (subtituloDetalhe) {
        subtituloDetalhe.textContent =
            ong.tipo || ong.categoria || "";
    }


    /* Endereço */

    if (enderecoDetalhe) {
        enderecoDetalhe.textContent = endereco;
        enderecoDetalhe.href = "#painel-detalhe";
        enderecoDetalhe.setAttribute("aria-disabled", String(!destinoDisponivel));
    }


    /* Botão Google Maps */

    if (botaoMaps) {
        botaoMaps.href = "#painel-detalhe";
        botaoMaps.setAttribute("aria-disabled", String(!destinoDisponivel));
        botaoMaps.hidden = !destinoDisponivel;
    }


    /* Botão perfil da OSC */

    if (botaoPerfil) {
        botaoPerfil.href =
            ong.urlPerfil ||
            ong.linkPerfil ||
            "#";
    }


    /* Limpar mensagem anterior */

    if (mensagemCopiado) {
        mensagemCopiado.textContent = "";
    }

    clearTimeout(timerCopiado);


    /* Mostrar overlay */

    if (overlayDetalhe) {
        overlayDetalhe.hidden = false;
        overlayDetalhe.classList.add("ativo");
    }

    elementosFundo.forEach(elemento => { elemento.inert = true; });


    /* Mostrar painel */

    painelDetalhe.classList.add("aberto");

    painelDetalhe.setAttribute(
        "aria-hidden",
        "false"
    );
    painelDetalhe.setAttribute("aria-modal", "true");
    botaoFechar?.focus();
}


/* =========================
   FECHAR PAINEL
========================= */

function fecharDetalhe() {
    if (!painelDetalhe) return;

    painelDetalhe.classList.remove("aberto");

    painelDetalhe.setAttribute(
        "aria-hidden",
        "true"
    );
    painelDetalhe.removeAttribute("aria-modal");

    elementosFundo.forEach(elemento => { elemento.inert = false; });

    if (overlayDetalhe) {
        overlayDetalhe.classList.remove("ativo");
        overlayDetalhe.hidden = true;
    }

    ongAberta = null;

    clearTimeout(timerCopiado);

    if (mensagemCopiado) {
        mensagemCopiado.textContent = "";
    }
    const foco = elementoRetornoFoco;
    elementoRetornoFoco = null;
    if (foco?.isConnected && !foco.inert) foco.focus();
}


/* =========================
   EVENTOS DE FECHAMENTO
========================= */

botaoFechar?.addEventListener(
    "click",
    fecharDetalhe
);

overlayDetalhe?.addEventListener(
    "click",
    fecharDetalhe
);

document.addEventListener("keydown", event => {
    if (!painelDetalhe?.classList.contains("aberto")) return;
    if (event.key === "Escape") {
        event.preventDefault();
        fecharDetalhe();
        return;
    }
    if (event.key !== "Tab") return;
    const focaveis = [...painelDetalhe.querySelectorAll(
        'a[href]:not([aria-disabled="true"]), button:not(:disabled):not([hidden]), input:not(:disabled), select:not(:disabled), textarea:not(:disabled), [tabindex]:not([tabindex="-1"])'
    )].filter(elemento => !elemento.hidden && elemento.getClientRects().length > 0);
    if (!focaveis.length) {
        event.preventDefault();
        painelDetalhe.focus();
        return;
    }
    const primeiro = focaveis[0];
    const ultimo = focaveis[focaveis.length - 1];
    if (event.shiftKey && (document.activeElement === primeiro || !painelDetalhe.contains(document.activeElement))) {
        event.preventDefault();
        ultimo.focus();
    } else if (!event.shiftKey && (document.activeElement === ultimo || !painelDetalhe.contains(document.activeElement))) {
        event.preventDefault();
        primeiro.focus();
    }
});


/* =========================
   COPIAR ENDEREÇO
========================= */

async function copiarEndereco() {
    if (!ongAberta || !ongAberta.endereco) {
        return false;
    }

    try {
        await navigator.clipboard.writeText(
            ongAberta.endereco
        );

        return true;

    } catch (erro) {
        console.error(
            "Erro ao copiar endereço:",
            erro
        );

        return false;
    }
}


/* =========================
   MOSTRAR MENSAGEM
========================= */

function mostrarMensagemCopiado(sucesso) {
    if (!mensagemCopiado) return;

    mensagemCopiado.textContent = sucesso
        ? "Endereço copiado!"
        : "Não foi possível copiar o endereço.";

    clearTimeout(timerCopiado);

    timerCopiado = setTimeout(() => {
        mensagemCopiado.textContent = "";
    }, 3000);
}


/* =========================
   BOTÃO COPIAR ENDEREÇO
========================= */

botaoCopiar?.addEventListener(
    "click",
    async () => {
        const sucesso = await copiarEndereco();

        mostrarMensagemCopiado(sucesso);
    }
);


/* =========================
   CLIQUE NO ENDEREÇO
========================= */

// O endereço abre o Google Maps.
// Também tentamos copiar o endereço.

enderecoDetalhe?.addEventListener(
    "click",
    async (event) => {
        event.preventDefault();
        if (!ongAberta || !ongAberta.endereco) {
            return;
        }

        void openNavigation({
            name: ongAberta.nome,
            latitude: ongAberta.latitude,
            longitude: ongAberta.longitude,
            address: ongAberta.endereco
        }, enderecoDetalhe);

        const sucesso = await copiarEndereco();

        mostrarMensagemCopiado(sucesso);
    }
);

botaoMaps?.addEventListener("click", event => {
    event.preventDefault();
    if (!ongAberta) return;
    void openNavigation({
        name: ongAberta.nome,
        latitude: ongAberta.latitude,
        longitude: ongAberta.longitude,
        address: ongAberta.endereco
    }, botaoMaps);
});
