$ErrorActionPreference = 'Stop'

# Prepared, not executed. Creates a schema-only archive from the source DB; no row data is exported.
# Source credentials are read from the repository .env into process environment only and never printed.
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$settings = @{}
foreach ($line in Get-Content -LiteralPath (Join-Path $repoRoot '.env')) {
    if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') {
        if ($matches[1] -in @('DB_URL','DB_USER','DB_PASSWORD')) {
            $settings[$matches[1]] = $matches[2].Trim().Trim('"').Trim("'")
        }
    }
}
if (-not $settings['DB_URL'] -or -not $settings['DB_USER'] -or -not $settings['DB_PASSWORD']) {
    throw 'Source database settings are incomplete.'
}

$dbUri = [Uri]($settings['DB_URL'] -replace '^jdbc:', '')
$pgEnvironmentNames = @('PGHOST','PGPORT','PGUSER','PGPASSWORD','PGDATABASE','PGSSLMODE')
$previousPgEnvironment = @{}
foreach ($name in $pgEnvironmentNames) { $previousPgEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }

try {
$env:PGHOST = $dbUri.Host
$env:PGPORT = [string]$dbUri.Port
$env:PGUSER = $settings['DB_USER']
$env:PGPASSWORD = $settings['DB_PASSWORD']
$env:PGDATABASE = $dbUri.AbsolutePath.TrimStart('/').Split('?')[0]
$env:PGSSLMODE = 'require'

$pgBin = $env:PORTO_PG_BIN
if (-not $pgBin) {
    $pgBin = 'C:\Program Files\PostgreSQL\18\bin'
}
if (-not (Test-Path -LiteralPath (Join-Path $pgBin 'pg_dump.exe')) -or -not (Test-Path -LiteralPath (Join-Path $pgBin 'pg_restore.exe'))) {
    throw 'Set PORTO_PG_BIN to an installed PostgreSQL client bin directory containing pg_dump.exe and pg_restore.exe.'
}
$outputDir = Join-Path $env:LOCALAPPDATA 'PortoAjuda\ProtectedBackups'
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$archivePath = Join-Path $outputDir "portoajuda-public-schema-$stamp.dump"

& (Join-Path $pgBin 'pg_dump.exe') --format=custom --schema-only --schema=public --no-password --file $archivePath
if ($LASTEXITCODE -ne 0) {
    throw "Schema-only pg_dump failed with exit code $LASTEXITCODE."
}

$toc = @(& (Join-Path $pgBin 'pg_restore.exe') --list $archivePath)
if ($LASTEXITCODE -ne 0 -or $toc.Count -lt 10) {
    throw 'Schema archive listing validation failed.'
}

$archive = Get-Item -LiteralPath $archivePath
$hash = (Get-FileHash -LiteralPath $archivePath -Algorithm SHA256).Hash
'SCHEMA_ARCHIVE=' + $archivePath
'SCHEMA_ARCHIVE_SIZE_BYTES=' + $archive.Length
'SCHEMA_ARCHIVE_TOC_LINES=' + $toc.Count
'SCHEMA_ARCHIVE_SHA256=' + $hash
}
finally {
    foreach ($name in $pgEnvironmentNames) {
        if ($null -eq $previousPgEnvironment[$name]) {
            Remove-Item -LiteralPath "Env:$name" -ErrorAction SilentlyContinue
        } else {
            [Environment]::SetEnvironmentVariable($name, $previousPgEnvironment[$name], 'Process')
        }
    }
}
