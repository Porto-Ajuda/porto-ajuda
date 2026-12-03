package com.portoajuda.aplicacao_osc.socialnews;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.apache.hc.client5.http.DnsResolver;

/** DNS is still checked against the source allowlist and public-address policy, with a bounded wait. */
final class BoundedPublicDnsResolver implements DnsResolver {
    private static final long TIMEOUT_MILLIS = Duration.ofSeconds(2).toMillis();
    private static final ThreadPoolExecutor LOOKUPS = new ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(8), task -> {
                Thread thread = new Thread(task, "social-news-dns"); thread.setDaemon(true); return thread;
            }, new ThreadPoolExecutor.AbortPolicy());

    private final SocialNewsSourcePolicy policy;
    private final boolean allowImageHost;

    BoundedPublicDnsResolver(SocialNewsSourcePolicy policy, boolean allowImageHost) {
        this.policy = policy;
        this.allowImageHost = allowImageHost;
    }

    @Override public InetAddress[] resolve(String host) throws UnknownHostException {
        Future<List<InetAddress>> lookup;
        try {
            lookup = LOOKUPS.submit(() -> allowImageHost
                    ? policy.resolvePublicImageAddresses(host, InetAddress::getAllByName)
                    : policy.resolvePublicAddresses(host, InetAddress::getAllByName));
        } catch (RejectedExecutionException saturated) {
            throw unknown("DNS lookup capacity is full", saturated);
        }
        try { return lookup.get(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS).toArray(InetAddress[]::new); }
        catch (java.util.concurrent.TimeoutException timeout) {
            lookup.cancel(true); throw unknown("DNS lookup timed out", timeout);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt(); lookup.cancel(true); throw unknown("DNS lookup interrupted", interrupted);
        } catch (java.util.concurrent.ExecutionException failed) {
            Throwable cause = failed.getCause();
            if (cause instanceof UnknownHostException unknown) throw unknown;
            throw unknown("DNS lookup failed", cause);
        }
    }

    @Override public String resolveCanonicalHostname(String host) throws UnknownHostException {
        resolve(host);
        return host;
    }

    private static UnknownHostException unknown(String message, Throwable cause) {
        UnknownHostException failure = new UnknownHostException(message);
        if (cause != null) failure.initCause(cause);
        return failure;
    }
}
