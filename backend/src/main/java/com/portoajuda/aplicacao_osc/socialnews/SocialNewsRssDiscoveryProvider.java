package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** RSS/Atom is the sole discovery mechanism; editorial classification is fully local and deterministic. */
@Component
@ConditionalOnProperty(prefix = "app.social-news", name = "discovery-mode", havingValue = "rss", matchIfMissing = true)
public class SocialNewsRssDiscoveryProvider implements SocialNewsDiscoveryProvider {
    private final List<String> feedUrls;
    private final SafeSocialNewsFeedFetcher fetcher;
    private final SocialNewsRssParser parser;
    private final SocialNewsEditorialClassifier classifier;
    private final SocialNewsSourcePolicy sourcePolicy;
    private final int maximumFeedItems;
    private final boolean nonCommercialReuseConfirmed;
    private final int unapprovedConfiguredFeeds;
    private final int unconfirmedReuseFeeds;

    public SocialNewsRssDiscoveryProvider(
            @Value("${app.social-news.feed-urls:https://agenciabrasil.ebc.com.br/rss/ultimasnoticias/feed.xml}") String configuredFeedUrls,
            @Value("${app.social-news.max-feed-sources:10}") int maximumFeedSources,
            @Value("${app.social-news.max-feed-items:300}") int maximumFeedItems,
            @Value("${app.social-news.non-commercial-reuse-confirmed:false}") boolean nonCommercialReuseConfirmed,
            SafeSocialNewsFeedFetcher fetcher,
            SocialNewsRssParser parser,
            SocialNewsSourcePolicy sourcePolicy,
            SocialNewsEditorialClassifier classifier) {
        if (maximumFeedSources < 1 || maximumFeedSources > 16 || maximumFeedItems < 10 || maximumFeedItems > 300) {
            throw new IllegalArgumentException("Limite de fontes RSS inválido.");
        }
        this.fetcher = fetcher;
        this.parser = parser;
        this.classifier = classifier;
        this.sourcePolicy = sourcePolicy;
        this.maximumFeedItems = maximumFeedItems;
        this.nonCommercialReuseConfirmed = nonCommercialReuseConfirmed;
        List<String> approved = new ArrayList<>();
        int unapproved = 0;
        int unconfirmed = 0;
        List<String> rawFeeds = java.util.Arrays.stream((configuredFeedUrls == null ? "" : configuredFeedUrls).split(","))
                .map(String::strip).filter(raw -> !raw.isBlank()).distinct().toList();
        if (rawFeeds.size() > maximumFeedSources) {
            throw new IllegalArgumentException("A configuração excede o orçamento máximo de feeds.");
        }
        for (String raw : rawFeeds) {
            if (raw.isBlank()) continue;
            final String canonical;
            try { canonical = sourcePolicy.canonicalize(raw).toString(); }
            catch (IllegalArgumentException invalid) { unapproved++; continue; }
            if (!sourcePolicy.permitsFeed(canonical)) { unapproved++; continue; }
            String host = java.net.URI.create(canonical).getHost();
            if (sourcePolicy.requiresNonCommercialReuseConfirmation(host) && !nonCommercialReuseConfirmed) {
                unconfirmed++;
                continue;
            }
            if (!approved.contains(canonical)) approved.add(canonical);
        }
        this.unapprovedConfiguredFeeds = unapproved;
        this.unconfirmedReuseFeeds = unconfirmed;
        this.feedUrls = List.copyOf(approved);
    }

    @Override public boolean isReady() {
        return !feedUrls.isEmpty();
    }

    public List<String> configuredFeedUrls() { return feedUrls; }
    public int unapprovedConfiguredFeedCount() { return unapprovedConfiguredFeeds; }
    public int reuseUnconfirmedFeedCount() { return unconfirmedReuseFeeds; }

    @Override
    public SocialNewsDiscoveryResult discover(Instant now, int maximumCandidates) {
        return discover(now, maximumCandidates, System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(240), ignored -> {});
    }

