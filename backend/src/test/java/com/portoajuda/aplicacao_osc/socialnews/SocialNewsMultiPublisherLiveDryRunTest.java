package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Opt-in, real HTTP dry run. It never connects to a database or writes application state. */
class SocialNewsMultiPublisherLiveDryRunTest {
    @Test
    @EnabledIfSystemProperty(named = "porto.socialnews.live-dry-run", matches = "true")
    void comparesPublisherFeedsFromOneReadOnlySnapshotWithoutPersistingArticles() throws Exception {
        Instant now = Instant.now();
        long startedNanos = System.nanoTime();
        SocialNewsSourcePolicy policy = new SocialNewsSourcePolicy();
        SocialNewsRssParser parser = new SocialNewsRssParser(policy);
        SocialNewsEditorialClassifier classifier = new DeterministicSocialNewsClassifier(policy);
        Map<String, SafeSocialNewsFeedFetcher.FetchedFeed> snapshot = new java.util.concurrent.ConcurrentHashMap<>();
        Map<String, String> failures = new java.util.concurrent.ConcurrentHashMap<>();
        java.util.concurrent.atomic.AtomicInteger requests = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger discovered = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger activeRequests = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger maximumConcurrency = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicReference<SocialNewsDiscoveryProvider.FeedProgress> latestFeedProgress = new java.util.concurrent.atomic.AtomicReference<>();
        long feedDiscoveryNanos;
        java.util.Set<String> uniqueFeedUrls = java.util.concurrent.ConcurrentHashMap.newKeySet();
        Map<String, String> publisherByFeedItem = new java.util.concurrent.ConcurrentHashMap<>();
        Map<String, Integer> repeatedUrlsByPublisher = new java.util.concurrent.ConcurrentHashMap<>();
        SocialNewsDiscoveryResult expanded;
        SafeSocialNewsFeedFetcher snapshotFetcher = mock(SafeSocialNewsFeedFetcher.class);
        try (SafeSocialNewsFeedFetcher http = new SafeSocialNewsFeedFetcher(policy,
                java.time.Duration.ofSeconds(3), java.time.Duration.ofSeconds(6), 1_000_000)) {
            SafeSocialNewsFeedFetcher observedFetcher = mock(SafeSocialNewsFeedFetcher.class);
            when(observedFetcher.fetch(org.mockito.ArgumentMatchers.anyString())).thenAnswer(call -> {
                String feed = call.getArgument(0);
                requests.incrementAndGet();
                int current = activeRequests.incrementAndGet();
                maximumConcurrency.accumulateAndGet(current, Math::max);
                try {
                    var response = http.fetch(feed);
                    snapshot.put(feed, response);
                    var parsed = parser.parse(response, now, 300);
                    discovered.addAndGet(parsed.items().size());
                    String feedPublisher = SocialNewsPublisherRegistry.byFeed(feed).id();
                    parsed.items().forEach(item -> {
                        uniqueFeedUrls.add(item.sourceUrl());
                        String previous = publisherByFeedItem.putIfAbsent(item.sourceUrl(), feedPublisher);
                        if (previous != null) repeatedUrlsByPublisher.merge(previous + "_DUPLICATE_URLS", 1, Integer::sum);
                    });
                    System.out.printf("FEED url=%s status=200 format=%s items=%d missingDate=%d expired=%d%n",
                            feed, response.contentType(), parsed.items().size(), parsed.missingDates(), parsed.expiredDates());
                    return response;
                } catch (RuntimeException failure) {
                    failures.put(feed, failure.getMessage());
                    System.out.printf("FEED url=%s failed=%s%n", feed, failure.getMessage());
                    throw failure;
                } finally { activeRequests.decrementAndGet(); }
            });
            String feeds = String.join(",", SocialNewsPublisherRegistry.enabled().stream()
                    .flatMap(publisher -> publisher.feedUrls().stream()).toList());
            SocialNewsRssDiscoveryProvider allSources = new SocialNewsRssDiscoveryProvider(
                    feeds, 10, 300, true, observedFetcher, parser, policy, classifier);
            expanded = allSources.discover(now, 150,
                    System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(240), latestFeedProgress::set);
            feedDiscoveryNanos = System.nanoTime() - startedNanos;
            assertEquals(10, requests.get());
            assertEquals(10, latestFeedProgress.get().configured());
            assertTrue(maximumConcurrency.get() <= 4);
            assertFalse(snapshot.isEmpty());

            snapshot.forEach((url, response) -> when(snapshotFetcher.fetch(url)).thenReturn(response));
        }
        String agencyFeeds = String.join(",", SocialNewsPublisherRegistry.byId("agencia-brasil").feedUrls());
        SocialNewsRssDiscoveryProvider agencyOnly = new SocialNewsRssDiscoveryProvider(
                agencyFeeds, 16, 300, true, snapshotFetcher, parser, policy, classifier);
        var baseline = agencyOnly.discover(now, 150);

        List<SocialNewsArticleValidator.ValidatedArticle> eligible = new ArrayList<>();
        Map<String, Integer> finalRejections = new HashMap<>();
        int pageRequests = 0;
        Map<String, Integer> articlePagesByPublisher = new HashMap<>();
        Map<String, Integer> imageDecisions = new HashMap<>();
        Map<String, Integer> imageProbeDecisions = new HashMap<>();
        long articleVerificationNanos = 0, duplicateDetectionNanos = 0, imageVerificationNanos = 0;
        int imageProbeRequests = 0;
        try (SafeNewsArticleFetcher articleHttp = new SafeNewsArticleFetcher(policy,
                new ArticlePageMetadataParser(tools.jackson.databind.json.JsonMapper.builder().build()),
                java.time.Duration.ofSeconds(3), java.time.Duration.ofSeconds(6), 1_000_000)) {
            SocialNewsArticleValidator validator = new SocialNewsArticleValidator(policy, 30, 7, true);
            long articleVerificationStarted = System.nanoTime();
            for (SocialNewsCandidate candidate : expanded.candidates()) {
                pageRequests++;
                String publisherId = publisherId(candidate.sourceUrl());
                articlePagesByPublisher.merge(publisherId, 1, Integer::sum);
                try {
                    ArticlePageMetadata page = articleHttp.fetch(candidate.sourceUrl());
                    var verified = validator.validate(candidate, page, now);
                    long duplicateStarted = System.nanoTime();
                    boolean duplicate = SocialNewsRefreshService.knownStory(verified, eligible.stream().map(item ->
                            new SocialNewsRepository.KnownArticle(item.canonicalUrl(), item.contentHash(), item.headline(),
                                    item.summary(), item.municipality(), item.causeId(), item.stateCode(), item.geographicScope(),
                                    item.publishedAt(), "PUBLISHED")).toList());
                    duplicateDetectionNanos += System.nanoTime() - duplicateStarted;
                    if (duplicate) {
                        finalRejections.merge("CROSS_PUBLISHER_DUPLICATE", 1, Integer::sum);
                    } else if (eligible.size() < 25) {
                        String articleHost = java.net.URI.create(candidate.sourceUrl()).getHost();
                        List<SocialNewsImageCandidate> imageCandidates = java.util.stream.Stream.concat(
                                page.imageCandidates().stream(), candidate.imageCandidates().stream()).distinct().toList();
                        imageCandidates.forEach(image -> {
                            var decision = policy.authorizeArticleImage(articleHost, image, true);
                            String key = publisherId + (decision.authorized() ? "_IMAGE_AUTHORIZED" : "_IMAGE_REJECTED_" + decision.evidence());
                            imageDecisions.merge(key, 1, Integer::sum);
                        });
                        if (verified.imageUrl() != null) {
                            SocialNewsImageCandidate selected = imageCandidates.stream()
                                    .filter(image -> verified.imageUrl().equals(image.url())).findFirst().orElse(null);
                            if (selected == null) imageProbeDecisions.merge("AUTHORIZED_URL_WITHOUT_CANDIDATE_METADATA", 1, Integer::sum);
                            else {
                                long imageStarted = System.nanoTime(); imageProbeRequests++;
                                var probe = articleHttp.probeImage(verified.canonicalUrl(), selected);
                                imageVerificationNanos += System.nanoTime() - imageStarted;
                                imageProbeDecisions.merge(probe.available() ? "ACCESSIBLE" : "UNAVAILABLE_OR_REJECTED", 1, Integer::sum);
                            }
                        } else imageProbeDecisions.merge("CATEGORY_FALLBACK_NO_AUTHORIZED_IMAGE", 1, Integer::sum);
                        eligible.add(verified);
                    }
                } catch (SocialNewsArticleValidator.CandidateRejected rejected) {
                    finalRejections.merge(publisherId + "_" + rejected.code(), 1, Integer::sum);
                } catch (RuntimeException failure) {
                    finalRejections.merge(publisherId + "_ARTICLE_FETCH_OR_VALIDATION_FAILURE", 1, Integer::sum);
                }
            }
            articleVerificationNanos = System.nanoTime() - articleVerificationStarted;
        }

        double elapsedSeconds = (System.nanoTime() - startedNanos) / 1_000_000_000d;
        System.out.printf("DRY_RUN elapsedSeconds=%.1f totalNetworkRequests=%d feedRequests=%d maxConcurrentFeeds=%d feedDiscoveryAndClassificationMs=%d articlePageRequests=%d articleVerificationMs=%d duplicateDetectionMs=%d imageProbeRequests=%d imageVerificationMs=%d feedItems=%d uniqueFeedUrls=%d feedDuplicateUrls=%d feedDuplicateUrlsByPublisher=%s baselineCandidates=%d expandedCandidates=%d baselineRejections=%s expandedRejections=%s articlePagesByPublisher=%s eligibleImageAuthorization=%s imageProbeResults=%s sourceFailures=%s finalEligible=%d finalRejections=%s%n",
                elapsedSeconds, requests.get() + pageRequests + imageProbeRequests, requests.get(), maximumConcurrency.get(),
                java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(feedDiscoveryNanos), pageRequests,
                java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(articleVerificationNanos),
                java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(duplicateDetectionNanos), imageProbeRequests,
                java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(imageVerificationNanos), discovered.get(), uniqueFeedUrls.size(),
                discovered.get() - uniqueFeedUrls.size(), repeatedUrlsByPublisher,
                baseline.candidates().size(), expanded.candidates().size(),
                baseline.rejectionCounts(), expanded.rejectionCounts(), articlePagesByPublisher, imageDecisions,
                imageProbeDecisions, failures, eligible.size(), finalRejections);
        eligible.forEach(article -> System.out.printf("ELIGIBLE title=%s | url=%s | source=%s | publishedAt=%s | location=%s/%s | cause=%s | socialScore=%d | relevance=%d | image=%s%n",
                article.headline(), article.canonicalUrl(), article.sourceName(), article.publishedAt(), article.geographicScope(),
                article.municipality() == null ? article.stateCode() : article.municipality(), article.causeId(),
                article.socialRelevanceScore(), article.relevanceScore(), article.imageUrl() == null ? "category-fallback" : "authorized-photo"));
    }

    private static String publisherId(String articleUrl) {
        SocialNewsPublisherRegistry.Publisher publisher = SocialNewsPublisherRegistry.byArticleHost(
                java.net.URI.create(articleUrl).getHost());
        return publisher == null ? "unknown" : publisher.id().toUpperCase(java.util.Locale.ROOT).replace('-', '_');
    }
}
