package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Local, deterministic classifier based only on publisher-provided title, excerpt and publication time. */
@Component
public final class DeterministicSocialNewsClassifier implements SocialNewsEditorialClassifier {
    private static final Set<String> COMMERCIAL_SIGNALS = Set.of("compre", "compre agora", "cupom", "desconto", "promocao",
            "oferta por tempo", "frete gratis", "patrocinado", "publieditorial", "anunciante");
    private static final Set<String> PARTNER_AGENCIES = Set.of("reuters", "associated press", "agencia france presse", "afp", "efe", "dpa");
    private final SocialNewsSourcePolicy sources;

    public DeterministicSocialNewsClassifier(SocialNewsSourcePolicy sources) { this.sources = sources; }

    @Override public ClassificationResult classify(List<SocialNewsFeedItem> items, Instant referenceTime, int maximumCandidates) {
        if (items == null || referenceTime == null || maximumCandidates < 1 || maximumCandidates > 150) {
            throw new IllegalArgumentException("CLASSIFIER_INPUT_INVALID");
        }
        List<SocialNewsCandidate> result = new ArrayList<>();
        Map<String, Integer> rejected = new LinkedHashMap<>();
        for (SocialNewsFeedItem item : items) {
            String text = SocialNewsTaxonomy.normalize(item.headline() + " " + item.excerpt());
            String rawText = item.headline() + " " + item.excerpt();
            String author = SocialNewsTaxonomy.normalize(item.publisherAuthor());
            String path = "";
            try { path = SocialNewsTaxonomy.normalize(java.net.URI.create(item.sourceUrl()).getPath()); }
            catch (RuntimeException invalidUrl) { reject(rejected, item, "INVALID_SOURCE_URL"); continue; }
            if (path.contains("/audios/") || path.contains("/videos/")) {
                reject(rejected, item, "NON_TEXT_PUBLICATION"); continue;
            }
            if (path.contains("internacional") || path.contains("international")) {
                reject(rejected, item, "FOREIGN_ARTICLE"); continue;
            }
            if (hasAny(author + " " + text, PARTNER_AGENCIES)) {
                reject(rejected, item, "PARTNER_CONTENT_NOT_REUSED"); continue;
            }
            if (hasAny(text, COMMERCIAL_SIGNALS) || text.matches(".*\\br\\$\\s*\\d.*")) {
                reject(rejected, item, "COMMERCIAL_CONTENT"); continue;
            }
            String municipality = SocialNewsTaxonomy.municipalityKeys().stream()
                    .filter(city -> containsPhrase(text, city)).map(SocialNewsTaxonomy::municipalityLabel)
                    .filter(java.util.Objects::nonNull).findFirst().orElse(null);
            String stateCode = SocialNewsTaxonomy.brazilianStateCode(rawText);
            if (municipality == null && stateCode != null) municipality = SocialNewsTaxonomy.brazilianMunicipalityBeforeState(rawText);
            if (municipality == null) municipality = SocialNewsTaxonomy.brazilianCapital(text);
            String geographicScope;
            if (SocialNewsTaxonomy.municipalityLabel(municipality) != null) {
                municipality = SocialNewsTaxonomy.municipalityLabel(municipality);
                stateCode = "SP";
                geographicScope = SocialNewsGeographicScope.REGIONAL.name();
            } else if (SocialNewsTaxonomy.hasNationwideScope(text)) {
                geographicScope = SocialNewsGeographicScope.NATIONAL.name();
                municipality = null;
                stateCode = null;
            } else if (stateCode != null) {
                geographicScope = SocialNewsGeographicScope.STATE.name();
            } else {
                // The original article is fetched by the validator before publication; RSS excerpts can omit geography.
                geographicScope = "UNVERIFIED";
            }
            if ("UNVERIFIED".equals(geographicScope) && SocialNewsTaxonomy.containsForeignCountrySignal(rawText)) {
                reject(rejected, item, "FOREIGN_ARTICLE"); continue;
            }
            String cause = SocialNewsRelevanceScorer.causeId(text);
            if (cause == null) { reject(rejected, item, "SOCIAL_RELEVANCE_NOT_CONFIRMED"); continue; }
            if (item.publishedAt() == null) { reject(rejected, item, "PUBLICATION_DATE_UNVERIFIED"); continue; }
            String excerpt = item.excerpt() == null ? "" : item.excerpt().replaceAll("\\s+", " ").trim();
            if (excerpt.length() < 30) { reject(rejected, item, "AUTHORIZED_DESCRIPTION_UNAVAILABLE"); continue; }
            String evidence = excerpt.length() > 500 ? excerpt.substring(0, 500) : excerpt;
            String summary = safeSummary(item.sourceUrl(), excerpt);
            int socialScore = SocialNewsRelevanceScorer.score(cause, text);
            SocialNewsGeographicScope scope = SocialNewsGeographicScope.parse(geographicScope);
            int score = SocialNewsRanking.total(socialScore, item.publishedAt(), referenceTime, 7, scope);
            String rationale = "Classificação determinística: localização, causa social, fonte autorizada e sinais textuais verificados.";
            result.add(new SocialNewsCandidate(item.sourceUrl(), item.sourceName(), item.headline(), item.publishedAt(),
                    excerpt.substring(0, Math.min(700, excerpt.length())), summary, municipality, cause,
                    Math.min(score, 100), rationale, evidence, geographicScope, stateCode, socialScore,
                    item.imageCandidates()));
        }
        result.sort(java.util.Comparator.comparingInt(SocialNewsCandidate::relevanceScore).reversed()
                .thenComparing(SocialNewsCandidate::publishedAt, java.util.Comparator.reverseOrder()));
        return new ClassificationResult(result.stream().limit(maximumCandidates).toList(), rejected);
    }

    private String safeSummary(String sourceUrl, String excerpt) {
        String host;
        try { host = java.net.URI.create(sourceUrl).getHost(); }
        catch (IllegalArgumentException invalid) { return null; }
        if (!sources.permitsExcerptReuse(host)) return null;
        String text = excerpt.trim();
        if (text.length() <= 300) return text.length() >= 80 ? text : null;
        int sentence = text.lastIndexOf('.', 300);
        int boundary = sentence >= 80 ? sentence + 1 : text.lastIndexOf(' ', 300);
        if (boundary < 80) return null;
        return text.substring(0, boundary).trim();
    }

    private static boolean containsPhrase(String normalizedText, String phrase) {
        return (" " + normalizedText + " ").contains(" " + SocialNewsTaxonomy.normalize(phrase) + " ");
    }
    private static boolean hasAny(String text, Set<String> terms) {
        return terms.stream().anyMatch(term -> containsPhrase(text, term));
    }
    private static void reject(Map<String, Integer> counts, String code) { counts.merge(code, 1, Integer::sum); }
    private static void reject(Map<String, Integer> counts, SocialNewsFeedItem item, String code) {
        reject(counts, code);
        if (item == null || item.sourceUrl() == null) return;
        try {
            SocialNewsPublisherRegistry.Publisher publisher = SocialNewsPublisherRegistry.byArticleHost(
                    java.net.URI.create(item.sourceUrl()).getHost());
            if (publisher != null) counts.merge("METRIC__" + publisher.id().toUpperCase(Locale.ROOT)
                    .replace('-', '_') + "__REJECTED_" + code, 1, Integer::sum);
        } catch (RuntimeException ignored) { }
    }
}
