package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class SocialNewsReferenceMigrationContractTest {
    @Test void migrationOnlyAddsNullableClassificationColumnsAndDoesNotBackfillOrDeleteRecords() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/manual/20261130_social_news_reference_only.sql"))
                .toUpperCase(Locale.ROOT);
        assertTrue(sql.contains("ADD COLUMN PUBLICATION_MODE VARCHAR(32)"));
        assertTrue(sql.contains("ADD COLUMN SUBMISSION_METHOD VARCHAR(32)"));
        assertTrue(sql.contains("ADD COLUMN SOURCE_CLASS VARCHAR(40)"));
        assertTrue(sql.contains("PUBLICATION_MODE IS NULL"));
        assertTrue(sql.contains("SUBMISSION_METHOD IS NULL"));
        assertTrue(sql.contains("SOURCE_CLASS IS NULL"));
        assertFalse(sql.contains("UPDATE PUBLIC.NOTICIAS_SOCIAIS"));
        assertFalse(sql.contains("DELETE FROM"));
        assertFalse(sql.contains("DROP TABLE"));
    }
}
