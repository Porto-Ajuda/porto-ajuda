import {
    TOUR_PROGRESS_KEY,
    clearTourProgress,
    createTourProgress,
    getNextTourRoute,
    getPreviousTourRoute,
    getTourRouteIndex,
    identifyTourPage,
    loadTourProgress,
    reconcileTourProgress,
    saveTourProgress
} from "./tour-routing-logic.js";
import {
    TOUR_STEP_MODE,
    getTourStepIdentity,
    getTourStepMode,
    getTourShieldLayout,
    getTourTooltipPlacement,
    isTourTargetVisible,
    resolveTourSteps
} from "./tour-engine-logic.js";

/* =========================================================
   PORTO AJUDA
   TOUR INTERATIVO DO SITE
========================================================= */

(() => {

    "use strict";


    /* =====================================================
       CONFIGURAÇÃO
    ===================================================== */

    let etapaAtual = 0;
    let etapasAtuais = [];
    let elementoAtual = null;
    let focoAnterior = null;
    let restaurarTabindexAlvo = null;
    let renderEtapaId = 0;
    let targetResolutionController = null;
    let pageTargetWaitUntil = 0;
    let caixaInformacional = true;
    let tourLayoutObserver = null;
    let alvoObservado = null;
    let restaurarMargensRolagem = null;
    let containersRolagemTour = [];



    /* =====================================================
       TOURS DAS PÁGINAS
    ===================================================== */

    const TOURS = {

        /* =================================================
           MAPA / ONGs
        ================================================= */

        mapa: [

            {
                seletor: ".section-ongs",
                prepararSeletor: "#botao-abrir-ongs",
                destaqueSeletor: ".titulo-ongs",
                titulo: "Encontre organizações",
                texto:
                    "Nesta área você encontra organizações e serviços disponíveis na sua região."
            },

            {
                seletor: ".barra-pesquisa",
                prepararSeletor: "#botao-abrir-ongs",
                modo: "interativo",
                titulo: "Pesquise uma organização",
                texto:
                    "Digite o nome ou parte do nome de uma organização para encontrá-la rapidamente."
            },

            {
                seletor: ".filtros",
                prepararSeletor: "#botao-abrir-ongs",
                modo: "interativo",
                titulo: "Filtre por categoria",
                texto:
                    "Use os filtros para encontrar organizações de acordo com a área de atuação."
            },

            {
                seletor: "#map",
                destaqueSeletor: ".leaflet-marker-icon",
                modo: "interativo",
                titulo: "Explore o mapa",
                texto:
                    "O mapa mostra onde as organizações estão localizadas. Você pode navegar, aproximar e selecionar os marcadores."
            },

            {
                seletor: "#botao-inicio",
                titulo: "Voltar à localização inicial",
                texto:
                    "Use este botão para retornar à posição inicial do mapa."
            }

        ],


        /* =================================================
           HOME
        ================================================= */

        home: [

            {
                seletor: ".hero",
                destaqueSeletor: ".hero h1",
                titulo: "Bem-vindo ao Porto Ajuda",
                texto:
                    "Esta é a página inicial. Aqui você encontra os principais caminhos para descobrir organizações, campanhas, voluntariados e formas de ajudar."
            },

            {
                seletor: ".navbar",
                destaqueSeletor: ".navbar",
                titulo: "Navegue pelo site",
                texto:
                    "O menu reúne os caminhos principais: conhecer o projeto, encontrar iniciativas e organizações ou apoiar o Porto Ajuda."
            },

            {
                seletor: "#cards-osc",
                destaqueSeletor: "#titulo-ongs",
                titulo: "ONGs em destaque",
                texto:
                    "Aqui aparecem organizações da sociedade civil que estão em destaque no Porto Ajuda."
            },

            {
                seletor: "#cards-voluntariacao",
                destaqueSeletor: "#titulo-voluntariado-home",
                titulo: "Voluntariados",
                texto:
                    "Nesta área você pode encontrar oportunidades de voluntariado e participação em iniciativas."
            },

            {
                seletor: "#cards-doacao",
                destaqueSeletor: "#titulo-doacoes-home",
                titulo: "Doações",
                texto:
                    "Aqui ficam iniciativas relacionadas a doações e formas de contribuir."
            }

        ],


        /* =================================================
           SOBRE
        ================================================= */

        sobre: [

            {
                seletor: ".sobre-hero",
                destaqueSeletor: ".sobre-titulo",
                titulo: "Sobre o Porto Ajuda",
                texto:
                    "Aqui você conhece a proposta e a ideia por trás do Porto Ajuda."
            },

            {
                seletor: ".missao-card",
                destaqueSeletor: ".missao-texto",
                titulo: "Nossa missão",
                texto:
                    "Esta seção apresenta a missão da iniciativa e o objetivo de aproximar solidariedade de quem precisa."
            },

            {
                seletor: ".pilares",
                destaqueSeletor: ".pilar h3",
                titulo: "Nossos pilares",
                texto:
                    "Os pilares mostram os princípios que orientam a atuação do Porto Ajuda."
            },

            {
                seletor: ".citacao",
                destaqueSeletor: ".citacao blockquote",
                titulo: "Uma ideia que resume a iniciativa",
                texto:
                    "A página termina reforçando a ideia de que pequenas ações podem gerar impacto quando realizadas coletivamente."
            }

        ],


        /* =================================================
           PERFIL
        ================================================= */

        perfil: [

            {
                seletor: ".painel-perfil",
                destaqueSeletor: "#perfil-nome",
                titulo: "Seu perfil",
                texto:
                    "Aqui ficam suas principais informações pessoais e os dados associados à sua conta."
            },

            {
                seletor: "#aba-registro",
                titulo: "Registro",
                texto:
                    "Nesta aba você pode acompanhar o registro das suas atividades e participações."
            },

            {
                seletor: "#aba-acss",
                titulo: "Acessibilidade",
                texto:
                    "Aqui você encontra configurações relacionadas à acessibilidade da sua experiência no Porto Ajuda."
            },

            {
                seletor: "#aba-configuracoes",
                titulo: "Configurações",
                texto:
                    "Use esta área para controlar configurações da sua conta."
            },

            {
                seletor: ".linha-tempo",
                titulo: "Seu histórico",
                texto:
                    "O histórico reúne registros importantes das atividades realizadas na plataforma."
            }

        ],


        /* =================================================
           CATÁLOGO
        ================================================= */

        catalogo: [

            {
                seletor: ".catalogo-heading",
                destaqueSeletor: "#catalogo-titulo",
                titulo: "Explorar ONGs",
                texto:
                    "Conheça as organizações disponíveis no catálogo."
            },

            {
                seletor: "#catalogo-filtros",
                destaqueSeletor: "#catalogo-termo",
                modo: "interativo",
                titulo: "Busca e filtros",
                texto:
                    "Pesquise e refine os resultados para encontrar o que procura."
            },

            {
                seletor: ".catalogo-card",
                titulo: "Veja uma organização",
                texto:
                    "Abra um cartão para conhecer melhor uma organização."
            }

        ],


        /* =================================================
           PERFIL DE ONG
        ================================================= */

        ongPerfil: [

            {
                seletor: ".infos-ong",
                destaqueSeletor: "#nome-ong",
                titulo: "Informações da organização",
                texto:
                    "Aqui você encontra as principais informações sobre esta organização."
            },

            {
                seletor: "#sobre-texto",
                titulo: "Sobre a organização",
                texto:
                    "Nesta área é apresentada a descrição e a finalidade da organização."
            },

            {
                seletor: "#contatos-lista",
                titulo: "Canais de contato",
                texto:
                    "Confira os canais públicos que a organização escolheu divulgar. Quando não houver contatos cadastrados, o perfil informa isso sem expor dados privados."
            },

            {
                seletor: "#ods-container",
                titulo: "Objetivos de Desenvolvimento Sustentável",
                texto:
                    "Esta seção relaciona a atuação da organização aos Objetivos de Desenvolvimento Sustentável."
            },

            {
                seletor: "#compartilhar",
                titulo: "Compartilhe ou apoie a organização",
                texto:
                    "Compartilhe o perfil por este botão. Se a organização estiver habilitada para receber pagamentos pela Stripe, uma opção de doação direta aparece separadamente; campanhas e vaquinhas ficam em sua própria aba."
            }

        ],


        /* =================================================
           CADASTRO / LOGIN
        ================================================= */

        cadastro: [

            {
                seletor: ".panel-login",
                destaqueSeletor: "#titulo-login",
                titulo: "Entre ou crie sua conta",
                texto:
                    "Nesta tela você pode entrar em uma conta existente ou iniciar um novo cadastro."
            },

            {
                seletor: "#goCad",
                modo: "interativo",
                titulo: "Criar uma conta",
                texto:
                    "Use esta opção para acessar o formulário de cadastro."
            },

            {
                seletor: "#form-cadastro",
                prepararSeletor: "#goCad",
                destaqueSeletor: "#titulo-cadastro",
                titulo: "Cadastro de pessoa usuária",
                texto:
                    "O cadastro é dividido em etapas para facilitar o preenchimento das informações."
            },

            {
                seletor: "#nextBtn",
                titulo: "Avance após preencher cada etapa",
                texto:
                    "Depois de preencher uma etapa, use este botão para continuar."
            },

            {
                seletor: ".panel-cadastro",
                destaqueSeletor: "#titulo-cadastro",
                id: "cadastro-senha-regras",
                titulo: "Senha e validações",
                texto:
                    "As regras da senha aparecem na etapa correspondente depois que você preencher os campos obrigatórios anteriores. O tour não preenche dados nem avança formulários por você."
            },

            {
                seletor: ".panel-cadastro",
                destaqueSeletor: "#titulo-cadastro",
                id: "cadastro-termos-privacidade",
                titulo: "Termos e privacidade no cadastro",
                texto:
                    "Na última etapa, leia e aceite separadamente os Termos de Uso e a Política de Privacidade. Esses controles aparecem quando você chega a essa etapa; o tour não aceita os termos nem envia o cadastro."
            }

        ],


        /* =================================================
           INICIATIVAS
        ================================================= */

        iniciativas: [

            {
                seletor: ".introducao_jornal",
                destaqueSeletor: ".introducao_jornal h1",
                titulo: "Notícias sociais",
                texto:
                    "Aqui você encontra notícias sobre iniciativas sociais, com a publicação original, sua origem e a data para consultar informações recentes."
            },

            {
                seletor: ".noticias",
                destaqueSeletor: "#noticias-sociais-status",
                titulo: "Conheça as iniciativas",
                texto:
                    "A lista mostra títulos, resumos, origem e data. Use os controles abaixo dos cartões para avançar pelo histórico disponível."
            },

            {
                seletor: ".noticia",
                destaqueSeletor: ".noticia .manchete",
                titulo: "Leia uma notícia",
                texto:
                    "Abra os detalhes para ler o resumo disponível e, se quiser, continue na publicação original. A página não reproduz automaticamente o artigo completo."
            }

        ],


        /* =================================================
           CONTATO
        ================================================= */

        contato: [

            {
                seletor: ".contato-introducao",
                destaqueSeletor: "#titulo-contato",
                titulo: "Entre em contato",
                texto:
                    "Use este formulário para enviar uma mensagem para a equipe do Porto Ajuda."
            },

            {
                seletor: "#nome",
                titulo: "Seu nome",
                texto:
                    "Informe seu nome para que sua mensagem possa ser identificada."
            },

            {
                seletor: "#email",
                titulo: "Seu e-mail",
                texto:
                    "Informe um endereço de e-mail válido para contato."
            },

            {
                seletor: "#mensagem",
                titulo: "Sua mensagem",
                texto:
                    "Escreva aqui sua dúvida, sugestão ou solicitação."
            },

            {
                seletor: "#form-contato button[type='submit']",
                titulo: "Enviar",
                texto:
                    "Depois de preencher o formulário, utilize este botão para enviar sua mensagem."
            }

        ],


        /* =================================================
           APOIE-NOS
        ================================================= */

        apoie: [
            {
                seletor: ".primeira_tela",
                destaqueSeletor: ".titulo_principal",
                titulo: "Apoie o Porto Ajuda",
                texto: "Nesta página você encontra formas de contribuir para manter o projeto funcionando."
            },

            {
                seletor: ".valores_site",
                destaqueSeletor: ".titulo_transparencia",
                titulo: "Transparência",
                texto: "Nesta seção você pode entender como os recursos ajudam a manter a infraestrutura do Porto Ajuda."
            },

            {
                seletor: ".opcoes_pagamento",
                titulo: "Escolha o valor",
                texto: "A página oferece valores sugeridos e a opção de informar outro valor. Durante o tour, esses controles ficam protegidos: ele não escolhe quantias nem cria cobranças.",
            },

            {
                seletor: ".area_pagamento",
                destaqueSeletor: ".opcoes_pagamento",
                demonstrarPix: true,
                id: "apoie-qr-demonstrativo",
                titulo: "Demonstração visual do QR Code",
                texto: "Este QR Code contém apenas um texto de demonstração, não é um Pix e não pode ser pago. Na página real, o QR de pagamento só aparece após uma escolha deliberada de valor. O tour não gera nem inicia uma doação.",
            },

            {
                seletor: ".area_pagamento",
                destaqueSeletor: ".opcoes_pagamento",
                demonstrarPix: true,
                id: "apoie-chave-pix",
                titulo: "Chave Pix na página real",
                texto: "Na área real de doação existe a opção de copiar a chave institucional. Para manter esta apresentação segura, o botão demonstrativo copia somente o texto não pagável mostrado aqui."
            },

            {
                seletor: ".area_pagamento",
                destaqueSeletor: ".opcoes_pagamento",
                demonstrarPix: true,
                id: "apoie-copia-cola",
                titulo: "Pix copia e cola na página real",
                texto: "Depois de escolher o valor na página real, também é possível copiar o código Pix completo. Esta demonstração não contém nem copia um código de pagamento."
            },

            {
                seletor: ".compartilhar_site",
                titulo: "Ajude compartilhando",
                texto: "Não precisa doar para ajudar. Compartilhar o projeto também aumenta o alcance da iniciativa."
            }
        ]

    };

    function salvarEstadoTourCompleto(estado) {

        try {

            if (!saveTourProgress(sessionStorage, estado, TOUR_PROGRESS_KEY)) {
                console.warn("Tour: não foi possível salvar o progresso.");
            }

        } catch (erro) {

            console.warn(
                "Tour: não foi possível salvar o progresso.",
                erro
            );

        }

    }


    function lerEstadoTourCompleto() {

        try {

            return loadTourProgress(sessionStorage, TOUR_PROGRESS_KEY);

        } catch (erro) {

            return null;

        }

    }


    function limparEstadoTourCompleto() {

        try {

            clearTourProgress(sessionStorage, TOUR_PROGRESS_KEY);

        } catch (erro) {

        }

    }


    /* =====================================================
       IDENTIFICAR PÁGINA
    ===================================================== */

    function identificarPagina() {
        return identifyTourPage(
            window.location.pathname,
            seletor => Boolean(document.querySelector(seletor))
        );
    }


    /* =====================================================
       PEGAR ETAPAS VÁLIDAS
    ===================================================== */

    function obterEtapas() {

        const pagina = identificarPagina();

        if (!pagina || !TOURS[pagina]) {
            return [];
        }

        return TOURS[pagina];

    }


    /* =====================================================
       ABRIR TOUR (pagina anterior)
    ===================================================== */

    function iniciarTour(opcoes = {}) {

        if (document.getElementById("tour-overlay")) {
            return;
        }

        const etapas = obterEtapas();

        if (!etapas.length) {

            console.warn(
                "Porto Ajuda: nenhuma etapa disponível para esta página."
            );

            return;
        }

        focoAnterior = document.activeElement instanceof HTMLElement ? document.activeElement : null;
        etapasAtuais = etapas.map(step => ({
            ...step,
            _tourIdentity: getTourStepIdentity(step),
            _tourTarget: null
        }));
        pageTargetWaitUntil = Date.now() + 11000;

        const etapaSolicitada = opcoes.etapaInicial ?? (opcoes.comecarNaUltimaEtapa ? "last" : 0);
        etapaAtual = etapaSolicitada === "last"
            ? etapasAtuais.length - 1
            : typeof etapaSolicitada === "string" && etapasAtuais.some(etapa => etapa._tourIdentity === etapaSolicitada)
                ? etapasAtuais.findIndex(etapa => etapa._tourIdentity === etapaSolicitada)
                : Math.max(0, Math.min(Number(etapaSolicitada) || 0, etapasAtuais.length - 1));

        criarInterface();

        mostrarEtapa();

    }


    /* =====================================================
       ABRIR TOUR
    ===================================================== */

    function iniciarTourCompleto() {

        const pagina =
            identificarPagina();

        const indice = getTourRouteIndex(pagina);

        if (indice === -1) {
            limparEstadoTourCompleto();
            iniciarTour();
            return;
        }

        salvarEstadoTourCompleto(createTourProgress(indice, 0));

        iniciarTour();

    }

    /* =====================================================
       CRIAR INTERFACE
    ===================================================== */

    function criarInterface() {

        const overlay =
            document.createElement("div");

        overlay.id = "tour-overlay";
        overlay.setAttribute("data-tour-mode", "informativo");

        overlay.setAttribute(
            "aria-label",
            "Tour pelo Porto Ajuda"
        );

        overlay.innerHTML = `

            <div class="tour-escudo tour-escudo-topo" data-tour-shield="top" aria-hidden="true"></div>
            <div class="tour-escudo tour-escudo-esquerda" data-tour-shield="left" aria-hidden="true"></div>
            <div class="tour-escudo tour-escudo-direita" data-tour-shield="right" aria-hidden="true"></div>
            <div class="tour-escudo tour-escudo-base" data-tour-shield="bottom" aria-hidden="true"></div>
            <div class="tour-escudo tour-escudo-alvo" data-tour-shield="target" aria-hidden="true"></div>

            <div
                id="tour-destaque"
                aria-hidden="true">
            </div>

            <div
                id="tour-caixa"
                role="dialog"
                aria-modal="true"
                aria-labelledby="tour-titulo"
                aria-describedby="tour-texto"
                tabindex="-1">

                <div class="tour-topo">

                    <div class="tour-marca">
                        <span class="tour-ponto"></span>
                        Porto Ajuda
                    </div>

                    <button
                        id="tour-fechar"
                        type="button"
                        aria-label="Fechar tour"
                        title="Fechar">
                        ×
                    </button>

                </div>

                <div class="tour-conteudo">

                    <span
                        id="tour-etiqueta">
                        TOUR PELO SITE
                    </span>

                    <h2 id="tour-titulo"></h2>

                    <p id="tour-texto" aria-live="polite" aria-atomic="true"></p>

                    <section id="tour-demo-pix" class="tour-demo-pix" role="group" aria-label="Demonstração Pix não pagável" hidden>
                        <p class="tour-demo-pix__aviso">Demonstração segura — este QR Code não é um Pix e não pode ser pago.</p>
                        <div id="tour-demo-pix-qrcode" class="tour-demo-pix__qrcode" role="img" aria-label="QR Code com texto de demonstração não pagável"></div>
                        <p class="tour-demo-pix__instrucoes">Em uma doação real, confira o beneficiário e o valor no aplicativo do banco antes de confirmar. Nenhuma transação acontece durante este tour.</p>
                        <label for="tour-demo-pix-texto">Texto de exemplo</label>
                        <div class="tour-demo-pix__linha">
                            <input id="tour-demo-pix-texto" type="text" readonly value="PORTO-AJUDA-DEMO-NAO-PAGAVEL">
                            <button id="tour-demo-pix-copiar" type="button">Copiar exemplo</button>
                        </div>
                        <p id="tour-demo-pix-status" role="status" aria-live="polite"></p>
                    </section>

                </div>

                <div class="tour-progresso">

                    <div
                        id="tour-progresso-barra">
                    </div>

                </div>

                <div class="tour-rodape">

                    <span
                        id="tour-contador">
                    </span>

                    <div class="tour-acoes">

                        <button
                            id="tour-pular"
                            type="button">
                            Pular
                        </button>

                        <button
                            id="tour-voltar"
                            type="button">
                            <i class="fa-solid fa-arrow-left"></i>
                            Voltar
                        </button>

                        <button
                            id="tour-proximo"
                            type="button">
                            Próximo
                            <i class="fa-solid fa-arrow-right"></i>
                        </button>

                    </div>

                </div>

                <div class="tour-dica">
                    <span>ESC</span>
                    para fechar
                    <span>F1</span>
                    para abrir novamente
                </div>

            </div>
        `;

        document.body.appendChild(overlay);
        document.addEventListener("keydown", tratarTeclasTour, true);
        document.getElementById("tour-fechar")?.focus({ preventScroll: true });
        document.getElementById("tour-caixa")?.addEventListener("animationend", atualizarPosicao, { once: true });
        observarLayoutTour(null);
        document.getElementById("tour-demo-pix-copiar")?.addEventListener("click", copiarTextoDemoPix);


        /* BOTÃO FECHAR */

        document
            .getElementById("tour-fechar")
            .addEventListener(
                "click",
                finalizarTour
            );


        /* PULAR */

        document
            .getElementById("tour-pular")
            .addEventListener(
                "click",
                finalizarTour
            );


        /* VOLTAR */

        document
            .getElementById("tour-voltar")
            .addEventListener(
                "click",
                etapaAnterior
            );


        /* PRÓXIMO */

        document
            .getElementById("tour-proximo")
            .addEventListener(
                "click",
                proximaEtapa
            );

        atualizarPosicao();

    }

    /* =====================================================
       MOSTRAR ETAPA
    ===================================================== */

    async function mostrarEtapa() {

        if (!etapasAtuais.length) {
            finalizarTour();
            return;
        }

        const etapa =
            etapasAtuais[etapaAtual];

        const renderId = ++renderEtapaId;
        document.getElementById("tour-titulo").textContent = etapa.titulo;
        document.getElementById("tour-texto").textContent = etapa.texto;
        document.getElementById("tour-contador").textContent = `${etapaAtual + 1} de ${etapasAtuais.length}`;
        targetResolutionController?.abort();
        const controller = new AbortController();
        targetResolutionController = controller;
        const tempoRestanteCarregamento = Math.max(0, pageTargetWaitUntil - Date.now());
        let resolvida = await resolveTourSteps([etapa], document, { timeoutMs: tempoRestanteCarregamento, settleMs: 220, signal: controller.signal });
        if (renderId !== renderEtapaId || !document.getElementById("tour-overlay")) return;
        if (!resolvida[0]?.target && prepararInterfaceDeEtapa(etapa)) {
            resolvida = await resolveTourSteps([etapa], document, { timeoutMs: tempoRestanteCarregamento, settleMs: 220, signal: controller.signal });
            if (renderId !== renderEtapaId || !document.getElementById("tour-overlay")) return;
        }
        if (targetResolutionController === controller) targetResolutionController = null;
        etapa._tourTarget = resolvida[0]?.target || null;

        let elemento =
            isTourTargetVisible(etapa._tourTarget, window) ? etapa._tourTarget : null;


        elementoAtual = elemento;
        const modoSolicitado = getTourStepMode(etapa);
        let modo = elemento && modoSolicitado === TOUR_STEP_MODE.INTERACTIVE
            ? TOUR_STEP_MODE.INTERACTIVE
            : TOUR_STEP_MODE.INFORMATIONAL;
        caixaInformacional = modo !== TOUR_STEP_MODE.INTERACTIVE;
        observarLayoutTour(elemento);
        document.getElementById("tour-overlay")?.setAttribute("data-tour-mode", modo);
        document.getElementById("tour-caixa")?.setAttribute("aria-modal", caixaInformacional ? "true" : "false");
        setTemporaryTargetTabindex(elemento, modo);

        const estadoSalvo = lerEstadoTourCompleto();
        const indicePagina = getTourRouteIndex(identificarPagina());
        if (estadoSalvo?.ativo && estadoSalvo.indice === indicePagina) {
            salvarEstadoTourCompleto({ ...estadoSalvo, etapa: getTourStepIdentity(etapa) });
        }


        /* ================================================
           TEXTO
        ================================================ */

        const titulo =
            document.getElementById(
                "tour-titulo"
            );

        const texto =
            document.getElementById(
                "tour-texto"
            );

        titulo.textContent =
            etapa.titulo;

        texto.textContent = elemento ? etapa.texto : `${etapa.texto} ${mensagemAlvoIndisponivel(etapa)}`;


        atualizarDemonstracaoPix(etapa);

        /* ================================================
           CONTADOR
        ================================================ */

        document.getElementById(
            "tour-contador"
        ).textContent =
            `${etapaAtual + 1} de ${etapasAtuais.length}`;


        /* ================================================
           PROGRESSO
        ================================================ */

        const progresso =
            ((etapaAtual + 1) /
                etapasAtuais.length) *
            100;

        document.getElementById(
            "tour-progresso-barra"
        ).style.width =
            `${progresso}%`;


        /* ================================================
           BOTÕES
        ================================================ */

        const voltar =
            document.getElementById(
                "tour-voltar"
            );

        const proximo =
            document.getElementById(
                "tour-proximo"
            );

        const estadoCompleto =
            lerEstadoTourCompleto();

        const temPaginaAnterior =
            !!estadoCompleto &&
            estadoCompleto.ativo &&
            estadoCompleto.indice > 0;

        const temProximaPagina =
            !!estadoCompleto &&
            estadoCompleto.ativo &&
            !!getNextTourRoute(estadoCompleto.indice);

        voltar.disabled =
            etapaAtual === 0 &&
            !temPaginaAnterior;

        const ultimaEtapaDaPagina =
            etapaAtual ===
            etapasAtuais.length - 1;

        if (
            ultimaEtapaDaPagina &&
            temProximaPagina
        ) {

            proximo.innerHTML = `
                Próxima página
                <i class="fa-solid fa-arrow-right"></i>
            `;

        } else if (ultimaEtapaDaPagina) {

            proximo.innerHTML = `
                Concluir
                <i class="fa-solid fa-check"></i>
            `;

        } else {

            proximo.innerHTML = `
                Próximo
                <i class="fa-solid fa-arrow-right"></i>
            `;

        }


        restaurarMargensRolagem?.();
        restaurarMargensRolagem = null;
        if (elemento) {
            restaurarMargensRolagem?.();
            restaurarMargensRolagem = definirMargensRolagem(elemento, medirAreaSeguraTour(elemento));
            const compactViewport = window.innerWidth <= 600 || window.innerHeight <= 800;
            elemento.scrollIntoView({
                behavior: window.matchMedia?.("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth",
                block: compactViewport ? "start" : "center",
                inline: "nearest"
            });
        }

        const scrollController = new AbortController();
        targetResolutionController = scrollController;
        if (elemento) await esperarRolagemEstabilizar(elemento, scrollController.signal);
        if (targetResolutionController === scrollController) targetResolutionController = null;
        if (renderId !== renderEtapaId || !document.getElementById("tour-overlay")) return;
        if (elemento && !isTourTargetVisible(elemento, window)) {
            elemento = null;
            elementoAtual = null;
            restaurarMargensRolagem?.();
            restaurarMargensRolagem = null;
            caixaInformacional = true;
            modo = TOUR_STEP_MODE.INFORMATIONAL;
            setTemporaryTargetTabindex(null, modo);
            observarLayoutTour(null);
            document.getElementById("tour-overlay")?.setAttribute("data-tour-mode", modo);
            document.getElementById("tour-caixa")?.setAttribute("aria-modal", "true");
            document.getElementById("tour-texto").textContent = `${etapa.texto} ${mensagemAlvoIndisponivel(etapa)}`;
        }
        atualizarPosicao();
        focarEtapa();

    }


    const TEXTO_PIX_DEMONSTRACAO = "PORTO-AJUDA-DEMO-NAO-PAGAVEL";

    function prepararInterfaceDeEtapa(etapa) {
        if (!etapa.prepararSeletor) return false;
        const trigger = document.querySelector(etapa.prepararSeletor);
        if (!trigger || !isTourTargetVisible(trigger, window) || trigger.disabled) return false;
        const isHashLink = trigger instanceof HTMLAnchorElement && trigger.getAttribute("href")?.startsWith("#");
        const isNonSubmittingButton = trigger instanceof HTMLButtonElement && trigger.type === "button";
        if (!isHashLink && !isNonSubmittingButton) return false;
        trigger.click();
        return true;
    }

    function mensagemAlvoIndisponivel(etapa) {
        const mapaCarregando = document.querySelector("#tela-carregamento:not(.oculto)");
        if (mapaCarregando && getComputedStyle(mapaCarregando).display !== "none" && getComputedStyle(mapaCarregando).visibility !== "hidden") {
            return "O mapa ainda está carregando. Aguarde a lista de organizações terminar de carregar e volte a esta etapa; o tour não inicia buscas nem usa sua localização por conta própria.";
        }
        const seletor = etapa.destaqueSeletor || etapa.seletor;
        const alvo = seletor ? document.querySelector(seletor) : null;
        const rect = alvo?.getBoundingClientRect?.();
        if (rect && rect.width > 0 && rect.height > 0 && document.elementsFromPoint) {
            const stack = document.elementsFromPoint(rect.left + rect.width / 2, rect.top + rect.height / 2)
                .filter(item => !item.closest?.("#tour-overlay"));
            const bloqueador = stack.find(item => item !== alvo && !alvo.contains(item));
            const dialogo = bloqueador?.closest?.("dialog[open], [role='dialog'], [aria-modal='true'], #pa-personalization-consent, .pa-personalization-consent");
            if (dialogo) {
                const rotulo = `${dialogo.id || ""} ${dialogo.getAttribute("aria-label") || ""} ${dialogo.textContent || ""}`;
                if (/privacidade|personaliza/i.test(rotulo)) {
                    return "Um aviso de privacidade está cobrindo este conteúdo. Feche o tour, responda ao aviso e depois reabra o tour; ele não escolhe essa opção por você.";
                }
                return "Há uma janela aberta sobre este conteúdo. Feche o tour, conclua essa janela e reabra o tour para continuar.";
            }
        }
        return "Este elemento está indisponível no momento. Você pode continuar ou fechar o tour; nenhuma navegação será iniciada automaticamente.";
    }

    function atualizarDemonstracaoPix(etapa) {
        const demo = document.getElementById("tour-demo-pix");
        const host = document.getElementById("tour-demo-pix-qrcode");
        if (!demo || !host) return;
        demo.hidden = etapa.demonstrarPix !== true;
        if (demo.hidden) {
            host.replaceChildren();
            host.dataset.qrGerado = "false";
            const status = document.getElementById("tour-demo-pix-status");
            if (status) status.textContent = "";
            return;
        }
        if (host.dataset.qrGerado === "true") return;
        host.replaceChildren();
        const GeradorQR = window.QRCode;
        if (typeof GeradorQR !== "function") {
            host.textContent = "A prévia do QR Code não está disponível neste navegador.";
            host.dataset.qrGerado = "false";
            return;
        }
        new GeradorQR(host, {
            text: TEXTO_PIX_DEMONSTRACAO,
            width: 144,
            height: 144,
            correctLevel: GeradorQR.CorrectLevel?.M
        });
        host.dataset.qrGerado = "true";
    }

    async function copiarTextoDemoPix() {
        const status = document.getElementById("tour-demo-pix-status");
        try {
            await navigator.clipboard.writeText(TEXTO_PIX_DEMONSTRACAO);
            if (status) status.textContent = "Texto demonstrativo copiado. Ele não é um código de pagamento.";
        } catch {
            document.getElementById("tour-demo-pix-texto")?.select();
            if (status) status.textContent = "Selecione o texto de exemplo para copiá-lo. Ele não é um código de pagamento.";
        }
    }

    function definirMargensRolagem(target, safe) {
        const originalTop = target.style.scrollMarginTop;
        const originalBottom = target.style.scrollMarginBottom;
        target.style.scrollMarginTop = `${safe.top + 16}px`;
        target.style.scrollMarginBottom = `${safe.bottom + 16}px`;
        return () => {
            target.style.scrollMarginTop = originalTop;
            target.style.scrollMarginBottom = originalBottom;
        };
    }

    function esperarRolagemEstabilizar(target, signal, { quietMs = 120, maxMs = 1500 } = {}) {
        return new Promise(resolve => {
            let quietTimer = null;
            let maxTimer = null;
            let finished = false;
            const containers = [window];
            for (let ancestor = target.parentElement; ancestor; ancestor = ancestor.parentElement) {
                const style = getComputedStyle(ancestor);
                const scrollable = /auto|scroll|overlay/.test(`${style.overflowX} ${style.overflowY}`) &&
                    (ancestor.scrollHeight > ancestor.clientHeight || ancestor.scrollWidth > ancestor.clientWidth);
                if (scrollable) containers.push(ancestor);
            }
            const cleanup = () => {
                clearTimeout(quietTimer);
                clearTimeout(maxTimer);
                containers.forEach(container => {
                    container.removeEventListener("scroll", onScroll);
                    container.removeEventListener("scrollend", finish);
                });
                signal?.removeEventListener("abort", finish);
            };
            const finish = () => {
                if (finished) return;
                finished = true;
                cleanup();
                resolve();
            };
            const onScroll = () => {
                clearTimeout(quietTimer);
                quietTimer = setTimeout(finish, quietMs);
            };
            containers.forEach(container => {
                container.addEventListener("scroll", onScroll, { passive: true });
                container.addEventListener("scrollend", finish, { once: true });
            });
            maxTimer = setTimeout(finish, maxMs);
            quietTimer = setTimeout(finish, quietMs);
            signal?.addEventListener("abort", finish, { once: true });
            if (signal?.aborted) finish();
        });
    }

    /* =====================================================
       ATUALIZAR POSIÇÃO
    ===================================================== */

    function atualizarPosicao() {

        const destaque =
            document.getElementById(
                "tour-destaque"
            );

        const caixa =
            document.getElementById(
                "tour-caixa"
            );

        if (!destaque || !caixa) {
            return;
        }


        const rect = elementoAtual && isTourTargetVisible(elementoAtual, window)
            ? elementoAtual.getBoundingClientRect()
            : null;
        const layout = getTourShieldLayout(
            window.innerWidth,
            window.innerHeight,
            rect,
            caixaInformacional ? TOUR_STEP_MODE.INFORMATIONAL : TOUR_STEP_MODE.INTERACTIVE,
            8
        );
        for (const [region, area] of Object.entries(layout)) {
            const shield = document.querySelector(`[data-tour-shield="${region}"]`);
            if (!shield) continue;
            shield.style.left = `${area.left}px`;
            shield.style.top = `${area.top}px`;
            shield.style.width = `${area.width}px`;
            shield.style.height = `${area.height}px`;
        }
        destaque.hidden = !rect;
        if (!rect) {
            caixa.dataset.tourPosition = "center";
            caixa.classList.add("tour-compacto");
            caixa.style.maxHeight = "calc(100dvh - 16px)";
            caixa.style.overflowY = "auto";
            caixa.style.left = `${Math.max(12, (window.innerWidth - caixa.offsetWidth) / 2)}px`;
            caixa.style.top = `${Math.max(12, (window.innerHeight - caixa.offsetHeight) / 2)}px`;
            caixa.style.bottom = "auto";
            return;
        }


        /* ================================================
           DESTAQUE
        ================================================ */

        const margem = 8;

        destaque.style.top =
            `${rect.top - margem}px`;

        destaque.style.left =
            `${rect.left - margem}px`;

        destaque.style.width =
            `${rect.width + margem * 2}px`;

        destaque.style.height =
            `${rect.height + margem * 2}px`;


        /* ================================================
           POSICIONAMENTO DA CAIXA
        ================================================ */

        const caixaWidth =
            caixa.offsetWidth;

        const placement = getTourTooltipPlacement(
            window.innerWidth,
            window.innerHeight,
            rect,
            { width: caixaWidth, height: Math.max(caixa.offsetHeight, caixa.scrollHeight) },
            medirAreaSeguraTour(elementoAtual),
            16
        );
        caixa.dataset.tourPosition = placement.position;
        caixa.classList.toggle("tour-compacto", placement.compact);
        caixa.style.left = `${placement.left}px`;
        caixa.style.top = `${placement.top}px`;
        caixa.style.right = "auto";
        caixa.style.bottom = "auto";
        caixa.style.maxHeight = placement.compact ? `${placement.height}px` : "";
        caixa.style.overflowY = placement.compact ? "auto" : "";

    }

    function medirAreaSeguraTour(target) {
        const insets = { top: 8, right: 8, bottom: 8, left: 8 };
        const elements = document.querySelectorAll("header.navbar, header[role='banner'], footer, #footer");
        for (const element of elements) {
            if (target && element.contains(target)) continue;
            const style = getComputedStyle(element);
            if (style.position !== "fixed" && style.position !== "sticky") continue;
            if (style.display === "none" || style.visibility === "hidden") continue;
            const rect = element.getBoundingClientRect();
            if (rect.width <= 0 || rect.height <= 0) continue;
            const spansViewportWidth = rect.width >= window.innerWidth * 0.75;
            const isNarrowSidePanel = rect.width < window.innerWidth * 0.5 && rect.height >= window.innerHeight * 0.5;
            if (spansViewportWidth && rect.top <= 2 && rect.bottom > insets.top) insets.top = Math.ceil(rect.bottom + 12);
            if (spansViewportWidth && rect.bottom >= window.innerHeight - 2 && rect.top < window.innerHeight - insets.bottom) {
                insets.bottom = Math.ceil(window.innerHeight - rect.top + 12);
            }
            if (isNarrowSidePanel && rect.left <= 2 && rect.right > insets.left) insets.left = Math.ceil(rect.right + 12);
            if (isNarrowSidePanel && rect.right >= window.innerWidth - 2 && rect.left < window.innerWidth - insets.right) {
                insets.right = Math.ceil(window.innerWidth - rect.left + 12);
            }
        }
        return insets;
    }

    function observarLayoutTour(alvo) {
        const caixa = document.getElementById("tour-caixa");
        containersRolagemTour.forEach(container => container.removeEventListener("scroll", atualizarPosicao));
        containersRolagemTour = [];
        for (let ancestor = alvo?.parentElement; ancestor; ancestor = ancestor.parentElement) {
            const style = getComputedStyle(ancestor);
            const scrollable = /auto|scroll|overlay/.test(`${style.overflowX} ${style.overflowY}`) &&
                (ancestor.scrollHeight > ancestor.clientHeight || ancestor.scrollWidth > ancestor.clientWidth);
            if (scrollable) {
                ancestor.addEventListener("scroll", atualizarPosicao, { passive: true });
                containersRolagemTour.push(ancestor);
            }
        }
        if (typeof ResizeObserver === "function") {
            if (!tourLayoutObserver) {
                tourLayoutObserver = new ResizeObserver(() => window.requestAnimationFrame(atualizarPosicao));
                if (caixa) tourLayoutObserver.observe(caixa);
            }
            if (alvoObservado && alvoObservado !== alvo) tourLayoutObserver.unobserve(alvoObservado);
            if (alvo && alvoObservado !== alvo) tourLayoutObserver.observe(alvo);
            alvoObservado = alvo || null;
        }
    }


    /* =====================================================
       PRÓXIMA ETAPA
    ===================================================== */

    function proximaEtapa() {

        if (
            etapaAtual <
            etapasAtuais.length - 1
        ) {

            etapaAtual++;

            mostrarEtapa();

            return;

        }

        const estado =
            lerEstadoTourCompleto();

        if (estado && estado.ativo) {

            const proxima = getNextTourRoute(estado.indice);

            if (proxima) {

                salvarEstadoTourCompleto(createTourProgress(estado.indice + 1, 0));

                window.location.href =
                    proxima.url;

                return;

            }

        }

        finalizarTour();

    }


    /* =====================================================
       ETAPA ANTERIOR
    ===================================================== */

    function etapaAnterior() {

        if (etapaAtual > 0) {

            etapaAtual--;

            mostrarEtapa();

            return;

        }

        const estado =
            lerEstadoTourCompleto();

        if (
            estado &&
            estado.ativo &&
            estado.indice > 0
        ) {

            const anterior = getPreviousTourRoute(estado.indice);

            salvarEstadoTourCompleto(createTourProgress(estado.indice - 1, "last"));

            window.location.href =
                anterior.url;

        }

    }

    function setTemporaryTargetTabindex(target, mode) {
        restaurarTabindexAlvo?.();
        restaurarTabindexAlvo = null;
        if (!target || mode !== TOUR_STEP_MODE.INTERACTIVE) return;
        const hadTabindex = target.hasAttribute("tabindex");
        const previousTabindex = target.getAttribute("tabindex");
        const needsTabindex = !target.matches("button,a,input,select,textarea,[tabindex]:not([tabindex='-1'])");
        target.classList.add("tour-alvo-foco");
        if (needsTabindex) target.setAttribute("tabindex", "-1");
        restaurarTabindexAlvo = () => {
            if (needsTabindex) {
                if (hadTabindex) target.setAttribute("tabindex", previousTabindex);
                else target.removeAttribute("tabindex");
            }
            target.classList.remove("tour-alvo-foco");
            restaurarTabindexAlvo = null;
        };
    }

    function focarEtapa() {
        // A etapa continua com foco nos controles do tour; campos de texto não abrem o teclado móvel sozinhos.
        if (document.activeElement?.closest?.("#tour-caixa")) return;
        document.getElementById("tour-fechar")?.focus({ preventScroll: true });
    }

    function tratarTeclasTour(event) {
        const overlay = document.getElementById("tour-overlay");
        if (!overlay) return;
        if (event.key === "Escape") {
            event.preventDefault();
            event.stopImmediatePropagation();
            finalizarTour();
            return;
        }
        if (event.key !== "Tab") return;

        const selector = "button:not(:disabled), a[href], input:not(:disabled), select:not(:disabled), textarea:not(:disabled), [tabindex]:not([tabindex='-1'])";
        const controls = [...overlay.querySelectorAll(selector)];
        const interactiveTargets = !caixaInformacional && elementoAtual && isTourTargetVisible(elementoAtual, window)
            ? [...(elementoAtual.matches(selector) ? [elementoAtual] : elementoAtual.querySelectorAll(selector))]
            : [];
        const focusables = [...new Set([...controls, ...interactiveTargets])].filter(element => !element.hidden && element.getClientRects().length > 0);
        if (!focusables.length) return;
        const activeIndex = focusables.indexOf(document.activeElement);
        const nextIndex = event.shiftKey
            ? activeIndex <= 0 ? focusables.length - 1 : activeIndex - 1
            : activeIndex < 0 || activeIndex === focusables.length - 1 ? 0 : activeIndex + 1;
        event.preventDefault();
        focusables[nextIndex].focus();
    }


    /* =====================================================
       FINALIZAR
    ===================================================== */

    function finalizarTour() {

        const overlay =
            document.getElementById(
                "tour-overlay"
            );

        if (!overlay) {
            return;
        }


        overlay.classList.add(
            "tour-saindo"
        );

        limparEstadoTourCompleto();
        targetResolutionController?.abort();
        targetResolutionController = null;
        restaurarMargensRolagem?.();
        restaurarMargensRolagem = null;
        renderEtapaId++;
        tourLayoutObserver?.disconnect();
        tourLayoutObserver = null;
        alvoObservado = null;
        containersRolagemTour.forEach(container => container.removeEventListener("scroll", atualizarPosicao));
        containersRolagemTour = [];
        restaurarTabindexAlvo?.();
        document.removeEventListener("keydown", tratarTeclasTour, true);


        setTimeout(() => {

            overlay.remove();

            elementoAtual = null;
            focoAnterior?.focus?.({ preventScroll: true });
            focoAnterior = null;

        }, 220);

    }


    /* =====================================================
       BOTÃO DO FOOTER
    ===================================================== */

    document.addEventListener(
        "click",
        evento => {

            const botao =
                evento.target.closest(
                    "#btn-tour"
                );

            if (!botao) {
                return;
            }

            iniciarTourCompleto();

        }
    );


    /* =====================================================
       F1 / ESC
    ===================================================== */

    document.addEventListener(
        "keydown",
        evento => {

            /* F1 */

            if (
                evento.key === "F1"
            ) {

                evento.preventDefault();

                if (
                    !document.getElementById(
                        "tour-overlay"
                    )
                ) {

                    iniciarTourCompleto();

                }

                return;
            }


            /* ESC */

            if (
                evento.key === "Escape"
            ) {

                if (
                    document.getElementById(
                        "tour-overlay"
                    )
                ) {

                    finalizarTour();

                }

            }

        }
    );


    /* =====================================================
       REDIMENSIONAMENTO
    ===================================================== */

    window.addEventListener(
        "resize",
        () => {

            if (
                !document.getElementById(
                    "tour-overlay"
                )
            ) {
                return;
            }

            atualizarPosicao();

        }
    );


    /* =====================================================
       SCROLL MANUAL
    ===================================================== */

    window.addEventListener(
        "scroll",
        () => {

            if (
                !document.getElementById(
                    "tour-overlay"
                )
            ) {
                return;
            }

            atualizarPosicao();

        },
        { passive: true }
    );

    window.visualViewport?.addEventListener("resize", () => {
        if (document.getElementById("tour-overlay")) {
            window.requestAnimationFrame(() => window.requestAnimationFrame(atualizarPosicao));
        }
    }, { passive: true });

    function retomarTourCompletoSeNecessario({ restauradoPeloHistorico = false } = {}) {
        const estado = lerEstadoTourCompleto();
        if (!estado?.ativo) {
            if (restauradoPeloHistorico && document.getElementById("tour-overlay")) finalizarTour();
            return;
        }

        const reconciliacao = reconcileTourProgress(estado, identificarPagina());
        if (reconciliacao.action !== "resume") {
            limparEstadoTourCompleto();
            if (restauradoPeloHistorico && document.getElementById("tour-overlay")) finalizarTour();
            return;
        }

        const progresso = reconciliacao.progress;
        salvarEstadoTourCompleto(progresso);

        // A página pode voltar do back-forward cache com o overlay antigo já no DOM.
        if (restauradoPeloHistorico) {
            document.getElementById("tour-overlay")?.remove();
            targetResolutionController?.abort();
            targetResolutionController = null;
            restaurarMargensRolagem?.();
            restaurarMargensRolagem = null;
            document.removeEventListener("keydown", tratarTeclasTour, true);
            restaurarTabindexAlvo?.();
            containersRolagemTour.forEach(container => container.removeEventListener("scroll", atualizarPosicao));
            containersRolagemTour = [];
            renderEtapaId++;
            elementoAtual = null;
        }

        const iniciar = () => iniciarTour({ etapaInicial: progresso.etapa });

        if (document.readyState === "complete") iniciar();
        else window.addEventListener("load", iniciar, { once: true });
    }

    retomarTourCompletoSeNecessario();

    window.addEventListener("pageshow", evento => {
        if (evento.persisted) {
            retomarTourCompletoSeNecessario({ restauradoPeloHistorico: true });
        }
    });


    /* =====================================================
       DISPONIBILIZAR GLOBALMENTE
    ===================================================== */

    window.iniciarTourPortoAjuda =
        iniciarTour;

    window.iniciarTourCompletoPortoAjuda =
        iniciarTourCompleto;

})();

// ========================================
// CÓDIGO SECRETO - KONAMI CODE
// ========================================

const easterEggs = [
    {
        tipo: "frase",
        conteudo: "The cake is a lie - Portal"
    },
    {
        tipo: "frase",
        conteudo: "You're gonna have a bad time. - Undertale"
    },
    {
        tipo: "frase",
        conteudo: "Toasty! - Mortal Kombat"
    },
    {
        tipo: "frase",
        conteudo: "There is no cow level - Diablo"
    },
    {
        tipo: "frase",
        conteudo: "All your base are belong to us - Zero Wing"
    },
    {
        tipo: "frase",
        conteudo: "Do a barrel roll! - Star Fox"
    },
    {
        tipo: "frase",
        conteudo: "Would you kindly? - BioShock"
    },
    {
        tipo: "frase",
        conteudo: "War never changes. - Fallout"
    },
    {
        tipo: "frase",
        conteudo: "It's dangerous to go alone! Take this. - The Legend of Zelda"
    },
    {
        tipo: "frase",
        conteudo: "The right man in the wrong place. - Half-Life 2"
    },
    {
        tipo: "frase",
        conteudo: "Stay awhile and listen. - Diablo II"
    },
    {
        tipo: "frase",
        conteudo: "Praise the sun! - Dark Souls"
    },
    {
        tipo: "frase",
        conteudo: "Snake? Snake?! SNAAAKE! - Metal Gear Solid"
    },
    {
        tipo: "frase",
        conteudo: "Irineu, você não sabe nem eu!"
    },
    {
        tipo: "frase",
        conteudo: "Dança, gatinho, dança!"
    },
    {
        tipo: "frase",
        conteudo: "Ô loco, meu!"
    },
    {
        tipo: "frase",
        conteudo: "Rapaz, que isso!"
    },
    {
        tipo: "frase",
        conteudo: "Quem quer dinheiro?"
    },
    {
        tipo: "frase",
        conteudo: "Ma ôê!"
    },
    {
        tipo: "frase",
        conteudo: "Tá pegando fogo, bicho!"
    },
    {
        tipo: "frase",
        conteudo: "Se vira nos 30!"
    },
    {
        tipo: "frase",
        conteudo: "You're gonna have a bad time. - Undertale"
    },
    {
        tipo: "frase",
        conteudo: "Rip and tear. - Doom"
    },
    {
        tipo: "frase",
        conteudo: "I used to be an adventurer like you... - Skyrim"
    },
    {
        tipo: "frase",
        conteudo: "Hey! Listen! - The Legend of Zelda: Ocarina of Time"
    },
    {
        tipo: "frase",
        conteudo: "Zug zug. - World of Warcraft"
    },
    {
        tipo: "frase",
        conteudo: "Parece que você descobriu uma coisa que não deveria estar aqui..."
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/xTQQ1vfn68g?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/RpeZtgF6zA4?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/FWuAiQt5bsc?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/-gJ6Yf5xbwA?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/7CHUtmnAS-k?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/f5pCVs10uZs?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/3QFhxUyMyM4?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/CIF-r7F2clc?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/vMJ6rUG2rGc?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/4iisysmwB_k?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/nXtU_ckgnl4?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/TpAu95MjO0I?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/4hYt9OsBJ-Q?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/1XSysnj2Bk0?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/9n7JNGYFidM?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/imM_BHL5EAw?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/BeSGOfUS-9I?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/qthxa7m_B4E?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/LJHZ15s0Tus?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/AFkoZRHE8fI?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "video",
        conteudo: "https://www.youtube.com/embed/Um9L184uXuI?autoplay=1&controls=0&disablekb=1&fs=0&rel=0&playsinline=1"
    },
    {
        tipo: "doom",
        conteudo: "../doom/index.html"
    }
];

const codigoSecreto = [
    "ArrowUp",
    "ArrowUp",
    "ArrowDown",
    "ArrowDown",
    "ArrowLeft",
    "ArrowRight",
    "ArrowLeft",
    "ArrowRight",
    "KeyB",
    "KeyA"
];

let progressoCodigo = 0;


// ========================================
// DETECTAR CÓDIGO SECRETO
// ========================================

document.addEventListener("keydown", (event) => {

    // Não interfere enquanto a pessoa estiver digitando
    const elemento = event.target;

    if (
        elemento.tagName === "INPUT" ||
        elemento.tagName === "TEXTAREA" ||
        elemento.tagName === "SELECT" ||
        elemento.isContentEditable
    ) {
        return;
    }


    // ========================================
    // FECHAR DOOM COM ESC
    // ========================================

    if (event.key === "Escape") {

        const mensagem =
            document.getElementById("mensagem-secreta");

        if (mensagem) {

            // Para qualquer narração
            if ("speechSynthesis" in window) {
                speechSynthesis.cancel();
            }

            mensagem.remove();
        }

        return;
    }


    // ========================================
    // VERIFICA A PRÓXIMA TECLA DA SEQUÊNCIA
    // ========================================

    if (event.code === codigoSecreto[progressoCodigo]) {

        progressoCodigo++;

        // Código completo
        if (progressoCodigo === codigoSecreto.length) {

            mostrarEasterEgg();

            // Reinicia para poder descobrir novamente
            progressoCodigo = 0;
        }

    } else {

        // Se errar, reinicia.
        // Se a tecla pressionada for um novo "↑",
        // ela já começa uma nova tentativa.
        progressoCodigo =
            event.code === codigoSecreto[0] ? 1 : 0;
    }
});


// ========================================
// MOSTRAR EASTER EGG
// ========================================

function mostrarEasterEgg() {

    // Não deixa abrir dois ao mesmo tempo
    if (document.getElementById("mensagem-secreta")) {
        return;
    }


    // ========================================
    // VERIFICA SE EXISTEM EASTER EGGS
    // ========================================

    if (!easterEggs || easterEggs.length === 0) {

        console.warn(
            "Nenhum easter egg foi cadastrado."
        );

        return;
    }


    // ========================================
    // SORTEIO POR PROBABILIDADE
    // ========================================
    //
    // 49,5% → frase
    // 49,5% → vídeo
    // 1%    → DOOM
    //

    const sorteio = Math.random() * 100;

    let tipoEscolhido;

    if (sorteio < 49.5) {

        tipoEscolhido = "frase";

    } else if (sorteio < 99) {

        tipoEscolhido = "video";

    } else {

        tipoEscolhido = "doom";
    }


    // ========================================
    // PEGA APENAS OS EASTER EGGS
    // DO TIPO SORTEADO
    // ========================================

    const easterEggsDisponiveis =
        easterEggs.filter(
            item => item.tipo === tipoEscolhido
        );


    // ========================================
    // VERIFICA SE EXISTE ALGUM ITEM
    // ========================================

    if (easterEggsDisponiveis.length === 0) {

        console.warn(
            `Nenhum easter egg do tipo "${tipoEscolhido}" foi cadastrado.`
        );

        return;
    }


    // ========================================
    // SORTEIA UM ITEM DENTRO DO TIPO
    // ========================================

    const easterEgg =
        easterEggsDisponiveis[
        Math.floor(
            Math.random() *
            easterEggsDisponiveis.length
        )
        ];


    // ========================================
    // VERIFICA SE O TIPO É VÁLIDO
    // ========================================

    if (
        easterEgg.tipo !== "frase" &&
        easterEgg.tipo !== "video" &&
        easterEgg.tipo !== "doom"
    ) {

        console.warn(
            "Tipo de easter egg inválido:",
            easterEgg.tipo
        );

        return;
    }


    // ========================================
    // CRIA O MODAL
    // ========================================

    const mensagem =
        document.createElement("div");

    mensagem.id = "mensagem-secreta";


    // ========================================
    // EASTER EGG DE FRASE
    // ========================================

    if (easterEgg.tipo === "frase") {

        mensagem.innerHTML = `
            <div class="mensagem-secreta-conteudo">

                <span class="mensagem-secreta-icone">
                    ✦
                </span>

                <h2>Easter Egg encontrado!</h2>

                <p>
                    ${easterEgg.conteudo}
                </p>

                <button
                    type="button"
                    id="fechar-segredo">
                    Fechar
                </button>

            </div>
        `;


        // ========================================
        // NARRAÇÃO DA FRASE
        // ========================================

        if ("speechSynthesis" in window) {

            const fala =
                new SpeechSynthesisUtterance(
                    easterEgg.conteudo
                );

            fala.lang = "pt-BR";
            fala.volume = 1;
            fala.rate = 1;
            fala.pitch = 1;


            // Cancela qualquer fala anterior
            speechSynthesis.cancel();


            // Fala a frase
            speechSynthesis.speak(fala);
        }
    }


    // ========================================
    // EASTER EGG DE VÍDEO
    // ========================================

    else if (easterEgg.tipo === "video") {

        mensagem.innerHTML = `
            <div class="mensagem-secreta-conteudo">

                <span class="mensagem-secreta-icone">
                    ✦
                </span>

                <h2>Easter Egg encontrado!</h2>

                <div class="video-secreto">

                    <iframe
                        src="${easterEgg.conteudo}"
                        title="Easter Egg"
                        frameborder="0"
                        allow="autoplay; encrypted-media"
                        tabindex="-1">
                    </iframe>

                </div>

                <button
                    type="button"
                    id="fechar-segredo">
                    Fechar
                </button>

            </div>
        `;
    }


    // ========================================
    // EASTER EGG DOOM
    // ========================================

    else if (easterEgg.tipo === "doom") {

        mensagem.innerHTML = `
            <div class="doom-container">

                <iframe
                    src="${easterEgg.conteudo}"
                    class="doom-frame"
                    title="DOOM"
                    allow="fullscreen; autoplay"
                    allowfullscreen>
                </iframe>

            </div>
        `;
    }


    // ========================================
    // ADICIONA AO SITE
    // ========================================

    document.body.appendChild(mensagem);


    // ========================================
    // CONFIGURA O IFRAME
    // ========================================

    const iframe =
        mensagem.querySelector("iframe");


    if (iframe) {

        // Vídeos não podem ser clicados
        if (easterEgg.tipo === "video") {

            iframe.style.pointerEvents = "none";
        }

        // DOOM permanece completamente interativo
    }


    // ========================================
    // BOTÃO FECHAR
    // ========================================

    const botaoFechar =
        mensagem.querySelector("#fechar-segredo");


    if (botaoFechar) {

        botaoFechar.addEventListener(
            "click",
            () => {

                // Para a narração
                if ("speechSynthesis" in window) {
                    speechSynthesis.cancel();
                }

                // Remove o modal
                mensagem.remove();
            }
        );
    }


    // ========================================
    // CLICAR FORA PARA FECHAR
    // ========================================

    mensagem.addEventListener(
        "click",
        (event) => {

            // O DOOM não fecha ao clicar fora
            if (easterEgg.tipo === "doom") {
                return;
            }


            // Frase e vídeo fecham ao clicar no fundo
            if (event.target === mensagem) {

                // Para a narração
                if ("speechSynthesis" in window) {
                    speechSynthesis.cancel();
                }

                mensagem.remove();
            }
        }
    );
}
