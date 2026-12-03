package com.portoajuda.aplicacao_osc.socialnews;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Deterministic 0–50 social-relevance rubric, independent of geographic and recency ranking. */
public final class SocialNewsRelevanceScorer {
    private static final Map<String, Set<String>> CAUSES = causes();
    private static final Set<String> INITIATIVE = Set.of("campanha de vacinacao", "campanha de imunizacao", "campanha de arrecadacao",
            "campanha de assistencia social", "campanha de arrecadacao de alimentos", "iniciativa de educacao",
            "iniciativa de saude", "iniciativa de protecao", "oferece atendimento gratuito", "atendimento gratuito a familias",
            "consulta participativa", "consulta publica", "plano municipal de educacao", "moradores podem contribuir",
            "contribuicoes da comunidade",
            "campanha solidaria", "projeto social", "projeto comunitario", "iniciativa social", "acao social", "mutirao de",
            "distribuicao de cestas", "distribuicao de alimentos", "distribuicao de kits", "doacao de sangue", "voluntariado",
            "coleta seletiva", "inscricoes abertas", "inscricao gratuita", "curso gratuito", "oficina gratuita",
            "programa social", "programa nacional", "programa pe de meia", "programa de transferencia de renda", "programa de assistencia",
            "piso salarial nacional do magisterio", "piso salarial do magisterio publico", "piso salarial dos professores",
            "piso do magisterio", "pagar o piso salarial",
            "programas de acesso ao ensino", "programa de acesso ao ensino", "programas de acesso a educacao",
            "programa de acesso a educacao", "guia de acolhimento de migrantes", "guia para acolhimento de migrantes",
            "guia com orientacoes para acolhimento", "guia que orienta estados e municipios", "guia com orientacoes",
            "programas educacionais do governo federal", "programas de acesso ao ensino superior",
            "protocolo contra", "selo nacional", "selo nao e nao", "guia para migrantes", "acolhimento de refugiados",
            "festival pautas sociais", "desenvolvimento comunitario", "beneficio social",
            "beneficio mensal", "incentivo financeiro", "bolsa de estudo", "matriculas abertas", "vagas gratuitas",
            "politica de cotas", "centro de referencia de assistencia social", "servico de protecao social",
            "transferencia de renda", "dia d de vacinacao", "dia d contra dengue", "dia d de combate a dengue",
            "acoes de combate a dengue", "vacinacao contra dengue", "prevencao e controle do mosquito",
            "decreta situacao de emergencia", "decreta emergencia",
            "envia kits", "distribui kits", "abrigo para desabrigados", "kit emergencial", "atendimento emergencial",
            "piso salarial da categoria", "auxilio emergencial", "auxilio financeiro", "pe de meia", "sala de vacina",
            "cadastro unico", "restaurante popular", "cozinha solidaria", "casa de acolhimento");
    private static final Set<String> BENEFICIARIES = Set.of("morador", "moradores", "familia", "familias", "estudante",
            "estudantes", "aluno", "alunos", "crianca", "criancas", "adolescente", "adolescentes", "idoso", "idosos",
            "mulher", "mulheres", "migrante", "migrantes", "refugiado", "refugiados", "pessoa com deficiencia",
            "pessoas com deficiencia", "baixa renda", "familias vulneraveis", "comunidade quilombola", "povos indigenas",
            "familias afetadas", "beneficiario", "beneficiarios", "alunos da rede publica", "estudantes de baixa renda",
            "criancas em situacao de vulnerabilidade", "mulheres vitimas de violencia", "pessoas em situacao de rua",
            "familias desalojadas", "professores da rede publica");
    private static final Set<String> COMMUNITY_ACTION = Set.of("inscricoes abertas", "inscricao gratuita", "podem se inscrever",
            "recebem parcela", "recebe beneficio", "tem direito ao beneficio", "oferece curso gratuito", "distribuicao gratuita",
            "distribui cestas", "distribui alimentos", "distribui kits", "atende familias afetadas", "abrigo para desabrigados",
            "acolhe refugiados", "cadastro aberto", "ponto de coleta", "bolsa de estudo", "beneficio mensal", "vacinacao gratuita",
            "kit emergencial", "auxilio financeiro", "auxilio emergencial", "receberao auxilio", "piso salarial da categoria",
            "matriculas abertas", "vagas gratuitas", "doacao de sangue", "voluntarios podem", "participacao gratuita",
            "consulta participativa", "consulta publica", "moradores podem contribuir", "participacao comunitaria");

    private SocialNewsRelevanceScorer() {}

