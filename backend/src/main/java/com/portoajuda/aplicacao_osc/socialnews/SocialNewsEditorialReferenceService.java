package com.portoajuda.aplicacao_osc.socialnews;

import com.portoajuda.aplicacao_osc.admin.AdminActor;
import com.portoajuda.aplicacao_osc.admin.AdminOperationAuditService;
import com.portoajuda.aplicacao_osc.admin.AdminPermission;
import com.portoajuda.aplicacao_osc.dto.request.AdminSocialNewsReferenceRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manual references are entered by an authorized editor; no URL is fetched by this service. */
@Service
public class SocialNewsEditorialReferenceService {
    private static final ZoneId EDITORIAL_ZONE = ZoneId.of("America/Sao_Paulo");
    private final SocialNewsSourcePolicy policy;
    private final SocialNewsRepository repository;
    private final AdminOperationAuditService audit;
    private final Clock clock;
    private final int maximumAgeDays;
    private final int minimumSocialRelevance;

    public SocialNewsEditorialReferenceService(SocialNewsSourcePolicy policy, SocialNewsRepository repository,
            AdminOperationAuditService audit, Clock clock,
            @org.springframework.beans.factory.annotation.Value("${app.social-news.max-age-days:7}") int maximumAgeDays,
            @org.springframework.beans.factory.annotation.Value("${app.social-news.min-social-relevance:30}") int minimumSocialRelevance) {
        if (maximumAgeDays < 1 || maximumAgeDays > 7 || minimumSocialRelevance < 0 || minimumSocialRelevance > 50) {
            throw new IllegalArgumentException("Limites editoriais invÃ¡lidos.");
        }
        this.policy = policy;
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
        this.maximumAgeDays = maximumAgeDays;
        this.minimumSocialRelevance = minimumSocialRelevance;
    }

    public java.util.List<SocialNewsSourcePolicy.ReferenceSource> approvedSources() {
        return policy.referenceSources();
    }

    @Transactional
    public void create(AdminSocialNewsReferenceRequest request, AdminActor actor) {
        if (request == null || actor == null) reject("EDITORIAL_CONTEXT_REQUIRED");
        final java.net.URI sourceUrl;
        try { sourceUrl = policy.canonicalizeReferenceUrl(request.sourceUrl()); }
        catch (IllegalArgumentException invalidSource) { reject("REFERENCE_URL_NOT_APPROVED"); return; }
        SocialNewsSourcePolicy.ReferenceSource source = policy.referenceSource(sourceUrl.getHost());
        if (source == null || !source.host().equalsIgnoreCase(request.sourceHost())
                || source.sourceClass() != SocialNewsSourcePolicy.SourceClass.OFFICIAL_INSTITUTIONAL) {
            reject("REFERENCE_SOURCE_NOT_APPROVED");
        }

        String municipality = request.municipality() == null || request.municipality().isBlank()
                ? null : clean(request.municipality(), 40);
        String stateCode = request.stateCode() == null || request.stateCode().isBlank()
                ? null : clean(request.stateCode(), 2).toUpperCase(java.util.Locale.ROOT);
        SocialNewsGeographicScope scope = SocialNewsGeographicScope.parse(request.geographicScope());
        if (scope == null) scope = municipality != null ? SocialNewsGeographicScope.REGIONAL
                : stateCode != null ? SocialNewsGeographicScope.STATE : SocialNewsGeographicScope.NATIONAL;
        if (scope == SocialNewsGeographicScope.REGIONAL) {
            municipality = SocialNewsTaxonomy.municipalityLabel(municipality);
            stateCode = "SP";
            if (municipality == null) reject("REGIONAL_GEOGRAPHY_UNVERIFIED");
        }
        if (scope == SocialNewsGeographicScope.STATE && !SocialNewsTaxonomy.isBrazilianStateCode(stateCode)) reject("STATE_GEOGRAPHY_UNVERIFIED");
        if (!SocialNewsTaxonomy.causeIds().contains(request.causeId())) reject("INVALID_CAUSE");
        String evidence = clean(request.geographicEvidence(), 500);
        String normalizedEvidence = SocialNewsTaxonomy.normalize(evidence);
        if (municipality != null && !normalizedEvidence.contains(SocialNewsTaxonomy.normalize(municipality))) {
            reject("GEOGRAPHIC_EVIDENCE_UNVERIFIED");
        }
        boolean geographicEvidenceValid = switch (scope) {
            case REGIONAL -> normalizedEvidence.contains(SocialNewsTaxonomy.normalize(municipality));
            case STATE -> stateCode != null && (normalizedEvidence.contains(SocialNewsTaxonomy.normalize(stateCode))
                    || java.util.Objects.equals(SocialNewsTaxonomy.brazilianStateCode(evidence), stateCode));
            case NATIONAL -> SocialNewsTaxonomy.hasNationwideScope(evidence);
        };
        if (evidence.length() < 12 || !geographicEvidenceValid) reject("GEOGRAPHIC_EVIDENCE_UNVERIFIED");

        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, EDITORIAL_ZONE);
        LocalDate publishedDate = request.publicationDate();
        if (publishedDate == null) reject("PUBLICATION_DATE_UNVERIFIED");
        if (publishedDate.isAfter(today)) reject("FUTURE_PUBLICATION_DATE");
        if (!publishedDate.isAfter(today.minusDays(maximumAgeDays))) reject("ARTICLE_EXPIRED");
        Instant publishedAt = publishedDate.atStartOfDay(EDITORIAL_ZONE).toInstant();

