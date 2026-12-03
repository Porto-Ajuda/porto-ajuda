package com.portoajuda.aplicacao_osc.socialnews;

import java.util.List;
import java.util.Set;

/** Explicit, source-by-source discovery and reuse decisions. Unknown domains are never trusted by RSS. */
public final class SocialNewsPublisherRegistry {
    private SocialNewsPublisherRegistry() { }

    private static final String AB_HOST = "agenciabrasil.ebc.com.br";
    private static final String CAMARA_HOST = "www.camara.leg.br";

    private static final List<Publisher> ALL = List.of(
            p("agencia-brasil", "Agência Brasil", "https://agenciabrasil.ebc.com.br/",
                    List.of("https://agenciabrasil.ebc.com.br/rss/direitos-humanos/feed.xml",
                            "https://agenciabrasil.ebc.com.br/rss/educacao/feed.xml",
                            "https://agenciabrasil.ebc.com.br/rss/saude/feed.xml",
                            "https://agenciabrasil.ebc.com.br/rss/meio-ambiente/feed.xml",
                            "https://agenciabrasil.ebc.com.br/rss/cultura/feed.xml",
                            "https://agenciabrasil.ebc.com.br/rss/geral/feed.xml"),
                    Set.of(AB_HOST), Set.of(AB_HOST, "imagens.ebc.com.br"), "NACIONAL", "RSS/Atom",
                    "LICENSED_REPRODUCTION", "Reprodução não comercial autorizada com crédito Agência Brasil; materiais de agências parceiras são excluídos.",
                    "Imagens próprias apenas com crédito identificado; imagens de parceiros não são aceitas.",
                    "https://www.gov.br/pt-br/servicos/acessar-noticias-em-tempo-real-gratuitamente",
                    "Agência Brasil; preservar integridade e link original.", "Drupal/HTML e RSS; imagem passa por autorização própria.",
                    "iframe avaliado individualmente; leitor externo usa origem permitida", 6, true, null),
            p("agencia-camara", "Agência Câmara", "https://www.camara.leg.br/noticias/",
                    List.of("https://www.camara.leg.br/noticias/rss/dinamico/DIREITOS-HUMANOS",
                            "https://www.camara.leg.br/noticias/rss/dinamico/ASSISTENCIA-SOCIAL",
                            "https://www.camara.leg.br/noticias/rss/dinamico/SAUDE",
                            "https://www.camara.leg.br/noticias/rss/dinamico/MEIO-AMBIENTE"),
                    Set.of(CAMARA_HOST), Set.of(), "NACIONAL", "RSS",
                    "LICENSED_REPRODUCTION", "A reprodução de notícias da Agência Câmara é autorizada com crédito; imagens exigem autorização/crédito próprios e ficam desativadas.",
                    "Não reutilizar imagens de RSS; só imagens do Banco de Imagens com os créditos exigidos, após validação específica.",
                    "https://www2.camara.leg.br/comunicacao/assessoria-de-imprensa/guia-para-jornalistas/noticias-e-fotografias",
                    "Agência Câmara; preservar sentido e link original.", "RSS oficial; imagem bloqueada até validação específica.",
                    "Política do leitor incorporado ainda não aprovada; link direto disponível.", 4, true, null),
            p("agencia-senado", "Agência Senado", "https://www12.senado.leg.br/noticias/",
                    List.of("https://www12.senado.leg.br/noticias/feed/todasnoticias/RSS"),
                    Set.of("www12.senado.leg.br"), Set.of(), "NACIONAL", "RSS",
                    "LICENSED_REPRODUCTION", "A política permite reprodução íntegra sem descaracterização, com citação Agência Senado e autor; fluxo atual não armazena autor de texto separadamente.",
                    "A política também permite fotografias com crédito, mas o fluxo atual não valida propriedade de cada imagem; imagens desativadas.",
                    "https://www12.senado.leg.br/assessoria-de-imprensa/noticias/politica-de-uso",
                    "Agência Senado e autor são exigidos.", "RSS mistura matérias e conteúdo de áudio/vídeo; autor ausente em itens verificados.",
                    "X-Frame-Options observado como SAMEORIGIN; não aprovado para iframe externo.", 1, false,
                    "Aguardando campo de autoria textual e filtro/validação de itens com autoria; não será coletado automaticamente."),
            p("ministerio-saude", "Ministério da Saúde", "https://www.gov.br/saude/pt-br/assuntos/noticias",
                    List.of(), Set.of("www.gov.br"), Set.of(), "NACIONAL", "RSS/Atom anunciado pelo CMS",
                    "REFERENCE_ONLY", "A página e feeds Atom estão acessíveis; os termos encontrados não comprovam licença específica para republicar notícias do Ministério e anexos de terceiros.",
                    "Sem autorização específica por imagem; usar fallback.", "https://www.gov.br/pt-br/rss/colecoes-de-rss",
                    "Somente referência independente após curadoria editorial.", "Feeds oficiais respondem 200/Atom; sem permissão de reprodução específica validada.",
                    "Não aprovado para incorporação; direct link somente.", 0, false,
                    "Uso editorial independente e condições de reutilização das notícias não confirmados."),
            p("mdhc", "Ministério dos Direitos Humanos e da Cidadania", "https://www.gov.br/mdh/pt-br/assuntos/noticias/noticias",
                    List.of(), Set.of("www.gov.br"), Set.of(), "NACIONAL", "Página institucional; feed não localizado",
                    "REFERENCE_ONLY", "Não foi encontrada licença de reprodução específica para a cobertura jornalística; licença geral não foi presumida para notícias e anexos de terceiros.",
                    "Não verificada.", "https://www.gov.br/mdh/pt-br/assuntos/noticias/noticias",
                    "Referência editorial manual, título factual e resumo independente.", "Página oficial responde 200; endpoints RSS tentados retornaram 404; sem API oficial localizada.",
                    "Não aprovado para incorporação; direct link somente.", 0, false,
                    "Feed/API oficial e direito de republicação automatizada não confirmados."),
            p("mds", "Ministério do Desenvolvimento e Assistência Social", "https://www.gov.br/mds/pt-br/noticias-e-conteudos/Noticias",
                    List.of(), Set.of("www.gov.br"), Set.of(), "NACIONAL", "Página institucional; URL feed candidate returned HTML",
                    "REFERENCE_ONLY", "Permissão específica para reprodução de notícias não localizada.",
                    "Não verificada.", "https://www.gov.br/mds/pt-br/noticias-e-conteudos/Noticias",
                    "Referência editorial manual, título factual e resumo independente.", "Página responde 200; candidate ?format=feed&type=rss retornou text/html, não RSS; sem API oficial localizada.",
                    "Não aprovado para incorporação; direct link somente.", 0, false,
                    "Feed/API válido e licença de reutilização não confirmados."),
            p("fiocruz", "Fiocruz / Agência Fiocruz de Notícias", "https://agencia.fiocruz.br/",
                    List.of(), Set.of(), Set.of(), "NACIONAL", "Feed/API oficial não confirmado",
                    "REFERENCE_ONLY", "Políticas encontradas de unidades específicas não podem ser generalizadas à Agência Fiocruz nacional.",
                    "Autorização por imagem não confirmada.", "https://agencia.fiocruz.br/",
                    "Referência manual após curadoria; resumo independente.", "Sem feed/API oficial e política nacional de reutilização confirmados nesta auditoria.",
                    "Não avaliado.", 0, false, "Escopo da licença e endpoint oficial de discovery não confirmados."),
            p("ipea", "Ipea", "https://www.ipea.gov.br/portal/",
                    List.of(), Set.of(), Set.of(), "NACIONAL", "Feed/API oficial não confirmado",
                    "REFERENCE_ONLY", "A licença CC BY da revista PPP cobre a revista, não pode ser estendida ao portal de notícias institucional.",
                    "Autorização por imagem não confirmada.", "https://www.ipea.gov.br/portal/acessoainformacao/diretoriacolegiada/2025/2025.07.31/Política%20de%20Comunicação%20Ipea%202025.pdf",
                    "Referência manual após curadoria; resumo independente.", "Sem feed/API de notícias e licença aplicável ao portal confirmados nesta auditoria.",
                    "Não avaliado.", 0, false, "Escopo de licença do portal e endpoint oficial de discovery não confirmados."),
            p("agencia-sp", "Agência SP", "https://www.agenciasp.sp.gov.br/",
                    List.of(), Set.of(), Set.of(), "ESTADO-SP", "Feed/API oficial não confirmado",
                    "REFERENCE_ONLY", "Não foi encontrada permissão de reprodução aplicável às notícias; feed de terceiro não é usado.",
                    "Não verificada.", "https://www.agenciasp.sp.gov.br/",
                    "Referência manual após curadoria; resumo independente.", "Site oficial acessível; nenhum feed/API oficialmente anunciado foi confirmado.",
                    "Não avaliado.", 0, false, "Feed/API oficial e licença de reutilização não confirmados."),
            municipal("santos", "Santos", "https://www.santos.sp.gov.br/", "www.santos.sp.gov.br"),
            municipal("sao-vicente", "São Vicente", "https://www.saovicente.sp.gov.br/", "www.saovicente.sp.gov.br"),
            municipal("praia-grande", "Praia Grande", "https://www2.praiagrande.sp.gov.br/", "www2.praiagrande.sp.gov.br"),
            municipal("guaruja", "Guarujá", "https://www.guaruja.sp.gov.br/", "www.guaruja.sp.gov.br"),
            municipal("cubatao", "Cubatão", "https://cubatao.sp.gov.br/", "cubatao.sp.gov.br"),
            municipal("bertioga", "Bertioga", "https://www.bertioga.sp.gov.br/", "www.bertioga.sp.gov.br"),
            municipal("mongagua", "Mongaguá", "https://www.mongagua.sp.gov.br/", "www.mongagua.sp.gov.br"),
            municipal("itanhaem", "Itanhaém", "https://www.itanhaem.sp.gov.br/", "www.itanhaem.sp.gov.br"),
            municipal("peruibe", "Peruíbe", "https://www.peruibe.sp.gov.br/", "www.peruibe.sp.gov.br"),
            commercial("g1-nacional", "G1 Nacional", "https://g1.globo.com/", "RSS endpoint unverified; no reuse permission verified."),
            commercial("g1-santos", "G1 Santos e Região", "https://g1.globo.com/sp/santos-regiao/", "RSS endpoint for this edition and reuse policy unverified."),
            commercial("a-tribuna", "A Tribuna", "https://www.atribuna.com.br/", "Terms prohibit copying/reproducing any content without express permission; no approved RSS/API verified."),
            commercial("uol", "UOL Notícias", "https://noticias.uol.com.br/", "Automated spider/data-mining prohibited; nonpersonal copying/storage and reproduction require written permission."),
            commercial("cnn-brasil", "CNN Brasil", "https://www.cnnbrasil.com.br/", "Terms require prior express authorization for reproduction/distribution; no approved feed licence verified."),
            commercial("r7", "R7", "https://www.r7.com/", "Automated access without a signed contract and redistribution/reuse require prior written consent."),
            commercial("bbc-brasil", "BBC News Brasil", "https://www.bbc.com/portuguese", "BBC syndication terms distinguish personal social sharing from business use; organizational metadata licence not verified."),
            commercial("folha", "Folha de S.Paulo", "https://www.folha.uol.com.br/", "Reuse requires written permission; paywall and RSS reuse permissions not verified."),
            commercial("estadao", "Estadão", "https://www.estadao.com.br/", "Terms for subscribers prohibit redistribution, reproduction, storage and clipping; no syndication licence verified.")
    );

