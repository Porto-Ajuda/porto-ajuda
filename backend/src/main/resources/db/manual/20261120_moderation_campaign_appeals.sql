-- Porto Ajuda: validate campaign moderation subjects and campaign appeal ownership.
-- Additive/manual migration. Review schema and preflight output before approval.
-- Requires the campaign/report schema and moderation points/appeals objects to exist.
-- Do not run automatically or against production without explicit operator approval.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '5min';

DO $approval$
BEGIN
    IF current_setting('app.moderation_campaign_appeals_approved', true) IS DISTINCT FROM 'yes' THEN
        RAISE EXCEPTION 'Manual approval required: set LOCAL app.moderation_campaign_appeals_approved = yes after reviewing this migration.';
    END IF;
END
$approval$;

DO $preflight$
DECLARE bad_count BIGINT;
BEGIN
    IF to_regclass('public.content_report_review_history') IS NULL
       OR to_regclass('public.moderation_point_ledger') IS NULL
       OR to_regclass('public.moderation_appeals') IS NULL
       OR to_regclass('public.donation_campaigns') IS NULL
       OR to_regclass('public.osc_membros') IS NULL
       OR to_regprocedure('public.guard_moderation_point_ledger()') IS NULL
       OR to_regprocedure('public.guard_moderation_appeal()') IS NULL THEN
        RAISE EXCEPTION 'Preflight failed: reporting, campaign, points, and appeal objects must already exist.';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
         WHERE conrelid='public.content_report_review_history'::regclass
           AND conname='ck_content_review_target'
           AND pg_get_constraintdef(oid) ILIKE '%CAMPAIGN%'
    ) THEN
        RAISE EXCEPTION 'Preflight failed: campaign review targets are not enabled; inspect the campaign schema migration first.';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
         WHERE conrelid='public.moderation_appeals'::regclass
           AND contype='u'
           AND pg_get_constraintdef(oid) ILIKE '%decision_history_id%'
    ) THEN
        RAISE EXCEPTION 'Preflight failed: one-appeal-per-decision uniqueness must remain enforced.';
    END IF;

    SELECT count(*) INTO bad_count
      FROM public.moderation_point_ledger l
      JOIN public.content_report_review_history h ON h.id=l.decision_history_id
      LEFT JOIN public.donation_campaigns c ON c.id=h.target_id
     WHERE l.origin='UPHELD_DECISION' AND h.target_type='CAMPAIGN'
       AND (h.decision IS DISTINCT FROM 'UPHOLD' OR c.id IS NULL
         OR l.subject_user_id IS NOT NULL OR l.subject_osc_id IS DISTINCT FROM c.osc_id);
    IF bad_count>0 THEN
        RAISE EXCEPTION 'Preflight failed: % existing campaign point grant(s) have an invalid target/subject; review data before migration.',bad_count;
    END IF;

    SELECT count(*) INTO bad_count
      FROM public.moderation_appeals a
      JOIN public.content_report_review_history h ON h.id=a.decision_history_id
      LEFT JOIN public.donation_campaigns c ON c.id=h.target_id
     WHERE h.target_type='CAMPAIGN'
       AND (c.id IS NULL OR a.subject_user_id IS NOT NULL
         OR a.subject_osc_id IS DISTINCT FROM c.osc_id
         OR NOT EXISTS (
             SELECT 1 FROM public.moderation_point_ledger l
              WHERE l.decision_history_id=a.decision_history_id
                AND l.origin='UPHELD_DECISION'
                AND l.subject_user_id IS NULL
                AND l.subject_osc_id=c.osc_id
         ));
    IF bad_count>0 THEN
        RAISE EXCEPTION 'Preflight failed: % existing campaign appeal(s) do not match the campaign owner and penalty; review data before migration.',bad_count;
    END IF;
END
$preflight$;

