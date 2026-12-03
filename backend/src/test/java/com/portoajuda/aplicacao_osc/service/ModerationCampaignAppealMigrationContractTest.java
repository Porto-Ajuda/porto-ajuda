package com.portoajuda.aplicacao_osc.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ModerationCampaignAppealMigrationContractTest {
    @Test void preparedMigrationRequiresApprovalAndGuardsCampaignOwnerRelationships() throws IOException {
        String migration;
        try(var input=getClass().getResourceAsStream("/db/manual/20261120_moderation_campaign_appeals.sql")) {
            assertTrue(input!=null,"Prepared campaign appeal migration must be packaged as a resource.");
            migration=new String(input.readAllBytes(),StandardCharsets.UTF_8);
        }

        assertTrue(migration.contains("app.moderation_campaign_appeals_approved"));
        assertTrue(migration.contains("CREATE OR REPLACE FUNCTION public.guard_moderation_point_ledger()"));
        assertTrue(migration.contains("CREATE OR REPLACE FUNCTION public.guard_moderation_appeal()"));
        assertTrue(migration.contains("decision_type='CAMPAIGN'"));
        assertTrue(migration.contains("h.target_type='CAMPAIGN'"));
        assertTrue(migration.contains("c.osc_id IS DISTINCT FROM a.subject_osc_id")
                || migration.contains("a.subject_osc_id IS DISTINCT FROM c.osc_id"));
        assertTrue(migration.contains("m.id_usuario=NEW.appellant_user_id"));
        assertTrue(migration.contains("m.cargo_osc IN ('CRIADOR','ADMINISTRADOR')"));
        assertTrue(migration.contains("uq_moderation") || migration.contains("one-appeal-per-decision"));
        assertTrue(migration.trim().startsWith("-- Porto Ajuda"));
        assertTrue(migration.trim().endsWith("COMMIT;"));
    }
}
