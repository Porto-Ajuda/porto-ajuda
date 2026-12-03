$ErrorActionPreference = 'Stop'

# Prepared, not executed. Imports a schema-only archive into a NEW staging Supabase project.
# Never point these target settings at the source database. No --clean/--drop options are used.
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$settings = @{}
foreach ($line in Get-Content -LiteralPath (Join-Path $repoRoot '.env')) {
    if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') {
        if ($matches[1] -in @('SUPABASE_URL','DB_URL','DB_USER')) {
            $settings[$matches[1]] = $matches[2].Trim().Trim('"').Trim("'")
        }
    }
}
$stagingConfigPath = Join-Path $env:LOCALAPPDATA 'PortoAjuda\Staging\staging.env'
if (-not (Test-Path -LiteralPath $stagingConfigPath -PathType Leaf)) {
    throw 'Protected local staging connection file is missing.'
}
$stagingSettings = @{}
foreach ($line in Get-Content -LiteralPath $stagingConfigPath) {
    if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') {
        $stagingSettings[$matches[1]] = $matches[2].Trim().Trim('"').Trim("'")
    }
}

if ($env:PORTO_STAGING_SCHEMA_IMPORT_APPROVED -ne 'yes') {
    throw 'Target schema import requires explicit staging-only approval.'
}
if (-not $env:PORTO_PUBLIC_SCHEMA_ARCHIVE -or -not (Test-Path -LiteralPath $env:PORTO_PUBLIC_SCHEMA_ARCHIVE)) {
    throw 'Set PORTO_PUBLIC_SCHEMA_ARCHIVE to the reviewed schema-only archive.'
}
if (-not $settings['SUPABASE_URL'] -or -not $settings['DB_URL'] -or -not $settings['DB_USER']) {
    throw 'Source project identity settings are incomplete.'
}
if (-not $stagingSettings['PORTO_STAGING_SUPABASE_URL'] -or -not $stagingSettings['PORTO_STAGING_DB_URL'] -or -not $stagingSettings['PORTO_STAGING_DB_USER'] -or -not $stagingSettings['PORTO_STAGING_DB_PASSWORD']) {
    throw 'Staging connection settings are incomplete.'
}
if (-not $stagingSettings['PORTO_STAGING_PROJECT_REF'] -or $stagingSettings['PORTO_STAGING_PROJECT_REF'] -notmatch '^[A-Za-z0-9_-]{1,64}$') {
    throw 'A reviewed staging project reference is required.'
}
if ($env:PORTO_CLEAN_TARGET_MARKER_CONFIRMED -ne 'yes') {
    throw 'The reviewed clean-staging marker must be provisioned in the target project.'
}

$temporaryEnvironmentNames = @('PORTO_STAGING_PROJECT_REF','PORTO_STAGING_DB_URL','PORTO_STAGING_DB_USER','PORTO_STAGING_DB_PASSWORD','PGHOST','PGPORT','PGUSER','PGPASSWORD','PGDATABASE','PGSSLMODE')
$previousEnvironment = @{}
foreach ($name in $temporaryEnvironmentNames) { $previousEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }

