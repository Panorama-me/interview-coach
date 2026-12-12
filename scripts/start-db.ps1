param([string]$Password = 'interview_local')
$ErrorActionPreference = 'Stop'
$runtime = Join-Path $env:LOCALAPPDATA 'InterviewCoach'
$pg = Join-Path $runtime 'pgsql'
$data = Join-Path $runtime 'pgdata'
$bin = Join-Path $pg 'bin'
$port = 55432

function Invoke-Checked {
    param([string]$Executable, [string[]]$Arguments)
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Executable exited with code $LASTEXITCODE" }
}

function Get-Archive {
    param([string]$Uri, [string]$Path, [string]$Hash)
    if (!(Test-Path -LiteralPath $Path) -or (Get-FileHash -LiteralPath $Path).Hash -ne $Hash) {
        Write-Host "Downloading $(Split-Path -Leaf $Path)..."
        Invoke-Checked 'curl.exe' @('-fsSL', '--retry', '2', '--max-time', '300', $Uri, '-o', $Path)
    }
    if ((Get-FileHash -LiteralPath $Path).Hash -ne $Hash) { throw "SHA-256 mismatch for $Path" }
}

New-Item -ItemType Directory -Path $runtime -Force | Out-Null
$postgres = Join-Path $bin 'postgres.exe'
if (!(Test-Path -LiteralPath $postgres) -or !(Test-Path -LiteralPath (Join-Path $pg 'lib\vector.dll'))) {
    $serverArchive = Join-Path $runtime 'postgres-17.12.zip'
    $vectorArchive = Join-Path $runtime 'pgvector-0.8.6.zip'
    Get-Archive 'https://get.enterprisedb.com/postgresql/postgresql-17.12-3-windows-x64-binaries.zip' $serverArchive `
        '6AE2465747D38647B156AD2465B16A3E463E88E4B22BD8E154333144C7B04EF4'
    Get-Archive 'https://github.com/andreiramani/pgvector_pgsql_windows/releases/download/0.8.6_17/vector.v0.8.6-pg17.zip' $vectorArchive `
        '420388E9E9F05D92F06D6967CE8772483629B27A66CA9255925FA0FDD445438E'
    Invoke-Checked 'tar.exe' @('-xf', $serverArchive, '-C', $runtime)
    if ((Get-AuthenticodeSignature -LiteralPath $postgres).Status -ne 'Valid') {
        throw 'PostgreSQL binary signature verification failed.'
    }
    Invoke-Checked 'tar.exe' @('-xf', $vectorArchive, '-C', $pg)
}

if (!(Test-Path -LiteralPath (Join-Path $data 'PG_VERSION'))) {
    $passwordFile = Join-Path $runtime ('init-password-' + [guid]::NewGuid() + '.txt')
    try {
        [IO.File]::WriteAllText($passwordFile, $Password, [Text.UTF8Encoding]::new($false))
        Invoke-Checked (Join-Path $bin 'initdb.exe') @('-D', $data, '-U', 'interview', '-A', 'scram-sha-256',
            "--pwfile=$passwordFile", '--encoding=UTF8', '--locale=C')
    } finally {
        if (Test-Path -LiteralPath $passwordFile) { Remove-Item -LiteralPath $passwordFile }
    }
}

$pgctl = Join-Path $bin 'pg_ctl.exe'
& $pgctl -D $data status | Out-Null
if ($LASTEXITCODE -ne 0) {
    # Give PostgreSQL its own console so closing start.cmd cannot shut it down.
    # Wait for pg_ctl only. Start-Process -Wait also waits for the database server.
    Write-Host 'Starting local PostgreSQL...'
    $log = Join-Path $runtime 'postgres.log'
    $ctlArgs = '-D "{0}" -l "{1}" -o "-h 127.0.0.1 -p {2}" -w -t 30 start' -f $data, $log, $port
    $ctl = Start-Process -FilePath $pgctl -ArgumentList $ctlArgs -WindowStyle Hidden -PassThru
    if (!$ctl.WaitForExit(35000) -or $ctl.ExitCode -ne 0) {
        throw "PostgreSQL could not start on port $port. Check $log"
    }
}
$oldPassword = $env:PGPASSWORD
$oldTimeout = $env:PGCONNECT_TIMEOUT
try {
    $env:PGPASSWORD = $Password
    $env:PGCONNECT_TIMEOUT = '5'
    $params = @('-h', '127.0.0.1', '-p', "$port", '-U', 'interview', '-w')
    $psql = Join-Path $bin 'psql.exe'
    $exists = & $psql @params -d postgres -At -v ON_ERROR_STOP=1 -c "SELECT 1 FROM pg_database WHERE datname='interview_coach';"
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL could not be reached with the configured credentials.' }
    if ($exists -ne '1') {
        Invoke-Checked (Join-Path $bin 'createdb.exe') ($params + @('interview_coach'))
    }
} finally {
    $env:PGPASSWORD = $oldPassword
    $env:PGCONNECT_TIMEOUT = $oldTimeout
}