        String headline = clean(request.headline(), 500);
        if (headline.length() < 12) reject("INDEPENDENT_TITLE_REQUIRED");
        String summary = clean(request.summary(), 300);
        String editorialNotes = clean(request.editorialReason(), 700);
        if (editorialNotes.length() < 20) reject("EDITORIAL_JUSTIFICATION_REQUIRED");
        if (!request.originalPublicationReviewed() || !request.sourceTermsPermitReference()
                || !request.dateAndMunicipalityVerified()
                || !request.independentEditorialText() || !request.nonCommercialSocialInitiative()) {
            reject("EDITORIAL_ATTESTATIONS_REQUIRED");
        }

        String editorialText = headline + " " + summary;
        String verifiedCauseId = SocialNewsRelevanceScorer.verifiedCauseId(headline, summary, "", request.causeId());
        if (verifiedCauseId == null) reject("SOCIAL_RELEVANCE_NOT_CONFIRMED");
        int socialScore = SocialNewsRelevanceScorer.score(verifiedCauseId, editorialText);
        if (socialScore < minimumSocialRelevance) reject("SOCIAL_RELEVANCE_NOT_CONFIRMED");
        if (!SocialNewsRelevanceScorer.hasConfirmedInitiative(editorialText)) reject("SOCIAL_INITIATIVE_NOT_CONFIRMED");
        int score = SocialNewsRanking.total(socialScore, publishedAt, now, maximumAgeDays, scope);

        String imageUrl = null;
        if (request.imageUrl() != null && !request.imageUrl().isBlank()) {
            if (!request.imageReuseAuthorized()) reject("IMAGE_REUSE_NOT_CONFIRMED");
            final java.net.URI canonicalImage;
            try { canonicalImage = policy.canonicalizeReferenceImage(sourceUrl.getHost(), request.imageUrl()); }
            catch (IllegalArgumentException invalidImage) { reject("IMAGE_SOURCE_NOT_AUTHORIZED"); return; }
            imageUrl = canonicalImage.toString();
        }
        String justification = clean("Curador confirmou que os termos permitem esta referÃªncia manual. "
                + editorialNotes + (imageUrl == null ? "" : " Imagem na mesma fonte confirmada como autorizada."), 800);

        var article = new SocialNewsArticleValidator.ValidatedArticle(
                sourceUrl.toString(), SocialNewsArticleValidator.fingerprint(headline, municipality == null ? stateCode : municipality, publishedAt),
                headline, summary.isBlank() ? null : summary, source.sourceName(), publishedAt,
                publishedAt.plus(Duration.ofDays(maximumAgeDays)), municipality, verifiedCauseId, score,
                justification, evidence, now, imageUrl, scope.name(), stateCode, socialScore);

        var known = repository.knownArticles(now.minus(Duration.ofDays(maximumAgeDays)));
        if (SocialNewsRefreshService.knownStory(article, known)) reject("DUPLICATE_STORY");
        if (!repository.insertReference(article, source.sourceClass().name())) reject("DUPLICATE_OR_ADMIN_BLOCKED");
        audit.record(actor, AdminPermission.SOCIAL_NEWS_CURATE, "SOCIAL_NEWS_REFERENCE_CREATED",
                "SOCIAL_NEWS_REFERENCE", article.contentHash(), justification, "NOT_PRESENT", "PUBLISHED_REFERENCE_ONLY");
    }

    private static String clean(String value, int maximum) {
        if (value == null) return "";
        String cleaned = value.replaceAll("[\\p{Cc}&&[^\\n\\t]]", " ").replaceAll("\\s+", " ").trim();
        return cleaned.length() > maximum ? cleaned.substring(0, maximum) : cleaned;
    }

    private static void reject(String code) { throw new ReferenceRejected(code); }

    public static final class ReferenceRejected extends IllegalArgumentException {
        private final String code;
        public ReferenceRejected(String code) { super(code); this.code = code; }
        public String code() { return code; }
    }
}
