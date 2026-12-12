param([switch]$SkipBuild, [switch]$Restart, [switch]$NoBrowser)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$backend = Join-Path $root 'backend'
$jar = Join-Path $backend 'target\interview-coach-1.0.0.jar'
$config = Join-Path $root '.env.local'

if (Test-Path -LiteralPath $config) {
    Get-Content -LiteralPath $config -Encoding utf8 | ForEach-Object {
        if ($_ -match '^\s*((?:DASHSCOPE|INTERVIEW)_[A-Z0-9_]+)\s*=\s*(.*)$' -and $Matches[2].Trim()) {
            [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim(), 'Process')
        }
    }
}
$preferredPort = if ($env:INTERVIEW_PORT) { $env:INTERVIEW_PORT } else { '8090' }
[int]$basePort = 0
if (![int]::TryParse($preferredPort, [ref]$basePort) -or $basePort -lt 1024 -or $basePort -gt 65535) {
    throw 'INTERVIEW_PORT must be an integer between 1024 and 65535.'
}

function Find-InterviewPort {
    $ports = $basePort..([Math]::Min($basePort + 10, 65535))
    $jarArgument = '(?i)(?:^|\s)-jar\s+(?:"{0}"|{0})(?:\s|$)' -f [regex]::Escape($jar)
    $listeners = @(Get-NetTCPConnection -State Listen -ErrorAction Stop |
        Where-Object { $_.LocalPort -in $ports })
    $occupied = @{}
    foreach ($listener in $listeners) {
        $port = [int]$listener.LocalPort
        $occupied[$port] = $true
        if ($listener.LocalAddress -notin @('127.0.0.1', '0.0.0.0', '::')) {
            continue
        }
        $owner = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
        if ($owner -and $owner.Name -in @('java.exe', 'javaw.exe') -and $owner.CommandLine -match $jarArgument) {
            return [pscustomobject]@{ Port = $port; ProcessId = $owner.ProcessId }
        }
    }
    foreach ($port in $ports) {
        if (!$occupied.ContainsKey($port)) {
            return [pscustomobject]@{ Port = $port; ProcessId = $null }
        }
    }
    throw "Ports $basePort to $($ports[-1]) are occupied. Set INTERVIEW_PORT in .env.local to use another range."
}

function Wait-InterviewReady {
    param([string]$Url, [int]$ProcessId, [string]$ErrorLog, [int]$TimeoutSeconds = 60)
    Write-Host "Checking $($Url)api/status (PID $ProcessId)..."
    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
    $nextNotice = [DateTime]::UtcNow.AddSeconds(5)
    do {
        if (!(Get-Process -Id $ProcessId -ErrorAction SilentlyContinue)) {
            throw "Backend exited. Check $ErrorLog and the backend log in .runtime."
        }
        try {
            $status = Invoke-RestMethod -Uri ($Url + 'api/status') -TimeoutSec 2
            if ($status.models.chat -and $status.index.documents -gt 0) {
                return
            }
        } catch {
            # Spring Boot is still starting or the listener is not ready.
        }
        if ([DateTime]::UtcNow -ge $nextNotice) {
            Write-Host 'Waiting for the backend and database connection...'
            $nextNotice = [DateTime]::UtcNow.AddSeconds(5)
        }
        Start-Sleep -Milliseconds 450
    } while ([DateTime]::UtcNow -lt $deadline)
    throw "No healthy response from $($Url)api/status. Check PostgreSQL and .runtime logs. To restart this backend, run .\start.cmd -Restart -SkipBuild"
}

function Open-Interview {
    param([string]$Url)
    Write-Host "Interview Studio  $Url"
    if (!$NoBrowser) {
        try {
            Start-Process -FilePath $Url
        } catch {
            Write-Host 'Open the address above in your browser.'
        }
    }
}

