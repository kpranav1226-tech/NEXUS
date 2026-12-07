@echo off
title Uninstall NEXUS Companion Setup
powershell -NoProfile -ExecutionPolicy Bypass -Command "
$principal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent());
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    Start-Process powershell -Verb RunAs -ArgumentList '-NoProfile -ExecutionPolicy Bypass -Command \"Get-NetFirewallRule -DisplayName ''NEXUS*'' -ErrorAction SilentlyContinue | Remove-NetFirewallRule\"' -Wait;
} else {
    Get-NetFirewallRule -DisplayName 'NEXUS*' -ErrorAction SilentlyContinue | Remove-NetFirewallRule;
}
Remove-Item (Join-Path ([Environment]::GetFolderPath('Desktop')) 'NEXUS Companion.lnk') -ErrorAction SilentlyContinue;
Remove-Item (Join-Path ([Environment]::GetFolderPath('Startup')) 'NEXUS Companion.lnk') -ErrorAction SilentlyContinue;
Remove-Item (Join-Path ([Environment]::GetFolderPath('Programs')) 'NEXUS Companion') -Recurse -Force -ErrorAction SilentlyContinue;
Write-Host 'NEXUS Companion shortcuts and firewall rules removed.' -ForegroundColor Yellow;
"
pause
