package com.portoajuda.aplicacao_osc.socialnews;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SafeNewsArticleFetcher implements AutoCloseable {
    private final SocialNewsSourcePolicy policy;
    private final ArticlePageMetadataParser parser;
    private final CloseableHttpClient client;
    private final int maximumBytes;
    @Autowired
    public SafeNewsArticleFetcher(SocialNewsSourcePolicy policy, ArticlePageMetadataParser parser,
            @Value("${app.social-news.article-connect-timeout:3s}") Duration connect,
            @Value("${app.social-news.article-read-timeout:4s}") Duration read,
            @Value("${app.social-news.max-article-bytes:1048576}") int maximumBytes) {
        this(policy, parser, createClient(policy, connect, read), maximumBytes);
    }
    SafeNewsArticleFetcher(SocialNewsSourcePolicy policy, ArticlePageMetadataParser parser,
            CloseableHttpClient client, int maximumBytes) {
        if (maximumBytes < 16_384 || maximumBytes > 2_000_000) throw new IllegalArgumentException("SOURCE_SIZE_LIMIT_INVALID");
        this.policy = policy; this.parser = parser; this.client = client; this.maximumBytes = maximumBytes;
    }
    public ArticlePageMetadata fetch(String rawUrl) {
        var uri = policy.canonicalize(rawUrl);
        HttpGet request = new HttpGet(uri);
        request.setHeader("Accept", "text/html,application/xhtml+xml;q=0.9");
        request.setHeader("Accept-Encoding", "identity");
        request.setHeader("User-Agent", "PortoAjudaSocialNews/1.0");
        try (var response = client.execute(request)) {
            int status = response.getCode();
            if (status >= 300 && status < 400) throw new SourceFetchFailure("UNSAFE_REDIRECT");
            if (status != 200) throw new SourceFetchFailure("SOURCE_HTTP_STATUS");
            HttpEntity entity = response.getEntity();
            if (entity == null) throw new SourceFetchFailure("SOURCE_EMPTY");
            String contentType = response.getFirstHeader("Content-Type") == null ? "" : response.getFirstHeader("Content-Type").getValue().toLowerCase(java.util.Locale.ROOT);
            if (!contentType.startsWith("text/html") && !contentType.startsWith("application/xhtml+xml")) throw new SourceFetchFailure("SOURCE_CONTENT_TYPE");
            if (entity.getContentLength() > maximumBytes) throw new SourceFetchFailure("SOURCE_TOO_LARGE");
            byte[] bytes;
            try (InputStream stream = entity.getContent()) { bytes = stream.readNBytes(maximumBytes + 1); }
            if (bytes.length == 0 || bytes.length > maximumBytes) throw new SourceFetchFailure("SOURCE_TOO_LARGE");
            return parser.parse(new String(bytes, StandardCharsets.UTF_8), uri.toString());
        } catch (SourceFetchFailure failure) { throw failure; }
        catch (IOException | RuntimeException failure) { throw new SourceFetchFailure("SOURCE_FETCH_FAILED"); }
    }
    /** Read-only image probe; uses this fetcher's DNS pinning, no-redirect client, timeouts and byte limit. */
    public ImageProbeResult probeImage(String rawArticleUrl, SocialNewsImageCandidate candidate) {
        final java.net.URI article;
        final java.net.URI image;
        try {
            article = policy.canonicalize(rawArticleUrl);
            image = policy.canonicalizeArticleImageUrl(article.getHost(), candidate);
        } catch (IllegalArgumentException invalid) {
            return new ImageProbeResult(false, null, 0, "IMAGE_URL_REJECTED");
        }
        HttpGet request = new HttpGet(image);
        request.setHeader("Accept", "image/jpeg,image/png,image/webp,image/avif;q=0.9");
        request.setHeader("Accept-Encoding", "identity");
        request.setHeader("User-Agent", "PortoAjudaSocialNews/1.0");
        try (var response = client.execute(request)) {
            int status = response.getCode();
            if (status >= 300 && status < 400) return new ImageProbeResult(false, null, 0, "UNSAFE_IMAGE_REDIRECT");
            if (status != 200) return new ImageProbeResult(false, null, 0, "IMAGE_HTTP_" + status);
            HttpEntity entity = response.getEntity();
            if (entity == null) return new ImageProbeResult(false, null, 0, "IMAGE_EMPTY");
            String contentType = response.getFirstHeader("Content-Type") == null ? ""
                    : response.getFirstHeader("Content-Type").getValue().split(";", 2)[0].trim().toLowerCase(java.util.Locale.ROOT);
            if (!java.util.Set.of("image/jpeg", "image/png", "image/webp", "image/avif").contains(contentType)) {
                return new ImageProbeResult(false, contentType.isBlank() ? null : contentType, 0, "IMAGE_CONTENT_TYPE");
            }
            if (entity.getContentLength() > maximumBytes) return new ImageProbeResult(false, contentType, 0, "IMAGE_TOO_LARGE");
            byte[] bytes;
            try (InputStream stream = entity.getContent()) { bytes = stream.readNBytes(maximumBytes + 1); }
            if (bytes.length == 0) return new ImageProbeResult(false, contentType, 0, "IMAGE_EMPTY");
            if (bytes.length > maximumBytes) return new ImageProbeResult(false, contentType, 0, "IMAGE_TOO_LARGE");
            return new ImageProbeResult(true, contentType, bytes.length, null);
        } catch (IOException | RuntimeException failure) {
            return new ImageProbeResult(false, null, 0, "IMAGE_FETCH_FAILED");
        }
    }
    private static CloseableHttpClient createClient(SocialNewsSourcePolicy policy, Duration connect, Duration read) {
        if (!valid(connect) || !valid(read)) throw new IllegalArgumentException("SOURCE_TIMEOUT_INVALID");
        var dns = new BoundedPublicDnsResolver(policy, true);
        PoolingHttpClientConnectionManager manager = PoolingHttpClientConnectionManagerBuilder.create().setDnsResolver(dns).setMaxConnTotal(2).setMaxConnPerRoute(1).build();
        RequestConfig config = RequestConfig.custom().setConnectionRequestTimeout(Timeout.of(connect)).setConnectTimeout(Timeout.of(connect))
                .setResponseTimeout(Timeout.of(read)).setRedirectsEnabled(false).setContentCompressionEnabled(false).build();
        return HttpClients.custom().setConnectionManager(manager).setDefaultRequestConfig(config).disableRedirectHandling()
                .disableAutomaticRetries().disableCookieManagement().disableAuthCaching().build();
    }
    private static boolean valid(Duration d) { return d != null && !d.isNegative() && !d.isZero() && d.compareTo(Duration.ofSeconds(10)) <= 0; }
    @Override public void close() throws IOException { client.close(); }
    public static final class SourceFetchFailure extends RuntimeException {
        private final String code;
        public SourceFetchFailure(String code) { super(code); this.code = code; }
        public String code() { return code; }
    }
    public record ImageProbeResult(boolean available, String contentType, long byteCount, String reasonCode) {}
}
