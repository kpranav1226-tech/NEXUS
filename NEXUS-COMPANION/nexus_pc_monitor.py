"""
NEXUS PC Monitor — Windows Companion Server
Collects real Windows system telemetry (CPU, GPU, RAM, Storage, Network, Battery,
Processes, Hardware Info, and real Thermal/Fan sensors when exposed) and serves
it over a TLS-encrypted, token-authenticated TCP JSON-lines protocol.

Never fabricates or estimates missing sensor readings.
"""

from __future__ import annotations

import argparse
import datetime
import hashlib
import ipaddress
import json
import os
import platform
import secrets
import shutil
import socket
import ssl
import subprocess
import sys
import threading
import time
import winreg
from pathlib import Path
from typing import Any

import psutil
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.x509.oid import NameOID

BASE_DIR = Path(__file__).resolve().parent
CERT_DIR = BASE_DIR / "certs"
CERT_FILE = CERT_DIR / "nexus_monitor.crt"
KEY_FILE = CERT_DIR / "nexus_monitor.key"
CONFIG_FILE = BASE_DIR / "pairing_config.json"

DEFAULT_PORT = 47725
APP_VERSION = "1.0.0"


def _local_ipv4_addresses() -> list[str]:
    ips: list[str] = []
    try:
        for iface, addrs in psutil.net_if_addrs().items():
            for addr in addrs:
                ip = addr.address
                if (
                    addr.family == socket.AF_INET
                    and not ip.startswith("127.")
                    and not ip.startswith("169.254.")
                ):
                    # Prefer standard LAN ranges (192.168., 10., 172.16-31.) first
                    if ip.startswith("192.168.") or ip.startswith("10."):
                        ips.insert(0, ip)
                    else:
                        ips.append(ip)
    except Exception:
        pass
    if not ips:
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            s.connect(("8.8.8.8", 80))
            ips.append(s.getsockname()[0])
            s.close()
        except Exception:
            ips.append("127.0.0.1")
    return ips


def ensure_tls_certificate() -> tuple[Path, Path, str]:
    """Create a self-signed TLS certificate if absent and return (cert, key, sha256_hex)."""
    CERT_DIR.mkdir(parents=True, exist_ok=True)
    if not CERT_FILE.exists() or not KEY_FILE.exists():
        key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
        hostname = socket.gethostname()
        subject = issuer = x509.Name(
            [
                x509.NameAttribute(NameOID.ORGANIZATION_NAME, "NEXUS Companion"),
                x509.NameAttribute(NameOID.COMMON_NAME, hostname),
            ]
        )
        san_entries: list[x509.GeneralName] = [
            x509.DNSName(hostname),
            x509.DNSName("localhost"),
            x509.IPAddress(ipaddress.ip_address("127.0.0.1")),
        ]
        for ip_str in _local_ipv4_addresses():
            try:
                san_entries.append(x509.IPAddress(ipaddress.ip_address(ip_str)))
            except ValueError:
                pass

        now = datetime.datetime.now(datetime.timezone.utc)
        cert = (
            x509.CertificateBuilder()
            .subject_name(subject)
            .issuer_name(issuer)
            .public_key(key.public_key())
            .serial_number(x509.random_serial_number())
            .not_valid_before(now - datetime.timedelta(minutes=5))
            .not_valid_after(now + datetime.timedelta(days=1825))
            .add_extension(x509.SubjectAlternativeName(san_entries), critical=False)
            .sign(key, hashes.SHA256())
        )
        KEY_FILE.write_bytes(
            key.private_bytes(
                encoding=serialization.Encoding.PEM,
                format=serialization.PrivateFormat.TraditionalOpenSSL,
                encryption_algorithm=serialization.NoEncryption(),
            )
        )
        CERT_FILE.write_bytes(cert.public_bytes(serialization.Encoding.PEM))

    loaded_cert = x509.load_pem_x509_certificate(CERT_FILE.read_bytes())
    fingerprint = loaded_cert.fingerprint(hashes.SHA256()).hex().upper()
    return CERT_FILE, KEY_FILE, fingerprint


