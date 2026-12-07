@echo off
title NEXUS Companion - Windows Host
cd /d "%~dp0"

echo Starting NEXUS Air Mouse Recenter helper (port 51724)...
start "NEXUS Air Mouse Recenter" /min python "%~dp0nexus_companion.py"

echo Starting NEXUS PC Monitor Companion (TLS 47725, Discovery 47724/5353, Wi-Fi Direct)...
python "%~dp0nexus_pc_monitor.py"
pause
