package com.portoajuda.aplicacao_osc.socialnews;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** IDs deliberately match public/components/cause-taxonomy.js. */
public final class SocialNewsTaxonomy {
    private static final Set<String> FOREIGN_COUNTRY_NAMES = Set.of("argentina", "chile", "uruguai", "paraguai", "espanha",
            "portugal", "franca", "alemanha", "italia", "estados unidos", "eua", "canada", "colombia", "venezuela",
            "bolivia", "peru", "china", "russia", "ucrania", "equador", "mexico", "republica dominicana");
    private static final Map<String, String> CAUSES = Map.ofEntries(
            Map.entry("alimentacao", "Combate à fome"),
            Map.entry("criancas-adolescentes", "Crianças e adolescentes"),
            Map.entry("idosos", "Pessoas idosas"),
            Map.entry("saude", "Saúde"),
            Map.entry("educacao", "Educação"),
            Map.entry("animais", "Proteção animal"),
            Map.entry("meio-ambiente", "Meio ambiente"),
            Map.entry("moradia", "Moradia"),
            Map.entry("pessoas-com-deficiencia", "Pessoas com deficiência"),
            Map.entry("mulheres", "Apoio às mulheres"),
            Map.entry("cultura-esporte", "Cultura e esporte"),
            Map.entry("emergencias", "Ajuda humanitária e emergências"),
            Map.entry("assistencia-social", "Assistência social"),
            Map.entry("direitos-humanos-cidadania", "Direitos humanos e cidadania"));

    private static final Map<String, String> MUNICIPALITIES = Map.ofEntries(
            Map.entry("santos", "Santos"),
            Map.entry("sao vicente", "São Vicente"),
            Map.entry("praia grande", "Praia Grande"),
            Map.entry("guaruja", "Guarujá"),
            Map.entry("cubatao", "Cubatão"),
            Map.entry("bertioga", "Bertioga"),
            Map.entry("mongagua", "Mongaguá"),
            Map.entry("itanhaem", "Itanhaém"),
            Map.entry("peruibe", "Peruíbe"));

    private static final Map<String, String> STATE_NAMES = Map.ofEntries(
            Map.entry("acre", "AC"), Map.entry("alagoas", "AL"), Map.entry("amapa", "AP"),
            Map.entry("amazonas", "AM"), Map.entry("bahia", "BA"), Map.entry("ceara", "CE"),
            Map.entry("distrito federal", "DF"), Map.entry("espirito santo", "ES"), Map.entry("goias", "GO"),
            Map.entry("maranhao", "MA"), Map.entry("mato grosso", "MT"), Map.entry("mato grosso do sul", "MS"),
            Map.entry("minas gerais", "MG"), Map.entry("para", "PA"), Map.entry("paraiba", "PB"),
            Map.entry("parana", "PR"), Map.entry("pernambuco", "PE"), Map.entry("piaui", "PI"),
            Map.entry("rio de janeiro", "RJ"), Map.entry("rio grande do norte", "RN"),
            Map.entry("rio grande do sul", "RS"), Map.entry("rondonia", "RO"), Map.entry("roraima", "RR"),
            Map.entry("santa catarina", "SC"), Map.entry("sao paulo", "SP"), Map.entry("sergipe", "SE"),
            Map.entry("tocantins", "TO"));

