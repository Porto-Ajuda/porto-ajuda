package com.portoajuda.aplicacao_osc.config;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.net.URI;
import org.springframework.core.env.Environment;

/** Fail-closed checks for the explicitly selected local smoke profile. */
public final class SmokeProfileSafety {
    private static final List<String> MUST_BE_FALSE = List.of(
            "app.initialization.seed-roles",
            "app.admin-auth.delivery-worker.enabled",
            "app.support-assistant.enabled",
            "app.support-assistant.retention-worker.enabled",
            "app.support-assistant.action-retention-worker.enabled",
            "app.support-assistant.ai.enabled",
            "app.ngo-verification.enabled",
            "app.ngo-verification.ai-analysis.enabled",
            "app.ngo-verification.ai-analysis.worker-enabled",
            "app.ngo-verification.ai-analysis.evaluation-worker-enabled",
            "app.ngo-verification.auto-approval.enabled",
            "managed-images.inventory.enabled",
            "managed-images.inventory.apply",
            "app.social-news.enabled",
            "app.social-news.worker.enabled");

    private SmokeProfileSafety() { }

    public static void validate(Environment environment) {
        boolean active = Arrays.stream(environment.getActiveProfiles()).anyMatch("smoke"::equalsIgnoreCase);
        if (!active) throw new IllegalStateException("Smoke safety checks require the explicit smoke profile.");
        boolean productionAlsoActive = Arrays.stream(environment.getActiveProfiles())
                .map(profile -> profile.toLowerCase(Locale.ROOT))
                .anyMatch(profile -> profile.equals("prod") || profile.equals("production") || profile.equals("railway"));
        if (productionAlsoActive) throw new IllegalStateException("The smoke profile cannot run with a production profile.");

        for (String property : MUST_BE_FALSE) {
            if (environment.getProperty(property, Boolean.class, false)) {
                throw new IllegalStateException("Unsafe smoke configuration: " + property + " must be false.");
            }
        }
        requireDisabledCron(environment, "app.maintenance.cleanup-cron");
        requireDisabledCron(environment, "app.admin-auth.controls-cleanup-cron");

        if (!environment.getProperty("spring.datasource.hikari.read-only", Boolean.class, false)) {
            throw new IllegalStateException("Smoke mode requires a read-only Hikari datasource.");
        }
        String initSql = environment.getProperty("spring.datasource.hikari.connection-init-sql", "")
                .replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
        if (!initSql.equals("set default_transaction_read_only=on")) {
            throw new IllegalStateException("Smoke mode requires a PostgreSQL read-only connection initialization statement.");
        }
        if (!"validate".equalsIgnoreCase(environment.getProperty("spring.jpa.hibernate.ddl-auto", ""))) {
            throw new IllegalStateException("Smoke mode requires Hibernate ddl-auto=validate.");
        }
        if (!"8080".equals(environment.getProperty("server.port", ""))) {
            throw new IllegalStateException("Smoke mode requires server.port=8080.");
        }
        try {
            URI frontend = URI.create(environment.getProperty("app.frontend-url", ""));
            if (!"https".equalsIgnoreCase(frontend.getScheme()) || frontend.getHost() == null) {
                throw new IllegalStateException("Smoke mode requires a valid HTTPS public frontend URL.");
            }
        } catch (IllegalArgumentException invalidFrontend) {
            throw new IllegalStateException("Smoke mode requires a valid HTTPS public frontend URL.");
        }
        if (!"postgres".equals(environment.getProperty("app.smoke.expected-database", ""))) {
            throw new IllegalStateException("Smoke mode is restricted to the expected PostgreSQL database.");
        }
        if (!"true".equalsIgnoreCase(environment.getProperty("PORTO_AJUDA_SMOKE_CONFIRM_DEVELOPMENT_DATABASE", "false"))) {
            throw new IllegalStateException("Confirm locally that DB_URL targets the development Supabase project before smoke startup.");
        }
    }

    private static void requireDisabledCron(Environment environment, String property) {
        if (!"-".equals(environment.getProperty(property, ""))) {
            throw new IllegalStateException("Unsafe smoke configuration: " + property + " must be '-'.");
        }
    }
}
