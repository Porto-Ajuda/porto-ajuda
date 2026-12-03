package com.portoajuda.aplicacao_osc.socialnews;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
public class SocialNewsManualRefreshLauncher {
    private final ExecutorService executor;
    private final SocialNewsRefreshService refreshService;

    public SocialNewsManualRefreshLauncher(
            @Qualifier("socialNewsRefreshExecutor") ExecutorService executor,
            SocialNewsRefreshService refreshService) {
        this.executor = executor;
        this.refreshService = refreshService;
    }

    public boolean enqueue() {
        try {
            executor.execute(() -> refreshService.refresh(true));
            return true;
        } catch (RejectedExecutionException full) {
            return false;
        }
    }
}
