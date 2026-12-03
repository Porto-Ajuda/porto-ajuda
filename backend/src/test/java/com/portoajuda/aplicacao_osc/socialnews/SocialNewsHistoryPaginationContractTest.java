package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class SocialNewsHistoryPaginationContractTest {
    private final Path root = Path.of("src/main/java/com/portoajuda/aplicacao_osc/socialnews");

    @Test void publicQueriesUseDatabasePagingAndChronologyWithoutExpiryOrRelevanceOrdering() throws Exception {
        String repository = Files.readString(root.resolve("SocialNewsRepository.java")).toLowerCase(Locale.ROOT);
        int pageStart = repository.indexOf("public list<socialnewsarticle> publicfeedpage");
        int pageEnd = repository.indexOf("public list<socialnewsarticle> publicrssfeed", pageStart);
        String pageQuery = repository.substring(pageStart, pageEnd);
        assertTrue(pageQuery.contains("created_at <= ?"));
        assertTrue(pageQuery.contains("status = 'published'"));
        assertTrue(pageQuery.contains("order by published_at desc, id desc limit ? offset ?"));
        assertFalse(pageQuery.contains("expires_at"));
        assertFalse(pageQuery.contains("relevance_score desc"));

        int rssStart = pageEnd;
        int rssEnd = repository.indexOf("public list<socialnewsarticle> publishedimageenrichmentcandidates", rssStart);
        String rssQuery = repository.substring(rssStart, rssEnd);
        assertTrue(rssQuery.contains("order by published_at desc, id desc limit ?"));
        assertFalse(rssQuery.contains("offset ?"));
        assertFalse(rssQuery.contains("expires_at"));
    }

    @Test void oldExactDuplicatesRemainProtectedAndRefreshNeverReplacesTheCollection() throws Exception {
        String repository = Files.readString(root.resolve("SocialNewsRepository.java")).toLowerCase(Locale.ROOT);
        String refresh = Files.readString(root.resolve("SocialNewsRefreshService.java")).toLowerCase(Locale.ROOT);
        String baseMigration = Files.readString(Path.of("src/main/resources/db/manual/20261128_noticias_sociais.sql")).toLowerCase(Locale.ROOT);
        assertTrue(repository.contains("on conflict do nothing"));
        assertTrue(baseMigration.contains("uq_noticias_sociais_canonical_url unique (canonical_url)"));
        assertTrue(baseMigration.contains("uq_noticias_sociais_content_hash unique (content_hash)"));
        assertTrue(refresh.contains("if (accepted >= maximumnewarticles) break"));
        assertFalse(repository.contains("delete from public.noticias_sociais"));
        assertFalse(refresh.contains("delete from public.noticias_sociais"));
        assertTrue(refresh.contains("knownstory(article, known)"));
    }

    @Test void migrationScriptsAreReadOnlyAndTheChronologicalIndexIsAdditive() throws Exception {
        Path migrations = Path.of("src/main/resources/db/manual");
        String geography = Files.readString(migrations.resolve("20261130_social_news_z_national_geography.sql")).toLowerCase(Locale.ROOT);
        String preflight = Files.readString(migrations.resolve("20261130_social_news_migration_preflight_readonly.sql")).toLowerCase(Locale.ROOT);
        String postflight = Files.readString(migrations.resolve("20261130_social_news_migration_postflight_readonly.sql")).toLowerCase(Locale.ROOT);
        assertTrue(geography.contains("ix_noticias_sociais_public_chronological"));
        assertTrue(geography.contains("published_at desc, id desc"));
        assertFalse(geography.contains("for old_check"));
        assertTrue(preflight.contains("begin transaction read only"));
        assertTrue(postflight.contains("begin transaction read only"));
        assertFalse(preflight.contains("alter table"));
        assertFalse(postflight.contains("alter table"));
        assertTrue(preflight.contains("role_table_grants"));
        assertTrue(postflight.contains("relrowsecurity"));
    }
}