    private static Publisher municipal(String id, String city, String website, String host) {
        return p("municipio-" + id, "Prefeitura de " + city, website, List.of(), Set.of(host), Set.of(), "REGIONAL-SP",
                "Página oficial; feeds não anunciados ou direitos não verificados", "REFERENCE_ONLY",
                "Site municipal é fonte oficial, mas não foi localizada licença específica para reprodução automatizada de notícias.",
                "Não verificada; fallback ilustrativo.", website, "Referência editorial manual, título factual e descrição escrita independentemente.",
                "Páginas oficiais verificadas; para Cubatão/Itanhaém/Mongaguá há feeds tecnicamente acessíveis, mas condições de reutilização não foram verificadas.",
                "Não avaliado.", 0, false, "Sem autorização de reutilização de conteúdo/imagens; feeds não serão coletados automaticamente.");
    }

    private static Publisher commercial(String id, String name, String website, String reason) {
        return p(id, name, website, List.of(), Set.of(), Set.of(), "BRASIL", "Discovery automática não autorizada/não verificada",
                "REFERENCE_ONLY", "Política não autoriza a reprodução automatizada para este uso sem permissão específica.",
                "Fotografias não autorizadas.", website, "Apenas referências editoriais manuais com descrição independente, quando legalmente apropriado.",
                reason, "Não avaliado; links externos serão usados.", 0, false, reason);
    }

