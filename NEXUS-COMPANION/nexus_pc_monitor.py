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
import struct
import subprocess
import sys
import threading
import time
import uuid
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
DISCOVERY_UDP_PORT = 47724
MDNS_ADDR = "224.0.0.251"
MDNS_PORT = 5353
MDNS_SERVICE_TYPE = "_nexus-pc._tcp.local."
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
    """Manages companion identity, pairing token, one-time pairing codes, and device trust."""

    def __init__(self, path: Path = CONFIG_FILE) -> None:
        self.path = path
        self._lock = threading.Lock()
        self._mtime = 0.0
        self._challenges: dict[str, dict[str, Any]] = {}
        self.data = self._load_or_init()

    def _load_or_init(self) -> dict[str, Any]:
        if self.path.exists():
            try:
                self._mtime = self.path.stat().st_mtime
                data = json.loads(self.path.read_text(encoding="utf-8"))
                if isinstance(data, dict) and data.get("token"):
                    data.setdefault("devices", {})
                    if not data.get("companionId"):
                        data["companionId"] = str(uuid.uuid4())
                        self._save(data)
                    return data
            except Exception:
                pass
        data = {
            "companionId": str(uuid.uuid4()),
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
    def companion_id(self) -> str:
        with self._lock:
            return str(self.data["companionId"])

    @property
    def token(self) -> str:
        with self._lock:
            return str(self.data["token"])

    def create_pairing_challenge(self, device_id: str | None, device_name: str | None) -> tuple[str, int, str]:
        """Generate a 120-second one-time 6-digit pairing code shown only on the PC console."""
        dev_id = (device_id or "unknown-device").strip()[:64]
        dev_name = (device_name or "Android Device").strip()[:64]
        challenge_id = secrets.token_urlsafe(12)
        code = f"{secrets.randbelow(1_000_000):06d}"
        expires_in = 120
        now = time.time()
        with self._lock:
            # Prune expired challenges
            self._challenges = {
                k: v for k, v in self._challenges.items() if v["expiresAt"] > now
            }
            self._challenges[challenge_id] = {
                "code": code,
                "deviceId": dev_id,
                "deviceName": dev_name,
                "expiresAt": now + expires_in,
            }
        print("\n" + "*" * 60)
        print(f"  [PAIRING REQUEST] From: {dev_name} ({dev_id})")
        print(f"  ONE-TIME PAIRING CODE:  {code}   (expires in {expires_in}s)")
        print("*" * 60 + "\n", flush=True)
        return challenge_id, expires_in, dev_name

    def verify_pairing_challenge(
        self,
        challenge_id: str | None,
        code: str | None,
        device_id: str | None,
        device_name: str | None,
    ) -> tuple[bool, str, str | None]:
        """Verify 6-digit one-time pairing code and issue pairing token."""
        if not challenge_id or not code:
            return False, "MISSING_CODE", None
        dev_id = (device_id or "unknown-device").strip()[:64]
        now = time.time()
        with self._lock:
            self._refresh_if_changed()
            ch = self._challenges.get(str(challenge_id))
            if not ch:
                return False, "INVALID_CHALLENGE", None
            if ch["expiresAt"] < now:
                self._challenges.pop(str(challenge_id), None)
                return False, "CODE_EXPIRED", None
            if ch["deviceId"] != dev_id:
                return False, "DEVICE_MISMATCH", None
            if not secrets.compare_digest(str(code).strip(), ch["code"]):
                return False, "INVALID_CODE", None

            self._challenges.pop(str(challenge_id), None)
            devices = self.data.setdefault("devices", {})
            ts = int(now)
            devices[dev_id] = {
                "deviceId": dev_id,
                "deviceName": (device_name or ch["deviceName"] or "Android Device")[:64],
                "pairedAt": ts,
                "lastSeenAt": ts,
                "revoked": False,
            }
            self._save(self.data)
            print(f"[PAIRED] Device '{devices[dev_id]['deviceName']}' ({dev_id}) authenticated.", flush=True)
            return True, "OK", str(self.data["token"])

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
        self._cached_slow: dict[str, Any] = {
            "thermals": {
                "cpuTempC": None,
                "cpuTempStatus": "UNAVAILABLE",
                "gpuTempC": None,
                "gpuTempStatus": "UNAVAILABLE",
                "fans": [],
                "fanStatus": "UNAVAILABLE",
                "sensorSource": "WARMING_UP",
            },
            "nv_gpu": None,
            "wifi": {"ssid": None, "signalPercent": None},
        }
        self._last_slow_ts = 0.0
        threading.Thread(target=self._refresh_slow_sensors, daemon=True).start()

    def _refresh_slow_sensors(self) -> None:
        thermals = self._probe_thermals_and_fans()
        nv_gpu = self._probe_nvidia_gpu()
        wifi = self._probe_wifi_info()
        with self._lock:
            self._cached_slow = {"thermals": thermals, "nv_gpu": nv_gpu, "wifi": wifi}
            self._last_slow_ts = time.monotonic()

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


def _encode_dns_name(name: str) -> bytes:
    parts = [p.encode("utf-8") for p in name.strip(".").split(".") if p]
    out = bytearray()
    for p in parts:
        out.append(len(p))
        out.extend(p)
    out.append(0)
    return bytes(out)


def _decode_dns_name(packet: bytes, offset: int) -> tuple[str, int]:
    labels: list[str] = []
    jumped = False
    orig_offset = offset
    seen: set[int] = set()
    while offset < len(packet):
        if offset in seen:
            break
        seen.add(offset)
        length = packet[offset]
        if length == 0:
            offset += 1
            break
        if (length & 0xC0) == 0xC0:
            if offset + 1 >= len(packet):
                break
            ptr = ((length & 0x3F) << 8) | packet[offset + 1]
            if not jumped:
                orig_offset = offset + 2
            offset = ptr
            jumped = True
            continue
        offset += 1
        labels.append(packet[offset : offset + length].decode("utf-8", errors="replace"))
        offset += length
    return ".".join(labels) + ".", (orig_offset if jumped else offset)


class MdnsServiceAdvertiser:
    """
    Pure-Python RFC 6762 / 6763 DNS-SD/mDNS responder for `_nexus-pc._tcp.local.`.
    Advertises ONLY public non-secret metadata (hostname, OS, port, companionId, cert hint).
    """

    def __init__(
        self,
        hostname: str,
        os_name: str,
        port: int,
        companion_id: str,
        cert_sha256: str,
    ) -> None:
        safe_host = "".join(c if c.isalnum() or c in "-_" else "-" for c in hostname).strip("-") or "nexus-pc"
        self.instance_name = f"{safe_host}.{MDNS_SERVICE_TYPE}"
        self.target_host = f"{safe_host}.local."
        self.port = port
        self.txt_items = [
            f"v=1",
            f"id={companion_id}",
            f"host={hostname}",
            f"os={os_name}",
            f"fp={cert_sha256[:16]}",
            f"ver={APP_VERSION}",
        ]
        self._stop = threading.Event()
        self._socks: list[socket.socket] = []
        self._threads: list[threading.Thread] = []

    def _build_txt_rdata(self) -> bytes:
        out = bytearray()
        for item in self.txt_items:
            raw = item.encode("utf-8")[:255]
            out.append(len(raw))
            out.extend(raw)
        return bytes(out)

    def _build_response_packet(self, ip_str: str, ttl: int = 120) -> bytes:
        # DNS header: ID=0, Flags=0x8400 (Response + Authoritative), QD=0, AN=4, NS=0, AR=0
        header = struct.pack("!HHHHHH", 0, 0x8400, 0, 4, 0, 0)

        ptr_rdata = _encode_dns_name(self.instance_name)
        ptr_rr = (
            _encode_dns_name(MDNS_SERVICE_TYPE)
            + struct.pack("!HHIH", 12, 1, ttl, len(ptr_rdata))
            + ptr_rdata
        )

        srv_rdata = struct.pack("!HHH", 0, 0, self.port) + _encode_dns_name(self.target_host)
        srv_rr = (
            _encode_dns_name(self.instance_name)
            + struct.pack("!HHIH", 33, 0x8001, ttl, len(srv_rdata))
            + srv_rdata
        )

        txt_rdata = self._build_txt_rdata()
        txt_rr = (
            _encode_dns_name(self.instance_name)
            + struct.pack("!HHIH", 16, 0x8001, ttl, len(txt_rdata))
            + txt_rdata
        )

        a_rdata = socket.inet_aton(ip_str)
        a_rr = (
            _encode_dns_name(self.target_host)
            + struct.pack("!HHIH", 1, 0x8001, ttl, len(a_rdata))
            + a_rdata
        )

        return header + ptr_rr + srv_rr + txt_rr + a_rr

    def start(self) -> None:
        ips = _local_ipv4_addresses()
        primary_ip = ips[0] if ips else "127.0.0.1"
        try:
            sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM, socket.IPPROTO_UDP)
            sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            sock.bind(("", MDNS_PORT))
            for ip in ips or ["0.0.0.0"]:
                try:
                    mreq = socket.inet_aton(MDNS_ADDR) + socket.inet_aton(ip)
                    sock.setsockopt(socket.IPPROTO_IP, socket.IP_ADD_MEMBERSHIP, mreq)
                except OSError:
                    pass
            sock.setsockopt(socket.IPPROTO_IP, socket.IP_MULTICAST_TTL, 255)
            sock.settimeout(1.0)
            self._socks.append(sock)

            t_recv = threading.Thread(target=self._serve_loop, args=(sock, primary_ip), daemon=True)
            t_ann = threading.Thread(target=self._announce_loop, args=(sock, primary_ip), daemon=True)
            self._threads.extend([t_recv, t_ann])
            t_recv.start()
            t_ann.start()
        except OSError:
            pass

    def _serve_loop(self, sock: socket.socket, primary_ip: str) -> None:
        targets = {
            MDNS_SERVICE_TYPE.lower(),
            "_services._dns-sd._udp.local.",
            self.instance_name.lower(),
            self.target_host.lower(),
        }
        while not self._stop.is_set():
            try:
                data, addr = sock.recvfrom(4096)
            except TimeoutError:
                continue
            except OSError:
                break
            if len(data) < 12:
                continue
            flags, qdcount = struct.unpack("!HH", data[2:6])
            if (flags & 0x8000) != 0 or qdcount == 0:
                continue
            offset = 12
            matched = False
            for _ in range(min(qdcount, 12)):
                qname, offset = _decode_dns_name(data, offset)
                if offset + 4 > len(data):
                    break
                offset += 4
                if qname.lower() in targets:
                    matched = True
            if matched:
                ips = _local_ipv4_addresses()
                ip_to_send = ips[0] if ips else primary_ip
                pkt = self._build_response_packet(ip_to_send, ttl=120)
                try:
                    sock.sendto(pkt, (MDNS_ADDR, MDNS_PORT))
                except OSError:
                    pass

    def _announce_loop(self, sock: socket.socket, primary_ip: str) -> None:
        while not self._stop.is_set():
            ips = _local_ipv4_addresses()
            ip_to_send = ips[0] if ips else primary_ip
            pkt = self._build_response_packet(ip_to_send, ttl=120)
            try:
                sock.sendto(pkt, (MDNS_ADDR, MDNS_PORT))
            except OSError:
                pass
            self._stop.wait(25.0)

    def stop(self) -> None:
        self._stop.set()
        ips = _local_ipv4_addresses()
        primary_ip = ips[0] if ips else "127.0.0.1"
        goodbye = self._build_response_packet(primary_ip, ttl=0)
        for sock in self._socks:
            try:
                sock.sendto(goodbye, (MDNS_ADDR, MDNS_PORT))
            except OSError:
                pass
            try:
                sock.close()
            except OSError:
                pass