class PairingManager:
    """Manages pairing token and authorized/revoked Android devices."""

    def __init__(self, path: Path = CONFIG_FILE) -> None:
        self.path = path
        self._lock = threading.Lock()
        self._mtime = 0.0
        self.data = self._load_or_init()

    def _load_or_init(self) -> dict[str, Any]:
        if self.path.exists():
            try:
                self._mtime = self.path.stat().st_mtime
                data = json.loads(self.path.read_text(encoding="utf-8"))
                if isinstance(data, dict) and data.get("token"):
                    data.setdefault("devices", {})
                    return data
            except Exception:
                pass
        data = {
            "token": secrets.token_urlsafe(24),
            "createdAt": int(time.time()),
            "devices": {},
        }
        self._save(data)
        return data

    def _refresh_if_changed(self) -> None:
        try:
            if self.path.exists():
                m = self.path.stat().st_mtime
                if m > self._mtime:
                    self._mtime = m
                    self.data = json.loads(self.path.read_text(encoding="utf-8"))
        except Exception:
            pass

    def _save(self, data: dict[str, Any]) -> None:
        self.path.write_text(json.dumps(data, indent=2), encoding="utf-8")
        try:
            self._mtime = self.path.stat().st_mtime
        except Exception:
            pass

    @property
    def token(self) -> str:
        with self._lock:
            return str(self.data["token"])

    def rotate_token(self) -> str:
        with self._lock:
            self.data["token"] = secrets.token_urlsafe(24)
            self._save(self.data)
            return str(self.data["token"])

    def authenticate(self, token: str | None, device_id: str | None, device_name: str | None) -> tuple[bool, str]:
        if not token:
            return False, "MISSING_TOKEN"
        with self._lock:
            self._refresh_if_changed()
            if not secrets.compare_digest(str(token), str(self.data["token"])):
                return False, "INVALID_TOKEN"
            dev_id = (device_id or "unknown-device").strip()[:64]
            devices = self.data.setdefault("devices", {})
            existing = devices.get(dev_id)
            if existing and existing.get("revoked"):
                return False, "DEVICE_REVOKED"
            now = int(time.time())
            if not existing:
                devices[dev_id] = {
                    "deviceId": dev_id,
                    "deviceName": (device_name or "Android Device")[:64],
                    "pairedAt": now,
                    "lastSeenAt": now,
                    "revoked": False,
                }
            else:
                existing["lastSeenAt"] = now
                if device_name:
                    existing["deviceName"] = device_name[:64]
            self._save(self.data)
            return True, "OK"

    def revoke_device(self, device_id: str) -> bool:
        with self._lock:
            dev = self.data.get("devices", {}).get(device_id)
            if not dev:
                return False
            dev["revoked"] = True
            self._save(self.data)
            return True

    def list_devices(self) -> list[dict[str, Any]]:
        with self._lock:
            return list(self.data.get("devices", {}).values())


