package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;

@Service
public class SocialNewsRefreshService {
    private static final Logger LOGGER = LoggerFactory.getLogger(SocialNewsRefreshService.class);
    public static final ZoneId SCHEDULE_ZONE = ZoneId.of("America/Sao_Paulo");

    private final SocialNewsRepository repository;
    private final ObjectProvider<SocialNewsDiscoveryProvider> providers;
    private final SafeNewsArticleFetcher fetcher;
    private final SocialNewsArticleValidator validator;
    private final Clock clock;
    private final boolean enabled;
    private final boolean workerEnabled;
    private final int maximumCandidates;
    private final int maximumNewArticles;
    private final int maximumAgeDays;
    private final int maximumProviderRequestsPerRefresh;
    private final int maximumManualRefreshesPerDay;
    private final Duration leaseDuration;
    private final Duration executionBudget;
    private final String refreshCron;

    @Autowired
    public SocialNewsRefreshService(SocialNewsRepository repository, ObjectProvider<SocialNewsDiscoveryProvider> providers,
            SafeNewsArticleFetcher fetcher, SocialNewsArticleValidator validator, Clock clock,
            @Value("${app.social-news.enabled:false}") boolean enabled,
            @Value("${app.social-news.worker.enabled:false}") boolean workerEnabled,
            @Value("${app.social-news.max-candidates:20}") int maximumCandidates,
            @Value("${app.social-news.max-new-articles:${app.social-news.max-active-articles:10}}") int maximumNewArticles,
            @Value("${app.social-news.max-age-days:7}") int maximumAgeDays,
            @Value("${app.social-news.max-provider-requests-per-refresh:1}") int maximumProviderRequestsPerRefresh,
            @Value("${app.social-news.max-manual-refreshes-per-day:2}") int maximumManualRefreshesPerDay,
            @Value("${app.social-news.refresh-lease-ms:300000}") long leaseMs,
            @Value("${app.social-news.refresh-cron:0 0 6,18 * * *}") String refreshCron,
            @Value("${app.social-news.max-execution-seconds:240}") int maximumExecutionSeconds) {
        if (maximumCandidates < 3 || maximumCandidates > 150 || maximumNewArticles < 1 || maximumNewArticles > 25
                || maximumAgeDays < 1 || maximumAgeDays > 7 || maximumProviderRequestsPerRefresh < 1
                || maximumProviderRequestsPerRefresh > 4 || maximumManualRefreshesPerDay < 0
                || maximumManualRefreshesPerDay > 10 || leaseMs < 60_000 || leaseMs > 900_000
                || maximumExecutionSeconds < 30 || maximumExecutionSeconds > 270
                || leaseMs < (maximumExecutionSeconds + 30L) * 1000L
                || !CronExpression.isValidExpression(refreshCron)) {
            throw new IllegalArgumentException("Limites do worker social inválidos.");
        }
        this.repository = repository; this.providers = providers; this.fetcher = fetcher; this.validator = validator; this.clock = clock;
        this.enabled = enabled; this.workerEnabled = workerEnabled; this.maximumCandidates = maximumCandidates;
        this.maximumNewArticles = maximumNewArticles; this.maximumAgeDays = maximumAgeDays;
        this.maximumProviderRequestsPerRefresh = maximumProviderRequestsPerRefresh;
        this.maximumManualRefreshesPerDay = maximumManualRefreshesPerDay;
        this.leaseDuration = Duration.ofMillis(leaseMs); this.executionBudget = Duration.ofSeconds(maximumExecutionSeconds);
        this.refreshCron = refreshCron;
    }

    /** Compatibility constructor for isolated service tests and callers predating the execution budget. */
    public SocialNewsRefreshService(SocialNewsRepository repository, ObjectProvider<SocialNewsDiscoveryProvider> providers,
            SafeNewsArticleFetcher fetcher, SocialNewsArticleValidator validator, Clock clock,
            boolean enabled, boolean workerEnabled, int maximumCandidates, int maximumNewArticles, int maximumAgeDays,
            int maximumProviderRequestsPerRefresh, int maximumManualRefreshesPerDay, long leaseMs, String refreshCron) {
        this(repository, providers, fetcher, validator, clock, enabled, workerEnabled, maximumCandidates,
                maximumNewArticles, maximumAgeDays, maximumProviderRequestsPerRefresh, maximumManualRefreshesPerDay,
                leaseMs, refreshCron, 240);
    }

