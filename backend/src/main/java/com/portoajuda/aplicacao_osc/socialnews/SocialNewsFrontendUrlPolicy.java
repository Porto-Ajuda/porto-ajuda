package com.portoajuda.aplicacao_osc.socialnews;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** Validates RSS channel links without changing the URL used by authentication or other features. */
final class SocialNewsFrontendUrlPolicy {
    static final String DEFAULT_PUBLIC_FRONTEND_URL = "https://www.portoajuda.com.br";

    private SocialNewsFrontendUrlPolicy() { }

    static String resolve(String configuredUrl, boolean socialNewsEnabled, Environment environment) {
        try {
            return validate(configuredUrl, environment);
        } catch (IllegalArgumentException invalidUrl) {
            if (socialNewsEnabled) throw invalidUrl;
            // RSS is inactive; keep its empty-feed route from blocking unrelated startup.
            return DEFAULT_PUBLIC_FRONTEND_URL;
        }
    }

    static String validate(String configuredUrl, Environment environment) {
        final URI uri;
        try {
            uri = new URI(configuredUrl).normalize();
        } catch (NullPointerException | URISyntaxException malformed) {
            throw invalidUrl();
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        if (!uri.isAbsolute() || uri.isOpaque() || host == null || host.isBlank()
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || uri.getPort() == 0 || uri.getPort() > 65535 || host.endsWith(".")) {
            throw invalidUrl();
        }

        String normalizedHost = host.toLowerCase(Locale.ROOT).replaceAll("^\\[|\\]$", "");
        if (normalizedHost.contains("localhost") && !normalizedHost.equals("localhost")) {
            throw invalidUrl();
        }

        boolean loopback = normalizedHost.equals("localhost")
                || normalizedHost.equals("127.0.0.1")
                || normalizedHost.equals("::1");
        if (scheme.equals("http")) {
            if (!isDevelopment(environment) || !loopback) throw invalidUrl();
        } else if (!scheme.equals("https")) {
            throw invalidUrl();
        }

        return uri.toString().replaceAll("/+$", "");
    }

    private static boolean isDevelopment(Environment environment) {
        String runtime = environment.getProperty("app.environment", "production").trim();
        boolean deploymentMarker = environment.acceptsProfiles(Profiles.of("prod", "production", "railway"))
                || hasText(environment.getProperty("RAILWAY_ENVIRONMENT"))
                || hasText(environment.getProperty("RAILWAY_ENVIRONMENT_NAME"))
                || "production".equalsIgnoreCase(environment.getProperty("VERCEL_ENV"))
                || "production".equalsIgnoreCase(environment.getProperty("NODE_ENV"));
        return !deploymentMarker && (runtime.equalsIgnoreCase("development") || runtime.equalsIgnoreCase("dev"));
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static IllegalArgumentException invalidUrl() {
        return new IllegalArgumentException("URL pública do frontend inválida para RSS.");
    }
}
