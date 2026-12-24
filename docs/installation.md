# Install LinuxCare AI on Ubuntu or Debian

The packages target Ubuntu 24.04 LTS and Debian 13 on ARM64 and AMD64. Choose the package matching `dpkg --print-architecture`. The package installs a Java 21 runtime if needed. It places the application under `/usr/lib/linuxcare-ai` and a systemd unit under `/usr/lib/systemd/system`. It uses a dedicated systemd user and does not start until you configure and enable it.

Java 21 is available from the [Ubuntu 24.04 package archive](https://packages.ubuntu.com/noble/openjdk-21-jre-headless) and the [Debian 13 package archive](https://packages.debian.org/trixie/openjdk-21-jre-headless).

## Install and configure

From a Linux terminal in the directory containing the package:

```sh
sudo apt update
sudo apt install "./linuxcare-ai_1.0.0_$(dpkg --print-architecture).deb"
sudo install -d -m 0700 /etc/linuxcare-ai
sudo touch /etc/linuxcare-ai/linuxcare.env
sudo chmod 0600 /etc/linuxcare-ai/linuxcare.env
sudoedit /etc/linuxcare-ai/linuxcare.env
```

Configure a dedicated database and account on a local PostgreSQL server. Set the following values in `/etc/linuxcare-ai/linuxcare.env`. Use independently generated credentials. An agent token requires at least 24 printable ASCII characters and an operator password requires at least 16.

```dotenv
LINUXCARE_USERNAME=operator
LINUXCARE_PASSWORD=REPLACE_WITH_UNIQUE_OPERATOR_PASSWORD
LINUXCARE_AGENT_TOKEN=REPLACE_WITH_UNIQUE_AGENT_TOKEN
LINUXCARE_DB_URL=jdbc:postgresql://127.0.0.1:5432/linuxcare
LINUXCARE_DB_USER=linuxcare
LINUXCARE_DB_PASSWORD=REPLACE_WITH_DATABASE_PASSWORD
```

```sh
sudo systemctl enable --now linuxcare-ai
sudo systemctl status linuxcare-ai --no-pager
```

Open [the local dashboard](http://127.0.0.1:8080/). Check the service log with `sudo journalctl -u linuxcare-ai -n 100`. After upgrading an existing package, restart the service when ready.

Open [the Linux VM verification checklist](linux-vm.md) for service and host telemetry testing. The package includes the smoke script at `/usr/lib/linuxcare-ai/smoke.py`. Run it from a shell that is authorized to read the service settings. Preserve the configuration and database if migrating or uninstalling the package.

## Build and verify a package

From a source checkout:

```sh
npm --prefix frontend ci
npm --prefix frontend run build
./scripts/mvn -Pdashboard clean package
python3 packaging/build_deb.py --arch both
packaging/test-container.sh ubuntu:24.04 arm64 .local/packages/linuxcare-ai_1.0.0_arm64.deb
packaging/test-container.sh debian:13-slim amd64 .local/packages/linuxcare-ai_1.0.0_amd64.deb
```

Repeat the container test for both architectures on both distributions. For a release, also test the installed systemd unit against PostgreSQL on clean Linux VMs or equivalent native hosts. Verify service start and restart, database persistence, loopback binding and real host telemetry. Record the distro, architecture, and checks before allowing release automation. Container installation tests run the packaged service directly using H2.
