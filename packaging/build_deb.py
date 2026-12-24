#!/usr/bin/env python3
"""Build Debian binary packages from the versioned, bundled dashboard JAR."""
import argparse
from pathlib import Path
import shutil
import tarfile
import tempfile
from xml.etree import ElementTree
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
VERSION = ElementTree.parse(ROOT / "backend/pom.xml").getroot().findtext("{*}version")
NAME = "linuxcare-ai"
DEBIAN = ROOT / "packaging/debian"


def archive(target, tree):
    def root_owned(info):
        info.uid = info.gid = 0
        info.uname = info.gname = "root"
        return info

    with tarfile.open(target, "w:gz", format=tarfile.GNU_FORMAT) as output:
        output.add(tree, arcname=".", filter=root_owned)


def debian_archive(target, directory):
    # Debian uses common ar format. BSD ar on macOS can add a symbol-table member.
    with target.open("wb") as output:
        output.write(b"!<arch>\n")
        for name in ("debian-binary", "control.tar.gz", "data.tar.gz"):
            member = directory / name
            size = member.stat().st_size
            output.write(f"{name + '/':<16}{0:<12}{0:<6}{0:<6}{'100644':<8}{size:<10}`\n".encode("ascii"))
            with member.open("rb") as contents:
                shutil.copyfileobj(contents, output)
            if size % 2:
                output.write(b"\n")


def stage(directory, jar):
    data = directory / "data"
    lib = data / "usr/lib/linuxcare-ai"
    unit = data / "usr/lib/systemd/system"
    docs = data / "usr/share/doc/linuxcare-ai"
    for target in (lib / "agent", unit, docs):
        target.mkdir(parents=True)
    shutil.copyfile(jar, lib / "linuxcare-ai.jar")
    for name in ("monitor.py", "server.py"):
        shutil.copyfile(ROOT / "agent" / name, lib / "agent" / name)
    for name in ("start.py", "smoke.py"):
        shutil.copyfile(ROOT / "scripts" / name, lib / name)
    shutil.copyfile(DEBIAN / "linuxcare-ai.service", unit / "linuxcare-ai.service")
    for name in ("installation.md", "linux-vm.md"):
        shutil.copyfile(ROOT / "docs" / name, docs / name)
    return data


def build(jar, directory, arch):
    name = f"{NAME}_{VERSION}_{arch}.deb"
    with tempfile.TemporaryDirectory(dir=directory) as temporary:
        staging = Path(temporary)
        control = staging / "metadata"
        control.mkdir()
        (control / "control").write_text(
            f"Package: {NAME}\nVersion: {VERSION}\nArchitecture: {arch}\n"
            "Section: admin\nPriority: optional\nMaintainer: CyberUday\n"
            "Depends: openjdk-21-jre-headless, python3 (>= 3.10), procps, systemd\n"
            "Description: Local system monitoring and troubleshooting dashboard\n"
            " LinuxCare AI collects read-only Linux resource metrics and keeps the\n"
            " authenticated management interface on loopback by default.\n"
        )
        for name_of_script in ("postinst", "prerm", "postrm"):
            script = control / name_of_script
            shutil.copyfile(DEBIAN / name_of_script, script)
            script.chmod(0o755)
        archive(staging / "control.tar.gz", control)
        archive(staging / "data.tar.gz", stage(staging, jar))
        (staging / "debian-binary").write_text("2.0\n")
        debian_archive(staging / name, staging)
        (staging / name).replace(directory / name)
    print(directory / name)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--arch", choices=("arm64", "amd64", "both"), default="both")
    parser.add_argument("--out", type=Path, default=ROOT / ".local/packages")
    parser.add_argument("--jar", type=Path, default=ROOT / "backend/target/linuxcare-ai.jar")
    args = parser.parse_args()
    if not args.jar.is_file():
        parser.error("Build the dashboard JAR with Maven's dashboard profile first.")
    with ZipFile(args.jar) as jar:
        if "BOOT-INF/classes/static/index.html" not in jar.namelist():
            parser.error("The JAR is missing the dashboard. Build with the dashboard profile.")
    args.out.mkdir(parents=True, exist_ok=True)
    for arch in ("arm64", "amd64") if args.arch == "both" else (args.arch,):
        build(args.jar.resolve(), args.out.resolve(), arch)


if __name__ == "__main__":
    main()