    private static final Map<String, String> STATE_CAPITALS = Map.ofEntries(
            Map.entry("rio branco", "AC"), Map.entry("maceio", "AL"), Map.entry("macapa", "AP"),
            Map.entry("manaus", "AM"), Map.entry("salvador", "BA"), Map.entry("fortaleza", "CE"),
            Map.entry("brasilia", "DF"), Map.entry("vitoria", "ES"), Map.entry("goiania", "GO"),
            Map.entry("sao luis", "MA"), Map.entry("cuiaba", "MT"), Map.entry("campo grande", "MS"),
            Map.entry("belo horizonte", "MG"), Map.entry("belem", "PA"), Map.entry("joao pessoa", "PB"),
            Map.entry("curitiba", "PR"), Map.entry("recife", "PE"), Map.entry("teresina", "PI"),
            Map.entry("rio de janeiro", "RJ"), Map.entry("natal", "RN"), Map.entry("porto alegre", "RS"),
            Map.entry("porto velho", "RO"), Map.entry("boa vista", "RR"), Map.entry("florianopolis", "SC"),
            Map.entry("sao paulo", "SP"), Map.entry("aracaju", "SE"), Map.entry("palmas", "TO"));
    private static final Map<String, String> STATE_DEMONYMS = Map.ofEntries(
            Map.entry("acreano", "AC"), Map.entry("acreana", "AC"), Map.entry("alagoano", "AL"), Map.entry("alagoana", "AL"),
            Map.entry("amapaense", "AP"), Map.entry("amazonense", "AM"), Map.entry("baiano", "BA"), Map.entry("baiana", "BA"),
            Map.entry("cearense", "CE"), Map.entry("brasiliense", "DF"), Map.entry("capixaba", "ES"), Map.entry("goiano", "GO"),
            Map.entry("goiana", "GO"), Map.entry("maranhense", "MA"), Map.entry("mato-grossense", "MT"),
            Map.entry("sul-mato-grossense", "MS"), Map.entry("mineiro", "MG"), Map.entry("mineira", "MG"),
            Map.entry("paraense", "PA"), Map.entry("paraibano", "PB"), Map.entry("paraibana", "PB"), Map.entry("paranaense", "PR"),
            Map.entry("pernambucano", "PE"), Map.entry("pernambucana", "PE"), Map.entry("piauiense", "PI"),
            Map.entry("fluminense", "RJ"), Map.entry("carioca", "RJ"), Map.entry("potiguar", "RN"),
            Map.entry("gaucho", "RS"), Map.entry("gaucha", "RS"), Map.entry("rondoniense", "RO"), Map.entry("roraimense", "RR"),
            Map.entry("catarinense", "SC"), Map.entry("paulista", "SP"), Map.entry("sergipano", "SE"),
            Map.entry("sergipana", "SE"), Map.entry("tocantinense", "TO"));
    private static final Map<String, String> CAPITAL_LABELS = Map.ofEntries(
            Map.entry("rio branco", "Rio Branco"), Map.entry("maceio", "Maceió"), Map.entry("macapa", "Macapá"),
            Map.entry("manaus", "Manaus"), Map.entry("salvador", "Salvador"), Map.entry("fortaleza", "Fortaleza"),
            Map.entry("brasilia", "Brasília"), Map.entry("vitoria", "Vitória"), Map.entry("goiania", "Goiânia"),
            Map.entry("sao luis", "São Luís"), Map.entry("cuiaba", "Cuiabá"), Map.entry("campo grande", "Campo Grande"),
            Map.entry("belo horizonte", "Belo Horizonte"), Map.entry("belem", "Belém"), Map.entry("joao pessoa", "João Pessoa"),
            Map.entry("curitiba", "Curitiba"), Map.entry("recife", "Recife"), Map.entry("teresina", "Teresina"),
            Map.entry("rio de janeiro", "Rio de Janeiro"), Map.entry("natal", "Natal"), Map.entry("porto alegre", "Porto Alegre"),
            Map.entry("porto velho", "Porto Velho"), Map.entry("boa vista", "Boa Vista"), Map.entry("florianopolis", "Florianópolis"),
            Map.entry("sao paulo", "São Paulo"), Map.entry("aracaju", "Aracaju"), Map.entry("palmas", "Palmas"));

    private SocialNewsTaxonomy() {}

    public static Set<String> causeIds() { return CAUSES.keySet(); }
    public static Set<String> municipalityKeys() { return MUNICIPALITIES.keySet(); }
    public static String causeLabel(String id) { return CAUSES.get(id); }
    public static String municipalityLabel(String input) {
        if (input == null) return null;
        return MUNICIPALITIES.get(normalize(input));
    }

    /** Extracts only an explicit Brazilian state name/code or capital; unknown stays null. */
    public static String brazilianStateCode(String text) {
        if (text == null) return null;
        String normalized = normalize(text);
        // Parenthesized UF attached to a named location is the strongest signal.
        var matcher = java.util.regex.Pattern.compile("(?i)\\(([a-z]{2})\\)|\\bestado de\\s+([a-z]{2})\\b").matcher(text);
        while (matcher.find()) {
            String code = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            if (java.util.Set.of("ac", "al", "ap", "am", "ba", "ce", "df", "es", "go", "ma", "mt", "ms", "mg", "pa", "pb", "pr", "pe", "pi", "rj", "rn", "rs", "ro", "rr", "sc", "sp", "se", "to").contains(code.toLowerCase(Locale.ROOT))) return code.toUpperCase(Locale.ROOT);
        }
        for (var state : STATE_NAMES.entrySet()) {
            if ("para".equals(state.getKey())) {
                if (containsPhrase(normalized, "estado do para") || containsPhrase(normalized, "no para")) return state.getValue();
            } else if (hasStateLocationContext(normalized, state.getKey())) return state.getValue();
        }
        for (var demonym : STATE_DEMONYMS.entrySet()) if (containsPhrase(normalized, demonym.getKey())) return demonym.getValue();
        for (var capital : STATE_CAPITALS.entrySet()) if (hasStateLocationContext(normalized, capital.getKey())) return capital.getValue();
        return null;
    }

    private static boolean hasStateLocationContext(String normalizedText, String locationName) {
        String location = java.util.regex.Pattern.quote(normalize(locationName));
        return java.util.regex.Pattern.compile("\\b(?:no estado de|no estado do|no estado da|estado de|estado do|estado da|em|no|na|cidade de|municipio de)\\s+" + location + "\\b")
                .matcher(normalizedText).find();
    }

