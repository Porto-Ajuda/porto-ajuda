$ErrorActionPreference = 'Stop'

# Loads only the protected staging credentials and runs read-only staging checks.
# No production database connection is opened and no environment value is printed.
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
if (-not (Test-Path -LiteralPath $stagingConfigPath -PathType Leaf)) {
    throw 'Protected local staging connection file is missing.'
}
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
if (-not $targetRefMatch.Success -or $targetRefMatch.Groups[1].Value -ne $stagingSettings['PORTO_STAGING_PROJECT_REF']) {
    throw 'Staging Supabase URL does not match the configured staging project reference.'
}
if ($targetRefMatch.Groups[1].Value -eq $sourceRefMatch.Groups[1].Value) {
    throw 'Staging project reference matches production; refusing to connect.'
}
$targetDbUrl = [Uri]($stagingSettings['PORTO_STAGING_DB_URL'] -replace '^jdbc:', '')
if ($targetDbUrl.UserInfo -or $targetDbUrl.Host -eq $sourceUrl.Host -or $targetDbUrl.Host -eq ('db.' + $sourceRefMatch.Groups[1].Value + '.supabase.co')) {
    throw 'Staging database URL embeds credentials or points to the production host.'
}
$expectedDirectHost = 'db.' + $targetRefMatch.Groups[1].Value + '.supabase.co'
$expectedPoolerUser = 'postgres.' + $targetRefMatch.Groups[1].Value
$isDirect = $targetDbUrl.Host -eq $expectedDirectHost -and $stagingSettings['PORTO_STAGING_DB_USER'] -eq 'postgres'
$isSessionPooler = $targetDbUrl.Host -match '\.pooler\.supabase\.com$' -and $stagingSettings['PORTO_STAGING_DB_USER'] -eq $expectedPoolerUser
if (-not $isDirect -and -not $isSessionPooler) {
    throw 'Staging host/user pair is not a matching Direct or Session pooler configuration.'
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

    $connectedRoleOutput = & $psql -X -w -A -t -q -v ON_ERROR_STOP=1 -h $env:PGHOST -p $env:PGPORT -U $env:PGUSER -d $env:PGDATABASE -c 'SELECT current_user'
    $connectExitCode = $LASTEXITCODE
    if ($connectExitCode -ne 0) {
        throw 'Could not connect to the staging database; review the configured host and network route.'
    }
    $connectedRole = ($connectedRoleOutput -join '').Trim()
    if ($connectedRole -ne $stagingSettings['PORTO_STAGING_DB_USER']) {
        throw 'Connected PostgreSQL role does not match the reviewed staging database user.'
    }
    & $psql -X -w -v ON_ERROR_STOP=1 -h $env:PGHOST -p $env:PGPORT -U $env:PGUSER -d $env:PGDATABASE -f (Join-Path $PSScriptRoot 'porto-ajuda-staging-preflight.sql')
    if ($LASTEXITCODE -ne 0) { throw 'Read-only staging preflight failed.' }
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