    public RefreshResult refresh(boolean manual) {
        if (!enabled) return RefreshResult.DISABLED;
        SocialNewsDiscoveryProvider provider = providers.getIfAvailable();
        Instant started = clock.instant();
        UUID token = UUID.randomUUID();
        try {
            if (!repository.tryAcquireRefreshLease(token, started, started.plus(leaseDuration), manual,
                    LocalDate.ofInstant(started, SCHEDULE_ZONE), maximumManualRefreshesPerDay)) {
                return RefreshResult.ALREADY_RUNNING_OR_RATE_LIMITED;
            }
        } catch (RuntimeException unavailable) {
            LOGGER.warn("Social news refresh lease unavailable; provider was not called.");
            return RefreshResult.UNAVAILABLE;
        }

        int discovered = 0, accepted = 0, providerRequests = 0, feedRequests = 0;
        long deadlineNanos = System.nanoTime() + executionBudget.toNanos();
        boolean executionBudgetExceeded = false;
        Map<String, Integer> rejections = new HashMap<>();
        int configuredFeeds = provider instanceof SocialNewsRssDiscoveryProvider rss ? rss.configuredFeedUrls().size() : 0;
        Map<String, Integer> progress = new HashMap<>();
        setProgress(progress, 1, started, deadlineNanos, configuredFeeds, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false);
        persistProgress(token, rejections, progress);
        try {
            if (provider == null || !provider.isReady()) throw new SocialNewsProviderFailure("PROVIDER_NOT_READY", 0);
            Consumer<SocialNewsDiscoveryProvider.FeedProgress> feedProgress = value -> {
                setProgress(progress, 1, started, deadlineNanos, value.configured(), value.processed(), value.succeeded(),
                        value.failed(), value.items(), 0, 0, 0, 0, 0, 0, 0, 0, 0, false);
                persistProgress(token, rejections, progress);
            };
            SocialNewsDiscoveryResult discovery = provider instanceof SocialNewsRssDiscoveryProvider rss
                    ? rss.discover(started, maximumCandidates, deadlineNanos, feedProgress)
                    : provider.discover(started, maximumCandidates);
            if (discovery == null || discovery.candidates().size() > maximumCandidates) {
                throw new SocialNewsProviderFailure("INVALID_PROVIDER_RESULT", 0);
            }
            discovered = discovery.candidates().size();
            providerRequests = discovery.providerRequests();
            feedRequests = discovery.feedRequests();
            merge(rejections, discovery.rejectionCounts());
            executionBudgetExceeded = rejections.containsKey("EXECUTION_BUDGET_EXCEEDED");
            discovered = discovery.candidates().size();
            int feedsProcessed = progress.getOrDefault("PROGRESS__FEEDS_PROCESSED", feedRequests);
            int feedsSucceeded = progress.getOrDefault("PROGRESS__FEEDS_SUCCEEDED", feedRequests);
            int feedsFailed = progress.getOrDefault("PROGRESS__FEEDS_FAILED", 0);
            int feedItems = progress.getOrDefault("PROGRESS__FEED_ITEMS", discovered);
            int analyzedCandidates = metricTotal(rejections, "__CANDIDATES_ANALYZED");
            if (analyzedCandidates == 0) analyzedCandidates = discovered;
            int crossPublisherDuplicates = rejections.getOrDefault("PROGRESS__CROSS_PUBLISHER_DUPLICATES", 0);
            setProgress(progress, 3, started, deadlineNanos, configuredFeeds, feedsProcessed, feedsSucceeded, feedsFailed,
                    feedItems, analyzedCandidates, 0, crossPublisherDuplicates,
                    0, 0, 0, 0, 0, 0, false);
            persistProgress(token, rejections, progress);
            if (providerRequests > maximumProviderRequestsPerRefresh) {
                throw new SocialNewsProviderFailure("REQUEST_BUDGET_EXCEEDED", providerRequests, feedRequests, rejections);
            }
            List<SocialNewsRepository.KnownArticle> known = new ArrayList<>(repository.knownArticles(
                    started.minus(Duration.ofDays(maximumAgeDays))));
            Set<String> existingCanonicalUrls = new HashSet<>();
            try { existingCanonicalUrls.addAll(repository.existingCanonicalUrls(discovery.candidates().stream()
                    .map(SocialNewsCandidate::sourceUrl).toList())); }
            catch (RuntimeException unsupportedRepository) { LOGGER.debug("Canonical precheck unavailable; unique insert still protects article history."); }
            int sourceFetchFailures = 0;
            int articleRequests = 0, candidateIndex = 0, imagesVerified = 0, imageFallbacks = 0;
            int previousDuplicates = 0, eligibleCount = 0;
            List<SocialNewsRepository.KnownArticle> acceptedThisRun = new ArrayList<>();
            for (SocialNewsCandidate candidate : discovery.candidates()) {
                if (accepted >= maximumNewArticles) break;
                candidateIndex++;
                if (System.nanoTime() >= deadlineNanos - Duration.ofSeconds(30).toNanos()) {
                    reject(rejections, "EXECUTION_BUDGET_EXCEEDED");
                    executionBudgetExceeded = true;
                    break;
                }
                SocialNewsPublisherRegistry.Publisher publisher = publisherFor(candidate.sourceUrl());
                try {
                    if (existingCanonicalUrls.contains(candidate.sourceUrl())) {
                        reject(rejections, "DUPLICATE_CANONICAL_URL"); metric(rejections, publisher, "DUPLICATES_REJECTED"); previousDuplicates++;
                        setProgress(progress, 4, started, deadlineNanos, configuredFeeds, feedsProcessed, feedsSucceeded, feedsFailed,
                                feedItems, analyzedCandidates, previousDuplicates, crossPublisherDuplicates, eligibleCount,
                                articleRequests, imagesVerified, imageFallbacks, accepted, 0, false);
                        persistProgress(token, rejections, progress); continue;
                    }
                    articleRequests++;
                    ArticlePageMetadata page = fetcher.fetch(candidate.sourceUrl());
                    SocialNewsArticleValidator.ValidatedArticle article = validator.validate(candidate, page, started);
                    if (knownStory(article, known)) {
                        reject(rejections, "DUPLICATE_STORY"); metric(rejections, publisher, "DUPLICATES_REJECTED");
                        if (knownStory(article, acceptedThisRun)) crossPublisherDuplicates++; else previousDuplicates++;
                        setProgress(progress, 4, started, deadlineNanos, configuredFeeds, feedsProcessed, feedsSucceeded, feedsFailed,
                                feedItems, analyzedCandidates, previousDuplicates, crossPublisherDuplicates, eligibleCount,
                                articleRequests, imagesVerified, imageFallbacks, accepted, 0, false);
                        persistProgress(token, rejections, progress); continue;
                    }
                    eligibleCount++;
                    if (article.imageUrl() != null) {
                        String authorizedImageUrl = article.imageUrl();
                        SocialNewsImageCandidate authorizedImage = java.util.stream.Stream.concat(
                                page.imageCandidates().stream(), candidate.imageCandidates().stream())
                                .filter(image -> authorizedImageUrl.equals(image.url())).findFirst().orElse(null);
                        if (authorizedImage != null && System.nanoTime() < deadlineNanos - Duration.ofSeconds(30).toNanos()) {
                            var probe = fetcher.probeImage(article.canonicalUrl(), authorizedImage);
                            if (probe.available()) imagesVerified++; else { imageFallbacks++; article = withoutImage(article); }
                        } else { imageFallbacks++; article = withoutImage(article); }
                    }
                    if (!repository.insert(article)) {
                        eligibleCount--;
                        reject(rejections, "DUPLICATE_OR_ADMIN_BLOCKED"); metric(rejections, publisher, "DUPLICATES_REJECTED"); continue;
                    }
                    accepted++;
                    metric(rejections, publisher, "ARTICLES_ACCEPTED");
                    SocialNewsRepository.KnownArticle saved = new SocialNewsRepository.KnownArticle(article.canonicalUrl(), article.contentHash(),
                            article.headline(), article.summary(), article.municipality(), article.causeId(),
                            article.stateCode(), article.geographicScope(), article.publishedAt(), "PUBLISHED");
                    known.add(saved); acceptedThisRun.add(saved);
                    existingCanonicalUrls.add(candidate.sourceUrl());
                } catch (SocialNewsArticleValidator.CandidateRejected rejected) {
                    reject(rejections, rejected.code());
                    metric(rejections, publisher, "REJECTED_" + rejected.code());
                } catch (SafeNewsArticleFetcher.SourceFetchFailure failed) {
                    sourceFetchFailures++;
                    reject(rejections, failed.code());
                    metric(rejections, publisher, "SOURCE_FAILURES");
                } catch (IllegalArgumentException invalid) {
                    reject(rejections, "INVALID_SOURCE_METADATA");
                }
                setProgress(progress, 5, started, deadlineNanos, configuredFeeds, feedsProcessed, feedsSucceeded, feedsFailed,
                        feedItems, analyzedCandidates, previousDuplicates, crossPublisherDuplicates, eligibleCount,
                        articleRequests, imagesVerified, imageFallbacks, accepted, 0, false);
                persistProgress(token, rejections, progress);
            }
            boolean partial = discovery.partial() || sourceFetchFailures > 0 || executionBudgetExceeded;
            setProgress(progress, 8, started, deadlineNanos, configuredFeeds, feedsProcessed, feedsSucceeded, feedsFailed,
                    feedItems, analyzedCandidates, previousDuplicates, crossPublisherDuplicates, eligibleCount,
                    articleRequests, imagesVerified, imageFallbacks, accepted, 0, false);
            persistProgress(token, rejections, progress);
            progress.put("PROGRESS__STAGE", executionBudgetExceeded ? 11 : partial ? 10 : 9);
            progress.put("PROGRESS__TIMED_OUT", executionBudgetExceeded ? 1 : 0);
            Map<String, Integer> completedCounts = new HashMap<>(rejections); completedCounts.putAll(progress);
            repository.finishRefresh(token, clock.instant(), true, partial,
                    executionBudgetExceeded ? "EXECUTION_BUDGET_EXCEEDED" : partial ? "PARTIAL_SOURCE_FAILURE" : null, discovered, accepted,
                    providerRequests, feedRequests, completedCounts);
            return RefreshResult.SUCCEEDED;
        } catch (SocialNewsProviderFailure failure) {
            providerRequests = Math.max(providerRequests, failure.providerRequests());
            feedRequests = Math.max(feedRequests, failure.feedRequests());
            merge(rejections, failure.rejectionCounts());
            boolean timedOut = rejections.containsKey("EXECUTION_BUDGET_EXCEEDED");
            progress.put("PROGRESS__STAGE", timedOut ? 11 : 12);
            progress.put("PROGRESS__TIMED_OUT", timedOut ? 1 : 0);
            progress.put("PROGRESS__ELAPSED_SECONDS", elapsedSeconds(started));
            String error = timedOut ? "EXECUTION_BUDGET_EXCEEDED" : failure.code();
            finishSafely(token, error, discovered, accepted, providerRequests, feedRequests, withProgress(rejections, progress));
            LOGGER.warn("Social news refresh failed; category={}", error);
            return RefreshResult.FAILED;
        } catch (RuntimeException failure) {
            progress.put("PROGRESS__STAGE", 12);
            progress.put("PROGRESS__ELAPSED_SECONDS", elapsedSeconds(started));
            finishSafely(token, "INTERNAL_ERROR", discovered, accepted, providerRequests, feedRequests, withProgress(rejections, progress));
            LOGGER.warn("Social news refresh failed; category=INTERNAL_ERROR");
            return RefreshResult.FAILED;
        } catch (Error failure) {
            progress.put("PROGRESS__STAGE", 12);
            progress.put("PROGRESS__ELAPSED_SECONDS", elapsedSeconds(started));
            finishSafely(token, "INTERNAL_ERROR", discovered, accepted, providerRequests, feedRequests, withProgress(rejections, progress));
            throw failure;
        }
    }

