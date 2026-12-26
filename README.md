# Vigil

**Self-hosted uptime monitoring, alerting and public status pages.** Vigil checks your websites, APIs, servers and cron jobs, tells you the moment one goes down (e-mail, Slack, Discord, Telegram or webhook), and gives you a public status page to share with your users.

[![CI](https://github.com/ogulcankirtay/vigil/actions/workflows/ci.yml/badge.svg)](https://github.com/ogulcankirtay/vigil/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-25-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1?logo=postgresql&logoColor=white)
![React](https://img.shields.io/badge/React-19-20232A?logo=react&logoColor=61DAFB)
![Docker](https://img.shields.io/badge/Docker-ready-2496ED?logo=docker&logoColor=white)

![Dashboard](docs/dashboard.jpg)

| Monitor detail | Public status page |
|---|---|
| ![Monitor detail](docs/monitor-detail.jpg) | ![Status page](docs/status-page.jpg) |

## Features

- **Monitor types**
  - **HTTP(S):** method, accepted status codes (`200-299`, `200,301`…), timeout, redirects.
  - **Keyword:** the page must contain a given text (catches "200 OK but broken" pages).
  - **TCP port:** databases, mail servers, game servers…
  - **Heartbeat:** for cron jobs and backups. Your job calls a secret URL; if a ping is missing, you get an alert.
- **SSL certificate expiry** is recorded on every HTTPS check.
- **No false alarms:** a monitor goes DOWN only after *N* consecutive failures (configurable per monitor).
- **Alerts:** e-mail, Slack, Discord, Telegram and generic webhooks, with retries and backoff. One alert when a monitor goes down and one when it recovers, including how long it was down.
- **Incidents:** opened and resolved automatically, with cause and duration.
- **Statistics:** 24h / 7d / 30d / 90d uptime, response-time charts and 90-day history bars.
- **Public status pages** at `/status/<slug>`. They show health only, never your URLs or hosts.
- **Live dashboard** over Server-Sent Events.
- **Multi-user:** every user sees only their own monitors, channels and pages.
- **Ops-ready:** Prometheus metrics, health probes, Docker images, Flyway migrations, graceful shutdown.

## Architecture

```mermaid
flowchart LR
    subgraph app["Vigil (Spring Boot)"]
        sched["Check scheduler"]
        workers["Checkers on virtual threads"]
        recorder["Check recorder"]
        dispatcher["Outbox dispatcher"]
        api["REST API + SSE"]
    end
    db[("PostgreSQL")]
    targets["Websites, APIs, servers"]
    channels["E-mail, Slack, Discord, Telegram, webhooks"]
    ui["React dashboard + status pages"]
    jobs["Cron jobs"]

    sched -- "claim due monitors (SKIP LOCKED)" --> db
    sched --> workers
    workers -- "HTTP / TCP" --> targets
    workers --> recorder
    recorder -- "result, state, incident, outbox row in one tx" --> db
    dispatcher -- "claim pending alerts" --> db
    dispatcher --> channels
    jobs -- "ping" --> api
    ui <--> api
    api <--> db
```

### How a check flows

1. **Claim.** Every second, the scheduler runs one statement that selects due monitors with `FOR UPDATE SKIP LOCKED` and pushes their `next_check_at` one interval ahead. Any number of instances can poll the same table. Each due monitor goes to exactly one of them, with no leader election and no lock service (`ClaimConcurrencyIT` proves this with 8 concurrent pollers).
2. **Check.** Checks run on **virtual threads**, outside any transaction, against an immutable snapshot of the monitor. A semaphore caps concurrency per instance.
3. **Record.** One transaction locks the monitor row and does everything that follows from the result: it inserts the raw result, upserts the daily rollup, runs the state machine, opens or resolves the incident and writes alert rows to the **transactional outbox**. An alert exists if and only if the state change committed.
4. **Deliver.** The dispatcher claims outbox rows (again `SKIP LOCKED`, with a lease) and sends them. A failed delivery is retried with exponential backoff (15s, 30s, 1m… up to 1h) and marked `FAILED` after a configurable number of attempts. A slow Slack webhook never delays a check.
5. **Push.** After commit, the new state is pushed to the owner's open dashboards over SSE.

### Design decisions

| Decision | Why |
|---|---|
| PostgreSQL as the job queue (`SKIP LOCKED`) instead of Kafka/RabbitMQ | One dependency to run for a self-hosted tool. It is horizontally safe, and the workload (thousands of checks per minute) is well within what Postgres handles. |
| Transactional outbox for alerts | No lost and no phantom alerts: an alert is written atomically with the state change, and delivery is decoupled and retried. |
| Virtual threads for checks | Checks are I/O-bound and blocking. Virtual threads give simple blocking code that scales to thousands of concurrent checks. |
| Daily rollup table upserted per check | 30- and 90-day uptime queries read at most 90 rows per monitor, however many raw results exist. Raw results are pruned after a retention window. |
| N consecutive failures before DOWN | A single network blip should not wake anyone up. |
| Rotating refresh tokens with reuse detection | Access tokens live 15 minutes. Reusing a rotated refresh token revokes all of that user's sessions. |
| SSRF guard on monitor and webhook targets | On a shared instance users must not be able to probe the server's own network (cloud metadata, internal services). Every redirect hop is checked too. |

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 25, Spring Boot 4.1 (Web MVC, Data JPA, Security, OAuth2 Resource Server, Validation, Mail, Actuator) |
| Database | PostgreSQL 18, Flyway migrations, Hibernate |
| Auth | JWT (HS256) access tokens, opaque rotating refresh tokens, BCrypt |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS, Recharts |
| Observability | Micrometer + Prometheus (`/actuator/prometheus`), health probes |
| Testing | JUnit 5, Testcontainers (real PostgreSQL), Awaitility, in-process fake HTTP servers |
| Delivery | Docker (layered JRE image, non-root), Docker Compose, GitHub Actions |

## Getting started

### Run everything with Docker

```bash
git clone https://github.com/ogulcankirtay/vigil.git
cd vigil
docker compose --profile app up --build
```

Open http://localhost:3000 and create an account. Alert e-mails are caught by Mailpit at http://localhost:8025.

### Development

Prerequisites: JDK 25 (Gradle downloads it if missing), Docker, Node 22.

```bash
./gradlew bootRun              # starts PostgreSQL + Mailpit from compose.yaml, API on :8080
npm --prefix web install
npm --prefix web run dev       # dashboard on http://localhost:5173
```

API docs: http://localhost:8080/swagger-ui.html

### Tests

```bash
./gradlew test    # unit + integration tests (needs Docker for Testcontainers)
```

The integration tests run real checks against local fake servers. A site goes down and comes back, and the tests assert the state changes, the incident lifecycle, exactly one DOWN and one UP webhook, heartbeat pings, status-page privacy, tenant isolation and refresh-token reuse detection.

### Configuration

| Variable | Default | Description |
|---|---|---|
| `VIGIL_JWT_SECRET` | dev value | **Set in production.** At least 32 bytes. |
| `VIGIL_PUBLIC_URL` | `http://localhost:5173` | Base URL used in alert links and heartbeat URLs. |
| `VIGIL_ALLOW_PRIVATE_TARGETS` | `true` | Set to `false` on a public multi-user instance to block private and loopback targets. |
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | – | PostgreSQL connection. |
| `SPRING_MAIL_HOST` / `SPRING_MAIL_PORT` | `localhost:1025` | SMTP server for e-mail alerts. |
| `vigil.checks.min-interval-seconds` | `30` | Shortest allowed check interval. |
| `vigil.checks.max-monitors-per-user` | `50` | Per-user monitor limit. |
| `vigil.checks.max-concurrent-checks` | `200` | Concurrent checks per instance. |
| `vigil.checks.retention-days` | `30` | Raw check results older than this are deleted (daily stats are kept). |
| `vigil.notifications.max-attempts` | `6` | Delivery attempts before an alert is marked failed. |

## API overview

| Method | Path | Description |
|---|---|---|
| POST | `/api/auth/register`, `/api/auth/login`, `/api/auth/refresh`, `/api/auth/logout` | Authentication |
| GET/POST | `/api/monitors` | List / create monitors |
| GET/PUT/DELETE | `/api/monitors/{id}` | Read / update / delete a monitor |
| POST | `/api/monitors/{id}/pause`, `/api/monitors/{id}/resume` | Pause or resume checks |
| GET | `/api/monitors/{id}/uptime`, `/response-times`, `/checks`, `/daily`, `/incidents` | Statistics and history |
| GET | `/api/incidents` | Recent incidents across all monitors |
| GET/POST/PUT/DELETE | `/api/channels`, `/api/channels/{id}` | Notification channels |
| POST | `/api/channels/{id}/test` | Send a test notification |
| GET/POST/PUT/DELETE | `/api/status-pages`, `/api/status-pages/{id}` | Manage status pages |
| GET | `/api/public/status-pages/{slug}` | Public status page data (no auth, cacheable) |
| GET/POST/HEAD | `/api/heartbeat/{token}` | Heartbeat ping (no auth) |
| GET | `/api/live` | Server-Sent Events stream of monitor updates |

Example heartbeat at the end of a backup script:

```bash
pg_dump mydb > backup.sql && curl -fsS https://vigil.example.com/api/heartbeat/<token>
```

## Roadmap

- Multi-instance SSE fan-out through Postgres `LISTEN/NOTIFY`
- Maintenance windows and alert muting
- Checks from multiple regions with quorum
- SSL expiry warnings as alerts
- Table partitioning for very large check histories

---

Developed by [Oğulcan Kırtay](https://github.com/ogulcankirtay)
