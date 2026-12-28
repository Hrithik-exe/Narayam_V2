<#
.SYNOPSIS
  Starts Narayam for development on Windows.
.DESCRIPTION
  Default: backend (mvn spring-boot:run) and the Vite dev server together.
  -BuiltUi: builds the frontend and serves it from the backend only.
  -InstallDeps: runs "npm ci" first (does not change package-lock.json).
  -DataDir: dev database folder. Default: NARAYAM_DATA_DIR, else %LOCALAPPDATA%\Narayam-dev.
  Press Ctrl+C to stop.
#>
[CmdletBinding()]
param(
    [switch]$BuiltUi,
    [switch]$InstallDeps,
    [string]$DataDir
)

$ErrorActionPreference = 'Stop'
$requiredJava = 25
$minimumNode = [version]'22.22.0'

function Stop-Dev([string]$Message) {
    Write-Host ''
    Write-Host "ERROR: $Message" -ForegroundColor Red
    exit 1
}

# Runs a native program and returns its output. Windows PowerShell 5.1 treats stderr
# text as an error under 'Stop', and "java -version" writes to stderr.
function Get-ToolOutput([string]$Path, [string[]]$Arguments) {
    $ErrorActionPreference = 'Continue'
    (& $Path @Arguments 2>&1 | ForEach-Object { "$_" }) -join "`n"
}

function Find-Tool([string[]]$Names) {
    foreach ($name in $Names) {
        $found = Get-Command $name -CommandType Application -ErrorAction SilentlyContinue |
            Select-Object -First 1
        if ($found) { return $found.Source }
    }
    return $null
}

function Test-PortInUse([int]$Port) {
    foreach ($address in @('127.0.0.1', '::1')) {
        $ip = [System.Net.IPAddress]::Parse($address)
        $client = $null
        try {
            $client = New-Object System.Net.Sockets.TcpClient($ip.AddressFamily)
            if ($client.ConnectAsync($ip, $Port).Wait(500) -and $client.Connected) { return $true }
        } catch {
            # Refused, or IPv6 is turned off: nothing is listening on this address
        } finally {
            if ($client) { $client.Close() }
        }
    }
    return $false
}

# Remembers every process started under ours, so it can still be stopped if its parent dies first.
function Update-Tracked([hashtable]$Tracked) {
    if (-not (Get-Command Get-CimInstance -ErrorAction SilentlyContinue)) { return }
    $all = @(Get-CimInstance Win32_Process -Property ProcessId, ParentProcessId)
    do {
        $added = $false
        foreach ($item in $all) {
            $id = [int]$item.ProcessId
            if ($Tracked.ContainsKey([int]$item.ParentProcessId) -and -not $Tracked.ContainsKey($id)) {
                $process = Get-Process -Id $id -ErrorAction SilentlyContinue
                if ($process) {
                    $Tracked[$id] = $process
                    $added = $true
                }
            }
        }
    } while ($added)
}

function Add-Tracked([hashtable]$Tracked, $Process) {
    $null = $Process.Handle
    $Tracked[$Process.Id] = $Process
}

function Stop-Tracked([hashtable]$Tracked) {
    $ErrorActionPreference = 'Continue'
    # Ctrl+C reaches the children too; give the backend time to close the database.
    $deadline = (Get-Date).AddSeconds(10)
    while ((Get-Date) -lt $deadline -and @($Tracked.Values | Where-Object { -not $_.HasExited }).Count) {
        Start-Sleep -Milliseconds 300
    }
    foreach ($process in @($Tracked.Values)) {
        if ($process.HasExited) { continue }
        if (Get-Command taskkill.exe -ErrorAction SilentlyContinue) {
            & taskkill.exe /PID $process.Id /T /F 2>&1 | Out-Null
        } else {
            Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
        }
    }
}

# ---- Paths and ports ----
if (-not $PSScriptRoot) { Stop-Dev 'Run this as a script file: scripts\dev.ps1' }
$root = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $root 'backend'
$frontend = Join-Path $root 'frontend'
$appYml = Join-Path $backend 'src/main/resources/application.yml'
$viteConfig = Join-Path $frontend 'vite.config.ts'
foreach ($file in @($appYml, $viteConfig, (Join-Path $backend 'pom.xml'), (Join-Path $frontend 'package.json'))) {
    if (-not (Test-Path $file)) { Stop-Dev "Missing $file. Keep dev.ps1 in the scripts folder of the repo." }
}