-- Preserve every existing guard and add the campaign -> owning OSC relation.
CREATE OR REPLACE FUNCTION public.guard_moderation_point_ledger() RETURNS trigger
LANGUAGE plpgsql AS $function$
DECLARE decision_target_type TEXT; decision_target_id INTEGER; decision_name TEXT; current_score BIGINT;
DECLARE appeal_user INTEGER; appeal_osc INTEGER; appeal_decision BIGINT; original_points INTEGER;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        RAISE EXCEPTION 'Moderation point ledger is append-only.';
    END IF;
    IF NEW.subject_user_id IS NOT NULL THEN
        PERFORM 1 FROM public.usuarios WHERE id=NEW.subject_user_id FOR UPDATE;
        IF NOT FOUND AND NEW.origin<>'APPEAL_CORRECTION' THEN
            RAISE EXCEPTION 'A new point decision must reference an existing user.';
        END IF;
        SELECT coalesce(sum(points_delta),0)::bigint INTO current_score FROM public.moderation_point_ledger WHERE subject_user_id=NEW.subject_user_id;
    ELSE
        PERFORM 1 FROM public.oscs WHERE id=NEW.subject_osc_id FOR UPDATE;
        SELECT coalesce(sum(points_delta),0)::bigint INTO current_score FROM public.moderation_point_ledger WHERE subject_osc_id=NEW.subject_osc_id;
    END IF;
    IF current_score+NEW.points_delta<0 THEN RAISE EXCEPTION 'Moderation point balance cannot be negative.'; END IF;
    IF NEW.origin='UPHELD_DECISION' THEN
        SELECT target_type,target_id,decision INTO decision_target_type,decision_target_id,decision_name
          FROM public.content_report_review_history WHERE id=NEW.decision_history_id;
        IF decision_name IS DISTINCT FROM 'UPHOLD'
           OR (decision_target_type='OSC' AND NEW.subject_osc_id IS DISTINCT FROM decision_target_id)
           OR (decision_target_type='POST' AND NOT EXISTS
                (SELECT 1 FROM public.post p WHERE p.id=decision_target_id AND p.id_usuario=NEW.subject_user_id))
           OR (decision_target_type='CAMPAIGN' AND NOT EXISTS
                (SELECT 1 FROM public.donation_campaigns c
                  WHERE c.id=decision_target_id AND c.osc_id=NEW.subject_osc_id
                    AND NEW.subject_user_id IS NULL)) THEN
            RAISE EXCEPTION 'Point subject does not match the upheld decision target.';
        END IF;
    ELSIF NEW.origin='APPEAL_CORRECTION' THEN
        SELECT subject_user_id,subject_osc_id,decision_history_id INTO appeal_user,appeal_osc,appeal_decision
          FROM public.moderation_appeals WHERE id=NEW.appeal_id FOR UPDATE;
        IF appeal_user IS DISTINCT FROM NEW.subject_user_id OR appeal_osc IS DISTINCT FROM NEW.subject_osc_id
           OR appeal_decision IS DISTINCT FROM NEW.decision_history_id THEN
            RAISE EXCEPTION 'Appeal correction subject mismatch.';
        END IF;
        SELECT coalesce(sum(points_delta),0) INTO original_points FROM public.moderation_point_ledger
         WHERE decision_history_id=NEW.decision_history_id AND origin IN ('UPHELD_DECISION','APPEAL_CORRECTION');
        IF NEW.points_delta >= 0 OR -NEW.points_delta > original_points THEN
            RAISE EXCEPTION 'Appeal correction exceeds unreversed points.';
        END IF;
    END IF;
    RETURN NEW;
END
$function$;

