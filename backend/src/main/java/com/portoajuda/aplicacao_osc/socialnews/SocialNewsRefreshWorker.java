package com.portoajuda.aplicacao_osc.socialnews;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Opt-in two-times-daily worker; no startup refresh and cross-instance lease is in PostgreSQL. */
@Component
@ConditionalOnProperties(value = {
        @ConditionalOnProperty(prefix = "app.social-news", name = "enabled", havingValue = "true"),
        @ConditionalOnProperty(prefix = "app.social-news.worker", name = "enabled", havingValue = "true")
})
public class SocialNewsRefreshWorker {
    private final SocialNewsRefreshService refreshService;

    public SocialNewsRefreshWorker(SocialNewsRefreshService refreshService) {
        this.refreshService = refreshService;
    }

    @Scheduled(cron = "${app.social-news.refresh-cron:0 0 */12 * * *}", zone = "America/Sao_Paulo")
    public void refreshFeed() {
        refreshService.refresh(false);
    }
}
