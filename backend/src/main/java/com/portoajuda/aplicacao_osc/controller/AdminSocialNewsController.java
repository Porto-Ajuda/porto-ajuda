package com.portoajuda.aplicacao_osc.controller;

import com.portoajuda.aplicacao_osc.admin.AdminAuthorizationService;
import com.portoajuda.aplicacao_osc.admin.AdminOperationAuditService;
import com.portoajuda.aplicacao_osc.admin.AdminPermission;
import com.portoajuda.aplicacao_osc.dto.request.AdminSocialNewsReasonRequest;
import com.portoajuda.aplicacao_osc.dto.request.AdminSocialNewsReferenceRequest;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsArticle;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsEditorialReferenceService;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsManualRefreshLauncher;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsRefreshService;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsRefreshStatus;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsRefreshRun;
import java.time.Instant;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/admin/social-news")
public class AdminSocialNewsController {
    private final SocialNewsRefreshService news;
    private final SocialNewsManualRefreshLauncher launcher;
    private final AdminAuthorizationService authorization;
    private final AdminOperationAuditService audit;
    private final SocialNewsEditorialReferenceService references;

    public AdminSocialNewsController(SocialNewsRefreshService news, SocialNewsManualRefreshLauncher launcher,
            AdminAuthorizationService authorization, AdminOperationAuditService audit,
            SocialNewsEditorialReferenceService references) {
        this.news = news;
        this.launcher = launcher;
        this.authorization = authorization;
        this.audit = audit;
        this.references = references;
    }

    @GetMapping("/status")
    @PreAuthorize("@adminAuthorization.hasPermission(authentication, T(com.portoajuda.aplicacao_osc.admin.AdminPermission).SOCIAL_NEWS_READ)")
    public AdminStatus status() {
        requireEnabled();
        int configuredFeeds = news.publisherMonitor().publishers().stream()
                .mapToInt(SocialNewsRefreshService.PublisherOperationalStatus::configuredFeedCount).sum();
        return new AdminStatus(news.status(), news.nextScheduledExecution(), news.isWorkerEnabled(),
                news.canRefresh(), news.publishedArticleCount(), configuredFeeds);
    }

    @GetMapping("/publishers")
    @PreAuthorize("@adminAuthorization.hasPermission(authentication, T(com.portoajuda.aplicacao_osc.admin.AdminPermission).SOCIAL_NEWS_READ)")
    public SocialNewsRefreshService.PublisherMonitor publishers() {
        requireEnabled();
        return news.publisherMonitor();
    }

