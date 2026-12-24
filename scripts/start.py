#!/usr/bin/env python3
"""Start and supervise the local LinuxCare AI agent and dashboard."""
import argparse
import os
from pathlib import Path
import re
import shlex
import shutil
import signal
import socket
import subprocess
import tempfile
import sys
import time
from urllib.error import URLError
from urllib.request import ProxyHandler, Request, build_opener

ROOT = Path(__file__).resolve().parents[1]
MAC_JAVA = Path("/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java")
LOCAL_HTTP = build_opener(ProxyHandler({}))


def environment(path):
    settings = {}
    for number, line in enumerate(path.read_text().splitlines(), 1):
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        name, sep, value = line.partition("=")
        if sep != "=" or not re.fullmatch(r"LINUXCARE_[A-Z0-9_]+", name):
            raise ValueError(f"Invalid LinuxCare environment entry on line {number}")
        parts = shlex.split(value, comments=True)
        if len(parts) > 1:
            raise ValueError(f"Quote values containing spaces on line {number}")
        settings[name] = parts[0] if parts else ""
    return {**os.environ, **settings}


def java_command(env):
    choices = [
        str(Path(env["JAVA_HOME"]) / "bin/java") if env.get("JAVA_HOME") else None,
        shutil.which("java"),
        str(MAC_JAVA) if MAC_JAVA.is_file() else None,
    ]
    for java in dict.fromkeys(filter(None, choices)):
        try:
            version = subprocess.check_output([java, "-version"], text=True, stderr=subprocess.STDOUT)
        except (OSError, subprocess.CalledProcessError):
            continue
        if re.search(r'version "21(?:[.\-"]|$)', version):
            return java
    raise ValueError("Java 21 is required. Set JAVA_HOME to a Java 21 installation.")


def check_port(port):
    with socket.socket() as listener:
        listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        try:
            listener.bind(("127.0.0.1", port))
            listener.listen(1)
        except OSError as error:
            raise ValueError(f"Cannot use local port {port}. Check for an existing service or bind restrictions.") from error


def wait_ready(child, address, headers=None):
    deadline = time.monotonic() + 45
    while time.monotonic() < deadline:
        if child.poll() is not None:
            raise ValueError(f"A LinuxCare component exited with status {child.returncode}")
        try:
            with LOCAL_HTTP.open(Request(address, headers=headers or {}), timeout=2) as response:
                if response.status == 200:
                    return
        except (OSError, URLError):
            time.sleep(0.25)
    raise ValueError(f"Timed out waiting for {address}")


def stop(_number, _frame):
    raise KeyboardInterrupt


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build", action="store_true", help="Install locked frontend dependencies and build the dashboard JAR")
    parser.add_argument("--db", choices=("compose", "existing", "h2"), help="Defaults to compose from source and existing when installed")
    parser.add_argument("--installed", action="store_true", help=argparse.SUPPRESS)
    parser.add_argument("--smoke-test", action="store_true", help="Run the live smoke checks after startup")
    args = parser.parse_args()
    if args.installed and (args.build or args.db == "compose"):
        parser.error("Installed mode uses an external PostgreSQL service or H2 and ships a prebuilt dashboard.")

    workspace = Path.cwd() if args.installed else ROOT
    files = Path(__file__).resolve().parent if args.installed else ROOT
    env_file = workspace / ".env"
    database = args.db or ("existing" if args.installed else "compose")

    if args.installed:
        env = dict(os.environ)
        jar = files / "linuxcare-ai.jar"
        agent = files / "agent/server.py"
        smoke = files / "smoke.py"
    else:
        if not env_file.is_file():
            subprocess.run([sys.executable, ROOT / "scripts/configure.py"], check=True)
        env = environment(env_file)
        jar = ROOT / "backend/target/linuxcare-ai.jar"
        agent = ROOT / "agent/server.py"
        smoke = ROOT / "scripts/smoke.py"

    for name in ("LINUXCARE_AGENT_TOKEN", "LINUXCARE_PASSWORD"):
        if not env.get(name):
            raise ValueError(f"Set {name} in the LinuxCare configuration.")
    java = java_command(env)
    if args.build:
        env["JAVA_HOME"] = str(Path(java).resolve().parent.parent)
        subprocess.run(["npm", "ci"], cwd=ROOT / "frontend", env=env, check=True)
        subprocess.run(["npm", "run", "build"], cwd=ROOT / "frontend", env=env, check=True)
        subprocess.run([ROOT / "scripts/mvn", "-Pdashboard", "clean", "package"], cwd=ROOT, env=env, check=True)
    if not jar.is_file():
        raise ValueError("Dashboard JAR not found. Run python3 scripts/start.py --build first.")

    api_port = int(env.get("LINUXCARE_API_PORT", "8080"))
    agent_port = int(env.get("LINUXCARE_AGENT_PORT", "8765"))
    if api_port == agent_port or any(not 1 <= port <= 65535 for port in (api_port, agent_port)):
        raise ValueError("The API and agent require distinct, valid TCP ports.")
    agent_origin = f"http://127.0.0.1:{agent_port}"
    if env.get("LINUXCARE_AGENT_URL", agent_origin).rstrip("/") != agent_origin:
        raise ValueError("The unified launcher expects a local agent on LINUXCARE_AGENT_PORT.")
    env["LINUXCARE_AGENT_URL"] = agent_origin
    api_origin = f"http://127.0.0.1:{api_port}"
    for port in (agent_port, api_port):
        check_port(port)
    if database == "compose":
        subprocess.run(["docker", "compose", "up", "-d", "--wait", "postgres"], cwd=workspace, env=env, check=True)

    java_args = []
    if database == "h2":
        (workspace / ".local").mkdir(exist_ok=True)
        java_args.append("--spring.profiles.active=local")

    if args.installed:
        run_services(workspace, env, jar, agent, smoke, java, java_args, agent_origin, api_origin, args.smoke_test)
    else:
        with tempfile.TemporaryDirectory(prefix="linuxcare-") as runtime:
            running_jar = Path(runtime) / jar.name
            shutil.copyfile(jar, running_jar)
            run_services(workspace, env, running_jar, agent, smoke, java, java_args,
                         agent_origin, api_origin, args.smoke_test)


def run_services(workspace, env, jar, agent, smoke, java, java_args, agent_origin, api_origin, smoke_test):
    children = []
    try:
        collector = subprocess.Popen([sys.executable, agent], cwd=workspace, env=env)
        children.append(collector)
        wait_ready(collector, agent_origin + "/v1/snapshot",
                   {"Authorization": "Bearer " + env["LINUXCARE_AGENT_TOKEN"]})
        api = subprocess.Popen([java, "-jar", jar, *java_args], cwd=workspace, env=env)
        children.append(api)
        wait_ready(api, api_origin + "/")
        if smoke_test:
            subprocess.run([sys.executable, smoke], cwd=workspace, env=env, check=True)
        print(f"LinuxCare AI dashboard: {api_origin}/", flush=True)
        while all(child.poll() is None for child in children):
            time.sleep(0.5)
        raise ValueError("A LinuxCare service stopped. See the process logs above.")
    finally:
        for child in reversed(children):
            if child.poll() is None:
                child.terminate()
        for child in children:
            try:
                child.wait(timeout=8)
            except subprocess.TimeoutExpired:
                child.kill()
                child.wait()


if __name__ == "__main__":
    signal.signal(signal.SIGTERM, stop)
    try:
        main()
    except KeyboardInterrupt:
        pass
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"LinuxCare startup failed: {error}")