    private static Map<String, Set<String>> causes() {
        Map<String, Set<String>> terms = new LinkedHashMap<>();
        terms.put("alimentacao", Set.of("alimento", "alimentos", "alimentacao", "fome", "refeicao", "cesta basica", "cestas basicas", "cozinha solidaria", "seguranca alimentar"));
        terms.put("criancas-adolescentes", Set.of("crianca", "criancas", "infantil", "adolescente", "adolescentes", "juventude", "creche", "infancia"));
        terms.put("idosos", Set.of("idoso", "idosos", "pessoa idosa", "terceira idade", "envelhecimento"));
        terms.put("saude", Set.of("saude", "vacina", "vacinacao", "atendimento medico", "doacao de sangue", "prevencao", "medicamento", "covid", "paciente"));
        terms.put("educacao", Set.of("educacao", "educacional", "ensino", "escola", "curso", "alfabetizacao", "oficina educativa", "estudante", "estudantes", "matricula", "aprendizagem", "permanencia escolar", "eja", "magisterio", "professores da rede publica"));
        terms.put("animais", Set.of("animal", "animais", "cachorro", "gato", "adocao", "protecao animal", "bem estar animal"));
        terms.put("meio-ambiente", Set.of("meio ambiente", "ambiental", "reciclagem", "plantio", "sustentabilidade", "desastre ambiental"));
        terms.put("moradia", Set.of("moradia", "habitacao", "reforma habitacional", "regularizacao fundiaria", "habitação"));
        terms.put("pessoas-com-deficiencia", Set.of("pessoa com deficiencia", "pessoas com deficiencia", "acessibilidade", "inclusao", "libras"));
        terms.put("mulheres", Set.of("mulher", "mulheres", "violencia contra a mulher", "violencia contra mulheres", "empreendedorismo feminino", "saude da mulher", "direitos das mulheres"));
        terms.put("cultura-esporte", Set.of("cultura", "esporte", "atividade esportiva", "atividade cultural", "cultural", "esportivo"));
        terms.put("emergencias", Set.of("emergencia", "enchente", "desabrigado", "desastre", "defesa civil", "kit emergencial", "chuva extrema"));
        terms.put("assistencia-social", Set.of("assistencia social", "atendimento social", "apoio social", "servico social", "doacao", "doacoes", "voluntariado", "mutirao", "campanha solidaria", "servico gratuito", "cadastro unico", "transferencia de renda", "beneficio social", "baixa renda", "pobreza", "desenvolvimento comunitario", "liderancas comunitarias", "lideranca comunitaria", "pautas sociais"));
        terms.put("direitos-humanos-cidadania", Set.of("direitos humanos", "cidadania", "igualdade racial", "racismo", "documentacao", "regularizacao civil", "migrante", "migrantes", "refugiado", "refugiados", "acolhimento", "integracao social", "violencia de genero"));
        return java.util.Collections.unmodifiableMap(terms);
    }

    public static String causeId(String text) {
        String normalized = SocialNewsTaxonomy.normalize(text);
        return CAUSES.entrySet().stream()
                .filter(entry -> entry.getValue().stream().anyMatch(term -> contains(normalized, term)))
                .map(Map.Entry::getKey).filter(SocialNewsTaxonomy.causeIds()::contains).findFirst().orElse(null);
    }

    /** Prefer the headline, then the description and lead, so incidental body mentions do not dictate the cause. */
    public static String verifiedCauseId(String headline, String description, String lead, String fallbackCauseId) {
        for (String text : new String[] { headline, description, lead }) {
            String detected = causeId(text);
            if (detected != null) return detected;
        }
        if (fallbackCauseId != null && CAUSES.containsKey(fallbackCauseId)
                && score(fallbackCauseId, String.join(" ", description == null ? "" : description,
                        lead == null ? "" : lead)) > 0) return fallbackCauseId;
        return null;
    }

    /** Cause 20, initiative 15, beneficiary 10, community access/action 5. */
    public static int score(String causeId, String text) {
        String normalized = SocialNewsTaxonomy.normalize(text);
        Set<String> terms = CAUSES.get(causeId);
        if (terms == null || terms.stream().noneMatch(term -> contains(normalized, term))) return 0;
        int score = 20;
        if (hasAny(normalized, INITIATIVE)) score += 15;
        if (hasAny(normalized, BENEFICIARIES)) score += 10;
        if (hasAny(normalized, COMMUNITY_ACTION)) score += 5;
        return Math.min(50, score);
    }

    /** A publication must describe a concrete program, service, campaign, or public action. */
    public static boolean hasConfirmedInitiative(String text) {
        String normalized = SocialNewsTaxonomy.normalize(text);
        return hasAny(normalized, INITIATIVE) || hasAny(normalized, COMMUNITY_ACTION);
    }

    private static boolean hasAny(String text, Set<String> terms) {
        return terms.stream().anyMatch(term -> contains(text, term));
    }
    private static boolean contains(String text, String term) {
        String normalizedTerm = SocialNewsTaxonomy.normalize(term);
        String padded = " " + text + " ";
        String needle = " " + normalizedTerm + " ";
        int from = 0;
        while ((from = padded.indexOf(needle, from)) >= 0) {
            int start = from + 1;
            int sentenceStart = Math.max(Math.max(padded.lastIndexOf('.', start), padded.lastIndexOf(';', start)), padded.lastIndexOf(':', start));
            String preceding = padded.substring(Math.max(sentenceStart + 1, start - 60), start).trim();
            if (preceding.matches("(?s).*\\bnao e nao\\b.*")) return true;
            if (!preceding.matches("(?s).*\\b(?:sem|nao|nao ha|nao existe|nao oferece|nao atende|nao disponibiliza)\\b(?:\\s+\\w+){0,4}\\s*$")) return true;
            from += needle.length();
        }
        return false;
    }
}