    @GetMapping("/runs")
    @PreAuthorize("@adminAuthorization.hasPermission(authentication, T(com.portoajuda.aplicacao_osc.admin.AdminPermission).SOCIAL_NEWS_READ)")
    public List<SocialNewsRefreshRun> runs(@RequestParam(defaultValue = "20") int limit) {
        requireEnabled();
        if (limit < 1 || limit > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Limite inválido.");
        return news.recentRuns(limit);
    }

    @GetMapping("/articles")
    @PreAuthorize("@adminAuthorization.hasPermission(authentication, T(com.portoajuda.aplicacao_osc.admin.AdminPermission).SOCIAL_NEWS_READ)")
    public AdminNewsPage articles(@RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        requireEnabled();
        if (status != null && !List.of("PUBLISHED", "HIDDEN", "BLOCKED").contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Filtro inválido.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginação inválida.");
        }
        if (q != null && q.length() > 120) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Busca invalida.");
        List<SocialNewsArticle> result = news.adminArticles(status, q, page, size + 1);
        boolean hasNext = result.size() > size;
        List<SocialNewsArticle> items = hasNext ? result.subList(0, size) : result;
        return new AdminNewsPage(items, page, size, hasNext);
    }

    @GetMapping("/reference-sources")
    @PreAuthorize("@adminAuthorization.hasPermission(authentication, T(com.portoajuda.aplicacao_osc.admin.AdminPermission).SOCIAL_NEWS_READ)")
    public List<com.portoajuda.aplicacao_osc.socialnews.SocialNewsSourcePolicy.ReferenceSource> referenceSources() {
        requireEnabled();
        return references.approvedSources();
    }

    @PostMapping("/references")
    @PreAuthorize("@adminAuthorization.hasPermission(authentication, T(com.portoajuda.aplicacao_osc.admin.AdminPermission).SOCIAL_NEWS_CURATE)")
    public ResponseEntity<Void> createReference(
            @Valid @RequestBody AdminSocialNewsReferenceRequest request) {
        requireEnabled();
        var actor = authorization.requirePermission(AdminPermission.SOCIAL_NEWS_CURATE);
        try {
            references.create(request, actor);
            return ResponseEntity.status(HttpStatus.CREATED).build();
        } catch (SocialNewsEditorialReferenceService.ReferenceRejected rejected) {
            HttpStatus status = rejected.code().startsWith("DUPLICATE") ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
            throw new ResponseStatusException(status, rejected.code());
        }
    }

    @PostMapping("/refresh")
    @PreAuthorize("@adminAuthorization.hasPermission(authentication, T(com.portoajuda.aplicacao_osc.admin.AdminPermission).SOCIAL_NEWS_REFRESH)")
    public ResponseEntity<RefreshAccepted> refresh(@Valid @RequestBody AdminSocialNewsReasonRequest request) {
        requireEnabled();
        if (!news.canRefresh()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Fonte autorizada indisponível ou reutilização não confirmada. Nenhuma coleta foi iniciada.");
        var actor = authorization.requirePermission(AdminPermission.SOCIAL_NEWS_REFRESH);
        String reason = authorization.requireReason(request.reason());
        if (!launcher.enqueue()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Já existe uma atualização manual na fila. Consulte o estado da coleta.");
        audit.record(actor, AdminPermission.SOCIAL_NEWS_REFRESH, "SOCIAL_NEWS_REFRESH_REQUESTED",
                "SOCIAL_NEWS", "feed", reason, "IDLE_OR_LAST_RUN", "QUEUED");
        return ResponseEntity.accepted().body(new RefreshAccepted("QUEUED"));
    }

    @PatchMapping("/articles/{id}/hide")
    @PreAuthorize("@adminAuthorization.hasPermission(authentication, T(com.portoajuda.aplicacao_osc.admin.AdminPermission).SOCIAL_NEWS_MODERATE)")
    public ArticleModerationResult hide(@PathVariable long id,
            @Valid @RequestBody AdminSocialNewsReasonRequest request) {
        return changeStatus(id, request, false);
    }

    @PatchMapping("/articles/{id}/block")
    @PreAuthorize("@adminAuthorization.hasPermission(authentication, T(com.portoajuda.aplicacao_osc.admin.AdminPermission).SOCIAL_NEWS_MODERATE)")
    public ArticleModerationResult block(@PathVariable long id,
            @Valid @RequestBody AdminSocialNewsReasonRequest request) {
        return changeStatus(id, request, true);
    }

    @PatchMapping("/articles/{id}/restore")
    @PreAuthorize("@adminAuthorization.hasPermission(authentication, T(com.portoajuda.aplicacao_osc.admin.AdminPermission).SOCIAL_NEWS_MODERATE)")
    public ArticleModerationResult restore(@PathVariable long id,
            @Valid @RequestBody AdminSocialNewsReasonRequest request) {
        requireEnabled();
        var actor = authorization.requirePermission(AdminPermission.SOCIAL_NEWS_MODERATE);
        String reason = authorization.requireReason(request.reason());
        if (id < 1 || !news.restoreArticle(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Somente artigos ocultados podem ser restaurados.");
        }
        audit.record(actor, AdminPermission.SOCIAL_NEWS_MODERATE, "SOCIAL_NEWS_RESTORED",
                "SOCIAL_NEWS_ARTICLE", Long.toString(id), reason, "HIDDEN", "PUBLISHED");
        return new ArticleModerationResult(id, "HIDDEN", "PUBLISHED");
    }

    private ArticleModerationResult changeStatus(long id, AdminSocialNewsReasonRequest request, boolean block) {
        requireEnabled();
        var actor = authorization.requirePermission(AdminPermission.SOCIAL_NEWS_MODERATE);
        String reason = authorization.requireReason(request.reason());
        String nextStatus = block ? "BLOCKED" : "HIDDEN";
        final String previous;
        try {
            previous = news.changeArticleStatus(id, block, reason);
        } catch (IllegalArgumentException invalid) {
            if ("ARTICLE_NOT_FOUND".equals(invalid.getMessage())) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notícia não encontrada.");
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Justificativa ou artigo inválido.");
        }
        audit.record(actor, AdminPermission.SOCIAL_NEWS_MODERATE,
                block ? "SOCIAL_NEWS_BLOCKED" : "SOCIAL_NEWS_HIDDEN",
                "SOCIAL_NEWS_ARTICLE", Long.toString(id), reason, previous, nextStatus);
        return new ArticleModerationResult(id, previous, nextStatus);
    }

    private void requireEnabled() {
        if (!news.isEnabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Curadoria de notícias indisponível nesta instância.");
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<SafeError> databaseUnavailable(DataAccessException ignored) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new SafeError("NOTICIAS_INDISPONIVEIS", "O armazenamento de notícias está indisponível."));
    }

    public record AdminNewsPage(List<SocialNewsArticle> items, int page, int size, boolean hasNext) {}
    public record AdminStatus(SocialNewsRefreshStatus refresh, Instant nextScheduledExecution,
            boolean schedulerEnabled, boolean sourceReady, long publishedArticles, int configuredFeeds) {}
    public record RefreshAccepted(String status) {}
    public record ArticleModerationResult(long id, String previousStatus, String status) {}
    public record SafeError(String code, String message) {}
}