$yml = Get-Content -Raw $appYml
if ($yml -notmatch '(?m)^server:\s*\r?\n(?:[ \t]+.*\r?\n)*?[ \t]+port:\s*(\d+)') {
    Stop-Dev "Could not read server.port from $appYml"
}
$backendPort = [int]$Matches[1]
$vite = Get-Content -Raw $viteConfig
$vitePort = 5173
if ($vite -match '\bport\s*:\s*(\d+)') { $vitePort = [int]$Matches[1] }

# ---- Java ----
$javaHelp = "Install Eclipse Temurin JDK $requiredJava, set JAVA_HOME to its folder, " +
    'put %JAVA_HOME%\bin first in PATH, then open a new window.'
if ($env:JAVA_HOME) {
    $java = Join-Path $env:JAVA_HOME 'bin/java.exe'
    if (-not (Test-Path $java)) { $java = Join-Path $env:JAVA_HOME 'bin/java' }
    if (-not (Test-Path $java)) { Stop-Dev "JAVA_HOME is '$env:JAVA_HOME' but it has no bin\java. $javaHelp" }
    $javaFrom = 'JAVA_HOME'
} else {
    $java = Find-Tool @('java.exe', 'java')
    if (-not $java) { Stop-Dev "Java was not found. $javaHelp" }
    $javaFrom = 'PATH'
}
$javaText = Get-ToolOutput $java @('-version')
if ($javaText -notmatch 'version "(\d+)(?:\.(\d+))?') { Stop-Dev "Could not read the Java version from $java" }
$major = [int]$Matches[1]
if ($major -eq 1) { $major = [int]$Matches[2] }
if ($major -ne $requiredJava) {
    Stop-Dev "Java $major found through $javaFrom ($java), but JDK $requiredJava is required. $javaHelp"
}
$javac = Join-Path (Split-Path -Parent $java) 'javac'
if ($env:JAVA_HOME -and -not ((Test-Path "$javac.exe") -or (Test-Path $javac))) {
    Stop-Dev "JAVA_HOME points to a runtime without a compiler. $javaHelp"
}

# ---- Maven ----
$wrapper = Join-Path $backend 'mvnw.cmd'
if (Test-Path $wrapper) { $mvn = $wrapper } else { $mvn = Find-Tool @('mvn.cmd', 'mvn') }
if (-not $mvn) { Stop-Dev 'Maven was not found. Install Apache Maven and add its bin folder to PATH.' }

# ---- Node and npm ----
$nodeHelp = "Install Node 24 LTS (at least $minimumNode), then open a new window."
$node = Find-Tool @('node.exe', 'node')
if (-not $node) { Stop-Dev "Node was not found. $nodeHelp" }
$nodeText = (Get-ToolOutput $node @('--version')).Trim()
if ($nodeText -notmatch '^v(\d+\.\d+\.\d+)') { Stop-Dev "Could not read the Node version. $nodeHelp" }
if ([version]$Matches[1] -lt $minimumNode) { Stop-Dev "Node $nodeText is too old. $nodeHelp" }
$npm = Find-Tool @('npm.cmd', 'npm')
if (-not $npm) { Stop-Dev "npm was not found. $nodeHelp" }

# ---- Ports ----
$ports = @($backendPort)
if (-not $BuiltUi) { $ports += $vitePort }
foreach ($port in $ports) {
    if (Test-PortInUse $port) {
        Stop-Dev ("Port $port is already in use. Close the other Narayam or dev server first. " +
            "To find it: netstat -ano | findstr :$port")
    }
}