    @Override
    public SocialNewsDiscoveryResult discover(Instant now, int maximumCandidates, long deadlineNanos,
            Consumer<SocialNewsDiscoveryProvider.FeedProgress> progress) {
        if (!isReady()) throw new SocialNewsProviderFailure("AUTHORIZED_SOURCE_OR_NONCOMMERCIAL_USE_NOT_CONFIRMED", 0);
        if (maximumCandidates < 1 || maximumCandidates > 150) throw new IllegalArgumentException("Limite de candidatas inválido.");
        int feedRequests = 0;
        int successfulFeeds = 0;
        int failedFeeds = 0;
        Map<String, Integer> rejected = new HashMap<>();
        merge(rejected, "CONFIGURED_FEED_NOT_AUTHORIZED", unapprovedConfiguredFeeds);
        merge(rejected, "NONCOMMERCIAL_REUSE_NOT_CONFIRMED", unconfirmedReuseFeeds);
        Map<String, SocialNewsFeedItem> unique = new LinkedHashMap<>();
        Map<String, String> itemFeedPublisher = new HashMap<>();
        int crossPublisherDuplicates = 0;
        java.util.concurrent.atomic.AtomicInteger actualFeedRequests = new java.util.concurrent.atomic.AtomicInteger();
        int processed = 0, items = 0;
        long requestStartDeadline = deadlineNanos - TimeUnit.SECONDS.toNanos(30);
        progress.accept(new SocialNewsDiscoveryProvider.FeedProgress(feedUrls.size(), 0, 0, 0, 0));
        var executor = Executors.newFixedThreadPool(4, task -> { Thread thread = new Thread(task, "social-news-feed"); thread.setDaemon(true); return thread; });
        CompletionService<FeedResult> completion = new ExecutorCompletionService<>(executor);
        List<Future<FeedResult>> futures = new ArrayList<>();
        try {
            for (String feedUrl : feedUrls) futures.add(completion.submit(() -> fetchFeed(feedUrl, now,
                    requestStartDeadline, actualFeedRequests)));
            for (int index = 0; index < futures.size(); index++) {
                long remaining = requestStartDeadline - System.nanoTime();
                if (remaining <= 0) { reject(rejected, "EXECUTION_BUDGET_EXCEEDED"); break; }
                FeedResult result;
                try {
                    Future<FeedResult> completed = completion.poll(remaining, TimeUnit.NANOSECONDS);
                    result = completed == null ? null : completed.get();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt(); reject(rejected, "EXECUTION_INTERRUPTED"); break;
                } catch (ExecutionException failed) {
                    result = FeedResult.failure(feedUrls.get(index), "FEED_FETCH_FAILED");
                }
                if (result == null) { reject(rejected, "EXECUTION_BUDGET_EXCEEDED"); break; }
                if ("EXECUTION_BUDGET_EXCEEDED".equals(result.error())) {
                    reject(rejected, "EXECUTION_BUDGET_EXCEEDED");
                    break;
                }
                processed++;
                if (result.error() != null) {
                    failedFeeds++; reject(rejected, result.error()); metricFailure(rejected, result.url());
                } else {
                    successfulFeeds++;
                    var parsed = result.parsed(); items += parsed.items().size();
                    SocialNewsPublisherRegistry.Publisher publisher = SocialNewsPublisherRegistry.byFeed(result.url());
                    if (publisher != null) { metric(rejected, publisher, "FEEDS_SUCCESS", 1); metric(rejected, publisher, "FEED_ITEMS", parsed.items().size()); }
                    merge(rejected, "RSS_DATE_UNVERIFIED", parsed.missingDates()); merge(rejected, "RSS_FUTURE_DATE", parsed.futureDates());
                    merge(rejected, "RSS_EXPIRED", parsed.expiredDates()); merge(rejected, "RSS_ITEM_INVALID", parsed.invalidItems());
                    String feedPublisher = publisher == null ? result.url() : publisher.id();
                    for (SocialNewsFeedItem item : parsed.items()) {
                        String previousFeed = itemFeedPublisher.putIfAbsent(item.sourceUrl(), feedPublisher);
                        if (previousFeed != null) {
                            reject(rejected, "DUPLICATE_FEED_ENTRY");
                            if (!previousFeed.equals(feedPublisher)) crossPublisherDuplicates++;
                        }
                        unique.putIfAbsent(item.sourceUrl(), item);
                    }
                }
                progress.accept(new SocialNewsDiscoveryProvider.FeedProgress(feedUrls.size(), processed,
                        successfulFeeds, failedFeeds, items));
            }
        } finally {
            futures.forEach(future -> { if (!future.isDone()) future.cancel(true); });
            executor.shutdownNow();
            try { executor.awaitTermination(2, TimeUnit.SECONDS); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        }
        feedRequests = actualFeedRequests.get();
        if (successfulFeeds == 0) {
            throw new SocialNewsProviderFailure("RSS_SOURCES_UNAVAILABLE", 0, feedRequests, rejected);
        }
        if (crossPublisherDuplicates > 0) rejected.merge("PROGRESS__CROSS_PUBLISHER_DUPLICATES", crossPublisherDuplicates, Integer::sum);
        List<SocialNewsFeedItem> sourceItems = fairInterleave(unique.values(), maximumCandidates);
        sourceItems.stream().collect(java.util.stream.Collectors.groupingBy(
                item -> publisherForArticleUrl(item.sourceUrl()), java.util.stream.Collectors.counting()))
                .forEach((publisher, count) -> { if (publisher != null) metric(rejected, publisher, "CANDIDATES_ANALYZED", Math.toIntExact(count)); });
        SocialNewsEditorialClassifier.ClassificationResult classified = classifier.classify(sourceItems, now, maximumCandidates);
        merge(rejected, classified.rejectionCounts());
        classified.candidates().stream().collect(java.util.stream.Collectors.groupingBy(
                candidate -> publisherForArticleUrl(candidate.sourceUrl()), java.util.stream.Collectors.counting()))
                .forEach((publisher, count) -> { if (publisher != null) metric(rejected, publisher, "CANDIDATES_ELIGIBLE", Math.toIntExact(count)); });
        if (classified.candidates().isEmpty() && rejected.isEmpty()) reject(rejected, "NO_ELIGIBLE_NEWS");
        return new SocialNewsDiscoveryResult(classified.candidates(), feedRequests, 0,
                failedFeeds > 0 || successfulFeeds < feedUrls.size(), rejected);
    }

    private FeedResult fetchFeed(String feedUrl, Instant now, long requestStartDeadline,
            java.util.concurrent.atomic.AtomicInteger actualFeedRequests) {
        try {
            if (System.nanoTime() >= requestStartDeadline) return FeedResult.failure(feedUrl, "EXECUTION_BUDGET_EXCEEDED");
            String host = java.net.URI.create(feedUrl).getHost();
            if (!sourcePolicy.permitsExcerptReuse(host)) return FeedResult.failure(feedUrl, "SOURCE_REUSE_NOT_AUTHORIZED");
            if (System.nanoTime() >= requestStartDeadline) return FeedResult.failure(feedUrl, "EXECUTION_BUDGET_EXCEEDED");
            actualFeedRequests.incrementAndGet();
            return new FeedResult(feedUrl, parser.parse(fetcher.fetch(feedUrl), now, maximumFeedItems), null);
        } catch (SafeSocialNewsFeedFetcher.FeedFetchFailure | SocialNewsRssParser.FeedParseFailure failure) {
            return FeedResult.failure(feedUrl, failure instanceof SafeSocialNewsFeedFetcher.FeedFetchFailure feed ? feed.code() : ((SocialNewsRssParser.FeedParseFailure) failure).code());
        } catch (RuntimeException failure) { return FeedResult.failure(feedUrl, "FEED_FETCH_FAILED"); }
    }

    private record FeedResult(String url, SocialNewsRssParser.ParseResult parsed, String error) {
        static FeedResult failure(String url, String error) { return new FeedResult(url, null, error); }
    }

    private static void merge(Map<String, Integer> counts, String code, int amount) {
        if (amount > 0) counts.merge(code, amount, Integer::sum);
    }

    private static void merge(Map<String, Integer> counts, Map<String, Integer> additional) {
        if (additional != null) additional.forEach((code, amount) -> merge(counts, code, amount));
    }

    private static void reject(Map<String, Integer> counts, String code) { counts.merge(code, 1, Integer::sum); }

    private void metricFailure(Map<String, Integer> counts, String feedUrl) {
        SocialNewsPublisherRegistry.Publisher publisher = SocialNewsPublisherRegistry.byFeed(feedUrl);
        if (publisher != null) metric(counts, publisher, "FEEDS_FAILED", 1);
    }

    private static SocialNewsPublisherRegistry.Publisher publisherForArticleUrl(String url) {
        try { return SocialNewsPublisherRegistry.byArticleHost(java.net.URI.create(url).getHost()); }
        catch (RuntimeException invalid) { return null; }
    }

    private static void metric(Map<String, Integer> counts, SocialNewsPublisherRegistry.Publisher publisher,
            String name, int amount) {
        if (amount > 0) counts.merge("METRIC__" + publisher.id().toUpperCase(java.util.Locale.ROOT)
                .replace('-', '_') + "__" + name, amount, Integer::sum);
    }

    /** Round-robin by publisher after per-source recency ordering, so one source cannot consume the cap. */
    private static List<SocialNewsFeedItem> fairInterleave(java.util.Collection<SocialNewsFeedItem> items, int limit) {
        Map<String, List<SocialNewsFeedItem>> grouped = new java.util.TreeMap<>();
        for (SocialNewsFeedItem item : items) {
            String host = java.net.URI.create(item.sourceUrl()).getHost();
            grouped.computeIfAbsent(host, ignored -> new ArrayList<>()).add(item);
        }
        grouped.values().forEach(list -> list.sort(Comparator.comparing(SocialNewsFeedItem::publishedAt).reversed()));
        List<SocialNewsFeedItem> result = new ArrayList<>(Math.min(limit, items.size()));
        for (int index = 0; result.size() < limit; index++) {
            boolean added = false;
            for (List<SocialNewsFeedItem> source : grouped.values()) {
                if (index < source.size()) { result.add(source.get(index)); added = true; }
                if (result.size() == limit) break;
            }
            if (!added) break;
        }
        return List.copyOf(result);
    }
}