def _run_powershell_json(script: str, timeout: float = 3.5) -> tuple[Any, str]:
    """Run a PowerShell snippet returning JSON; returns (parsed_or_none, status_tag)."""
    try:
        proc = subprocess.run(
            ["powershell", "-NoProfile", "-NonInteractive", "-Command", script],
            capture_output=True,
            text=True,
            timeout=timeout,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        stderr = (proc.stderr or "").strip()
        stdout = (proc.stdout or "").strip()
        if proc.returncode != 0:
            lower = stderr.lower()
            if "access" in lower and "denied" in lower:
                return None, "ACCESS_DENIED"
            if "invalid namespace" in lower or "not supported" in lower:
                return None, "UNSUPPORTED"
            return None, "UNAVAILABLE"
        if not stdout:
            return None, "UNAVAILABLE"
        return json.loads(stdout), "AVAILABLE"
    except subprocess.TimeoutExpired:
        return None, "READ_ERROR"
    except Exception:
        return None, "READ_ERROR"


class StaticHardwareProbe:
    """Collects static hardware metadata once at startup."""

    def __init__(self) -> None:
        self.cpu_model = self._read_cpu_model()
        self.hostname = socket.gethostname()
        self.os_name = f"{platform.system()} {platform.release()}"
        self.os_version = platform.version()
        self.architecture = platform.machine()
        self.motherboard = "Unavailable"
        self.bios = "Unavailable"
        self.ram_spec = "Unavailable"
        self.gpu_adapters: list[dict[str, Any]] = []
        self._load_cim_static()

    def _read_cpu_model(self) -> str:
        try:
            with winreg.OpenKey(
                winreg.HKEY_LOCAL_MACHINE,
                r"HARDWARE\DESCRIPTION\System\CentralProcessor\0",
            ) as key:
                val, _ = winreg.QueryValueEx(key, "ProcessorNameString")
                if val and str(val).strip():
                    return " ".join(str(val).split())
        except Exception:
            pass
        return platform.processor() or "Unknown CPU"

    def _load_cim_static(self) -> None:
        ps = """
$board = Get-CimInstance Win32_BaseBoard -ErrorAction SilentlyContinue | Select-Object -First 1 Manufacturer, Product
$bios = Get-CimInstance Win32_BIOS -ErrorAction SilentlyContinue | Select-Object -First 1 Manufacturer, SMBIOSBIOSVersion
$gpus = @(Get-CimInstance Win32_VideoController -ErrorAction SilentlyContinue | Select-Object Name, DriverVersion, AdapterRAM)
$mem = @(Get-CimInstance Win32_PhysicalMemory -ErrorAction SilentlyContinue | Select-Object Speed, Capacity, Manufacturer)
@{
  board = $board
  bios = $bios
  gpus = $gpus
  mem = $mem
} | ConvertTo-Json -Depth 4 -Compress
"""
        data, status = _run_powershell_json(ps, timeout=6.0)
        if status != "AVAILABLE" or not isinstance(data, dict):
            return
        board = data.get("board") or {}
        if isinstance(board, dict) and (board.get("Manufacturer") or board.get("Product")):
            self.motherboard = f"{board.get('Manufacturer', '')} {board.get('Product', '')}".strip()
        bios = data.get("bios") or {}
        if isinstance(bios, dict) and (bios.get("Manufacturer") or bios.get("SMBIOSBIOSVersion")):
            self.bios = f"{bios.get('Manufacturer', '')} {bios.get('SMBIOSBIOSVersion', '')}".strip()
        gpus = data.get("gpus") or []
        if isinstance(gpus, dict):
            gpus = [gpus]
        for g in gpus:
            if isinstance(g, dict) and g.get("Name"):
                vram_bytes = g.get("AdapterRAM") or 0
                try:
                    vram_mb = round(int(vram_bytes) / (1024 * 1024), 1) if int(vram_bytes) > 0 else None
                except Exception:
                    vram_mb = None
                self.gpu_adapters.append(
                    {
                        "name": str(g.get("Name")),
                        "driverVersion": str(g.get("DriverVersion") or "Unknown"),
                        "adapterRamMb": vram_mb,
                    }
                )
        mem = data.get("mem") or []
        if isinstance(mem, dict):
            mem = [mem]
        if mem:
            speeds = sorted({str(m.get("Speed")) for m in mem if m.get("Speed")})
            slots = len(mem)
            speed_str = f"{'/'.join(speeds)} MHz" if speeds else "Unknown speed"
            self.ram_spec = f"{slots} module(s) @ {speed_str}"


class TelemetryCollector:
    """Thread-safe Windows telemetry collector with rate calculation and honest sensor status."""

    def __init__(self) -> None:
        self.static = StaticHardwareProbe()
        self._lock = threading.Lock()
        # Prime psutil CPU counters
        psutil.cpu_percent(interval=None)
        psutil.cpu_percent(interval=None, percpu=True)
        self._last_net = psutil.net_io_counters()
        self._last_disk = psutil.disk_io_counters()
        self._last_ts = time.monotonic()
        self._nvidia_smi = shutil.which("nvidia-smi")
        self._cached_slow: dict[str, Any] = {}
        self._last_slow_ts = 0.0

    def _probe_thermals_and_fans(self) -> dict[str, Any]:
        """Probe real thermal/fan sensors in a single PowerShell invocation. Never fabricates temperatures."""
        ps = """
$result = @{ source = 'NONE'; cpuTempC = $null; cpuTempStatus = 'UNAVAILABLE'; gpuTempC = $null; gpuTempStatus = 'UNAVAILABLE'; fans = @(); fanStatus = 'UNAVAILABLE' }
foreach ($ns in @('root\\LibreHardwareMonitor', 'root\\OpenHardwareMonitor')) {
  try {
    $s = @(Get-CimInstance -Namespace $ns -ClassName Sensor -ErrorAction Stop | Where-Object { $_.SensorType -eq 'Temperature' -or $_.SensorType -eq 'Fan' } | Select-Object Name, SensorType, Value)
    if ($s.Count -gt 0) {
      $result.source = $ns
      foreach ($item in $s) {
        if ($null -eq $item.Value) { continue }
        if ($item.SensorType -eq 'Temperature') {
          $n = ($item.Name + '').ToLower()
          if ($null -eq $result.cpuTempC -and ($n -like '*cpu*' -or $n -like '*package*' -or $n -like '*core*')) {
            $result.cpuTempC = [math]::Round([double]$item.Value, 1)
            $result.cpuTempStatus = 'AVAILABLE'
          } elseif ($null -eq $result.gpuTempC -and $n -like '*gpu*') {
            $result.gpuTempC = [math]::Round([double]$item.Value, 1)
            $result.gpuTempStatus = 'AVAILABLE'
          }
        } elseif ($item.SensorType -eq 'Fan') {
          $result.fans += @{ name = $item.Name; rpm = [math]::Round([double]$item.Value) }
          $result.fanStatus = 'AVAILABLE'
        }
      }
      $result | ConvertTo-Json -Depth 4 -Compress
      exit 0
    }
  } catch {}
}
try {
  $t = @(Get-CimInstance -Namespace 'root/WMI' -ClassName MSAcpi_ThermalZoneTemperature -ErrorAction Stop | Select-Object CurrentTemperature)
  $temps = @()
  foreach ($item in $t) {
    if ($null -ne $item.CurrentTemperature) {
      $c = [math]::Round(([double]$item.CurrentTemperature / 10.0) - 273.15, 1)
      if ($c -gt -20.0 -and $c -lt 130.0) { $temps += $c }
    }
  }
  if ($temps.Count -gt 0) {
    $result.source = 'MSAcpi_ThermalZoneTemperature'
    $result.cpuTempC = ($temps | Measure-Object -Maximum).Maximum
    $result.cpuTempStatus = 'AVAILABLE'
  }
} catch {
  $msg = ($_.Exception.Message + '').ToLower()
  if ($msg -like '*access*denied*') { $result.cpuTempStatus = 'ACCESS_DENIED' }
  elseif ($msg -like '*not supported*' -or $msg -like '*invalid namespace*') { $result.cpuTempStatus = 'UNSUPPORTED' }
}
$result | ConvertTo-Json -Depth 4 -Compress
"""
        data, status = _run_powershell_json(ps, timeout=4.5)
        if status == "AVAILABLE" and isinstance(data, dict):
            return {
                "cpuTempC": data.get("cpuTempC"),
                "cpuTempStatus": data.get("cpuTempStatus", "UNAVAILABLE"),
                "gpuTempC": data.get("gpuTempC"),
                "gpuTempStatus": data.get("gpuTempStatus", "UNAVAILABLE"),
                "fans": data.get("fans") if isinstance(data.get("fans"), list) else [],
                "fanStatus": data.get("fanStatus", "UNAVAILABLE"),
                "sensorSource": data.get("source", "NONE"),
            }
        return {
            "cpuTempC": None,
            "cpuTempStatus": status if status in ("ACCESS_DENIED", "UNSUPPORTED") else "UNAVAILABLE",
            "gpuTempC": None,
            "gpuTempStatus": "UNAVAILABLE",
            "fans": [],
            "fanStatus": "UNAVAILABLE",
            "sensorSource": "NONE",
        }

    def _probe_nvidia_gpu(self) -> dict[str, Any] | None:
        if not self._nvidia_smi:
            return None
        try:
            proc = subprocess.run(
                [
                    self._nvidia_smi,
                    "--query-gpu=name,utilization.gpu,temperature.gpu,memory.used,memory.total,clocks.current.graphics",
                    "--format=csv,noheader,nounits",
                ],
                capture_output=True,
                text=True,
                timeout=2.0,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            )
            if proc.returncode != 0 or not proc.stdout.strip():
                return None
            line = proc.stdout.strip().splitlines()[0]
            parts = [p.strip() for p in line.split(",")]
            if len(parts) < 6:
                return None

            def _num(s: str) -> float | None:
                try:
                    return float(s)
                except ValueError:
                    return None

            return {
                "model": parts[0],
                "utilizationPercent": _num(parts[1]),
                "utilizationStatus": "AVAILABLE" if _num(parts[1]) is not None else "UNAVAILABLE",
                "temperatureC": _num(parts[2]),
                "temperatureStatus": "AVAILABLE" if _num(parts[2]) is not None else "UNAVAILABLE",
                "memoryUsedMb": _num(parts[3]),
                "memoryTotalMb": _num(parts[4]),
                "memoryStatus": "AVAILABLE" if _num(parts[3]) is not None else "UNAVAILABLE",
                "clockMhz": _num(parts[5]),
                "clockStatus": "AVAILABLE" if _num(parts[5]) is not None else "UNAVAILABLE",
                "source": "nvidia-smi",
            }
        except Exception:
            return None

    def _probe_wifi_info(self) -> dict[str, Any]:
        try:
            proc = subprocess.run(
                ["netsh", "wlan", "show", "interfaces"],
                capture_output=True,
                text=True,
                timeout=2.0,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            )
            if proc.returncode != 0:
                return {"ssid": None, "signalPercent": None}
            ssid = None
            signal = None
            for raw_line in proc.stdout.splitlines():
                line = raw_line.strip()
                if line.startswith("SSID") and "BSSID" not in line and ":" in line:
                    ssid = line.split(":", 1)[1].strip()
                elif line.startswith("Signal") and ":" in line:
                    val = line.split(":", 1)[1].strip().rstrip("%")
                    try:
                        signal = int(val)
                    except ValueError:
                        pass
            return {"ssid": ssid, "signalPercent": signal}
        except Exception:
            return {"ssid": None, "signalPercent": None}

    def collect(self) -> dict[str, Any]:
        with self._lock:
            now_mono = time.monotonic()
            dt = max(0.25, now_mono - self._last_ts)

            # CPU
            cpu_total = round(psutil.cpu_percent(interval=None), 1)
            per_core = [round(c, 1) for c in psutil.cpu_percent(interval=None, percpu=True)]
            freq = psutil.cpu_freq()
            cpu_clock_mhz = round(freq.current, 1) if freq else None
            cpu_max_mhz = round(freq.max, 1) if freq and freq.max else None

            # Slow sensor probes cached every 4 seconds to keep overhead minimal
            if now_mono - self._last_slow_ts >= 4.0 or not self._cached_slow:
                thermals = self._probe_thermals_and_fans()
                nv_gpu = self._probe_nvidia_gpu()
                wifi = self._probe_wifi_info()
                self._cached_slow = {
                    "thermals": thermals,
                    "nv_gpu": nv_gpu,
                    "wifi": wifi,
                }
                self._last_slow_ts = now_mono

            thermals = self._cached_slow["thermals"]
            nv_gpu = self._cached_slow["nv_gpu"]
            wifi = self._cached_slow["wifi"]

            # GPU (prefer NVIDIA live telemetry if available, else CIM adapter metadata with honest sensor status)
            if nv_gpu:
                gpu_info = nv_gpu
            else:
                primary_gpu = (
                    self.static.gpu_adapters[0]
                    if self.static.gpu_adapters
                    else {"name": "Unavailable", "adapterRamMb": None, "driverVersion": "Unknown"}
                )
                gpu_temp = thermals.get("gpuTempC")
                gpu_temp_status = thermals.get("gpuTempStatus", "UNAVAILABLE")
                gpu_info = {
                    "model": primary_gpu["name"],
                    "utilizationPercent": None,
                    "utilizationStatus": "UNAVAILABLE",
                    "temperatureC": gpu_temp,
                    "temperatureStatus": gpu_temp_status,
                    "memoryUsedMb": None,
                    "memoryTotalMb": primary_gpu.get("adapterRamMb"),
                    "memoryStatus": "UNAVAILABLE" if primary_gpu.get("adapterRamMb") is None else "PARTIAL",
                    "clockMhz": None,
                    "clockStatus": "UNAVAILABLE",
                    "driverVersion": primary_gpu.get("driverVersion", "Unknown"),
                    "source": "Win32_VideoController",
                }

            # RAM
            vm = psutil.virtual_memory()
            swap = psutil.swap_memory()
            ram_info = {
                "totalBytes": vm.total,
                "usedBytes": vm.used,
                "availableBytes": vm.available,
                "usagePercent": round(vm.percent, 1),
                "swapTotalBytes": swap.total,
                "swapUsedBytes": swap.used,
                "spec": self.static.ram_spec,
            }

            # Storage
            disk_io = psutil.disk_io_counters()
            disk_read_mbps = 0.0
            disk_write_mbps = 0.0
            if disk_io and self._last_disk:
                disk_read_mbps = round(max(0, disk_io.read_bytes - self._last_disk.read_bytes) / dt / (1024 * 1024), 2)
                disk_write_mbps = round(max(0, disk_io.write_bytes - self._last_disk.write_bytes) / dt / (1024 * 1024), 2)
            self._last_disk = disk_io

            drives = []
            for part in psutil.disk_partitions(all=False):
                if "cdrom" in part.opts.lower() or not part.mountpoint:
                    continue
                try:
                    usage = psutil.disk_usage(part.mountpoint)
                    drives.append(
                        {
                            "mount": part.mountpoint,
                            "fsType": part.fstype or "Unknown",
                            "totalBytes": usage.total,
                            "usedBytes": usage.used,
                            "freeBytes": usage.free,
                            "usagePercent": round(usage.percent, 1),
                        }
                    )
                except Exception:
                    continue

            # Network
            net_io = psutil.net_io_counters()
            rx_kbps = 0.0
            tx_kbps = 0.0
            if net_io and self._last_net:
                rx_kbps = round(max(0, net_io.bytes_recv - self._last_net.bytes_recv) / dt / 1024.0, 1)
                tx_kbps = round(max(0, net_io.bytes_sent - self._last_net.bytes_sent) / dt / 1024.0, 1)
            self._last_net = net_io
            self._last_ts = now_mono

            interfaces = []
            stats = psutil.net_if_stats()
            for iface, addrs in psutil.net_if_addrs().items():
                st = stats.get(iface)
                if not st or not st.isup:
                    continue
                ipv4s = [a.address for a in addrs if a.family == socket.AF_INET and not a.address.startswith("127.")]
                if ipv4s:
                    interfaces.append({"name": iface, "ipv4": ipv4s[0], "speedMbps": st.speed})

            network_info = {
                "downloadKbps": rx_kbps,
                "uploadKbps": tx_kbps,
                "totalReceivedBytes": net_io.bytes_recv if net_io else 0,
                "totalSentBytes": net_io.bytes_sent if net_io else 0,
                "wifiSsid": wifi.get("ssid"),
                "wifiSignalPercent": wifi.get("signalPercent"),
                "interfaces": interfaces,
            }

            # Battery
            bat = psutil.sensors_battery()
            if bat is None:
                battery_info = {
                    "present": False,
                    "percent": None,
                    "powerPlugged": None,
                    "state": "UNAVAILABLE",
                    "secondsRemaining": None,
                }
            else:
                secs = None
                if bat.secsleft not in (psutil.POWER_TIME_UNLIMITED, psutil.POWER_TIME_UNKNOWN, -1, -2, 0xFFFFFFFF):
                    secs = int(bat.secsleft)
                state = "CHARGING" if bat.power_plugged else "DISCHARGING"
                if bat.power_plugged and bat.percent >= 99:
                    state = "FULL"
                battery_info = {
                    "present": True,
                    "percent": round(float(bat.percent), 1),
                    "powerPlugged": bool(bat.power_plugged),
                    "state": state,
                    "secondsRemaining": secs,
                }

            # Top Processes (Read-only)
            logical_cores = psutil.cpu_count(logical=True) or 1
            proc_list = []
            for p in psutil.process_iter(["pid", "name", "cpu_percent", "memory_info", "memory_percent", "status"]):
                try:
                    info = p.info
                    pid = info.get("pid", 0)
                    if pid == 0:
                        continue
                    mem_info = info.get("memory_info")
                    mem_mb = round(mem_info.rss / (1024 * 1024), 1) if mem_info else 0.0
                    raw_cpu = float(info.get("cpu_percent") or 0.0)
                    norm_cpu = round(min(100.0, raw_cpu / logical_cores), 1)
                    proc_list.append(
                        {
                            "pid": pid,
                            "name": info.get("name") or "Unknown",
                            "cpuPercent": norm_cpu,
                            "memoryMb": mem_mb,
                            "memoryPercent": round(float(info.get("memory_percent") or 0.0), 1),
                            "status": str(info.get("status") or "running"),
                        }
                    )
                except (psutil.NoSuchProcess, psutil.AccessDenied, psutil.ZombieProcess):
                    continue

            proc_list.sort(key=lambda item: (item["cpuPercent"], item["memoryMb"]), reverse=True)
            top_processes = proc_list[:35]

            uptime_sec = max(0, int(time.time() - psutil.boot_time()))

            return {
                "timestamp": int(time.time() * 1000),
                "companionVersion": APP_VERSION,
                "cpu": {
                    "model": self.static.cpu_model,
                    "utilizationPercent": cpu_total,
                    "perCorePercent": per_core,
                    "temperatureC": thermals["cpuTempC"],
                    "temperatureStatus": thermals["cpuTempStatus"],
                    "clockMhz": cpu_clock_mhz,
                    "maxClockMhz": cpu_max_mhz,
                    "physicalCores": psutil.cpu_count(logical=False) or 0,
                    "logicalThreads": logical_cores,
                },
                "gpu": gpu_info,
                "ram": ram_info,
                "storage": {
                    "readMbps": disk_read_mbps,
                    "writeMbps": disk_write_mbps,
                    "drives": drives,
                },
                "network": network_info,
                "battery": battery_info,
                "processes": top_processes,
                "fans": thermals["fans"],
                "fanStatus": thermals["fanStatus"],
                "sensorSource": thermals["sensorSource"],
                "hardware": {
                    "hostname": self.static.hostname,
                    "os": self.static.os_name,
                    "osVersion": self.static.os_version,
                    "architecture": self.static.architecture,
                    "uptimeSeconds": uptime_sec,
                    "motherboard": self.static.motherboard,
                    "bios": self.static.bios,
                    "gpuAdapters": self.static.gpu_adapters,
                },
            }


def handle_client(
    conn: ssl.SSLSocket,
    addr: tuple[str, int],
    pairing: PairingManager,
    collector: TelemetryCollector,
) -> None:
    try:
        conn.settimeout(15.0)
        buf = b""
        while True:
            chunk = conn.recv(4096)
            if not chunk:
                break
            buf += chunk
            while b"\n" in buf:
                line, buf = buf.split(b"\n", 1)
                raw = line.decode("utf-8", errors="replace").strip()
                if not raw:
                    continue
                try:
                    req = json.loads(raw)
                except json.JSONDecodeError:
                    resp = {"ok": False, "error": "INVALID_JSON"}
                    conn.sendall((json.dumps(resp) + "\n").encode("utf-8"))
                    continue

                cmd = str(req.get("cmd", "")).upper()
                token = req.get("token")
                device_id = req.get("deviceId")
                device_name = req.get("deviceName")

                ok, reason = pairing.authenticate(token, device_id, device_name)
                if not ok:
                    resp = {"ok": False, "error": reason}
                    conn.sendall((json.dumps(resp) + "\n").encode("utf-8"))
                    continue

                if cmd == "PING":
                    resp = {
                        "ok": True,
                        "cmd": "PING",
                        "hostname": collector.static.hostname,
                        "version": APP_VERSION,
                    }
                elif cmd == "PAIR_VERIFY":
                    resp = {
                        "ok": True,
                        "cmd": "PAIR_VERIFY",
                        "hostname": collector.static.hostname,
                        "os": collector.static.os_name,
                        "version": APP_VERSION,
                    }
                elif cmd == "GET_TELEMETRY":
                    resp = {
                        "ok": True,
                        "cmd": "GET_TELEMETRY",
                        "telemetry": collector.collect(),
                    }
                else:
                    resp = {"ok": False, "error": f"UNKNOWN_CMD:{cmd}"}

                conn.sendall((json.dumps(resp) + "\n").encode("utf-8"))
    except (ssl.SSLError, OSError, TimeoutError):
        pass
    finally:
        try:
            conn.close()
        except Exception:
            pass


def build_pairing_payload(port: int, token: str, cert_sha256: str) -> dict[str, Any]:
    ips = _local_ipv4_addresses()
    return {
        "service": "NEXUS_PC_MONITOR",
        "version": APP_VERSION,
        "hostname": socket.gethostname(),
        "host": ips[0] if ips else "127.0.0.1",
        "alternateHosts": ips,
        "port": port,
        "token": token,
        "certSha256": cert_sha256,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description="NEXUS PC Monitor Windows Companion")
    parser.add_argument("--host", default="0.0.0.0", help="Bind address (default 0.0.0.0)")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help=f"TLS port (default {DEFAULT_PORT})")
    parser.add_argument("--rotate-token", action="store_true", help="Rotate pairing token on startup")
    parser.add_argument("--revoke", metavar="DEVICE_ID", help="Revoke a paired device ID and exit")
    parser.add_argument("--list-devices", action="store_true", help="List paired devices and exit")
    parser.add_argument("--once-json", action="store_true", help="Print one telemetry snapshot as JSON and exit")
    args = parser.parse_args()

    pairing = PairingManager()

    if args.revoke:
        ok = pairing.revoke_device(args.revoke)
        print(f"Revoke {args.revoke}: {'OK' if ok else 'NOT_FOUND'}")
        return

    if args.list_devices:
        print(json.dumps(pairing.list_devices(), indent=2))
        return

    if args.rotate_token:
        pairing.rotate_token()

    collector = TelemetryCollector()
    if args.once_json:
        # brief delay so second cpu_percent read reflects actual load
        time.sleep(0.35)
        print(json.dumps(collector.collect(), indent=2))
        return

    cert_file, key_file, fingerprint = ensure_tls_certificate()
    ssl_ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ssl_ctx.minimum_version = ssl.TLSVersion.TLSv1_2
    ssl_ctx.load_cert_chain(certfile=str(cert_file), keyfile=str(key_file))

    payload = build_pairing_payload(args.port, pairing.token, fingerprint)
    payload_json = json.dumps(payload, separators=(",", ":"))

    print("============================================================")
    print("  NEXUS PC Monitor Companion (TLS + Token Auth)")
    print("============================================================")
    print(f"  Hostname    : {payload['hostname']}")
    print(f"  Listening   : {args.host}:{args.port}")
    print(f"  Local IPs   : {', '.join(payload['alternateHosts'])}")
    print(f"  Token       : {pairing.token}")
    print(f"  TLS SHA-256 : {fingerprint}")
    print("------------------------------------------------------------")
    print("  Pairing Payload (copy into NEXUS Android -> PC Monitor):")
    print(f"  {payload_json}")
    print("============================================================")

    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind((args.host, args.port))
    srv.listen(16)
    srv.settimeout(1.0)

    try:
        while True:
            try:
                raw_sock, addr = srv.accept()
            except TimeoutError:
                continue
            try:
                tls_sock = ssl_ctx.wrap_socket(raw_sock, server_side=True)
            except ssl.SSLError:
                raw_sock.close()
                continue
            t = threading.Thread(
                target=handle_client,
                args=(tls_sock, addr, pairing, collector),
                daemon=True,
            )
            t.start()
    except KeyboardInterrupt:
        print("\nShutting down NEXUS PC Monitor Companion...")
    finally:
        srv.close()


if __name__ == "__main__":
    main()
