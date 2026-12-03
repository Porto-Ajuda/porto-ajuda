package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portoajuda.aplicacao_osc.admin.AdminActor;
import com.portoajuda.aplicacao_osc.admin.AdminOperationAuditService;
import com.portoajuda.aplicacao_osc.admin.AdminPermission;
import com.portoajuda.aplicacao_osc.admin.AdminProfile;
import com.portoajuda.aplicacao_osc.dto.request.AdminSocialNewsReferenceRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SocialNewsEditorialReferenceServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-29T15:00:00Z");
    @Mock SocialNewsRepository repository;
    @Mock AdminOperationAuditService audit;
    private SocialNewsEditorialReferenceService service;
    private final AdminActor actor = new AdminActor(8, UUID.fromString("00000000-0000-0000-0000-000000000008"), AdminProfile.MODERATOR);

    @BeforeEach void setUp() {
        service = new SocialNewsEditorialReferenceService(new SocialNewsSourcePolicy(""), repository, audit,
                Clock.fixed(NOW, ZoneOffset.UTC), 7, 30);
    }

    @Test void createsAuditedReferenceWithoutFetchingSourceAndStoresNoImageByDefault() {
        when(repository.knownArticles(any())).thenReturn(List.of());
        when(repository.insertReference(any(), eq("OFFICIAL_INSTITUTIONAL"))).thenReturn(true);

        service.create(request(), actor);

        var article = org.mockito.ArgumentCaptor.forClass(SocialNewsArticleValidator.ValidatedArticle.class);
        verify(repository).insertReference(article.capture(), eq("OFFICIAL_INSTITUTIONAL"));
        assertEquals("https://www.peruibe.sp.gov.br/2026/11/plano/", article.getValue().canonicalUrl());
        assertEquals(null, article.getValue().imageUrl());
        assertEquals("Prefeitura de Peruibe", article.getValue().sourceName());
        assertEquals(50, article.getValue().socialRelevanceScore());
        verify(audit).record(eq(actor), eq(AdminPermission.SOCIAL_NEWS_CURATE), eq("SOCIAL_NEWS_REFERENCE_CREATED"),
                eq("SOCIAL_NEWS_REFERENCE"), eq(article.getValue().contentHash()), any(), eq("NOT_PRESENT"), eq("PUBLISHED_REFERENCE_ONLY"));
    }

    @Test void rejectsUnknownAndNonHttpsDomainsWithoutCallingRepository() {
        var unknown = request("https://news.example.com/story");
        assertEquals("REFERENCE_URL_NOT_APPROVED", assertThrows(SocialNewsEditorialReferenceService.ReferenceRejected.class,
                () -> service.create(unknown, actor)).code());
        var insecure = request("http://www.peruibe.sp.gov.br/story");
        assertThrows(IllegalArgumentException.class, () -> service.create(insecure, actor));
        verify(repository, never()).insertReference(any(), any());
    }

    @Test void rejectsMismatchedPublisherAndUnconfirmedTermsOrImageRights() {
        var mismatchedPublisher = withSourceHost(request(), "www.santos.sp.gov.br");
        assertEquals("REFERENCE_SOURCE_NOT_APPROVED", assertThrows(SocialNewsEditorialReferenceService.ReferenceRejected.class,
                () -> service.create(mismatchedPublisher, actor)).code());

        var termsNotConfirmed = withTermsConfirmation(request(), false);
        assertEquals("EDITORIAL_ATTESTATIONS_REQUIRED", assertThrows(SocialNewsEditorialReferenceService.ReferenceRejected.class,
                () -> service.create(termsNotConfirmed, actor)).code());

        var imageWithoutRights = withImage(request(), "https://agenciabrasil.ebc.com.br/foto.jpg", false);
        assertEquals("IMAGE_REUSE_NOT_CONFIRMED", assertThrows(SocialNewsEditorialReferenceService.ReferenceRejected.class,
                () -> service.create(imageWithoutRights, actor)).code());
        var imageFromOtherPublisher = withImage(request(), "https://agenciabrasil.ebc.com.br/foto.jpg", true);
        assertEquals("IMAGE_SOURCE_NOT_AUTHORIZED", assertThrows(SocialNewsEditorialReferenceService.ReferenceRejected.class,
                () -> service.create(imageFromOtherPublisher, actor)).code());
        verify(repository, never()).insertReference(any(), any());
    }

    @Test void rejectsUnverifiedGeographyOldPublicationAndMissingEditorialAttestation() {
        var wrongGeography = new AdminSocialNewsReferenceRequest(
                "https://www.peruibe.sp.gov.br/2026/11/plano/", "www.peruibe.sp.gov.br", "PeruÃ­be convida comunidade para consulta educacional",
                "DescriÃ§Ã£o editorial independente.", LocalDate.of(2026, 11, 29), "Santos", "educacao",
                "A iniciativa acontece em Peruibe com participacao social", "Analise editorial baseada na publicacao consultada.",
                null, true, true, true, true, true, false, false);
        assertEquals("GEOGRAPHIC_EVIDENCE_UNVERIFIED", assertThrows(SocialNewsEditorialReferenceService.ReferenceRejected.class,
                () -> service.create(wrongGeography, actor)).code());

        var oldRequest = withDate(request(), LocalDate.of(2026, 11, 21));
        assertEquals("ARTICLE_EXPIRED", assertThrows(SocialNewsEditorialReferenceService.ReferenceRejected.class,
                () -> service.create(oldRequest, actor)).code());
        var unattested = withAttestations(request(), false);
        assertEquals("EDITORIAL_ATTESTATIONS_REQUIRED", assertThrows(SocialNewsEditorialReferenceService.ReferenceRejected.class,
                () -> service.create(unattested, actor)).code());
        verify(repository, never()).insertReference(any(), any());
    }

    @Test void rejectsDuplicateOrAdministrativelyBlockedStory() {
        var duplicate = new SocialNewsRepository.KnownArticle("https://www.peruibe.sp.gov.br/2026/11/plano/", "x",
                "Peruibe abre consulta participativa para novo plano educacional", "Peruibe",
                LocalDate.of(2026, 11, 29).atStartOfDay(java.time.ZoneId.of("America/Sao_Paulo")).toInstant(), "BLOCKED");
        when(repository.knownArticles(any())).thenReturn(List.of(duplicate));
        assertEquals("DUPLICATE_STORY", assertThrows(SocialNewsEditorialReferenceService.ReferenceRejected.class,
                () -> service.create(request(), actor)).code());
        verify(repository, never()).insertReference(any(), any());
    }

    @Test void rejectsAnIssueMentionWithoutAConcreteInitiativeEvenWhenEditorialAttestationsArePresent() {
        var statisticsOnly = withText(request(), "Dados de educação em Peruíbe",
                "Levantamento apresenta o número de estudantes e famílias no município.");
        assertEquals("SOCIAL_INITIATIVE_NOT_CONFIRMED", assertThrows(SocialNewsEditorialReferenceService.ReferenceRejected.class,
                () -> service.create(statisticsOnly, actor)).code());
        verify(repository, never()).insertReference(any(), any());
    }

    private static AdminSocialNewsReferenceRequest request() {
        return request("https://www.peruibe.sp.gov.br/2026/11/plano/");
    }
    private static AdminSocialNewsReferenceRequest request(String url) {
        return new AdminSocialNewsReferenceRequest(url, "www.peruibe.sp.gov.br",
                "PeruÃ­be abre consulta participativa para novo plano educacional",
                "Moradores podem contribuir com o planejamento das polÃ­ticas educacionais atÃ© dezembro.",
                LocalDate.of(2026, 11, 29), "Peruibe", "educacao",
                "O processo em Peruibe coleta contribuicoes da comunidade para o plano municipal.",
                "A publicacao descreve consulta municipal de educacao, com periodo de participacao aberto.",
                null, true, true, true, true, true, true, false);
    }
    private static AdminSocialNewsReferenceRequest withDate(AdminSocialNewsReferenceRequest r, LocalDate date) {
        return new AdminSocialNewsReferenceRequest(r.sourceUrl(), r.sourceHost(), r.headline(), r.summary(), date, r.municipality(),
                r.causeId(), r.geographicEvidence(), r.editorialReason(), r.imageUrl(), r.originalPublicationReviewed(),
                r.sourceTermsPermitReference(), r.dateAndMunicipalityVerified(), r.independentEditorialText(), r.nonCommercialSocialInitiative(),
                r.communityParticipationOpportunity(), r.imageReuseAuthorized());
    }
    private static AdminSocialNewsReferenceRequest withAttestations(AdminSocialNewsReferenceRequest r, boolean confirmed) {
        return new AdminSocialNewsReferenceRequest(r.sourceUrl(), r.sourceHost(), r.headline(), r.summary(), r.publicationDate(), r.municipality(),
                r.causeId(), r.geographicEvidence(), r.editorialReason(), r.imageUrl(), confirmed,
                r.sourceTermsPermitReference(), r.dateAndMunicipalityVerified(), r.independentEditorialText(), r.nonCommercialSocialInitiative(),
                r.communityParticipationOpportunity(), r.imageReuseAuthorized());
    }
    private static AdminSocialNewsReferenceRequest withTermsConfirmation(AdminSocialNewsReferenceRequest r, boolean confirmed) {
        return new AdminSocialNewsReferenceRequest(r.sourceUrl(), r.sourceHost(), r.headline(), r.summary(), r.publicationDate(), r.municipality(),
                r.causeId(), r.geographicEvidence(), r.editorialReason(), r.imageUrl(), r.originalPublicationReviewed(),
                confirmed, r.dateAndMunicipalityVerified(), r.independentEditorialText(), r.nonCommercialSocialInitiative(),
                r.communityParticipationOpportunity(), r.imageReuseAuthorized());
    }
    private static AdminSocialNewsReferenceRequest withSourceHost(AdminSocialNewsReferenceRequest r, String sourceHost) {
        return new AdminSocialNewsReferenceRequest(r.sourceUrl(), sourceHost, r.headline(), r.summary(), r.publicationDate(), r.municipality(),
                r.causeId(), r.geographicEvidence(), r.editorialReason(), r.imageUrl(), r.originalPublicationReviewed(),
                r.sourceTermsPermitReference(), r.dateAndMunicipalityVerified(), r.independentEditorialText(),
                r.nonCommercialSocialInitiative(), r.communityParticipationOpportunity(), r.imageReuseAuthorized());
    }
    private static AdminSocialNewsReferenceRequest withImage(AdminSocialNewsReferenceRequest r, String imageUrl, boolean authorized) {
        return new AdminSocialNewsReferenceRequest(r.sourceUrl(), r.sourceHost(), r.headline(), r.summary(), r.publicationDate(), r.municipality(),
                r.causeId(), r.geographicEvidence(), r.editorialReason(), imageUrl, r.originalPublicationReviewed(),
                r.sourceTermsPermitReference(), r.dateAndMunicipalityVerified(), r.independentEditorialText(),
                r.nonCommercialSocialInitiative(), r.communityParticipationOpportunity(), authorized);
    }
    private static AdminSocialNewsReferenceRequest withText(AdminSocialNewsReferenceRequest r, String headline, String summary) {
        return new AdminSocialNewsReferenceRequest(r.sourceUrl(), r.sourceHost(), headline, summary, r.publicationDate(), r.municipality(),
                r.causeId(), r.geographicEvidence(), r.editorialReason(), r.imageUrl(), r.originalPublicationReviewed(),
                r.sourceTermsPermitReference(), r.dateAndMunicipalityVerified(), r.independentEditorialText(),
                r.nonCommercialSocialInitiative(), r.communityParticipationOpportunity(), r.imageReuseAuthorized());
    }
}