try {
$env:PORTO_STAGING_PROJECT_REF = $stagingSettings['PORTO_STAGING_PROJECT_REF']
$env:PORTO_STAGING_DB_URL = $stagingSettings['PORTO_STAGING_DB_URL']
$env:PORTO_STAGING_DB_USER = $stagingSettings['PORTO_STAGING_DB_USER']
$env:PORTO_STAGING_DB_PASSWORD = $stagingSettings['PORTO_STAGING_DB_PASSWORD']

$sourceSupabaseUri = [Uri]$settings['SUPABASE_URL']
$sourceUrlMatch = [regex]::Match($sourceSupabaseUri.Host, '^([A-Za-z0-9_-]+)\.supabase\.co$')
$sourceUserMatch = [regex]::Match($settings['DB_USER'], '^postgres\.([A-Za-z0-9_-]+)$')
if (-not $sourceUrlMatch.Success -or -not $sourceUserMatch.Success -or $sourceUrlMatch.Groups[1].Value -ne $sourceUserMatch.Groups[1].Value) {
    throw 'Production Supabase URL and project-scoped database role do not identify the same source project.'
}
$targetSupabaseUri = [Uri]$stagingSettings['PORTO_STAGING_SUPABASE_URL']
$targetUrlMatch = [regex]::Match($targetSupabaseUri.Host, '^([A-Za-z0-9_-]+)\.supabase\.co$')
if (-not $targetUrlMatch.Success -or $targetUrlMatch.Groups[1].Value -ne $env:PORTO_STAGING_PROJECT_REF) {
    throw 'Staging Supabase URL does not match the reviewed staging project reference.'
}
$expectedTargetUser = 'postgres.' + $env:PORTO_STAGING_PROJECT_REF
if ($env:PORTO_STAGING_DB_USER -ne $expectedTargetUser) {
    throw 'Staging DB user must be the project-scoped postgres role for the reviewed target project.'
}
if ($sourceUrlMatch.Groups[1].Value -eq $env:PORTO_STAGING_PROJECT_REF) {
    throw 'Target project reference matches the source project; refusing to continue.'
}

$targetUri = [Uri]($env:PORTO_STAGING_DB_URL -replace '^jdbc:', '')
if ($targetUri.UserInfo) {
    throw 'Staging DB URL must not embed credentials; use the separate protected username/password fields.'
}
if ($targetUri.Host -eq $sourceSupabaseUri.Host -or $targetUri.Host -eq ('db.' + $sourceUrlMatch.Groups[1].Value + '.supabase.co')) {
    throw 'Staging database host resolves to the production project; refusing to continue.'
}

$env:PGHOST = $targetUri.Host
$env:PGPORT = [string]$targetUri.Port
$env:PGUSER = $env:PORTO_STAGING_DB_USER
$env:PGPASSWORD = $env:PORTO_STAGING_DB_PASSWORD
$env:PGDATABASE = $targetUri.AbsolutePath.TrimStart('/').Split('?')[0]
$env:PGSSLMODE = 'require'

$pgBin = $env:PORTO_PG_BIN
if (-not $pgBin) {
    $pgBin = 'C:\Program Files\PostgreSQL\18\bin'
}
if (-not (Test-Path -LiteralPath (Join-Path $pgBin 'pg_restore.exe')) -or -not (Test-Path -LiteralPath (Join-Path $pgBin 'psql.exe'))) {
    throw 'Set PORTO_PG_BIN to an installed PostgreSQL client bin directory containing pg_restore.exe and psql.exe.'
}
$preflightSql = @'
SELECT
    current_user = 'postgres.__TARGET_REF__'
    AND current_database()='postgres'
    AND (SELECT count(*) FROM public.porto_ajuda_clean_target_marker
      WHERE target_code='porto-ajuda-clean-staging'
        AND target_ref='__TARGET_REF__')=1
    AND to_regnamespace('auth') IS NOT NULL
    AND to_regnamespace('storage') IS NOT NULL
    AND to_regnamespace('realtime') IS NOT NULL
    AND to_regnamespace('vault') IS NOT NULL
    AND NOT EXISTS (
      SELECT 1
        FROM pg_class c
        JOIN pg_namespace n ON n.oid=c.relnamespace
        LEFT JOIN pg_depend d ON d.classid='pg_class'::regclass
          AND d.objid=c.oid AND d.refclassid='pg_extension'::regclass AND d.deptype='e'
       WHERE n.nspname='public'
         AND c.relkind IN ('r','p','v','m','S','f')
         AND c.relname<>'porto_ajuda_clean_target_marker'
         AND d.objid IS NULL
    )
    AND (SELECT count(*) FROM pg_roles
      WHERE rolname IN ('anon','authenticated','authenticator','service_role','postgres',
                        'supabase_admin','supabase_auth_admin','supabase_storage_admin',
                        'supabase_realtime_admin','supabase_replication_admin',
                        'supabase_read_only_user','pgbouncer'))=12
    AND (SELECT count(*) FROM pg_extension
      WHERE (extname,extversion) IN
        (('pg_stat_statements','1.11'),('pgcrypto','1.3'),('plpgsql','1.0'),
         ('supabase_vault','0.3.1'),('uuid-ossp','1.1')))=5;
'@
$preflightSql = $preflightSql.Replace('__TARGET_REF__', $env:PORTO_STAGING_PROJECT_REF)
$preflightResult = (& (Join-Path $pgBin 'psql.exe') -X -A -t -q -v ON_ERROR_STOP=1 -c $preflightSql).Trim()
if ($LASTEXITCODE -ne 0 -or $preflightResult -ne 't') {
    throw 'Staging target marker, empty public schema, managed roles, or extension versions failed preflight.'
}

$toc = @(& (Join-Path $pgBin 'pg_restore.exe') --list $env:PORTO_PUBLIC_SCHEMA_ARCHIVE)
if ($LASTEXITCODE -ne 0 -or -not ($toc | Where-Object { $_ -match '\sSCHEMA\s+-\s+public\s' })) {
    throw 'Schema archive listing is invalid or does not contain the public schema.'
}
if ($toc | Where-Object { $_ -match '\s(?:TABLE DATA|SEQUENCE SET|BLOBS?)\s' -or $_ -match '\sSCHEMA\s+-\s+(?:auth|storage|realtime|vault)\s' }) {
    throw 'Schema archive contains row data or a Supabase-managed schema; refusing to restore it.'
}
$dumpClientVersion = $toc | Where-Object { $_ -match '^; Dumped by pg_dump version: ([0-9]+)\.' } | Select-Object -First 1
if (-not $dumpClientVersion) {
    throw 'Cannot determine the pg_dump client major version from the schema archive.'
}
$dumpClientMajor = [int]([regex]::Match($dumpClientVersion, '^; Dumped by pg_dump version: ([0-9]+)\.').Groups[1].Value)
$targetVersionText = (& (Join-Path $pgBin 'psql.exe') -X -A -t -q -v ON_ERROR_STOP=1 -c 'SHOW server_version_num').Trim()
if ($LASTEXITCODE -ne 0 -or $targetVersionText -notmatch '^\d+$') {
    throw 'Could not read the staging PostgreSQL server version.'
}
$targetMajor = [int][Math]::Floor(([double]$targetVersionText) / 10000)
if ($targetMajor -lt $dumpClientMajor) {
    throw 'Staging PostgreSQL is older than the pg_dump client that produced the schema archive; use a compatible client/archive.'
}

$restoreListPath = Join-Path (Split-Path -Parent $env:PORTO_PUBLIC_SCHEMA_ARCHIVE) ('porto-ajuda-public-schema-restore-list-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff') + '.txt')
if (Test-Path -LiteralPath $restoreListPath) {
    throw 'Restore-list path already exists; refusing to overwrite it.'
}
$restoreList = @($toc | ForEach-Object {
    if ($_ -match '^\d+;\s+\d+\s+\d+\s+SCHEMA\s+-\s+public\s') { ';' + $_ } else { $_ }
})
[System.IO.File]::WriteAllLines($restoreListPath, [string[]]$restoreList, [System.Text.UTF8Encoding]::new($false))

# One transaction. Restore only public definitions; skip CREATE SCHEMA public because
# Supabase provisions that schema, and never load any rows or managed Supabase schemas.
& (Join-Path $pgBin 'pg_restore.exe') --single-transaction --exit-on-error --schema-only --schema=public --use-list=$restoreListPath --no-owner --host $env:PGHOST --port $env:PGPORT --username $env:PGUSER --dbname $env:PGDATABASE $env:PORTO_PUBLIC_SCHEMA_ARCHIVE
if ($LASTEXITCODE -ne 0) {
    throw "Staging schema import failed with exit code $LASTEXITCODE; target transaction was rolled back."
}
'STAGING_SCHEMA_IMPORT=completed'
}
finally {
    foreach ($name in $temporaryEnvironmentNames) {
        if ($null -eq $previousEnvironment[$name]) {
            Remove-Item -LiteralPath "Env:$name" -ErrorAction SilentlyContinue
        } else {
            [Environment]::SetEnvironmentVariable($name, $previousEnvironment[$name], 'Process')
        }
    }
}
