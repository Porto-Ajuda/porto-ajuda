package com.portoajuda.aplicacao_osc.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.portoajuda.aplicacao_osc.support.SupportVolunteerActionRetentionJob;
import com.portoajuda.aplicacao_osc.support.SupportVolunteerApplicationDraftRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class SmokeProfileSafetyConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(TestConfiguration.class)
            .withBean(SupportVolunteerApplicationDraftRepository.class,
                    () -> mock(SupportVolunteerApplicationDraftRepository.class));

    @Test
    void normalProfileKeepsTheActionRetentionJobEnabledByDefault() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getEnvironment().acceptsProfiles(org.springframework.core.env.Profiles.of("smoke")))
                    .isFalse();
            assertThat(context).hasSingleBean(SupportVolunteerActionRetentionJob.class);
            assertThat(context.getEnvironment().getProperty(
                    "app.support-assistant.action-retention-worker.enabled", Boolean.class)).isTrue();
        });
    }

    @Test
    void explicitSmokeProfileDisablesWritersAndKeepsValidationAndDatabaseReadOnly() {
        runner.withPropertyValues(
                "spring.profiles.active=smoke",
                "PORTO_AJUDA_SMOKE_CONFIRM_DEVELOPMENT_DATABASE=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getEnvironment().acceptsProfiles(org.springframework.core.env.Profiles.of("smoke")))
                            .isTrue();
                    assertThat(context).doesNotHaveBean(SupportVolunteerActionRetentionJob.class);
                    assertThat(context.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto"))
                            .isEqualTo("validate");
                    assertThat(context.getEnvironment().getProperty("app.frontend-url"))
                            .isEqualTo("https://www.portoajuda.com.br");
                    assertThat(context.getEnvironment().getProperty("spring.datasource.hikari.read-only", Boolean.class))
                            .isTrue();
                    assertThat(context.getEnvironment().getProperty("spring.datasource.hikari.connection-init-sql"))
                            .isEqualTo("SET default_transaction_read_only=on");
                    assertThat(context.getEnvironment().getProperty("app.admin-auth.delivery-worker.enabled", Boolean.class))
                            .isFalse();
                    assertThat(context.getEnvironment().getProperty("app.social-news.enabled", Boolean.class)).isFalse();
                    assertThat(context.getEnvironment().getProperty("app.ngo-verification.ai-analysis.enabled", Boolean.class))
                            .isFalse();
                });
    }

    @Test
    void environmentVariableOverrideThatReenablesAWriterFailsBeforeSingletonCreation() {
        runner.withPropertyValues(
                "spring.profiles.active=smoke",
                "PORTO_AJUDA_SMOKE_CONFIRM_DEVELOPMENT_DATABASE=true")
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("testSystemEnvironment", Map.of(
                                "APP_ADMIN_AUTH_DELIVERY_WORKER_ENABLED", "true"))))
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining(
                            "app.admin-auth.delivery-worker.enabled must be false");
                });
    }

    @Test
    void environmentVariableCannotReenableTheSophieRetentionJobInSmoke() {
        runner.withPropertyValues(
                "spring.profiles.active=smoke",
                "PORTO_AJUDA_SMOKE_CONFIRM_DEVELOPMENT_DATABASE=true")
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("testSystemEnvironment", Map.of(
                                "APP_SUPPORT_ASSISTANT_ACTION_RETENTION_WORKER_ENABLED", "true"))))
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining(
                            "app.support-assistant.action-retention-worker.enabled must be false");
                });
    }

    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @org.springframework.context.annotation.Import({
            SupportVolunteerActionRetentionJob.class,
            SmokeProfileSafetyConfiguration.class
    })
    static class TestConfiguration { }
}
