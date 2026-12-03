package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class SocialNewsNationalGeographyMigrationContractTest {
    @Test void migrationDropsOnlyTheVerifiedLegacyAllowlistAndAddsNullSafeScopeAndPaginationRules() throws Exception {
        Path directory = Path.of("src/main/resources/db/manual");
        Path reference = directory.resolve("20261130_social_news_reference_only.sql");
        Path geography = directory.resolve("20261130_social_news_z_national_geography.sql");
        assertTrue(Files.exists(reference));
        assertTrue(Files.exists(geography));
        assertTrue(geography.getFileName().toString().compareTo(reference.getFileName().toString()) > 0);
        String sql = Files.readString(geography).toLowerCase(java.util.Locale.ROOT);
        assertTrue(sql.contains("alter column municipality drop not null"));
        assertTrue(sql.contains("noticias_sociais_municipality_check"));
        assertTrue(sql.contains("drop constraint noticias_sociais_municipality_check"));
        assertFalse(sql.contains("for old_check"));
        assertTrue(sql.contains("municipality is not null"));
        assertTrue(sql.contains("state_code is not null"));
        assertTrue(sql.contains("state_code = 'sp'"));
        assertTrue(sql.contains("ix_noticias_sociais_public_rank"));
        assertTrue(sql.contains("ix_noticias_sociais_public_chronological"));
        assertTrue(sql.contains("published_at desc, id desc"));
        assertFalse(sql.contains("update public.noticias_sociais"));
        assertFalse(sql.contains("delete from public.noticias_sociais"));
    }
}
