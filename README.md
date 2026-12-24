# LinuxCare AI

LinuxCare AI by CyberUday is a local monitoring console for Linux and macOS. The React dashboard reads through a Java 21 Spring Boot API. A Python agent samples the monitored host. PostgreSQL stores 24 hours of metric history and 30 days of activity. The local development profile uses H2.

## Run locally

Prerequisites are Python 3.10+, Java 21, Maven 3.9+, Node 20.19+ with npm, and PostgreSQL. Docker Compose can start the database. On macOS, `scripts/mvn` can use the Java and Maven already bundled with Android Studio and IntelliJ. Set `JAVA_HOME` if using another Java 21 installation.

From the repository root:

```sh
python3 scripts/configure.py
docker compose up -d --wait postgres
./scripts/mvn package
npm --prefix frontend install
npm --prefix frontend run build
```

Start each component in its own terminal. Run the commands from the repository root.

1. Agent: `set -a; source .env; set +a; python3 agent/server.py`
2. API: `set -a; source .env; set +a; "${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}/bin/java" -jar backend/target/linuxcare-api-0.3.0.jar`. On Linux with Java 21 on PATH, use `java -jar backend/target/linuxcare-api-0.3.0.jar` after loading the environment.
3. Dashboard: `npm --prefix frontend run dev`

Open [Dashboard](http://127.0.0.1:5173). Use `LINUXCARE_USERNAME` and `LINUXCARE_PASSWORD` from your local `.env`. The API listens on [port 8080](http://127.0.0.1:8080/openapi.json) and the Python agent listens on port 8765. The Vite proxy keeps dashboard API requests on the same origin. `npm --prefix frontend run preview` serves a built dashboard on port 4173.

For a local run without PostgreSQL, skip the Docker step, create `.local/` at the repository root, and add `--spring.profiles.active=local` to the Java command. The H2 database lives in `.local/` and has its own history. For an existing PostgreSQL instance, set `LINUXCARE_DB_URL`, `LINUXCARE_DB_USER` and `LINUXCARE_DB_PASSWORD` in `.env`.

The API uses HTTP Basic authentication and session-backed CSRF protection for assistant requests. It expects a loopback agent URL and a shared bearer token. Keep the services on loopback for development. The built-in account is intended for a single local operator.

## Monitoring and troubleshooting

- Resource charts use agent samples. Filesystem totals cover the root mount. Process tables show the 100 highest-CPU processes at each collection.
- Package inventory supports dpkg, RPM, Pacman and Homebrew formulae. The inventory shows installed versions.
- The offline assistant selects built-in guides in [trusted](backend/src/main/resources/trusted) from keywords in the question. To enable an optional OpenAI-compatible provider, set `LINUXCARE_AI_URL` to the full chat-completions endpoint, `LINUXCARE_AI_MODEL` to the provider’s model name, and `LINUXCARE_AI_KEY` if required. Use HTTPS or a loopback HTTP endpoint.
- The provider runs only when the operator opts in for a question. It receives that question and matching guides. The dashboard renders replies as text and exposes read-only monitoring and troubleshooting endpoints. System changes require separate operator action.
- OpenAPI 3.1 is served at `/openapi.json`.

## Verify

```sh
PYTHONPATH=agent python3 -m unittest discover -s agent/tests -v
./scripts/mvn test
npm --prefix frontend test
npm --prefix frontend run build
set -a; source .env; set +a
python3 scripts/smoke.py
```

The smoke check needs the live agent and API. The Spring integration tests use the H2 development database, exercise authentication, CSRF, JPA history and diagnostic events, and substitute a deterministic agent. See the [Linux VM checklist](docs/linux-vm.md) for testing against real Linux telemetry and PostgreSQL.