# ---- Data folder (never inside the repo, never the real app data) ----
if (-not $DataDir) { $DataDir = $env:NARAYAM_DATA_DIR }
if (-not $DataDir) {
    if (-not $env:LOCALAPPDATA) { Stop-Dev 'LOCALAPPDATA is not set. Pass -DataDir <folder>.' }
    $DataDir = Join-Path $env:LOCALAPPDATA 'Narayam-dev'
}
$DataDir = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($DataDir)
$DataDir = [System.IO.Path]::GetFullPath($DataDir).TrimEnd('\', '/')
$separator = [System.IO.Path]::DirectorySeparatorChar
if (($DataDir + $separator).StartsWith($root + $separator, [System.StringComparison]::OrdinalIgnoreCase)) {
    Stop-Dev "The data folder must be outside the repo: $DataDir"
}
if ($env:LOCALAPPDATA -and $DataDir -eq (Join-Path $env:LOCALAPPDATA 'Narayam')) {
    Stop-Dev "That is the real app's data folder. Choose another one for development."
}

# ---- Frontend packages ----
if ($InstallDeps) {
    Write-Host 'Installing frontend packages (npm ci)...'
    Push-Location $frontend
    try {
        & $npm ci
        if ($LASTEXITCODE -ne 0) { Stop-Dev 'npm ci failed. Read the npm output above.' }
    } finally {
        Pop-Location
    }
}
if (-not (Test-Path (Join-Path $frontend 'node_modules/vite/bin/vite.js'))) {
    Stop-Dev 'Frontend packages are missing. Run: scripts\dev.ps1 -InstallDeps'
}
if ($BuiltUi) {
    Write-Host 'Building the frontend...'
    Push-Location $frontend
    try {
        & $npm run build
        if ($LASTEXITCODE -ne 0) { Stop-Dev 'The frontend build failed. Read the output above.' }
    } finally {
        Pop-Location
    }
}

# ---- Start ----
New-Item -ItemType Directory -Force -Path $DataDir | Out-Null
# An empty input file stops "Terminate batch job (Y/N)?" from waiting after Ctrl+C.
$noInput = Join-Path $DataDir 'dev-no-input.txt'
Set-Content -Path $noInput -Value $null

$tracked = @{}
$previousDataDir = $env:NARAYAM_DATA_DIR
$exitCode = 0
try {
    $env:NARAYAM_DATA_DIR = $DataDir
    Write-Host "Dev data folder: $DataDir"
    Write-Host 'Starting the backend. The first run downloads libraries and can take several minutes.'
    $mavenLine = "`"$mvn`" -B -Dmaven.test.skip=true " +
        '-Dspring-boot.run.jvmArguments=--enable-native-access=ALL-UNNAMED spring-boot:run'
    $shell = $env:ComSpec
    if (-not $shell) { Stop-Dev 'ComSpec is not set. This script is for Windows.' }
    $server = Start-Process -FilePath $shell -ArgumentList "/d /s /c `"$mavenLine`"" `
        -WorkingDirectory $backend -NoNewWindow -PassThru -RedirectStandardInput $noInput
    Add-Tracked $tracked $server

    $deadline = (Get-Date).AddMinutes(15)
    while (-not (Test-PortInUse $backendPort)) {
        Update-Tracked $tracked
        if ($server.HasExited) { throw 'The backend stopped while starting. Read the Maven output above.' }
        if ((Get-Date) -gt $deadline) { throw 'The backend did not start within 15 minutes.' }
        Start-Sleep -Seconds 1
    }

    $web = $null
    if (-not $BuiltUi) {
        $web = Start-Process -FilePath $node `
            -ArgumentList "node_modules/vite/bin/vite.js --port $vitePort --strictPort" `
            -WorkingDirectory $frontend -NoNewWindow -PassThru
        Add-Tracked $tracked $web
        while (-not (Test-PortInUse $vitePort)) {
            Update-Tracked $tracked
            if ($web.HasExited) { throw 'Vite stopped while starting. Read its output above.' }
            Start-Sleep -Seconds 1
        }
    }

    Write-Host ''
    Write-Host "Backend: http://127.0.0.1:$backendPort" -ForegroundColor Green
    if ($web) {
        Write-Host "Frontend: http://localhost:$vitePort" -ForegroundColor Green
        if ($vite -notmatch '\bproxy\b') {
            Write-Host ('WARNING: vite.config.ts has no /api proxy, so setup and login will not work ' +
                'on the Vite address. Use -BuiltUi until the proxy is added.') -ForegroundColor Yellow
        }
    }
    Write-Host 'Press Ctrl+C to stop.'

    while (-not $server.HasExited -and -not ($web -and $web.HasExited)) {
        Update-Tracked $tracked
        Start-Sleep -Seconds 2
    }
    Write-Host 'A server stopped. Shutting down the other one.'
    $exitCode = 1
} catch {
    Write-Host ''
    Write-Host "ERROR: $($_.Exception.Message)" -ForegroundColor Red
    $exitCode = 1
} finally {
    Update-Tracked $tracked
    Stop-Tracked $tracked
    $env:NARAYAM_DATA_DIR = $previousDataDir
    Remove-Item $noInput -ErrorAction SilentlyContinue
    Write-Host 'Stopped.'
}
exit $exitCode
