package com.portoajuda.aplicacao_osc.socialnews;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;

import com.portoajuda.aplicacao_osc.admin.AdminAuthorizationService;
import com.portoajuda.aplicacao_osc.admin.AdminOperationAuditService;
import com.portoajuda.aplicacao_osc.controller.AdminSocialNewsController;
import com.portoajuda.aplicacao_osc.config.ClockConfiguration;
import com.portoajuda.aplicacao_osc.config.SocialNewsRefreshExecutorConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import tools.jackson.databind.json.JsonMapper;

class SocialNewsApplicationContextTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
            .withUserConfiguration(ProductionSocialNewsConfiguration.class)
            .withBean("conversionService", org.springframework.core.convert.ConversionService.class,
                    ApplicationConversionService::getSharedInstance)
            .withBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class))
            .withBean(AdminAuthorizationService.class, () -> mock(AdminAuthorizationService.class))
            .withBean(AdminOperationAuditService.class, () -> mock(AdminOperationAuditService.class));

    @Test
    void productionComponentsStartWhenSocialNewsIsDisabledWithoutDatabaseOrNetworkCalls() {
        verifyProductionWiring("false");
    }

    @Test
    void productionComponentsStartWhenSocialNewsIsEnabledButWorkerRemainsDisabled() {
        verifyProductionWiring("true");
    }

    @Test
    void automaticWorkerIsRegisteredOnlyForTheExplicitlyEnabledConfiguration() {
        contextRunner.withPropertyValues(
                "app.social-news.enabled=true",
                "app.social-news.worker.enabled=true",
                "app.social-news.refresh-cron=0 0 6,18 * * *")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(SocialNewsRefreshWorker.class);
                    JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
                    clearInvocations(jdbc);
                    verifyNoInteractions(jdbc);
                });
    }

    @Test
    void normalDevelopmentContextStartsWithLocalHttpFrontendUrl() {
        contextRunner.withPropertyValues(
                "app.environment=development",
                "app.frontend-url=http://localhost:8080",
                "app.social-news.enabled=false",
                "app.social-news.worker.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    String rss = context.getBean(SocialNewsRssWriter.class).write(List.of(), Instant.parse("2026-11-29T12:00:00Z"));
                    assertThat(rss).contains("http://localhost:8080/iniciativas");
                    clearInvocations(context.getBean(JdbcTemplate.class));
                    verifyNoInteractions(context.getBean(JdbcTemplate.class));
                });
    }

    @Test
    void smokeContextAcceptsTheConfiguredHttpsFrontendUrl() {
        contextRunner.withInitializer(context -> context.getEnvironment().setActiveProfiles("smoke"))
                .withPropertyValues(
                        "app.environment=production",
                        "app.frontend-url=https://www.portoajuda.com.br",
                        "app.social-news.enabled=false",
                        "app.social-news.worker.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    String rss = context.getBean(SocialNewsRssWriter.class).write(List.of(), Instant.parse("2026-11-29T12:00:00Z"));
                    assertThat(rss).contains("https://www.portoajuda.com.br/iniciativas");
                });
    }

    @Test
    void publisherMonitoringEndpointResolvesTheApprovedFeedRegistryWithoutDatabaseCalls() {
        String cameraFeed = "https://www.camara.leg.br/noticias/rss/dinamico/SAUDE";
        contextRunner.withPropertyValues(
                "app.social-news.enabled=true",
                "app.social-news.worker.enabled=false",
                "app.social-news.feed-urls=" + cameraFeed,
                "app.social-news.max-feed-sources=1",
                "app.social-news.max-new-articles=25",
                "app.social-news.max-candidates=150",
                "app.social-news.max-execution-seconds=240")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var monitor = context.getBean(AdminSocialNewsController.class).publishers();
                    assertThat(monitor.publishers()).anySatisfy(status -> {
                        assertThat(status.publisher().id()).isEqualTo("agencia-camara");
                        assertThat(status.configuredFeedCount()).isEqualTo(1);
                        assertThat(status.active()).isTrue();
                    });
                    assertThat(monitor.maxNewArticles()).isEqualTo(25);
                    assertThat(monitor.maxCandidates()).isEqualTo(150);
                    assertThat(monitor.maxExecutionSeconds()).isEqualTo(240);
                    JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
                    clearInvocations(jdbc);
                    verifyNoInteractions(jdbc);
                });
    }

    private void verifyProductionWiring(String enabled) {
        contextRunner.withPropertyValues(
                "app.social-news.enabled=" + enabled,
                "app.social-news.worker.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(JsonMapper.class);
                    assertThat(context).hasSingleBean(SocialNewsRepository.class);
                    assertThat(context).hasSingleBean(ArticlePageMetadataParser.class);
                    assertThat(context).hasSingleBean(SafeNewsArticleFetcher.class);
                    assertThat(context).hasSingleBean(SafeSocialNewsFeedFetcher.class);
                    assertThat(context).hasSingleBean(SocialNewsSourcePolicy.class);
                    assertThat(context).hasSingleBean(SocialNewsArticleValidator.class);
                    assertThat(context).hasSingleBean(DeterministicSocialNewsClassifier.class);
                    assertThat(context).hasSingleBean(SocialNewsRssParser.class);
                    assertThat(context).hasSingleBean(SocialNewsRssDiscoveryProvider.class);
                    assertThat(context).hasSingleBean(SocialNewsRefreshService.class);
                    assertThat(context).hasSingleBean(SocialNewsManualRefreshLauncher.class);
                    assertThat(context).hasSingleBean(SocialNewsRssWriter.class);
                    assertThat(context).hasSingleBean(AdminSocialNewsController.class);
                    assertThat(context).hasSingleBean(com.portoajuda.aplicacao_osc.controller.SocialNewsController.class);
                    assertThat(context.getBeansOfType(SocialNewsDiscoveryProvider.class)).hasSize(1);
                    assertThat(context).doesNotHaveBean(SocialNewsRefreshWorker.class);
                    assertThat(context.getBean(SocialNewsRefreshService.class).isEnabled())
                            .isEqualTo(Boolean.parseBoolean(enabled));
                    assertThat(org.mockito.Mockito.mockingDetails(context.getBean(SafeNewsArticleFetcher.class)).isMock())
                            .isFalse();
                    assertThat(org.mockito.Mockito.mockingDetails(context.getBean(SafeSocialNewsFeedFetcher.class)).isMock())
                            .isFalse();
                    JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
                    clearInvocations(jdbc); // Ignore the lifecycle callback Spring invokes on the mock.
                    verifyNoInteractions(jdbc);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @ComponentScan(basePackageClasses = SocialNewsRepository.class)
    @Import({
            ClockConfiguration.class,
            SocialNewsRefreshExecutorConfiguration.class,
            AdminSocialNewsController.class,
            com.portoajuda.aplicacao_osc.controller.SocialNewsController.class
    })
    @EnableScheduling
    static class ProductionSocialNewsConfiguration {
    }
}
