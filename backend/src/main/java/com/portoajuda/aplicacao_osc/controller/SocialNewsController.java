package com.portoajuda.aplicacao_osc.controller;

import com.portoajuda.aplicacao_osc.socialnews.SocialNewsArticle;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsRefreshService;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsRssWriter;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsPublicPage;
import java.time.Clock;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/noticias-sociais")
public class SocialNewsController {
    private final SocialNewsRefreshService news;
    private final SocialNewsRssWriter rss;
    private final Clock clock;

    public SocialNewsController(SocialNewsRefreshService news, SocialNewsRssWriter rss, Clock clock) {
        this.news = news;
        this.rss = rss;
        this.clock = clock;
    }

    @GetMapping
    public ResponseEntity<SocialNewsPublicPage> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) java.time.Instant snapshotAt) {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.maxAge(java.time.Duration.ofSeconds(60)).cachePublic())
                    .body(news.publicPage(page, size, snapshotAt));
        } catch (IllegalArgumentException invalidPagination) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "PAGINATION_INVALID");
        }
    }

    @GetMapping(value = "/rss.xml", produces = "application/rss+xml;charset=UTF-8")
    public ResponseEntity<String> rss() {
        List<SocialNewsArticle> articles = news.publicFeed();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/rss+xml;charset=UTF-8"))
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofSeconds(60)).cachePublic())
                .body(rss.write(articles, clock.instant()));
    }
}
