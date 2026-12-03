$ErrorActionPreference = 'Stop'

# Creates only the staging guard row/table after explicit approval.
if ($env:PORTO_STAGING_MARKER_APPROVED -ne 'yes') {
    throw 'Creating the staging marker requires PORTO_STAGING_MARKER_APPROVED=yes.'
}
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$sourceSettings = @{}
foreach ($line in Get-Content -LiteralPath (Join-Path $repoRoot '.env')) {
    if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$' -and $matches[1] -in @('SUPABASE_URL','DB_USER')) {
        $sourceSettings[$matches[1]] = $matches[2].Trim().Trim('"').Trim("'")
    }
}
$sourceUrl = [Uri]$sourceSettings['SUPABASE_URL']
$sourceRefMatch = [regex]::Match($sourceUrl.Host, '^([A-Za-z0-9_-]+)\.supabase\.co$')
$sourceUserMatch = [regex]::Match($sourceSettings['DB_USER'], '^postgres\.([A-Za-z0-9_-]+)$')
if (-not $sourceRefMatch.Success -or -not $sourceUserMatch.Success -or $sourceRefMatch.Groups[1].Value -ne $sourceUserMatch.Groups[1].Value) {
    throw 'Production project identity could not be verified from its URL and database role.'
}

$stagingConfigPath = Join-Path $env:LOCALAPPDATA 'PortoAjuda\Staging\staging.env'
if (-not (Test-Path -LiteralPath $stagingConfigPath -PathType Leaf)) { throw 'Protected local staging connection file is missing.' }
$stagingSettings = @{}
foreach ($line in Get-Content -LiteralPath $stagingConfigPath) {
    if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') {
        $stagingSettings[$matches[1]] = $matches[2].Trim().Trim('"').Trim("'")
    }
}
foreach ($name in @('PORTO_STAGING_PROJECT_REF','PORTO_STAGING_SUPABASE_URL','PORTO_STAGING_DB_URL','PORTO_STAGING_DB_USER','PORTO_STAGING_DB_PASSWORD')) {
    if (-not $stagingSettings[$name]) { throw 'Staging connection settings are incomplete.' }
}
$targetUrl = [Uri]$stagingSettings['PORTO_STAGING_SUPABASE_URL']
$targetRefMatch = [regex]::Match($targetUrl.Host, '^([A-Za-z0-9_-]+)\.supabase\.co$')
if (-not $targetRefMatch.Success -or $targetRefMatch.Groups[1].Value -ne $stagingSettings['PORTO_STAGING_PROJECT_REF'] -or $targetRefMatch.Groups[1].Value -eq $sourceRefMatch.Groups[1].Value) {
    throw 'Staging project reference is invalid, mismatched, or identical to production.'
}
if ($stagingSettings['PORTO_STAGING_DB_USER'] -ne ('postgres.' + $targetRefMatch.Groups[1].Value)) {
    throw 'Staging DB user does not match the staging project reference.'
}
$targetDbUrl = [Uri]($stagingSettings['PORTO_STAGING_DB_URL'] -replace '^jdbc:', '')
if ($targetDbUrl.UserInfo -or $targetDbUrl.Host -eq $sourceUrl.Host -or $targetDbUrl.Host -eq ('db.' + $sourceRefMatch.Groups[1].Value + '.supabase.co')) {
    throw 'Staging database URL embeds credentials or points to the production host.'
}
$databaseName = $targetDbUrl.AbsolutePath.TrimStart('/').Split('?')[0]
if ($databaseName -ne 'postgres') { throw 'Staging connection must target the Supabase postgres database.' }

$pgBin = $env:PORTO_PG_BIN
if (-not $pgBin) { $pgBin = 'C:\Program Files\PostgreSQL\18\bin' }
$psql = Join-Path $pgBin 'psql.exe'
if (-not (Test-Path -LiteralPath $psql)) { throw 'Set PORTO_PG_BIN to a PostgreSQL client directory containing psql.exe.' }
$environmentNames = @('PGHOST','PGPORT','PGUSER','PGPASSWORD','PGDATABASE','PGSSLMODE')
$previousEnvironment = @{}
foreach ($name in $environmentNames) { $previousEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }
try {
    $env:PGHOST = $targetDbUrl.Host
    $env:PGPORT = [string]$targetDbUrl.Port
    $env:PGUSER = $stagingSettings['PORTO_STAGING_DB_USER']
    $env:PGPASSWORD = $stagingSettings['PORTO_STAGING_DB_PASSWORD']
    $env:PGDATABASE = $databaseName
    $env:PGSSLMODE = 'require'

    $identity = (& $psql -X -w -A -t -q -v ON_ERROR_STOP=1 -h $env:PGHOST -p $env:PGPORT -U $env:PGUSER -d $env:PGDATABASE -c 'SELECT current_user || ''|'' || current_database() || ''|'' || (to_regclass(''public.porto_ajuda_clean_target_marker'') IS NULL)::text').Trim()
    $expectedIdentity = $stagingSettings['PORTO_STAGING_DB_USER'] + '|postgres|true'
    if ($LASTEXITCODE -ne 0 -or $identity -ne $expectedIdentity) {
        throw 'Staging connection identity or marker state failed the read-only guard.'
    }
    & $psql -X -w -v ON_ERROR_STOP=1 -v staging_approved=yes -v source_project_ref=$sourceRefMatch.Groups[1].Value -v target_project_ref=$targetRefMatch.Groups[1].Value -h $env:PGHOST -p $env:PGPORT -U $env:PGUSER -d $env:PGDATABASE -f (Join-Path $PSScriptRoot 'porto-ajuda-staging-marker-template.psql')
    if ($LASTEXITCODE -ne 0) { throw 'Could not create the target-only staging marker.' }
}
finally {
    foreach ($name in $environmentNames) {
        if ($null -eq $previousEnvironment[$name]) {
            Remove-Item -LiteralPath "Env:$name" -ErrorAction SilentlyContinue
        } else {
            [Environment]::SetEnvironmentVariable($name, $previousEnvironment[$name], 'Process')
        }
    }
}