    private void persistProgress(UUID token, Map<String, Integer> rejections, Map<String, Integer> progress) {
        Map<String, Integer> snapshot = new HashMap<>(rejections);
        snapshot.putAll(progress);
        try { repository.updateRefreshProgress(token, snapshot); }
        catch (RuntimeException unavailable) { LOGGER.debug("Live social news progress could not be persisted."); }
    }

    private static Map<String, Integer> withProgress(Map<String, Integer> rejected, Map<String, Integer> progress) {
        Map<String, Integer> result = new HashMap<>(rejected); result.putAll(progress); return result;
    }

    private int elapsedSeconds(Instant started) {
        return Math.toIntExact(Math.min(Integer.MAX_VALUE, Math.max(0, Duration.between(started, clock.instant()).toSeconds())));
    }

    private static SocialNewsArticleValidator.ValidatedArticle withoutImage(SocialNewsArticleValidator.ValidatedArticle article) {
        return new SocialNewsArticleValidator.ValidatedArticle(article.canonicalUrl(), article.contentHash(), article.headline(),
                article.summary(), article.sourceName(), article.publishedAt(), article.expiresAt(), article.municipality(),
                article.causeId(), article.relevanceScore(), article.classificationJustification(), article.geographicEvidence(),
                article.verifiedAt(), null, article.geographicScope(), article.stateCode(), article.socialRelevanceScore(),
                null, null, null, null);
    }

