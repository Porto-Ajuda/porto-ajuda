package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

class SocialNewsRefreshWorkerTest {

    @Test
    void scheduledCallbackUsesTheExistingAutomaticRefreshPath() throws Exception {
        SocialNewsRefreshService refreshService = mock(SocialNewsRefreshService.class);
        SocialNewsRefreshWorker worker = new SocialNewsRefreshWorker(refreshService);

        worker.refreshFeed();

        verify(refreshService).refresh(false);
        Scheduled schedule = SocialNewsRefreshWorker.class.getMethod("refreshFeed").getAnnotation(Scheduled.class);
        assertEquals("${app.social-news.refresh-cron:0 0 */12 * * *}", schedule.cron());
        assertEquals("America/Sao_Paulo", schedule.zone());
    }
}