    private static Publisher p(String id, String name, String website, List<String> feeds, Set<String> articleHosts,
            Set<String> imageHosts, String geography, String discovery, String mode, String reuse, String image,
            String policyUrl, String attribution, String extraction, String framing, int requestLimit,
            boolean enabled, String disabledReason) {
        return new Publisher(id, name, website, List.copyOf(feeds), Set.copyOf(articleHosts), Set.copyOf(imageHosts),
                geography, discovery, mode, reuse, image, policyUrl, attribution, extraction, framing, requestLimit,
                enabled, disabledReason);
    }

    public static List<Publisher> all() { return ALL; }
    public static List<Publisher> enabled() { return ALL.stream().filter(Publisher::enabled).toList(); }
    public static Publisher byId(String id) { return ALL.stream().filter(p -> p.id().equals(id)).findFirst().orElse(null); }
    public static Publisher byArticleHost(String host) {
        if (host == null) return null;
        return ALL.stream().filter(Publisher::enabled).filter(p -> p.articleHosts().contains(host.toLowerCase())).findFirst().orElse(null);
    }
    public static Publisher byFeed(String feedUrl) {
        return ALL.stream().filter(Publisher::enabled).filter(p -> p.feedUrls().contains(feedUrl)).findFirst().orElse(null);
    }

    public record Publisher(String id, String displayName, String officialWebsite, List<String> feedUrls,
            Set<String> articleHosts, Set<String> imageHosts, String geographicCoverage, String discoveryMethods,
            String publicationMode, String articleReusePolicy, String imageReusePolicy, String officialPolicyUrl,
            String requiredAttribution, String extractionRules, String framingCompatibility, int requestLimit,
            boolean enabled, String disabledReason) { }
}