    private void setProgress(Map<String, Integer> values, int stage, Instant started, long deadline,
            int feeds, int processed, int succeeded, int failed, int feedItems, int analyzed, int previousDuplicates,
            int crossDuplicates, int eligible, int articleRequests, int imagesVerified,
            int imageFallbacks, int accepted, int ignored, boolean timedOut) {
        values.putAll(new SocialNewsRefreshProgress(stage, SocialNewsRefreshProgress.stageName(stage), started,
                Math.max(0, Duration.between(started, clock.instant()).toSeconds()),
                Math.toIntExact(executionBudget.toSeconds()), feeds, processed, succeeded, failed,
                Math.max(0, feeds - processed), feedItems, analyzed, previousDuplicates, crossDuplicates,
                eligible, articleRequests, imagesVerified, imageFallbacks, accepted, timedOut).toCounts());
        // Started time is persisted separately in last_attempt_at; elapsed is computed when status is read.
    }

    private void finishSafely(UUID token, String error, int discovered, int accepted,
            int providerRequests, int feedRequests, Map<String, Integer> rejected) {
        try {
            repository.finishRefresh(token, clock.instant(), false, false, error, discovered, accepted,
                    providerRequests, feedRequests, rejected);
        } catch (RuntimeException ignored) {
            // A persistence outage leaves the lease to expire; stored verified articles are preserved.
        }
    }