class UdpDiscoveryResponder:
    """
    Lightweight local-subnet UDP discovery responder on DISCOVERY_UDP_PORT (47724).
    Supplements mDNS when routers restrict multicast 224.0.0.251.
    Never broadcasts tokens or secret credentials.
    """

    def __init__(
        self,
        hostname: str,
        os_name: str,
        tls_port: int,
        companion_id: str,
        cert_sha256: str,
    ) -> None:
        self.hostname = hostname
        self.os_name = os_name
        self.tls_port = tls_port
        self.companion_id = companion_id
        self.cert_sha256 = cert_sha256
        self._stop = threading.Event()
        self._sock: socket.socket | None = None

    def start(self) -> None:
        try:
            sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            sock.bind(("0.0.0.0", DISCOVERY_UDP_PORT))
            sock.settimeout(1.0)
            self._sock = sock
            t = threading.Thread(target=self._loop, daemon=True)
            t.start()
        except OSError:
            pass

    def _loop(self) -> None:
        assert self._sock is not None
        while not self._stop.is_set():
            try:
                data, addr = self._sock.recvfrom(1024)
            except TimeoutError:
                continue
            except OSError:
                break
            if b"NEXUS_DISCOVER_V1" not in data:
                continue
            ips = _local_ipv4_addresses()
            reply = {
                "service": "NEXUS_PC_MONITOR",
                "version": APP_VERSION,
                "companionId": self.companion_id,
                "hostname": self.hostname,
                "os": self.os_name,
                "host": ips[0] if ips else addr[0],
                "port": self.tls_port,
                "certSha256": self.cert_sha256,
            }
            try:
                self._sock.sendto(json.dumps(reply).encode("utf-8"), addr)
            except OSError:
                pass

    def stop(self) -> None:
        self._stop.set()
        if self._sock:
            try:
                self._sock.close()
            except OSError:
                pass


