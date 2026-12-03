package com.portoajuda.aplicacao_osc.config;

import java.net.URI;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Properties;
import java.util.Arrays;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

/** Verifies the smoke target read-only before Spring creates scheduled jobs or starts Tomcat. */
public final class SmokeStartupPreflight implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    private static final Logger LOGGER = LoggerFactory.getLogger(SmokeStartupPreflight.class);

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        Environment environment = context.getEnvironment();
        if (Arrays.stream(environment.getActiveProfiles()).noneMatch("smoke"::equalsIgnoreCase)) return;
        SmokeProfileSafety.validate(environment);
        verifyDatabaseTarget(environment);
    }

    private static void verifyDatabaseTarget(Environment environment) {
        String url = environment.getProperty("spring.datasource.url", "");
        String username = environment.getProperty("spring.datasource.username", "");
        String password = environment.getProperty("spring.datasource.password", "");
        if (!url.startsWith("jdbc:postgresql://") || username.isBlank() || password.isBlank()) {
            throw new IllegalStateException("Smoke database preflight requires the existing PostgreSQL datasource configuration.");
        }

        final String host;
        try {
            host = URI.create(url.substring("jdbc:".length())).getHost();
        } catch (RuntimeException invalidUrl) {
            throw new IllegalStateException("Smoke database preflight rejected the configured datasource URL.");
        }
        if (host == null || !(host.toLowerCase(Locale.ROOT).endsWith(".supabase.co")
                || host.toLowerCase(Locale.ROOT).endsWith(".pooler.supabase.com"))) {
            throw new IllegalStateException("Smoke database preflight requires the configured Supabase development target.");
        }

        Properties properties = new Properties();
        properties.setProperty("user", username);
        properties.setProperty("password", password);
        try (Connection connection = DriverManager.getConnection(url, properties)) {
            connection.setReadOnly(true);
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET SESSION default_transaction_read_only=on");
            }
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET TRANSACTION READ ONLY");
            }
            try (Statement statement = connection.createStatement();
                    ResultSet result = statement.executeQuery("SELECT current_database(), current_user, "
                            + "current_setting('transaction_read_only'), "
                            + "current_setting('default_transaction_read_only'), "
                            + "(SELECT current_user=pg_get_userbyid(relowner) FROM pg_class WHERE oid='public.sessoes_usuario'::regclass), "
                            + "(SELECT current_user=pg_get_userbyid(relowner) FROM pg_class WHERE oid='public.admin_auth_controls'::regclass), "
                            + "has_table_privilege(current_user,'public.usuarios','SELECT')")) {
                if (!result.next()) throw new IllegalStateException("Smoke database preflight returned no identity row.");
                boolean databaseMatches = environment.getProperty("app.smoke.expected-database", "").equals(result.getString(1));
                boolean roleMatches = result.getBoolean(5) && result.getBoolean(6) && result.getBoolean(7);
                boolean transactionReadOnly = "on".equalsIgnoreCase(result.getString(3));
                boolean defaultReadOnly = "on".equalsIgnoreCase(result.getString(4));
                if (!databaseMatches || !roleMatches || !transactionReadOnly || !defaultReadOnly) {
                    throw new IllegalStateException("Smoke database preflight failed: databaseMatches=" + databaseMatches
                            + ", effectiveRoleHasExpectedAccess=" + roleMatches + ", transactionReadOnly=" + transactionReadOnly
                            + ", defaultTransactionReadOnly=" + defaultReadOnly + ".");
                }
                LOGGER.info("Smoke DB preflight passed: provider=Supabase, database={}, effectiveRoleHasExpectedAccess=true, readOnly=true.",
                        result.getString(1));
            }
            connection.rollback();
        } catch (IllegalStateException failure) {
            throw failure;
        } catch (Exception failure) {
            // Do not attach/log the JDBC exception: drivers may include host or credential details.
            throw new IllegalStateException("Smoke database preflight failed; connection details were omitted.");
        }
    }
}
