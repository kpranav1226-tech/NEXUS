param(
    [switch]$Silent,
    [switch]$EnableAutoStart,
    [switch]$SkipFirewall
)

$ErrorActionPreference = "Stop"
$CompanionDir = Split-Path -Parent $MyInvocation.MyCommand.Path

$principal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
$isAdmin = $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)

if (-not $isAdmin -and -not $SkipFirewall) {
    try {
        Write-Host "Requesting Administrator privileges to configure Windows Firewall..." -ForegroundColor Yellow
        $argList = "-NoProfile -ExecutionPolicy Bypass -File `"$($MyInvocation.MyCommand.Path)`""
        if ($Silent) { $argList += " -Silent" }
        if ($EnableAutoStart) { $argList += " -EnableAutoStart" }
        Start-Process powershell -Verb RunAs -ArgumentList $argList -Wait
        exit 0
    } catch {
        Write-Host "UAC elevation unavailable in this session; installing shortcuts and skipping firewall rules." -ForegroundColor Yellow
        $SkipFirewall = $true
    }
}

Write-Host "============================================================" -ForegroundColor Green
Write-Host "  NEXUS Companion - Windows Setup" -ForegroundColor Green
Write-Host "============================================================" -ForegroundColor Green

# 1. Verify Python
$pythonCmd = Get-Command python -ErrorAction SilentlyContinue
if (-not $pythonCmd) {
    Write-Host "ERROR: Python 3.10+ was not found in PATH." -ForegroundColor Red
    Write-Host "Install Python from https://www.python.org/downloads/ and check 'Add Python to PATH'." -ForegroundColor Yellow
    if (-not $Silent) { Read-Host "Press Enter to exit" }
    exit 1
}
Write-Host "Python found: $($pythonCmd.Source)"

# 2. Verify / Install required Python packages
Write-Host "Checking Python packages (psutil, cryptography)..."
python -c "import psutil, cryptography" 2>$null
if ($LASTEXITCODE -ne 0) {
    Write-Host "Installing psutil and cryptography..."
    python -m pip install --upgrade psutil cryptography
}

# 3. Configure Windows Defender Firewall Inbound Rules (requires Admin)
if (-not $SkipFirewall -and $isAdmin) {
    $rules = @(
        @{ Name = "NEXUS Companion TLS Telemetry (TCP 47725)"; Protocol = "TCP"; Port = 47725 },
        @{ Name = "NEXUS Companion Discovery (UDP 47724)";     Protocol = "UDP"; Port = 47724 },
        @{ Name = "NEXUS Companion mDNS (UDP 5353)";           Protocol = "UDP"; Port = 5353  },
        @{ Name = "NEXUS Air Mouse Recenter (TCP 51724)";      Protocol = "TCP"; Port = 51724 }
    )

    foreach ($r in $rules) {
        Get-NetFirewallRule -DisplayName $r.Name -ErrorAction SilentlyContinue | Remove-NetFirewallRule -ErrorAction SilentlyContinue
        New-NetFirewallRule `
            -DisplayName $r.Name `
            -Direction Inbound `
            -Action Allow `
            -Protocol $r.Protocol `
            -LocalPort $r.Port `
            -Profile Private,Public `
            -Enabled True | Out-Null
        Write-Host "Firewall rule added: $($r.Name)" -ForegroundColor Cyan
    }
} else {
    Write-Host "Skipped Windows Firewall rules (run Install_NEXUS_Companion.bat as Administrator to add them)." -ForegroundColor Yellow
}

# 4. Create Desktop and Start Menu shortcuts
$launcherPath = Join-Path $CompanionDir "launch_nexus_companion.bat"
$wsh = New-Object -ComObject WScript.Shell

$desktopLnk = Join-Path ([Environment]::GetFolderPath("Desktop")) "NEXUS Companion.lnk"
$sc1 = $wsh.CreateShortcut($desktopLnk)
$sc1.TargetPath = $launcherPath
$sc1.WorkingDirectory = $CompanionDir
$sc1.Description = "Start NEXUS Windows Companion (PC Monitor + Air Mouse Recenter)"
$sc1.Save()
Write-Host "Created Desktop shortcut: $desktopLnk"

$startMenuDir = Join-Path ([Environment]::GetFolderPath("Programs")) "NEXUS Companion"
if (-not (Test-Path $startMenuDir)) { New-Item -ItemType Directory -Path $startMenuDir | Out-Null }
$startLnk = Join-Path $startMenuDir "NEXUS Companion.lnk"
$sc2 = $wsh.CreateShortcut($startLnk)
$sc2.TargetPath = $launcherPath
$sc2.WorkingDirectory = $CompanionDir
$sc2.Description = "Start NEXUS Windows Companion"
$sc2.Save()
Write-Host "Created Start Menu shortcut: $startLnk"

if ($EnableAutoStart) {
    $startupLnk = Join-Path ([Environment]::GetFolderPath("Startup")) "NEXUS Companion.lnk"
    $sc3 = $wsh.CreateShortcut($startupLnk)
    $sc3.TargetPath = $launcherPath
    $sc3.WorkingDirectory = $CompanionDir
    $sc3.WindowStyle = 7
    $sc3.Save()
    Write-Host "Enabled Windows Startup shortcut: $startupLnk"
}

Write-Host ""
Write-Host "NEXUS Companion setup complete!" -ForegroundColor Green
Write-Host "Double-click 'NEXUS Companion' on your Desktop to start." -ForegroundColor Green
if (-not $Silent) { Read-Host "Press Enter to close" }