    static boolean knownStory(SocialNewsArticleValidator.ValidatedArticle candidate,
            List<SocialNewsRepository.KnownArticle> known) {
        for (SocialNewsRepository.KnownArticle old : known) {
            if (candidate.canonicalUrl().equals(old.canonicalUrl()) || candidate.contentHash().equals(old.contentHash())) return true;
            if (old.publishedAt() == null || Math.abs(Duration.between(candidate.publishedAt(), old.publishedAt()).toHours()) > 36) continue;
            if (old.causeId() != null && !old.causeId().equals(candidate.causeId())) continue;
            boolean bothMunicipalitiesKnown = candidate.municipality() != null && !candidate.municipality().isBlank()
                    && old.municipality() != null && !old.municipality().isBlank();
            boolean sameMunicipality = bothMunicipalitiesKnown
                    && SocialNewsTaxonomy.normalize(candidate.municipality()).equals(SocialNewsTaxonomy.normalize(old.municipality()));
            boolean sameState = !bothMunicipalitiesKnown && candidate.stateCode() != null && old.stateCode() != null
                    && candidate.stateCode().equals(old.stateCode());
            boolean sameNationalScope = candidate.geographicScope() != null && old.geographicScope() != null
                    && "NATIONAL".equals(candidate.geographicScope()) && "NATIONAL".equals(old.geographicScope());
            if (!sameMunicipality && !sameState && !sameNationalScope) continue;
            Set<String> candidateTitleTerms = tokens(candidate.headline());
            Set<String> oldTitleTerms = tokens(old.headline());
            double titleSimilarity = similarity(candidateTitleTerms, oldTitleTerms);
            double descriptionSimilarity = similarity(tokens(candidate.summary()), tokens(old.summary()));
            if (titleSimilarity >= .76 || descriptionSimilarity >= .90
                    && commonSpecificTerms(candidateTitleTerms, oldTitleTerms) >= 2) return true;
        }
        return false;
    }