$hash = [Security.Cryptography.SHA256]::Create()
try {
    $projectHash = [BitConverter]::ToString($hash.ComputeHash([Text.Encoding]::UTF8.GetBytes($root.ToUpperInvariant())))
} finally {
    $hash.Dispose()
}
$launchLock = [Threading.Mutex]::new($false, ('Local\InterviewCoach-' + $projectHash.Substring(0, 23)))
$locked = $false
try {
    try {
        $locked = $launchLock.WaitOne(0)
        if (!$locked) {
            Write-Host 'Another launch is in progress. Waiting for it to finish...'
            $locked = $launchLock.WaitOne([TimeSpan]::FromSeconds(15))
        }
    } catch [Threading.AbandonedMutexException] {
        $locked = $true
    }
    if (!$locked) {
        throw 'Another launch is still in progress. Check its console before retrying.'
    }

    Write-Host "Checking for a running backend on port $basePort and nearby ports..."
    $target = Find-InterviewPort
    $port = $target.Port
    $url = "http://127.0.0.1:$port/"
    $runtime = Join-Path $root '.runtime'
    $outputLog = Join-Path $runtime "backend-$port.log"
    $errorLog = Join-Path $runtime "backend-$port.error.log"

    # PostgreSQL may have stopped while the JVM is still listening.
    if (!$env:INTERVIEW_DB_URL) {
        Write-Host 'Checking local PostgreSQL on port 55432...'
        $dbPassword = if ($env:INTERVIEW_DB_PASSWORD) { $env:INTERVIEW_DB_PASSWORD } else { 'interview_local' }
        & (Join-Path $root 'scripts\start-db.ps1') -Password $dbPassword
    } else {
        Write-Host 'Using the database configured by INTERVIEW_DB_URL.'
    }

    if ($target.ProcessId -and !$Restart) {
        Wait-InterviewReady -Url $url -ProcessId $target.ProcessId -ErrorLog $errorLog -TimeoutSeconds 20
        Write-Host 'Reusing the running Interview Studio.'
        Open-Interview -Url $url
        return
    }
    if ($target.ProcessId) {
        Stop-Process -Id $target.ProcessId
        Wait-Process -Id $target.ProcessId -Timeout 12 -ErrorAction SilentlyContinue
        if (Get-Process -Id $target.ProcessId -ErrorAction SilentlyContinue) {
            throw "Could not stop Interview Studio (PID $($target.ProcessId))."
        }
    }

    if (!$SkipBuild -or !(Test-Path -LiteralPath $jar)) {
        Write-Host 'Building the frontend and backend...'
        Push-Location (Join-Path $root 'frontend')
        try {
            if (!(Test-Path -LiteralPath 'node_modules/echarts/package.json') -or !(Test-Path -LiteralPath 'node_modules/vite/package.json')) {
                & npm.cmd ci --no-audit --no-fund
                if ($LASTEXITCODE -ne 0) { throw 'npm ci failed.' }
            }
            & npm.cmd run build
            if ($LASTEXITCODE -ne 0) { throw 'Vue build failed.' }
        } finally {
            Pop-Location
        }
        Push-Location $backend
        try {
            & mvn.cmd -B -ntp -DskipTests package
            if ($LASTEXITCODE -ne 0) { throw 'Spring Boot package failed.' }
        } finally {
            Pop-Location
        }
    }

    if ($port -ne $basePort) {
        Write-Host "Port $basePort is occupied. Starting on port $port."
    }
    New-Item -ItemType Directory -Path $runtime -Force | Out-Null
    $env:INTERVIEW_PORT = [string]$port
    $java = (Get-Command java.exe -ErrorAction Stop).Source
    $launch = @{
        FilePath = $java
        ArgumentList = @('-jar', ('"' + $jar + '"'))
        WorkingDirectory = $root
        WindowStyle = 'Hidden'
        PassThru = $true
        RedirectStandardOutput = $outputLog
        RedirectStandardError = $errorLog
    }
    $server = Start-Process @launch
    Wait-InterviewReady -Url $url -ProcessId $server.Id -ErrorLog $errorLog
    Open-Interview -Url $url
} finally {
    if ($locked) {
        $launchLock.ReleaseMutex()
    }
    $launchLock.Dispose()
}
