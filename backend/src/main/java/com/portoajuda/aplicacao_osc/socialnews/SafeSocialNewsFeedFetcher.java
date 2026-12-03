package com.portoajuda.aplicacao_osc.socialnews;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.List;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Reads configured RSS/Atom endpoints only; DNS is pinned, redirects and retries are disabled. */
@Component
public class SafeSocialNewsFeedFetcher implements AutoCloseable {
    private final SocialNewsSourcePolicy policy;
    private final CloseableHttpClient client;
    private final int maximumBytes;

    @Autowired
    public SafeSocialNewsFeedFetcher(SocialNewsSourcePolicy policy,
            @Value("${app.social-news.article-connect-timeout:3s}") Duration connectTimeout,
            @Value("${app.social-news.article-read-timeout:4s}") Duration readTimeout,
            @Value("${app.social-news.max-article-bytes:1048576}") int maximumBytes) {
        this(policy, buildClient(policy, connectTimeout, readTimeout), maximumBytes);
    }

    SafeSocialNewsFeedFetcher(SocialNewsSourcePolicy policy, CloseableHttpClient client, int maximumBytes) {
        if (maximumBytes < 16_384 || maximumBytes > 2_000_000) throw new IllegalArgumentException("Limite de feed inválido.");
        this.policy = policy;
        this.client = client;
        this.maximumBytes = maximumBytes;
    }

    public FetchedFeed fetch(String rawFeedUrl) {
        var uri = policy.canonicalize(rawFeedUrl);
        HttpGet request = new HttpGet(uri);
        request.setHeader("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9");
        request.setHeader("Accept-Encoding", "identity");
        request.setHeader("User-Agent", "PortoAjudaSocialNews/1.0");
        request.setHeader("Connection", "close");
        try (var response = client.execute(request)) {
            if (response.getCode() >= 300 && response.getCode() < 400) throw new FeedFetchFailure("FEED_REDIRECT_REJECTED");
            if (response.getCode() != 200) throw new FeedFetchFailure("FEED_HTTP_STATUS");
            HttpEntity entity = response.getEntity();
            if (entity == null) throw new FeedFetchFailure("FEED_EMPTY");
            String contentType = response.getFirstHeader("Content-Type") == null ? ""
                    : response.getFirstHeader("Content-Type").getValue().toLowerCase(java.util.Locale.ROOT);
            if (!(contentType.contains("xml") || contentType.contains("rss") || contentType.contains("atom"))) {
                throw new FeedFetchFailure("FEED_CONTENT_TYPE");
            }
            if (entity.getContentLength() > maximumBytes) throw new FeedFetchFailure("FEED_TOO_LARGE");
            byte[] body;
            try (InputStream input = entity.getContent()) { body = input.readNBytes(maximumBytes + 1); }
            if (body.length == 0 || body.length > maximumBytes) throw new FeedFetchFailure("FEED_TOO_LARGE");
            return new FetchedFeed(uri.toString(), contentType, body);
        } catch (FeedFetchFailure failure) {
            throw failure;
        } catch (IOException | RuntimeException failure) {
            throw new FeedFetchFailure("FEED_FETCH_FAILED");
        }
    }

    private static CloseableHttpClient buildClient(SocialNewsSourcePolicy policy,
            Duration connectTimeout, Duration readTimeout) {
        if (!validTimeout(connectTimeout) || !validTimeout(readTimeout)) throw new IllegalArgumentException("Timeout de feed inválido.");
        var resolver = new BoundedPublicDnsResolver(policy, false);
        PoolingHttpClientConnectionManager manager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(resolver).setMaxConnTotal(3).setMaxConnPerRoute(1).build();
        RequestConfig config = RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.of(connectTimeout))
                .setConnectTimeout(Timeout.of(connectTimeout))
                .setResponseTimeout(Timeout.of(readTimeout))
                .setRedirectsEnabled(false).setContentCompressionEnabled(false).build();
        return HttpClients.custom().setConnectionManager(manager).setDefaultRequestConfig(config)
                .disableRedirectHandling().disableAutomaticRetries().disableCookieManagement()
                .disableAuthCaching().disableDefaultUserAgent().build();
    }

    private static boolean validTimeout(Duration timeout) {
        return timeout != null && !timeout.isNegative() && !timeout.isZero()
                && timeout.compareTo(Duration.ofSeconds(10)) <= 0;
    }

    @Override public void close() throws IOException { client.close(); }

    public record FetchedFeed(String canonicalUrl, String contentType, byte[] content) {
        public FetchedFeed { content = content.clone(); }
        @Override public byte[] content() { return content.clone(); }
    }

    public static final class FeedFetchFailure extends RuntimeException {
        private final String code;
        public FeedFetchFailure(String code) { super(code); this.code = code; }
        public String code() { return code; }
    }
}
