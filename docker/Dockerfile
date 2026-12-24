FROM node:22-bookworm-slim AS web
WORKDIR /src/frontend
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY backend/ backend/
COPY --from=web /src/frontend/dist frontend/dist
RUN mvn -B -f backend/pom.xml -Pdashboard -DskipTests package

FROM eclipse-temurin:21-jre-noble
RUN apt-get update \
    && apt-get install -y --no-install-recommends python3 procps \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --home-dir /opt/linuxcare linuxcare
WORKDIR /opt/linuxcare
COPY --from=build /src/backend/target/linuxcare-ai.jar ./
COPY scripts/start.py scripts/smoke.py ./
COPY agent/ agent/
USER 10001
ENTRYPOINT ["python3", "/opt/linuxcare/start.py", "--installed"]
