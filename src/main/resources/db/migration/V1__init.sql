-- Users and authentication -------------------------------------------------

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(320) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    display_name  VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Refresh tokens are stored hashed (SHA-256) so a database leak does not leak sessions.
CREATE TABLE refresh_tokens (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);

-- Monitors -------------------------------------------------------------------

CREATE TABLE monitors (
    id                    BIGSERIAL PRIMARY KEY,
    owner_id              BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name                  VARCHAR(100) NOT NULL,
    type                  VARCHAR(20)  NOT NULL,           -- HTTP, KEYWORD, TCP, HEARTBEAT
    url                   VARCHAR(2048),                   -- HTTP / KEYWORD
    http_method           VARCHAR(10)  NOT NULL DEFAULT 'GET',
    expected_status       VARCHAR(50)  NOT NULL DEFAULT '200-299',
    keyword               VARCHAR(500),                    -- KEYWORD
    host                  VARCHAR(255),                    -- TCP
    port                  INTEGER,                         -- TCP
    heartbeat_token       VARCHAR(64) UNIQUE,              -- HEARTBEAT
    interval_seconds      INTEGER      NOT NULL,
    timeout_ms            INTEGER      NOT NULL DEFAULT 10000,
    failure_threshold     INTEGER      NOT NULL DEFAULT 2,
    paused                BOOLEAN      NOT NULL DEFAULT FALSE,

    -- runtime state, owned by the check pipeline
    status                VARCHAR(20)  NOT NULL DEFAULT 'PENDING', -- PENDING, UP, DOWN
    consecutive_failures  INTEGER      NOT NULL DEFAULT 0,
    last_checked_at       TIMESTAMPTZ,
    last_response_ms      INTEGER,
    last_message          VARCHAR(500),
    last_ping_at          TIMESTAMPTZ,                     -- HEARTBEAT
    ssl_expires_at        TIMESTAMPTZ,
    next_check_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    status_changed_at     TIMESTAMPTZ,

    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version               BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_monitors_owner ON monitors (owner_id);
-- The scheduler polls this: only active monitors, ordered by due time.
CREATE INDEX idx_monitors_due ON monitors (next_check_at) WHERE paused = FALSE;

-- One row per executed check. Raw rows are pruned after a retention window;
-- long-term uptime comes from monitor_daily_stats.
CREATE TABLE check_results (
    id                BIGSERIAL PRIMARY KEY,
    monitor_id        BIGINT       NOT NULL REFERENCES monitors (id) ON DELETE CASCADE,
    checked_at        TIMESTAMPTZ  NOT NULL,
    success           BOOLEAN      NOT NULL,
    response_time_ms  INTEGER,
    status_code       INTEGER,
    message           VARCHAR(500)
);
CREATE INDEX idx_check_results_monitor_time ON check_results (monitor_id, checked_at DESC);
CREATE INDEX idx_check_results_time ON check_results (checked_at);

-- Daily rollup, upserted on every check so uptime queries never scan raw results.
CREATE TABLE monitor_daily_stats (
    monitor_id          BIGINT  NOT NULL REFERENCES monitors (id) ON DELETE CASCADE,
    day                 DATE    NOT NULL,
    total_checks        INTEGER NOT NULL DEFAULT 0,
    successful_checks   INTEGER NOT NULL DEFAULT 0,
    response_time_sum   BIGINT  NOT NULL DEFAULT 0,
    response_time_count INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (monitor_id, day)
);

CREATE TABLE incidents (
    id           BIGSERIAL PRIMARY KEY,
    monitor_id   BIGINT       NOT NULL REFERENCES monitors (id) ON DELETE CASCADE,
    started_at   TIMESTAMPTZ  NOT NULL,
    resolved_at  TIMESTAMPTZ,
    cause        VARCHAR(500)
);
CREATE INDEX idx_incidents_monitor ON incidents (monitor_id, started_at DESC);
-- At most one open incident per monitor.
CREATE UNIQUE INDEX uq_incidents_open ON incidents (monitor_id) WHERE resolved_at IS NULL;

-- Notifications ----------------------------------------------------------------

CREATE TABLE notification_channels (
    id          BIGSERIAL PRIMARY KEY,
    owner_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type        VARCHAR(20)  NOT NULL,   -- EMAIL, WEBHOOK, SLACK, DISCORD, TELEGRAM
    name        VARCHAR(100) NOT NULL,
    target      VARCHAR(2048) NOT NULL,  -- e-mail address, webhook URL or Telegram chat id
    secret      VARCHAR(255),            -- Telegram bot token
    enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_channels_owner ON notification_channels (owner_id);

CREATE TABLE monitor_channels (
    monitor_id  BIGINT NOT NULL REFERENCES monitors (id) ON DELETE CASCADE,
    channel_id  BIGINT NOT NULL REFERENCES notification_channels (id) ON DELETE CASCADE,
    PRIMARY KEY (monitor_id, channel_id)
);

-- Transactional outbox: alerts are written in the same transaction as the state
-- change that caused them, then delivered (with retries) by a separate dispatcher.
CREATE TABLE notification_outbox (
    id               BIGSERIAL PRIMARY KEY,
    channel_id       BIGINT       NOT NULL REFERENCES notification_channels (id) ON DELETE CASCADE,
    monitor_id       BIGINT       REFERENCES monitors (id) ON DELETE CASCADE,
    event_type       VARCHAR(20)  NOT NULL,   -- DOWN, UP, TEST
    subject          VARCHAR(300) NOT NULL,
    body             TEXT         NOT NULL,
    status           VARCHAR(20)  NOT NULL DEFAULT 'PENDING',  -- PENDING, SENT, FAILED
    attempts         INTEGER      NOT NULL DEFAULT 0,
    next_attempt_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_error       VARCHAR(1000),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    sent_at          TIMESTAMPTZ
);
CREATE INDEX idx_outbox_pending ON notification_outbox (next_attempt_at) WHERE status = 'PENDING';

-- Public status pages ------------------------------------------------------------

CREATE TABLE status_pages (
    id           BIGSERIAL PRIMARY KEY,
    owner_id     BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    slug         VARCHAR(60)  NOT NULL UNIQUE,
    title        VARCHAR(100) NOT NULL,
    description  VARCHAR(500),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE status_page_monitors (
    status_page_id  BIGINT  NOT NULL REFERENCES status_pages (id) ON DELETE CASCADE,
    monitor_id      BIGINT  NOT NULL REFERENCES monitors (id) ON DELETE CASCADE,
    position        INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (status_page_id, monitor_id)
);
