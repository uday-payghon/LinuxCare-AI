"""Read-only host monitoring for Linux and macOS using the Python standard library."""
import ctypes
from datetime import datetime, timezone
import os
from pathlib import Path
import platform
import re
import shutil
import subprocess
import threading
import time


def run(*parts):
    return subprocess.check_output(
        parts, text=True, errors="replace", timeout=8,
        env={**os.environ, "LC_ALL": "C"}, stderr=subprocess.DEVNULL,
    )


def linux_memory():
    values = {}
    for line in Path("/proc/meminfo").read_text().splitlines():
        name, _, value = line.partition(":")
        values[name] = int(value.split()[0]) * 1024
    total = values["MemTotal"]
    available = values.get("MemAvailable", values["MemFree"])
    swap = values.get("SwapTotal", 0)
    return total, total - available, swap, swap - values.get("SwapFree", 0)


def mac_memory():
    stats = run("/usr/bin/vm_stat")
    page_size = int(re.search(r"page size of (\d+) bytes", stats)[1])
    pages = {name: int(count) for name, count in re.findall(r"^([^:\n]+):\s+(\d+)\.", stats, re.M)}
    total = int(run("/usr/sbin/sysctl", "-n", "hw.memsize"))
    available = sum(pages.get(name, 0) for name in (
        "Pages free", "Pages inactive", "Pages speculative",
    )) * page_size
    swap = run("/usr/sbin/sysctl", "-n", "vm.swapusage")
    values = {
        name: round(float(value) * 1024 ** "BKMGT".index(unit))
        for name, value, unit in re.findall(r"(total|used)\s*=\s*(\d+(?:\.\d+)?)\s*([BKMGT])", swap)
    }
    return total, max(0, total - available), values["total"], values["used"]


def linux_cpu():
    fields = [int(value) for value in Path("/proc/stat").read_text().splitlines()[0].split()[1:9]]
    return sum(fields), fields[3] + fields[4]


class MacCpu:
    def __init__(self):
        self.lib = ctypes.CDLL("/usr/lib/libSystem.B.dylib")
        self.lib.mach_host_self.restype = ctypes.c_uint
        self.host = self.lib.mach_host_self()
        self.lib.host_statistics.argtypes = (
            ctypes.c_uint, ctypes.c_int, ctypes.POINTER(ctypes.c_int), ctypes.POINTER(ctypes.c_uint)
        )

    def __call__(self):
        ticks = (ctypes.c_int * 4)()
        count = ctypes.c_uint(len(ticks))
        if self.lib.host_statistics(self.host, 3, ticks, ctypes.byref(count)) != 0:
            raise OSError("macOS CPU counters unavailable")
        user, system, idle, nice = (ctypes.c_uint(value).value for value in ticks)
        return user + system + idle + nice, idle


def host_details():
    system = platform.system()
    release = f"macOS {platform.mac_ver()[0]}" if system == "Darwin" else platform.release()
    if system == "Linux":
        release = platform.freedesktop_os_release().get("PRETTY_NAME", release)
    return {
        "hostname": platform.node(),
        "system": system,
        "release": release,
        "architecture": platform.machine(),
        "cores": os.cpu_count() or 1,
    }


def usage(total, used):
    return {"totalBytes": total, "usedBytes": min(total, max(0, used))}


class Monitor:
    def __init__(self):
        self.host = host_details()
        readers = {"Darwin": (MacCpu, mac_memory), "Linux": (lambda: linux_cpu, linux_memory)}
        if self.host["system"] not in readers:
            raise RuntimeError("Only Linux and macOS are supported")
        cpu_factory, self.memory = readers[self.host["system"]]
        self.cpu = cpu_factory()
        self.previous = self.cpu()
        self.last_cpu = None
        self.last_sample = time.monotonic()
        self.cpu_lock = threading.Lock()
        self.package_lock = threading.Lock()
        self.package_cache = None
        self.package_time = 0

    def snapshot(self):
        ram, used, swap, swap_used = self.memory()
        disk = shutil.disk_usage("/")
        with self.cpu_lock:
            now = time.monotonic()
            if now - self.last_sample >= 0.2:
                total, idle = self.cpu()
                delta = total - self.previous[0]
                if delta > 0:
                    busy = delta - (idle - self.previous[1])
                    self.last_cpu = round(100 * min(1, max(0, busy / delta)), 2)
                self.previous = total, idle
                self.last_sample = now
            cpu = self.last_cpu
        return {
            "sampledAt": datetime.now(timezone.utc).isoformat(),
            "host": self.host,
            "cpuPercent": cpu,
            "ram": usage(ram, used),
            "disk": usage(disk.total, disk.used),
            "swap": usage(swap, swap_used),
            "load": list(os.getloadavg()),
        }

    def processes(self):
        rows = []
        for line in run("/bin/ps", "-axo", "pid=,pcpu=,pmem=,comm=").splitlines():
            fields = line.split(maxsplit=3)
            if len(fields) != 4:
                continue
            pid, cpu, memory, command = fields
            rows.append({
                "pid": int(pid), "cpuPercent": float(cpu), "memoryPercent": float(memory),
                "name": Path(command).name,
            })
        return {
            "total": len(rows),
            "items": sorted(rows, key=lambda row: (-row["cpuPercent"], row["pid"]))[:100],
        }

    def packages(self):
        with self.package_lock:
            now = time.monotonic()
            if self.package_cache is None or now - self.package_time >= 60:
                manager, packages = (brew_packages() if self.host["system"] == "Darwin"
                                     else linux_packages())
                packages.sort(key=lambda row: (row["name"].casefold(), row["version"]))
                self.package_cache = {"manager": manager, "total": len(packages), "items": packages}
                self.package_time = now
            return self.package_cache


def brew_packages():
    roots = (Path("/opt/homebrew/Cellar"), Path("/usr/local/Cellar"))
    packages = []
    for root in roots:
        if root.is_dir():
            for formula in root.iterdir():
                if formula.is_dir():
                    packages.extend(
                        {"name": formula.name, "version": version.name}
                        for version in formula.iterdir() if version.is_dir()
                    )
    return ("Homebrew", packages) if any(root.is_dir() for root in roots) else ("Unavailable", [])


def linux_packages():
    if shutil.which("dpkg-query"):
        output = run("dpkg-query", "-W", "-f=${db:Status-Abbrev}\t${binary:Package}\t${Version}\n")
        fields = (line.split("\t") for line in output.splitlines())
        return "dpkg", [
            {"name": name, "version": version}
            for status, name, version in fields if len(status) >= 2 and status[1] == "i"
        ]
    if shutil.which("rpm"):
        output = run("rpm", "-qa", "--qf", "%{NAME}.%{ARCH}\t%{VERSION}-%{RELEASE}\n")
        return "RPM", [
            {"name": name, "version": version}
            for name, version in (line.split("\t", 1) for line in output.splitlines())
        ]
    if shutil.which("pacman"):
        output = run("pacman", "-Q")
        return "pacman", [
            {"name": name, "version": version}
            for name, version in (line.split(maxsplit=1) for line in output.splitlines())
        ]
    return "Unavailable", []
