-- READ-ONLY inspection for the new Supabase staging project.
-- Run only after loading the local staging.env into the current process environment.
-- This script performs no DDL/DML and never queries application row contents.
BEGIN TRANSACTION READ ONLY;
SET LOCAL statement_timeout='60s';

SELECT current_database() AS database_name,
       current_user AS connected_role,
       current_setting('server_version') AS server_version,
       current_setting('server_version_num') AS server_version_num,
       current_setting('transaction_read_only') AS transaction_read_only;

SELECT n.nspname AS managed_schema,
       to_regnamespace(n.nspname) IS NOT NULL AS present
  FROM (VALUES ('auth'),('storage'),('realtime'),('vault')) AS n(nspname)
 ORDER BY n.nspname;

SELECT extname,extversion
  FROM pg_extension
 WHERE extname IN ('pg_stat_statements','pgcrypto','plpgsql','supabase_vault','uuid-ossp')
 ORDER BY extname;

SELECT rolname
  FROM pg_roles
 WHERE rolname IN ('anon','authenticated','authenticator','service_role','postgres',
                   'supabase_admin','supabase_auth_admin','supabase_storage_admin',
                   'supabase_realtime_admin','supabase_replication_admin',
                   'supabase_read_only_user','pgbouncer')
 ORDER BY rolname;

-- The staging-only marker is expected to be absent during this read-only preflight.
SELECT to_regclass('public.porto_ajuda_clean_target_marker') IS NOT NULL AS staging_marker_already_exists;

-- Report public application relations without exposing row data. A clean project
-- should have no Porto Ajuda relations before schema installation.
SELECT c.relname AS public_relation,
       c.relkind AS relation_kind,
       COALESCE(d.deptype='e',false) AS owned_by_extension
  FROM pg_class c
  JOIN pg_namespace n ON n.oid=c.relnamespace
  LEFT JOIN pg_depend d ON d.classid='pg_class'::regclass
       AND d.objid=c.oid AND d.refclassid='pg_extension'::regclass AND d.deptype='e'
 WHERE n.nspname='public'
   AND c.relkind IN ('r','p','v','m','S','f')
 ORDER BY c.relname;

SELECT to_regclass('public.usuarios') IS NOT NULL AS usuarios_exists,
       to_regclass('public.oscs') IS NOT NULL AS oscs_exists,
       to_regclass('public.roles') IS NOT NULL AS roles_exists,
       to_regclass('public.admin_assignments') IS NOT NULL AS admin_assignments_exists;

ROLLBACK;
