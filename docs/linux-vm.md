# Linux VM verification

Use a fresh Ubuntu 24.04 or Debian 13 guest and record the distribution and architecture. Before release, cover ARM64 and AMD64 for both distributions. A Docker installation test checks package contents and starts the packaged application. The VM check also exercises the real systemd service and PostgreSQL.

1. Install the correct `.deb` using the [installation guide](installation.md). Configure a fresh local PostgreSQL database and start `linuxcare-ai.service`. Confirm `systemctl is-active linuxcare-ai` and record the result.
2. Confirm the API and agent bind only to loopback using `ss -lnt`. Check the dashboard and OpenAPI on port 8080. To view it from a host workstation, use `ssh -N -L 127.0.0.1:8080:127.0.0.1:8080 USER@GUEST_IP`.
3. Run the installed smoke test with the service settings loaded in an authorized shell. Verify CPU, RAM, root disk, swap, processes, packages, diagnostics, assistant guidance, activity, and settings. Compare with `free -b`, `df -h /`, and `ps -eo pid,pcpu,pmem,comm --sort=-pcpu`.
4. Restart the service and confirm metric history and recent activity survive. Confirm journal output contains no credentials. Record the service, persistence, and loopback results.
5. If testing Ollama, use a locally installed model, opt in for one question, and record whether the UI returns provider guidance. Stop Ollama and verify the same question uses offline fallback.
6. On a disposable VM, test package removal. Confirm the service stops and operator configuration and database data remain available for recovery.

Keep any VM verification evidence private. Do not attach screenshots, host details, credentials, or stored telemetry to public distribution artifacts.