    private static Set<String> tokens(String title) {
        Set<String> result = new HashSet<>();
        Set<String> stop = Set.of("para", "com", "por", "uma", "uns", "das", "dos", "nas", "nos", "que", "sua", "seu", "mais", "sobre", "após", "entre", "desde", "ate", "pelo", "pela", "ser", "tem", "pode", "podem", "serao", "sera", "sao", "foi", "the", "and", "of", "in", "to");
        for (String token : SocialNewsTaxonomy.normalize(title == null ? "" : title).split(" "))
            if (token.length() >= 4 && !stop.contains(token)) result.add(token);
        return result;
    }

    private static double similarity(Set<String> left, Set<String> right) {
        if (left.isEmpty() || right.isEmpty()) return 0;
        Set<String> intersection = new HashSet<>(left); intersection.retainAll(right);
        Set<String> union = new HashSet<>(left); union.addAll(right);
        return (double) intersection.size() / union.size();
    }

    private static long commonSpecificTerms(Set<String> left, Set<String> right) {
        Set<String> intersection = new HashSet<>(left); intersection.retainAll(right);
        return intersection.size();
    }

    private static void reject(Map<String, Integer> counts, String code) {
        String safe = code == null ? "INVALID_CANDIDATE" : code.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]", "_");
        counts.merge(safe.length() > 64 ? safe.substring(0, 64) : safe, 1, Integer::sum);
    }

    private static void merge(Map<String, Integer> into, Map<String, Integer> from) {
        if (from != null) from.forEach((code, count) -> { if (count != null && count > 0) reject(into, code, count); });
    }

    private static SocialNewsPublisherRegistry.Publisher publisherFor(String url) {
        try { return SocialNewsPublisherRegistry.byArticleHost(java.net.URI.create(url).getHost()); }
        catch (RuntimeException invalid) { return null; }
    }

    private static void metric(Map<String, Integer> counts, SocialNewsPublisherRegistry.Publisher publisher, String name) {
        if (publisher != null) counts.merge("METRIC__" + publisher.id().toUpperCase(Locale.ROOT)
                .replace('-', '_') + "__" + name, 1, Integer::sum);
    }

    private static int metricTotal(Map<String, Integer> counts, String suffix) {
        return counts.entrySet().stream().filter(entry -> entry.getKey().startsWith("METRIC__")
                        && entry.getKey().endsWith(suffix))
                .mapToInt(entry -> Math.max(0, entry.getValue())).sum();
    }

    private static void reject(Map<String, Integer> counts, String code, int amount) {
        if (amount > 0) for (int i = 0; i < amount; i++) reject(counts, code);
    }

    public SocialNewsRefreshStatus status() {
        if (!enabled) return new SocialNewsRefreshStatus(null, null, "FEATURE_DISABLED", "IDLE", 0, 0,
                0, 0, 0, 0, Map.of(), false);
        return repository.status(clock.instant());
    }

    public boolean isEnabled() { return enabled; }
    public boolean canRefresh() { SocialNewsDiscoveryProvider provider = providers.getIfAvailable(); return enabled && provider != null && provider.isReady(); }
    public boolean isWorkerEnabled() { return enabled && workerEnabled && canRefresh(); }
    public String refreshCron() { return refreshCron; }
    public PublisherMonitor publisherMonitor() {
        SocialNewsDiscoveryProvider provider = providers.getIfAvailable();
        Set<String> configuredFeeds = provider instanceof SocialNewsRssDiscoveryProvider rss
                ? Set.copyOf(rss.configuredFeedUrls()) : Set.of();
        int rejectedConfigurationFeeds = provider instanceof SocialNewsRssDiscoveryProvider rss
                ? rss.unapprovedConfiguredFeedCount() : 0;
        int reuseNotConfirmedFeeds = provider instanceof SocialNewsRssDiscoveryProvider rss
                ? rss.reuseUnconfirmedFeedCount() : 0;
        List<PublisherOperationalStatus> publishers = SocialNewsPublisherRegistry.all().stream().map(publisher -> {
            int configured = (int) publisher.feedUrls().stream().filter(configuredFeeds::contains).count();
            return new PublisherOperationalStatus(publisher, configured,
                    publisher.enabled() && configured > 0);
        }).toList();
        return new PublisherMonitor(publishers, maximumNewArticles, maximumCandidates, maximumAgeDays,
                executionBudget.toSeconds(), refreshCron, SCHEDULE_ZONE.getId(), isWorkerEnabled(),
                rejectedConfigurationFeeds, reuseNotConfirmedFeeds);
    }
    public Instant nextScheduledExecution() {
        if (!isWorkerEnabled()) return null;
        ZonedDateTime now = ZonedDateTime.now(clock).withZoneSameInstant(SCHEDULE_ZONE);
        ZonedDateTime next = CronExpression.parse(refreshCron).next(now);
        return next == null ? null : next.toInstant();
    }
    public SocialNewsPublicPage publicPage(int requestedPage, int size, Instant requestedSnapshot) {
        Instant now = clock.instant();
        if (requestedPage < 0 || requestedPage > 1_000_000 || size < 1 || size > 10
                || (requestedSnapshot != null && requestedSnapshot.isAfter(now))) {
            throw new IllegalArgumentException("PAGINATION_INVALID");
        }
        Instant snapshot = requestedSnapshot == null ? now : requestedSnapshot;
        if (!enabled) return new SocialNewsPublicPage(List.of(), 0, size, 0, 0, false, false, snapshot);
        long total = repository.publicFeedCount(snapshot);
        int totalPages = total == 0 ? 0 : Math.toIntExact((total - 1) / size + 1);
        int page = totalPages == 0 ? 0 : Math.min(requestedPage, totalPages - 1);
        int offset = Math.multiplyExact(page, size);
        List<PublicSocialNewsItem> items = repository.publicFeedPage(snapshot, size, offset).stream()
                .map(PublicSocialNewsItem::from).toList();
        return new SocialNewsPublicPage(items, page, size, total, totalPages,
                page + 1 < totalPages, page > 0, snapshot);
    }
    public List<SocialNewsArticle> publicFeed() {
        if (!enabled) return List.of();
        return repository.publicRssFeed(clock.instant(), 10);
    }
    public List<SocialNewsArticle> adminArticles(String status, String query, int page, int size) {
        if (!enabled) throw new IllegalStateException("SOCIAL_NEWS_DISABLED");
        if (page < 0 || page > 1000 || size < 1 || size > 100) throw new IllegalArgumentException("PAGINATION_INVALID");
        return repository.adminArticles(status, query, size, page * size);
    }
    public long publishedArticleCount() { return repository.countPublishedArticles(); }
    public String changeArticleStatus(long id, boolean block, String reason) {
        if (!enabled) throw new IllegalStateException("SOCIAL_NEWS_DISABLED");
        if (id < 1) throw new IllegalArgumentException("ARTICLE_ID_INVALID");
        String clean = reason == null ? "" : reason.replaceAll("[\\p{Cc}&&[^\\n\\t]]", " ").trim();
        if (clean.isBlank() || clean.length() > 2000) throw new IllegalArgumentException("REASON_REQUIRED");
        String old = repository.changeStatus(id, block ? "BLOCKED" : "HIDDEN", clean);
        if (old == null) throw new IllegalArgumentException("ARTICLE_NOT_FOUND");
        return old;
    }
    public boolean restoreArticle(long id) {
        if (!enabled) throw new IllegalStateException("SOCIAL_NEWS_DISABLED");
        if (id < 1) throw new IllegalArgumentException("ARTICLE_ID_INVALID");
        return repository.restoreHiddenArticle(id);
    }
    public List<SocialNewsRefreshRun> recentRuns(int limit) {
        if (!enabled) throw new IllegalStateException("SOCIAL_NEWS_DISABLED");
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("PAGINATION_INVALID");
        return repository.recentRuns(limit);
    }
    public enum RefreshResult { DISABLED, UNAVAILABLE, ALREADY_RUNNING_OR_RATE_LIMITED, SUCCEEDED, FAILED }
    public record PublisherOperationalStatus(SocialNewsPublisherRegistry.Publisher publisher,
            int configuredFeedCount, boolean active) { }
    public record PublisherMonitor(List<PublisherOperationalStatus> publishers, int maxNewArticles,
            int maxCandidates, int maxAgeDays, long maxExecutionSeconds, String refreshCron,
            String timezone, boolean schedulerEnabled, int rejectedConfigurationFeeds,
            int reuseNotConfirmedFeeds) { }
}