def handle_client(
    conn: ssl.SSLSocket,
    addr: tuple[str, int],
    pairing: PairingManager,
    collector: TelemetryCollector,
    cert_fingerprint: str,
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

                # Pre-pairing / discovery-verification commands (no telemetry exposed!)
                if cmd == "PING":
                    resp = {
                        "ok": True,
                        "cmd": "PING",
                        "companionId": pairing.companion_id,
                        "hostname": collector.static.hostname,
                        "os": collector.static.os_name,
                        "version": APP_VERSION,
                    }
                    conn.sendall((json.dumps(resp) + "\n").encode("utf-8"))
                    continue
                elif cmd == "PAIR_REQUEST":
                    ch_id, expires_in, _ = pairing.create_pairing_challenge(device_id, device_name)
                    resp = {
                        "ok": True,
                        "cmd": "PAIR_REQUEST",
                        "challengeId": ch_id,
                        "expiresIn": expires_in,
                        "companionId": pairing.companion_id,
                        "hostname": collector.static.hostname,
                        "os": collector.static.os_name,
                    }
                    conn.sendall((json.dumps(resp) + "\n").encode("utf-8"))
                    continue
                elif cmd == "PAIR_COMPLETE":
                    ok_pair, reason, issued_token = pairing.verify_pairing_challenge(
                        req.get("challengeId"),
                        req.get("code"),
                        device_id,
                        device_name,
                    )
                    if not ok_pair:
                        resp = {"ok": False, "error": reason}
                    else:
                        resp = {
                            "ok": True,
                            "cmd": "PAIR_COMPLETE",
                            "companionId": pairing.companion_id,
                            "hostname": collector.static.hostname,
                            "os": collector.static.os_name,
                            "token": issued_token,
                            "certSha256": cert_fingerprint,
                        }
                    conn.sendall((json.dumps(resp) + "\n").encode("utf-8"))
                    continue

                # All telemetry and authenticated commands require a valid token + non-revoked device
                ok, reason = pairing.authenticate(token, device_id, device_name)
                if not ok:
                    resp = {"ok": False, "error": reason}
                    conn.sendall((json.dumps(resp) + "\n").encode("utf-8"))
                    continue

                if cmd == "PAIR_VERIFY":
                    resp = {
                        "ok": True,
                        "cmd": "PAIR_VERIFY",
                        "companionId": pairing.companion_id,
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


class WifiDirectAdvertiser:
    """
    Starts Windows WinRT WiFiDirectAdvertisementPublisher so Android WifiP2pManager
    can discover and negotiate a Wi-Fi Direct group with this Windows PC when supported
    by the Wi-Fi adapter and driver.
    """

    def __init__(self) -> None:
        self._proc: subprocess.Popen[str] | None = None
        self.status = "NOT_STARTED"

    def start(self) -> str:
        ps_script = """
try {
  Add-Type -AssemblyName System.Runtime.WindowsRuntime
  [Windows.Devices.WiFiDirect.WiFiDirectAdvertisementPublisher,Windows.Devices.WiFiDirect,ContentType=WindowsRuntime] | Out-Null
  $pub = [Windows.Devices.WiFiDirect.WiFiDirectAdvertisementPublisher]::new()
  $pub.Advertisement.ListenStateDiscoverability = [Windows.Devices.WiFiDirect.WiFiDirectAdvertisementListenStateDiscoverability]::Normal
  $pub.Advertisement.IsAutonomousGroupOwnerEnabled = $true
  $pub.Start()
  Start-Sleep -Milliseconds 600
  Write-Output ("WFD_STATUS:" + $pub.Status)
  while ($true) { Start-Sleep -Seconds 2 }
} catch {
  Write-Output ("WFD_ERROR:" + $_.Exception.Message)
}
"""
        try:
            self._proc = subprocess.Popen(
                ["powershell", "-NoProfile", "-NonInteractive", "-Command", ps_script],
                stdout=subprocess.PIPE,
                stderr=subprocess.STDOUT,
                text=True,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            )
            if self._proc.stdout:
                line = self._proc.stdout.readline().strip()
                if line.startswith("WFD_STATUS:"):
                    self.status = line.split(":", 1)[1].strip()
                elif line.startswith("WFD_ERROR:"):
                    self.status = f"UNSUPPORTED ({line.split(':', 1)[1].strip()})"
                else:
                    self.status = line or "UNKNOWN"
        except Exception as exc:
            self.status = f"UNSUPPORTED ({exc})"
        return self.status

    def stop(self) -> None:
        if self._proc:
            try:
                self._proc.terminate()
                self._proc.wait(timeout=3)
            except Exception:
                pass
            self._proc = None


def _detect_usb_rndis_interfaces() -> list[str]:
    found: list[str] = []
    try:
        stats = psutil.net_if_stats()
        for iface, addrs in psutil.net_if_addrs().items():
            lname = iface.lower()
            if "rndis" in lname or "usb" in lname or "ncm" in lname:
                st = stats.get(iface)
                if st and st.isup:
                    ips = [a.address for a in addrs if a.family == socket.AF_INET]
                    if ips:
                        found.append(f"{iface} ({ips[0]})")
    except Exception:
        pass
    return found


def build_pairing_payload(port: int, token: str, cert_sha256: str, companion_id: str) -> dict[str, Any]:
    ips = _local_ipv4_addresses()
    return {
        "service": "NEXUS_PC_MONITOR",
        "version": APP_VERSION,
        "companionId": companion_id,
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
    parser.add_argument("--no-discovery", action="store_true", help="Disable mDNS/UDP local network discovery")
    parser.add_argument("--no-wifi-direct", action="store_true", help="Disable Windows WinRT Wi-Fi Direct advertisement")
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

    payload = build_pairing_payload(args.port, pairing.token, fingerprint, pairing.companion_id)
    payload_json = json.dumps(payload, separators=(",", ":"))

    mdns_adv: MdnsServiceAdvertiser | None = None
    udp_adv: UdpDiscoveryResponder | None = None
    wfd_adv: WifiDirectAdvertiser | None = None
    if not args.no_discovery:
        mdns_adv = MdnsServiceAdvertiser(
            hostname=collector.static.hostname,
            os_name=collector.static.os_name,
            port=args.port,
            companion_id=pairing.companion_id,
            cert_sha256=fingerprint,
        )
        mdns_adv.start()
        udp_adv = UdpDiscoveryResponder(
            hostname=collector.static.hostname,
            os_name=collector.static.os_name,
            tls_port=args.port,
            companion_id=pairing.companion_id,
            cert_sha256=fingerprint,
        )
        udp_adv.start()
    if not args.no_wifi_direct:
        wfd_adv = WifiDirectAdvertiser()
        wfd_status = wfd_adv.start()
    else:
        wfd_status = "Disabled (--no-wifi-direct)"

    usb_ifaces = _detect_usb_rndis_interfaces()
    paired_count = sum(1 for d in pairing.list_devices() if not d.get("revoked"))
    print("============================================================")
    print("  NEXUS PC Monitor Companion (Universal Transports)")
    print("============================================================")
    print(f"  Hostname    : {payload['hostname']} ({collector.static.os_name})")
    print(f"  CompanionID : {pairing.companion_id}")
    print(f"  Listening   : {args.host}:{args.port} (TLS 1.2+)")
    print(f"  Same-Wi-Fi  : {'Disabled (--no-discovery)' if args.no_discovery else f'Active ({MDNS_SERVICE_TYPE} + UDP {DISCOVERY_UDP_PORT})'}")
    print(f"  Wi-Fi Direct: {wfd_status}")
    print(f"  USB RNDIS   : {', '.join(usb_ifaces) if usb_ifaces else 'No active USB RNDIS/NCM adapter'}")
    print(f"  Local IPs   : {', '.join(payload['alternateHosts'])}")
    print(f"  Paired Devs : {paired_count} active")
    print(f"  TLS SHA-256 : {fingerprint}")
    print("------------------------------------------------------------")
    print("  QR / Manual Pairing Payload:")
    print(f"  {payload_json}")
    print("============================================================", flush=True)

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
                args=(tls_sock, addr, pairing, collector, fingerprint),
                daemon=True,
            )
            t.start()
    except KeyboardInterrupt:
        print("\nShutting down NEXUS PC Monitor Companion...")
    finally:
        if wfd_adv:
            wfd_adv.stop()
        if mdns_adv:
            mdns_adv.stop()
        if udp_adv:
            udp_adv.stop()
        srv.close()


if __name__ == "__main__":
    main()
