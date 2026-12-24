# LinuxCare AI

LinuxCare AI by CyberUday provides local system monitoring for Linux and macOS. Its Python agent reports read-only telemetry. The Java 21 backend serves the React dashboard and API on one loopback address. PostgreSQL stores 24 hours of metric history and 30 days of activity, with an optional H2 development database.

## Start from source

Use Python 3.10+, Java 21, Maven, Node 20.19+ with npm, and Docker Compose or a local PostgreSQL server. On macOS, the scripts can use Java 21 from Android Studio and Maven from IntelliJ.

```sh
python3 scripts/start.py --build --smoke-test
```

The launcher creates an owner-only `.env` if needed, builds the frontend and backend, starts PostgreSQL through Compose, and runs the agent and application. Open [LinuxCare AI](http://127.0.0.1:8080/) and use the operator credentials from your `.env`. The [OpenAPI reference](http://127.0.0.1:8080/openapi.json) is served on the same address. Control-C stops the two application processes and preserves the database.

Use `python3 scripts/start.py --db existing` with an existing local PostgreSQL server. Set `LINUXCARE_DB_URL`, `LINUXCARE_DB_USER` and `LINUXCARE_DB_PASSWORD` in `.env` as needed. Use `--db h2` for a local H2 database under `.local/`. The agent and API ports default to 8765 and 8080 and can be changed with `LINUXCARE_AGENT_PORT` and `LINUXCARE_API_PORT`.

For frontend development, start the application first and run `npm --prefix frontend run dev`. It proxies API requests from `http://127.0.0.1:5173` to the live local backend. Set `LINUXCARE_PROXY_TARGET` if you changed the backend port.

## Optional Ollama assistant

Install Ollama separately and load a local model that fits your machine. Set the model name in `.env` and restart LinuxCare AI:

```dotenv
LINUXCARE_AI_PROVIDER=ollama
LINUXCARE_AI_MODEL=qwen2.5:3b
```

The Ollama adapter uses `http://127.0.0.1:11434/api/chat` by default. The operator opts in for each question. The adapter sends the question and relevant built-in guides, and an unavailable model, timeout, or empty reply falls back to those guides. The assistant has no command execution or system modification feature. To use the existing OpenAI-compatible adapter, set `LINUXCARE_AI_PROVIDER=compatible`, the full chat-completions `LINUXCARE_AI_URL`, `LINUXCARE_AI_MODEL`, and an optional `LINUXCARE_AI_KEY`. [Ollama chat API](https://docs.ollama.com/api/chat)

## Docker development

```sh
test -f .env || python3 scripts/configure.py
docker compose -f compose.dev.yaml up --build
```

This isolated environment exposes only the dashboard on host loopback. It samples the Linux container environment and keeps the agent and PostgreSQL ports internal. The source launcher runs the agent natively for real Mac or Linux host telemetry. Use `docker compose -f compose.dev.yaml down` to stop the development stack while preserving its data volume.

## Verify and distribute

```sh
PYTHONPATH=agent python3 -m unittest discover -s agent/tests -v
npm --prefix frontend test
npm --prefix frontend run build
./scripts/mvn -Pdashboard package
# Run these with an authenticated stack already running
set -a; . ./.env; set +a
python3 scripts/smoke.py
npm --prefix frontend run test:e2e
```

The browser test requires a local browser. Use `LINUXCARE_BROWSER_CHANNEL=chrome npm --prefix frontend run test:e2e` with Google Chrome installed, or run `npm --prefix frontend exec -- playwright install chromium` for Playwright's browser. Tests avoid saving screenshots, traces, or video of real telemetry.

- [Ubuntu and Debian packages](docs/installation.md)
- [Linux VM verification](docs/linux-vm.md)
- [Static demo](demo/README.md)
- [Release gates](docs/release-v1.0.md)