CREATE OR REPLACE FUNCTION public.guard_moderation_appeal() RETURNS trigger
LANGUAGE plpgsql AS $function$
DECLARE decision_name TEXT; decision_type TEXT; decision_target INTEGER; original_points INTEGER;
BEGIN
    IF TG_OP='INSERT' THEN
        IF NEW.status<>'PENDING' OR NEW.reviewed_at IS NOT NULL THEN
            RAISE EXCEPTION 'An appeal must be submitted as pending.';
        END IF;
        SELECT decision,target_type,target_id INTO decision_name,decision_type,decision_target
          FROM public.content_report_review_history WHERE id=NEW.decision_history_id;
        IF decision_name IS DISTINCT FROM 'UPHOLD'
           OR (decision_type='OSC' AND (NEW.subject_osc_id IS DISTINCT FROM decision_target OR NOT EXISTS
             (SELECT 1 FROM public.moderation_point_ledger l WHERE l.decision_history_id=NEW.decision_history_id
                AND l.origin='UPHELD_DECISION' AND l.subject_user_id IS NULL AND l.subject_osc_id=NEW.subject_osc_id)))
           OR (decision_type='POST' AND NOT EXISTS
             (SELECT 1 FROM public.moderation_point_ledger l WHERE l.decision_history_id=NEW.decision_history_id
                AND l.origin='UPHELD_DECISION' AND l.subject_osc_id IS NULL AND l.subject_user_id=NEW.subject_user_id))
           OR (decision_type='CAMPAIGN' AND (NEW.subject_user_id IS NOT NULL OR NOT EXISTS
             (SELECT 1 FROM public.donation_campaigns c
               JOIN public.moderation_point_ledger l ON l.decision_history_id=NEW.decision_history_id
              WHERE c.id=decision_target AND c.osc_id=NEW.subject_osc_id
                AND l.origin='UPHELD_DECISION' AND l.subject_user_id IS NULL
                AND l.subject_osc_id=NEW.subject_osc_id))) THEN
            RAISE EXCEPTION 'Appeal does not match a point-bearing upheld decision.';
        END IF;
        IF NOT EXISTS (SELECT 1 FROM public.usuarios WHERE id=NEW.appellant_user_id) THEN
            RAISE EXCEPTION 'An appeal must be submitted by an existing account.';
        END IF;
        IF decision_type='CAMPAIGN' THEN
            PERFORM 1 FROM public.osc_membros m
             WHERE m.id_osc=NEW.subject_osc_id AND m.id_usuario=NEW.appellant_user_id
               AND m.cargo_osc IN ('CRIADOR','ADMINISTRADOR')
             FOR UPDATE;
            IF NOT FOUND THEN
                RAISE EXCEPTION 'Campaign appeal must be filed by an authorized NGO representative.';
            END IF;
        END IF;
        RETURN NEW;
    END IF;
    IF TG_OP='DELETE' OR OLD.decision_history_id IS DISTINCT FROM NEW.decision_history_id
       OR OLD.subject_user_id IS DISTINCT FROM NEW.subject_user_id OR OLD.subject_osc_id IS DISTINCT FROM NEW.subject_osc_id
       OR OLD.appellant_user_id IS DISTINCT FROM NEW.appellant_user_id OR OLD.justification IS DISTINCT FROM NEW.justification
       OR OLD.created_at IS DISTINCT FROM NEW.created_at OR OLD.status<>'PENDING'
       OR NEW.status NOT IN ('REJECTED','PARTIAL','ACCEPTED') THEN
        RAISE EXCEPTION 'Appeal identity/history is immutable and can be reviewed only once.';
    END IF;
    SELECT coalesce(sum(points_delta),0)::integer INTO original_points FROM public.moderation_point_ledger
     WHERE decision_history_id=NEW.decision_history_id AND origin='UPHELD_DECISION';
    IF (NEW.status='REJECTED' AND NEW.points_reversed<>0)
       OR (NEW.status='ACCEPTED' AND NEW.points_reversed<>original_points)
       OR (NEW.status='PARTIAL' AND NOT (NEW.points_reversed BETWEEN 1 AND original_points-1)) THEN
        RAISE EXCEPTION 'Appeal decision and point reversal amount are inconsistent.';
    END IF;
    RETURN NEW;
END
$function$;

COMMIT;
