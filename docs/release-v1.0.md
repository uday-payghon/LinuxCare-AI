# LinuxCare AI 1.0.0

LinuxCare AI by CyberUday monitors local Linux and macOS systems with a single loopback dashboard. It includes resource history, read-only process and package inventory, diagnostics, an activity log, and offline troubleshooting with optional local Ollama inference.

## Release gates

- Java, frontend and Python tests, the bundled build, and the live API and browser checks pass.
- Ubuntu 24.04 and Debian 13 package installation smoke tests pass for ARM64 and AMD64.
- The demo artifact is built from `demo/` alone. It contains fictional sample telemetry and makes no API requests.

The release workflow creates a draft in the existing private repository after the automated Linux installation checks. GitHub-hosted workflows are manually triggered because private-repository jobs consume the owner's compute allowance. Public distribution or paid hosting requires separate authorization. [GitHub Actions billing](https://docs.github.com/en/billing/concepts/product-billing/github-actions)

Before publishing, verify the installed systemd service with PostgreSQL on the target Linux systems and record the results using the [Linux VM checklist](linux-vm.md).

## Packages

Select the `arm64` or `amd64` package for your system. Compare the downloaded file with the published `SHA256SUMS` before installing. Read the [installation guide](installation.md) for PostgreSQL and systemd setup.

The static demo is distributed separately. To explore it locally, serve the demo directory over a loopback-only web server.
