package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class SocialNewsRefreshServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-28T12:00:00Z");
    private SocialNewsRepository repository;
    private ObjectProvider<SocialNewsDiscoveryProvider> providers;
    private SocialNewsDiscoveryProvider provider;
    private SafeNewsArticleFetcher fetcher;
    private SocialNewsArticleValidator validator;
    private SocialNewsRefreshService service;

    @BeforeEach @SuppressWarnings("unchecked") void setUp() {
        repository = mock(SocialNewsRepository.class);
        providers = mock(ObjectProvider.class);
        provider = mock(SocialNewsDiscoveryProvider.class);
        fetcher = mock(SafeNewsArticleFetcher.class);
        validator = mock(SocialNewsArticleValidator.class);
        when(providers.getIfAvailable()).thenReturn(provider);
        when(repository.tryAcquireRefreshLease(any(UUID.class), any(Instant.class), any(Instant.class), anyBoolean(), any(LocalDate.class), eq(2))).thenReturn(true);
        when(repository.knownArticles(any())).thenReturn(new ArrayList<>());
        when(repository.insert(any())).thenReturn(true);
        service = createService(true);
    }

    @Test void disabledWorkerDoesNotConsultProviderOrDatabase() {
        var disabled = createService(false);
        assertEquals(SocialNewsRefreshService.RefreshResult.DISABLED, disabled.refresh(false));
        verifyNoInteractions(providers, repository);
    }

    @Test void restoresOnlyWhenRepositoryAllowsAnAdministrativelyHiddenArticle() {
        when(repository.restoreHiddenArticle(42L)).thenReturn(true, false);

        assertTrue(service.restoreArticle(42L));
        assertFalse(service.restoreArticle(42L));
        verify(repository, times(2)).restoreHiddenArticle(42L);
    }

    @Test void configuredScheduleUsesSaoPauloTimeAndComputesTheNextDailyRun() {
        when(provider.isReady()).thenReturn(true);
        var scheduled = createService(true, true);

        assertEquals(ZoneId.of("America/Sao_Paulo"), SocialNewsRefreshService.SCHEDULE_ZONE);
        assertTrue(scheduled.isWorkerEnabled());
        assertEquals(Instant.parse("2026-11-28T21:00:00Z"), scheduled.nextScheduledExecution());
    }

    @Test void requiresApprovedGroundingProviderAndRecordsFailureWithoutNetworkCalls() {
        when(provider.isReady()).thenReturn(false);
        assertEquals(SocialNewsRefreshService.RefreshResult.FAILED, service.refresh(false));
        verify(provider, never()).discover(any(), anyInt());
        verify(repository).finishRefresh(any(UUID.class), eq(NOW), eq(false), eq(false), eq("PROVIDER_NOT_READY"), eq(0), eq(0), eq(0), eq(0), anyMap());
    }

    @Test void completeGroundingToPersistenceWorkflowAcceptsThreeValidCandidates() {
        when(provider.isReady()).thenReturn(true);
        List<SocialNewsCandidate> candidates = candidates(3);
        when(provider.discover(NOW, 150)).thenReturn(new SocialNewsDiscoveryResult(candidates, 0, 2, false, Map.of()));
        for (SocialNewsCandidate candidate : candidates) {
            when(fetcher.fetch(candidate.sourceUrl())).thenReturn(new ArticlePageMetadata(candidate.headline(), "", List.of(NOW.minusSeconds(120).toString()), candidate.geographicEvidence()));
            when(validator.validate(eq(candidate), any(ArticlePageMetadata.class), eq(NOW))).thenReturn(validated(candidate));
        }
        assertEquals(SocialNewsRefreshService.RefreshResult.SUCCEEDED, service.refresh(false));
        verify(provider).discover(NOW, 150);
        verify(fetcher, times(3)).fetch(anyString());
        verify(repository, times(3)).insert(any());
        verify(repository).finishRefresh(any(UUID.class), eq(NOW), eq(true), eq(false), isNull(), eq(3), eq(3), eq(2), eq(0), anyMap());
    }

    @Test void distinctSocialStoriesInSameMunicipalityAreNotFuzzyDuplicates() {
        List<SocialNewsCandidate> candidates = candidates(3);
        var first = validated(candidates.get(0));
        var second = validated(candidates.get(1));
        var known = new SocialNewsRepository.KnownArticle(first.canonicalUrl(), first.contentHash(), first.headline(),
                first.summary(), first.municipality(), first.causeId(), first.stateCode(), first.geographicScope(),
                first.publishedAt(), "PUBLISHED");
        assertFalse(SocialNewsRefreshService.knownStory(second, List.of(known)),
                first.headline() + " / " + second.headline());
    }

    @Test void preservesValidRowsWhenDiscoveryProviderIsUnavailable() {
        when(provider.isReady()).thenReturn(true);
        when(provider.discover(NOW, 150)).thenThrow(new SocialNewsProviderFailure("PROVIDER_UNAVAILABLE", 1));
        assertEquals(SocialNewsRefreshService.RefreshResult.FAILED, service.refresh(true));
        verify(repository, never()).insert(any());
        verify(repository).finishRefresh(any(UUID.class), eq(NOW), eq(false), eq(false), eq("PROVIDER_UNAVAILABLE"), eq(0), eq(0), eq(1), eq(0), anyMap());
    }

    @Test void rejectsPreviouslyPublishedCanonicalUrlBeforePersistence() {
        when(provider.isReady()).thenReturn(true);
        SocialNewsCandidate candidate = candidates(1).getFirst();
        when(provider.discover(NOW, 150)).thenReturn(new SocialNewsDiscoveryResult(List.of(candidate), 0, 2, false, Map.of()));
        when(repository.knownArticles(any())).thenReturn(List.of(new SocialNewsRepository.KnownArticle(
                candidate.sourceUrl(), "0".repeat(64), candidate.headline(), candidate.municipality(),
                NOW.minusSeconds(120), "PUBLISHED")));
        when(fetcher.fetch(candidate.sourceUrl())).thenReturn(new ArticlePageMetadata(candidate.headline(), "",
                List.of(NOW.minusSeconds(120).toString()), candidate.geographicEvidence()));
        when(validator.validate(eq(candidate), any(ArticlePageMetadata.class), eq(NOW))).thenReturn(validated(candidate));

        assertEquals(SocialNewsRefreshService.RefreshResult.SUCCEEDED, service.refresh(false));
        verify(repository, never()).insert(any());
        verify(repository).finishRefresh(any(UUID.class), eq(NOW), eq(true), eq(false), isNull(),
                eq(1), eq(0), eq(2), eq(0), argThat(rejections -> rejections.get("DUPLICATE_STORY") == 1));
    }

    @Test void checksCanonicalHistoryBeforeFetchingOriginalArticle() {
        when(provider.isReady()).thenReturn(true);
        SocialNewsCandidate candidate = candidates(1).getFirst();
        when(provider.discover(NOW, 150)).thenReturn(new SocialNewsDiscoveryResult(List.of(candidate), 1, 0, false, Map.of()));
        when(repository.existingCanonicalUrls(List.of(candidate.sourceUrl()))).thenReturn(java.util.Set.of(candidate.sourceUrl()));
        assertEquals(SocialNewsRefreshService.RefreshResult.SUCCEEDED, service.refresh(false));
        verify(fetcher, never()).fetch(anyString());
        verify(repository, never()).insert(any());
        verify(repository).finishRefresh(any(UUID.class), eq(NOW), eq(true), eq(false), isNull(), eq(1), eq(0), eq(0), eq(1),
                argThat(counts -> counts.get("DUPLICATE_CANONICAL_URL") == 1));
    }

    @Test void refreshNeverAutomaticallyRepublishesAPreviouslyBlockedArticle() {
        when(provider.isReady()).thenReturn(true);
        SocialNewsCandidate candidate = candidates(1).getFirst();
        when(provider.discover(NOW, 150)).thenReturn(new SocialNewsDiscoveryResult(List.of(candidate), 0, 2, false, Map.of()));
        when(repository.knownArticles(any())).thenReturn(List.of(new SocialNewsRepository.KnownArticle(
                candidate.sourceUrl(), "0".repeat(64), candidate.headline(), candidate.municipality(),
                NOW.minusSeconds(120), "BLOCKED")));
        when(fetcher.fetch(candidate.sourceUrl())).thenReturn(new ArticlePageMetadata(candidate.headline(), "",
                List.of(NOW.minusSeconds(120).toString()), candidate.geographicEvidence()));
        when(validator.validate(eq(candidate), any(ArticlePageMetadata.class), eq(NOW))).thenReturn(validated(candidate));

        assertEquals(SocialNewsRefreshService.RefreshResult.SUCCEEDED, service.refresh(false));
        verify(repository, never()).insert(any());
        verify(repository).finishRefresh(any(UUID.class), eq(NOW), eq(true), eq(false), isNull(),
                eq(1), eq(0), eq(2), eq(0), argThat(rejections -> rejections.get("DUPLICATE_STORY") == 1));
    }

    @Test void distributedLeasePreventsConcurrentProviderRuns() throws Exception {
        when(provider.isReady()).thenReturn(true);
        AtomicInteger leases = new AtomicInteger();
        when(repository.tryAcquireRefreshLease(any(), any(), any(), anyBoolean(), any(), eq(2))).thenAnswer(call -> leases.getAndIncrement() == 0);
        CountDownLatch providerEntered = new CountDownLatch(1), finishProvider = new CountDownLatch(1);
        when(provider.discover(NOW, 150)).thenAnswer(call -> {
            providerEntered.countDown();
            assertTrue(finishProvider.await(3, TimeUnit.SECONDS));
            return new SocialNewsDiscoveryResult(List.of(), 0, 2, false, Map.of());
        });
        Thread first = new Thread(() -> service.refresh(false));
        first.start();
        assertTrue(providerEntered.await(3, TimeUnit.SECONDS));
        assertEquals(SocialNewsRefreshService.RefreshResult.ALREADY_RUNNING_OR_RATE_LIMITED, service.refresh(true));
        finishProvider.countDown(); first.join(3000);
        assertFalse(first.isAlive());
        verify(provider, times(1)).discover(NOW, 150);
    }

    @Test void rssFeedRemainsLimitedToTenMostRecentRowsWithoutAgeFiltering() {
        when(repository.publicRssFeed(any(), anyInt())).thenReturn(List.of());
        assertTrue(service.publicFeed().isEmpty());
        verify(repository).publicRssFeed(eq(NOW), eq(10));
    }

    @Test void publicHistoryPaginatesEmptyOneTenElevenAndTwentyFiveRowsWithoutAgeExpiry() {
        for (long total : List.of(0L, 1L, 10L, 11L, 25L)) {
            when(repository.publicFeedCount(NOW)).thenReturn(total);
            List<SocialNewsArticle> rows = total == 0 ? List.of() : List.of(publicArticle(8));
            when(repository.publicFeedPage(eq(NOW), eq(10), anyInt())).thenReturn(rows);
            var result = service.publicPage(0, 10, null);
            assertEquals(total, result.totalElements());
            assertEquals(total == 0 ? 0 : (int) ((total - 1) / 10 + 1), result.totalPages());
            assertEquals(total == 0, result.items().isEmpty());
            assertTrue(result.items().isEmpty() || result.items().getFirst().publishedAt().isBefore(NOW.minusSeconds(7 * 86_400L)));
        }
        verify(repository, times(5)).publicFeedCount(NOW);
    }

    @Test void clampsAnOutOfRangePageAndKeepsTheSameSnapshotForChronologicalTraversal() {
        when(repository.publicFeedCount(NOW)).thenReturn(25L);
        when(repository.publicFeedPage(NOW, 10, 0)).thenReturn(publicRows(100, 10));
        when(repository.publicFeedPage(NOW, 10, 10)).thenReturn(publicRows(90, 10));
        when(repository.publicFeedPage(NOW, 10, 20)).thenReturn(publicRows(80, 5));
        var first = service.publicPage(0, 10, NOW);
        assertEquals(0, first.page());
        assertTrue(first.hasNext());
        assertFalse(first.hasPrevious());
        assertEquals("History 100", first.items().getFirst().title());
        var second = service.publicPage(1, 10, first.snapshotAt());
        assertEquals(1, second.page());
        assertTrue(second.hasNext());
        assertTrue(second.hasPrevious());
        assertEquals("History 90", second.items().getFirst().title());
        var last = service.publicPage(2, 10, second.snapshotAt());
        assertEquals(5, last.items().size());
        assertFalse(last.hasNext());
        assertTrue(last.hasPrevious());
        assertEquals("History 80", last.items().getFirst().title());
        var beyondLast = service.publicPage(99, 10, null);
        assertEquals(2, beyondLast.page());
        assertFalse(beyondLast.hasNext());
        assertTrue(beyondLast.hasPrevious());
        verify(repository).publicFeedPage(NOW, 10, 0);
        verify(repository).publicFeedPage(NOW, 10, 10);
        verify(repository, times(2)).publicFeedPage(NOW, 10, 20);
        assertThrows(IllegalArgumentException.class, () -> service.publicPage(-1, 10, NOW));
        assertThrows(IllegalArgumentException.class, () -> service.publicPage(0, 11, NOW));
        assertThrows(IllegalArgumentException.class, () -> service.publicPage(0, 10, NOW.plusSeconds(1)));
    }

    @Test void refreshAcceptsAtMostTwentyFiveNewRowsAndLeavesHistoryUntouched() {
        when(provider.isReady()).thenReturn(true);
        List<SocialNewsCandidate> candidates = new ArrayList<>();
        for (int i = 0; i < 27; i++) {
            SocialNewsCandidate template = candidates(1).getFirst();
            candidates.add(new SocialNewsCandidate("https://agenciabrasil.ebc.com.br/noticias/candidate-" + i,
                    template.sourceName(), template.headline() + " iniciativa " + i, NOW.minusSeconds(120),
                    template.sourceExcerpt(), template.summary(), "Cidade " + i, template.causeId(),
                    template.relevanceScore(), template.classificationJustification(), template.geographicEvidence(),
                    "STATE", "SP", template.socialRelevanceScore()));
        }
        when(provider.discover(NOW, 150)).thenReturn(new SocialNewsDiscoveryResult(candidates, 0, 2, false, Map.of()));
        for (SocialNewsCandidate candidate : candidates) {
            when(fetcher.fetch(candidate.sourceUrl())).thenReturn(new ArticlePageMetadata(candidate.headline(), "",
                    List.of(NOW.minusSeconds(120).toString()), candidate.geographicEvidence()));
            when(validator.validate(eq(candidate), any(ArticlePageMetadata.class), eq(NOW))).thenReturn(validated(candidate));
        }
        assertEquals(SocialNewsRefreshService.RefreshResult.SUCCEEDED, service.refresh(false));
        verify(repository, times(25)).insert(any());
        verify(fetcher, times(25)).fetch(anyString());
    }

    private static SocialNewsArticle publicArticle(int daysOld) {
        Instant published = NOW.minusSeconds(daysOld * 86_400L);
        return new SocialNewsArticle(1, "https://agenciabrasil.ebc.com.br/old", "hash", "Histórica", null,
                "Agência Brasil", published, published.plusSeconds(7 * 86_400L), null, "educacao", 60,
                "Curadoria válida", "Abrangência nacional da iniciativa", "PUBLISHED", null, NOW, null,
                "LICENSED_REPRODUCTION", "RSS_ATOM", "LICENSED_JOURNALISTIC", "NATIONAL", null, 40);
    }
    private static List<SocialNewsArticle> publicRows(long firstId, int count) {
        List<SocialNewsArticle> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            long id = firstId - i;
            result.add(new SocialNewsArticle(id, "https://agenciabrasil.ebc.com.br/" + id, "hash" + id,
                    "History " + id, null, "Agência Brasil", NOW.minusSeconds(20 * 86_400L),
                    NOW.minusSeconds(20 * 86_400L).plusSeconds(7 * 86_400L), null, "educacao", 90,
                    "Verified", "National program", "PUBLISHED", null, NOW, null,
                    "LICENSED_REPRODUCTION", "RSS_ATOM", "LICENSED_JOURNALISTIC", "NATIONAL", null, 40));
        }
        return result;
    }

    private SocialNewsRefreshService createService(boolean enabled) {
        return createService(enabled, false);
    }
    private SocialNewsRefreshService createService(boolean enabled, boolean workerEnabled) {
        return new SocialNewsRefreshService(repository, providers, fetcher, validator, Clock.fixed(NOW, ZoneOffset.UTC),
                enabled, workerEnabled, 150, 25, 7, 4, 2, 300_000, "0 0 6,18 * * *");
    }
    private static List<SocialNewsCandidate> candidates(int count) {
        String summary = "A iniciativa mobiliza organizações locais para ampliar o apoio a famílias vulneráveis, com participação comunitária, pontos de atendimento e serviços gratuitos oferecidos no município para quem precisa.";
        List<SocialNewsCandidate> items = new ArrayList<>();
        List<String> headlines = List.of("Campanha de alimentos amplia apoio a famílias em Santos",
                "Mutirão de vacinação oferece atendimento gratuito em Santos",
                "Projeto de reforço escolar atende estudantes de Santos");
        for (int i = 0; i < count; i++) {
            String evidence = "Prefeitura de Santos promove campanha de arrecadação de alimentos para famílias da comunidade local.";
            items.add(new SocialNewsCandidate("https://agenciabrasil.ebc.com.br/noticias/" + i, "Ag\u00eancia Brasil",
                    headlines.get(i % headlines.size()), null, evidence, summary, "Santos",
                    "assistencia-social", 90, "Campanha local com benefício para famílias da cidade.", evidence));
        }
        return items;
    }
    private static SocialNewsArticleValidator.ValidatedArticle validated(SocialNewsCandidate item) {
        String hash = String.format("%064x", Integer.toUnsignedLong(item.sourceUrl().hashCode()));
        return new SocialNewsArticleValidator.ValidatedArticle(item.sourceUrl(), hash, item.headline(), item.summary(),
                item.sourceName(), NOW.minusSeconds(120), NOW.plusSeconds(604_680), item.municipality(), item.causeId(),
                item.relevanceScore(), item.classificationJustification(), item.geographicEvidence(), NOW, null);
    }
}