    public static boolean isBrazilianStateCode(String code) {
        return code != null && STATE_NAMES.containsValue(code.strip().toUpperCase(Locale.ROOT));
    }

    /** A Brazil mention is not enough; the article must state a national scope. */
    public static boolean hasNationwideScope(String text) {
        String normalized = normalize(text);
        return java.util.Set.of("todo o brasil", "em todo o brasil", "no brasil inteiro", "em todo o pais",
                "todos os estados", "estados e municipios", "todas as capitais", "capitais brasileiras",
                "abrangencia nacional", "campanha nacional", "mobilizacao nacional", "programa nacional",
                "protocolo nacional", "iniciativa nacional", "beneficio nacional", "brasil tem", "brasil registra",
                "brasil atinge", "brasileiros vivem", "brasileiras vivem", "no brasil", "territorio nacional",
                "nacionalmente")
                .stream().anyMatch(term -> containsPhrase(normalized, term));
    }

    public static boolean containsForeignCountrySignal(String text) {
        String normalized = normalize(text);
        return FOREIGN_COUNTRY_NAMES.stream().anyMatch(country -> containsPhrase(normalized, country));
    }

    public static String brazilianMunicipalityFromText(String text) {
        if (text == null || text.isBlank()) return null;
        var pair = brazilianMunicipalityBeforeState(text);
        if (pair != null) return pair;
        var matcher = java.util.regex.Pattern.compile("(?U)(?:munic[ií]pio|cidade)\\s+(?:de\\s+)?([\\p{Lu}][\\p{L}.'-]*(?:\\s+(?:(?:da|de|do|das|dos|e)\\s+)?[\\p{Lu}][\\p{L}.'-]*){0,4})").matcher(text);
        if (matcher.find()) {
            String city = matcher.group(1).strip();
            if (city.length() <= 40) return city;
        }
        return null;
    }

    /** Uses a city-leading headline only when a Brazilian UF is independently confirmed in the same publication. */
    public static String brazilianMunicipalityFromTitle(String title, String stateCode) {
        if (title == null || !isBrazilianStateCode(stateCode)) return null;
        String normalized = normalize(title);
        if (java.util.Set.of("policia", "camara", "stf", "lula", "brasil", "ministerio", "governo", "anvisa",
                "ibge", "inca", "inmet", "ses", "abi", "onu", "flamengo", "linha").stream()
                .anyMatch(stop -> normalized.startsWith(stop + " ") || normalized.equals(stop))) return null;
        var verb = java.util.regex.Pattern.compile("(?i)\\s+(?:tem|registra|decreta|recebe|suspende|retoma|inicia|abre|oferece|realiza|promove|faz|lan[cç]a|chega|volta|confirma|passa|vence|discute|atende|concentra|anuncia)\\b").matcher(title);
        if (!verb.find() || verb.start() < 1 || verb.start() > 60) return null;
        String prefix = title.substring(0, verb.start()).strip().replaceAll("[,:;.-]+$", "").trim();
        if (prefix.length() > 40 || !prefix.matches("(?U)[\\p{Lu}][\\p{L}.'-]*(?:\\s+(?:(?:da|de|do|das|dos|e)\\s+)?[\\p{Lu}][\\p{L}.'-]*){0,4}")) return null;
        return prefix;
    }

    public static String brazilianCapital(String text) {
        String normalized = normalize(text);
        return CAPITAL_LABELS.entrySet().stream().filter(entry -> containsPhrase(normalized, entry.getKey()))
                .map(Map.Entry::getValue).findFirst().orElse(null);
    }

    /** Returns a municipality only when the publisher explicitly presents it adjacent to a Brazilian UF. */
    public static String brazilianMunicipalityBeforeState(String text) {
        if (text == null || text.isBlank()) return null;
        var matcher = java.util.regex.Pattern.compile("(?U)(?:^|[\\s,;:])([\\p{Lu}][\\p{L}.'-]*(?:\\s+(?:(?:da|de|do|das|dos|e)\\s+)?[\\p{Lu}][\\p{L}.'-]*){0,4})\\s*\\(([A-Z]{2})\\)").matcher(text);
        while (matcher.find()) {
            if (isBrazilianStateCode(matcher.group(2))) {
                String municipality = matcher.group(1).strip().replaceFirst(
                        "(?iu)^(?:(?:a|o)\\s+)?(?:prefeitura(?:\\s+municipal)?|munic[ií]pio|cidade)(?:\\s+de)?\\s+", "");
                if (municipality.length() <= 40) return municipality;
            }
        }
        return null;
    }

    private static boolean containsPhrase(String normalized, String phrase) {
        return (" " + normalized + " ").contains(" " + phrase + " ");
    }

    public static String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }
}
