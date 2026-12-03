package com.portoajuda.aplicacao_osc.socialnews;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class SocialNewsArticleValidator {
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final Pattern WORDS = Pattern.compile("\\s+");

    private final SocialNewsSourcePolicy sourcePolicy;
    private final int minimumSocialRelevance;
    private final int maximumAgeDays;
    private final boolean nonCommercialReuseConfirmed;

    @Autowired
    public SocialNewsArticleValidator(SocialNewsSourcePolicy sourcePolicy,
            @Value("${app.social-news.min-social-relevance:30}") int minimumSocialRelevance,
            @Value("${app.social-news.max-age-days:7}") int maximumAgeDays,
            @Value("${app.social-news.non-commercial-reuse-confirmed:false}") boolean nonCommercialReuseConfirmed) {
        if (minimumSocialRelevance < 0 || minimumSocialRelevance > 50) throw new IllegalArgumentException("SOCIAL_RELEVANCE_THRESHOLD_INVALID");
        this.sourcePolicy = sourcePolicy;
        this.minimumSocialRelevance = minimumSocialRelevance;
        this.maximumAgeDays = maximumAgeDays;
        this.nonCommercialReuseConfirmed = nonCommercialReuseConfirmed;
    }
    public SocialNewsArticleValidator(SocialNewsSourcePolicy sourcePolicy, int minimumSocialRelevance, int maximumAgeDays) {
        this(sourcePolicy, minimumSocialRelevance, maximumAgeDays, false);
    }

    public ValidatedArticle validate(SocialNewsCandidate candidate, ArticlePageMetadata page, Instant now) {
        if (candidate == null || page == null || now == null) reject("INVALID_FIELDS");
        if (!SocialNewsTaxonomy.causeIds().contains(candidate.causeId())) reject("INVALID_CAUSE");
        String sourceContent = page.title() + " " + page.description() + " " + page.visibleText();
        String sourceLead = lead(page.visibleText(), 1600);
        String editorialEvidence = page.title() + " " + page.description() + " " + sourceLead;
        String verifiedCauseId = SocialNewsRelevanceScorer.verifiedCauseId(page.title(), page.description(), sourceLead, candidate.causeId());
        if (verifiedCauseId == null) reject("SOCIAL_RELEVANCE_NOT_CONFIRMED");
        Geography resolved = resolveGeography(page.title(), page.description(), page.visibleText());
        SocialNewsGeographicScope scope = resolved.scope();
        String municipality = resolved.municipality();
        String stateCode = resolved.stateCode();
        if (scope == null) reject(SocialNewsTaxonomy.containsForeignCountrySignal(sourceContent)
                ? "FOREIGN_ARTICLE" : "GEOGRAPHY_NOT_CONFIRMED");
        if (municipality != null && municipality.length() > 40) reject("MUNICIPALITY_INVALID");
        if (scope == null) reject("GEOGRAPHIC_SCOPE_UNVERIFIED");
        if (scope == SocialNewsGeographicScope.REGIONAL
                && (SocialNewsTaxonomy.municipalityLabel(municipality) == null || !"SP".equals(stateCode))) {
            reject("REGIONAL_GEOGRAPHY_UNVERIFIED");
        }
        if (scope == SocialNewsGeographicScope.STATE && !SocialNewsTaxonomy.isBrazilianStateCode(stateCode)) reject("STATE_GEOGRAPHY_UNVERIFIED");
        var canonical = sourcePolicy.canonicalize(candidate.sourceUrl());
        String canonicalUrl = canonical.toString();
        if (sourcePolicy.publicationMode(canonical.getHost()) != SocialNewsSourcePolicy.PublicationMode.LICENSED_REPRODUCTION
                || !sourcePolicy.permitsExcerptReuse(canonical.getHost())) reject("SOURCE_REUSE_NOT_AUTHORIZED");
        String sourceName = sourcePolicy.sourceName(canonical.getHost());
        if (sourceName.isBlank() || !sourceName.equals(candidate.sourceName())) reject("SOURCE_ATTRIBUTION_INVALID");
        Instant visiblePublicationDate = verifiedPublicationInstant(page.displayedPublicationDates());
        Instant publishedAt = visiblePublicationDate == null
                ? verifiedPublicationInstant(page.publicationDates()) : visiblePublicationDate;
        if (publishedAt == null) reject("PUBLICATION_DATE_UNVERIFIED");
        if (candidate.publishedAt() != null && Duration.between(candidate.publishedAt(), publishedAt).abs().compareTo(Duration.ofMinutes(1)) > 0) reject("PUBLICATION_DATE_CONFLICT");
        if (publishedAt.isAfter(now)) reject("FUTURE_PUBLICATION_DATE");
        if (publishedAt.isBefore(now.minus(Duration.ofDays(maximumAgeDays)))) reject("ARTICLE_EXPIRED");

        String sourceTitle = clean(page.title(), 500);
        if (sourceTitle.isBlank()) reject("SOURCE_TITLE_MISSING");
        String headline = chooseHeadline(candidate.headline(), sourceTitle);
        String sourceExcerpt = clean(candidate.sourceExcerpt(), 700);
        if (sourceExcerpt.length() < 30) reject("SOURCE_EXCERPT_MISSING");
        String summary = clean(candidate.summary(), 300);
        boolean licensedPublisherExcerpt = !summary.isBlank()
                && sourcePolicy.permitsExcerptReuse(canonical.getHost()) && sourceExcerpt.startsWith(summary);
        if (!summary.isBlank() && summary.length() < 80) reject("SUMMARY_LENGTH_INVALID");
        if (copiesLongSourcePhrase(summary, sourceExcerpt) && !licensedPublisherExcerpt) reject("SUMMARY_TOO_CLOSE_TO_SOURCE");
        if (copiesLongSourcePhrase(summary, page.visibleText()) && !licensedPublisherExcerpt) reject("SUMMARY_TOO_CLOSE_TO_SOURCE");

        String body = SocialNewsTaxonomy.normalize(sourceContent);
        String evidenceText = geographicEvidenceContext(sourceContent, municipality, stateCode, scope);
        String evidence = SocialNewsTaxonomy.normalize(evidenceText);
        String normalizedMunicipality = SocialNewsTaxonomy.normalize(municipality);
        if (evidence.length() < 12 || evidence.length() > 500 || !body.contains(evidence)) reject("GEOGRAPHIC_EVIDENCE_UNVERIFIED");
        boolean locationConfirmed = switch (scope) {
            case REGIONAL -> municipality != null && evidence.contains(normalizedMunicipality);
            case STATE -> SocialNewsTaxonomy.isBrazilianStateCode(stateCode)
                    && java.util.Objects.equals(SocialNewsTaxonomy.brazilianStateCode(sourceContent), stateCode)
                    && (municipality == null || body.contains(normalizedMunicipality));
            case NATIONAL -> SocialNewsTaxonomy.hasNationwideScope(evidence);
        };
        if (!locationConfirmed) reject("GEOGRAPHIC_EVIDENCE_UNVERIFIED");
        int verifiedSocialRelevance = SocialNewsRelevanceScorer.score(verifiedCauseId, editorialEvidence);
        if (verifiedSocialRelevance < minimumSocialRelevance) reject("SOCIAL_RELEVANCE_NOT_CONFIRMED");
        if (!SocialNewsRelevanceScorer.hasConfirmedInitiative(editorialEvidence)) reject("SOCIAL_INITIATIVE_NOT_CONFIRMED");
        int verifiedRelevance = SocialNewsRanking.total(verifiedSocialRelevance, publishedAt, now, maximumAgeDays, scope);
        String justification = clean(candidate.classificationJustification(), 800);
        if (justification.length() < 20) reject("CLASSIFICATION_JUSTIFICATION_MISSING");

        String imageUrl = null, imageAuthor = null, imageCredit = null, imageCaption = null, imageEvidence = null;
        List<SocialNewsImageCandidate> imageCandidates = new ArrayList<>(page.imageCandidates());
        imageCandidates.addAll(candidate.imageCandidates());
        for (SocialNewsImageCandidate image : imageCandidates) {
            SocialNewsSourcePolicy.ImageAuthorization authorization = sourcePolicy.authorizeArticleImage(
                    canonical.getHost(), image, nonCommercialReuseConfirmed);
            if (!authorization.authorized()) continue;
            imageUrl = authorization.imageUrl();
            imageAuthor = clean(image.author(), 250);
            imageCredit = clean(image.credit(), 500);
            imageCaption = clean(image.caption(), 800);
            imageEvidence = authorization.evidence();
            break;
        }

        Instant expiresAt = publishedAt.plus(Duration.ofDays(maximumAgeDays));
        return new ValidatedArticle(canonicalUrl, fingerprint(headline, municipality == null ? stateCode : municipality, publishedAt), headline,
                summary.isBlank() ? null : summary, sourceName, publishedAt, expiresAt, municipality, verifiedCauseId,
                verifiedRelevance, justification, clean(evidenceText, 500), now, imageUrl,
                scope.name(), stateCode, verifiedSocialRelevance, imageAuthor, imageCredit, imageCaption, imageEvidence);
    }

    public Instant verifiedPublicationInstant(List<String> sourceDates) {
        if (sourceDates == null || sourceDates.isEmpty()) return null;
        List<Instant> parsed = new ArrayList<>();
        for (String value : sourceDates) {
            Instant instant = parseDate(value);
            if (instant == null) return null;
            parsed.add(instant);
        }
        Instant first = parsed.getFirst();
        if (parsed.stream().anyMatch(value -> Duration.between(first, value).abs().compareTo(Duration.ofMinutes(1)) > 0)) {
            return null;
        }
        return first;
    }

    public static Instant parseDate(String value) {
        if (value == null || value.isBlank() || value.length() > 100) return null;
        try { return Instant.parse(value); } catch (DateTimeParseException ignored) { }
        try { return ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant(); }
        catch (DateTimeParseException ignored) { }
        try { return OffsetDateTime.parse(value).toInstant(); } catch (DateTimeParseException ignored) { }
        try { return ZonedDateTime.parse(value).toInstant(); } catch (DateTimeParseException ignored) { }
        try { return LocalDateTime.parse(value).atZone(DISPLAY_ZONE).toInstant(); } catch (DateTimeParseException ignored) { }
        try { return LocalDate.parse(value).atStartOfDay(DISPLAY_ZONE).toInstant(); } catch (DateTimeParseException ignored) { }
        return null;
    }

    private static String chooseHeadline(String candidateHeadline, String sourceHeadline) {
        String proposed = clean(candidateHeadline, 500);
        if (proposed.isBlank()) return sourceHeadline;
        Set<String> sourceWords = words(sourceHeadline);
        Set<String> proposedWords = words(proposed);
        long common = proposedWords.stream().filter(sourceWords::contains).count();
        double overlap = (double) common / Math.max(1, Math.min(sourceWords.size(), proposedWords.size()));
        return overlap >= 0.6 ? proposed : sourceHeadline;
    }

    private static Set<String> words(String value) {
        return java.util.Arrays.stream(SocialNewsTaxonomy.normalize(value).split(" "))
                .filter(word -> !word.isBlank()).collect(Collectors.toUnmodifiableSet());
    }

    private static boolean copiesLongSourcePhrase(String summary, String sourceText) {
        List<String> sourceWords = List.of(SocialNewsTaxonomy.normalize(sourceText).split(" "));
        List<String> summaryWords = List.of(SocialNewsTaxonomy.normalize(summary).split(" "));
        if (summaryWords.size() < 14) return false;
        Set<String> phrases = sourceWindows(sourceWords, 14);
        for (String phrase : sourceWindows(summaryWords, 14)) if (phrases.contains(phrase)) return true;
        return false;
    }

    private static Set<String> sourceWindows(List<String> words, int length) {
        if (words.size() < length) return Set.of();
        return java.util.stream.IntStream.rangeClosed(0, words.size() - length)
                .mapToObj(start -> String.join(" ", words.subList(start, start + length)))
                .collect(Collectors.toUnmodifiableSet());
    }

    private static Geography resolveGeography(String title, String description, String visibleText) {
        String rawText = title + " " + description + " " + visibleText;
        String text = SocialNewsTaxonomy.normalize(rawText);
        for (String key : SocialNewsTaxonomy.municipalityKeys()) {
            if (hasMunicipalityLocationEvidence(text, key)) return new Geography(SocialNewsGeographicScope.REGIONAL,
                    SocialNewsTaxonomy.municipalityLabel(key), "SP");
        }
        String state = SocialNewsTaxonomy.brazilianStateCode(rawText);
        String municipality = state == null ? null : SocialNewsTaxonomy.brazilianMunicipalityFromText(rawText);
        if (SocialNewsTaxonomy.hasNationwideScope(text)) {
            return new Geography(SocialNewsGeographicScope.NATIONAL, null, null);
        }
        if (state != null && municipality == null) municipality = SocialNewsTaxonomy.brazilianMunicipalityFromTitle(title, state);
        if (municipality == null) municipality = SocialNewsTaxonomy.brazilianCapital(text);
        if (state != null) return new Geography(SocialNewsGeographicScope.STATE, municipality, state);
        return new Geography(null, null, null);
    }

    private static boolean hasMunicipalityLocationEvidence(String normalizedText, String municipality) {
        String city = java.util.regex.Pattern.quote(SocialNewsTaxonomy.normalize(municipality));
        return java.util.regex.Pattern.compile("\\b(?:em|no municipio de|na cidade de|municipio de|cidade de|prefeitura de)\\s+" + city + "\\b").matcher(normalizedText).find()
                || java.util.regex.Pattern.compile("\\b" + city + "\\s*(?:\\((?:sp|sao paulo)\\)|[-,]\\s*(?:sp|sao paulo))\\b").matcher(normalizedText).find();
    }

    private static String lead(String text, int maximumCharacters) {
        if (text == null) return "";
        String normalized = text.replaceAll("\\s+", " ").trim();
        return normalized.substring(0, Math.min(normalized.length(), maximumCharacters));
    }

    private static String geographicEvidenceContext(String pageText, String municipality, String stateCode,
            SocialNewsGeographicScope scope) {
        String source = pageText == null ? "" : pageText.replaceAll("\\s+", " ").trim();
        if (source.length() <= 500) return source;
        String[] markers = scope == SocialNewsGeographicScope.REGIONAL ? new String[] { municipality }
                : scope == SocialNewsGeographicScope.STATE ? new String[] { municipality, stateCode }
                : new String[] { "todas as capitais brasileiras", "capitais brasileiras", "estados e municípios",
                        "todo o Brasil", "Brasil inteiro", "Brasil tem", "programa nacional", "mobilização nacional",
                        "protocolo nacional", "no Brasil", "nacional" };
        int position = -1;
        for (String marker : markers) {
            if (marker == null || marker.isBlank()) continue;
            position = source.toLowerCase(Locale.ROOT).indexOf(marker.toLowerCase(Locale.ROOT));
            if (position >= 0) break;
        }
        if (position < 0) return source.substring(0, 500);
        int start = Math.max(0, position - 100);
        int end = Math.min(source.length(), start + 500);
        return source.substring(start, end);
    }

    private static boolean containsPhrase(String text, String phrase) {
        return (" " + text + " ").contains(" " + SocialNewsTaxonomy.normalize(phrase) + " ");
    }

    private record Geography(SocialNewsGeographicScope scope, String municipality, String stateCode) {}

    private static String clean(String value, int maximum) {
        if (value == null) return "";
        String text = value.replaceAll("[\\p{Cc}&&[^\\n\\t]]", " ").replaceAll("\\s+", " ").trim();
        return text.length() > maximum ? text.substring(0, maximum) : text;
    }

    static String fingerprint(String headline, String municipality, Instant publishedAt) {
        String input = SocialNewsTaxonomy.normalize(headline) + "|"
                + SocialNewsTaxonomy.normalize(municipality) + "|" + publishedAt.atZone(DISPLAY_ZONE).toLocalDate();
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 não disponível.");
        }
    }

    private static void reject(String code) { throw new CandidateRejected(code); }

    public record ValidatedArticle(String canonicalUrl, String contentHash, String headline, String summary,
            String sourceName, Instant publishedAt, Instant expiresAt, String municipality, String causeId,
            int relevanceScore, String classificationJustification, String geographicEvidence,
            Instant verifiedAt, String imageUrl, String geographicScope, String stateCode, int socialRelevanceScore,
            String imageAuthor, String imageCredit, String imageCaption, String imageAuthorizationEvidence) {
        public ValidatedArticle(String canonicalUrl, String contentHash, String headline, String summary,
                String sourceName, Instant publishedAt, Instant expiresAt, String municipality, String causeId,
                int relevanceScore, String classificationJustification, String geographicEvidence,
                Instant verifiedAt, String imageUrl, String geographicScope, String stateCode, int socialRelevanceScore) {
            this(canonicalUrl, contentHash, headline, summary, sourceName, publishedAt, expiresAt, municipality,
                    causeId, relevanceScore, classificationJustification, geographicEvidence, verifiedAt, imageUrl,
                    geographicScope, stateCode, socialRelevanceScore, null, null, null, null);
        }
        public ValidatedArticle(String canonicalUrl, String contentHash, String headline, String summary,
                String sourceName, Instant publishedAt, Instant expiresAt, String municipality, String causeId,
                int relevanceScore, String classificationJustification, String geographicEvidence,
                Instant verifiedAt, String imageUrl) {
            this(canonicalUrl, contentHash, headline, summary, sourceName, publishedAt, expiresAt, municipality,
                    causeId, relevanceScore, classificationJustification, geographicEvidence, verifiedAt, imageUrl,
                    municipality == null ? "NATIONAL" : "REGIONAL", null, Math.min(50, relevanceScore), null, null, null, null);
        }
    }

    public static final class CandidateRejected extends RuntimeException {
        private final String code;
        CandidateRejected(String code) { super(code); this.code = code; }
        public String code() { return code; }
    }
}
