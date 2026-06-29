# Implementation Plan — OpenClaw Sandbox

## Build Order

### 1. Project scaffold

- Create a new project directory for the prototype.
- Initialize a git repository there.
- Add `.gitignore` first for `data/`, build outputs, env files, internal conductor docs, and local IDE files.
- Create `backend/` Kotlin/Ktor project.
- Create `frontend/` React/Vite/TypeScript project.
- Add host-run demo and smoke scripts.

### 2. Backend foundation

- Ktor app with config loaded from env.
- `/healthz`, `/readyz`, `/metrics`.
- SQLite connection and explicit schema initializer.
- Tables:
 - `sessions`
 - `events`
- Structured stdout logging.

### 3. Session lifecycle

- `POST /api/sessions/current`: get or create current browser-client session.
- `GET /api/sessions/current`.
- `POST /api/sessions/{id}/stop`.
- HttpOnly random `client_id` cookie.
- Enforce one active session per browser client.
- Enforce `MAX_ACTIVE_SESSIONS`.

### 4. Docker runtime manager

- Docker availability check.
- OpenClaw image check/pull helper.
- Start container with:
 - session labels;
 - per-session workspace under `data/workspaces/<sessionId>`;
 - CPU/memory/process limits;
 - no Docker socket.
- Stop/remove container.
- Startup reconciliation from Docker labels.

### 5. OpenClaw provider/runtime setup

- Read provider secrets from env only.
- Admin provider status page/API.
- Check OpenClaw image availability.
- Check runtime startup and Gateway readiness.
- Check chat protocol readiness.

### 6. OpenClaw chat adapter

- Backend WebSocket endpoint for browser chat.
- Adapter calls OpenClaw Gateway HTTP chat-completions endpoint.
- Keep OpenClaw Gateway tokens backend-side.
- Record activity timestamps and lifecycle events without storing message content.

### 7. Cleanup and snapshot

- Hard TTL.
- Idle TTL based on backend-observed activity.
- Snapshot workspace to `data/snapshots/<sessionId>.tar.gz` before stop.
- Document that production runtime leases should account for background tasks/cron.

### 8. Frontend

- Landing page.
- Session status panel with start/refresh/stop controls.
- Embedded chat UI.
- Stop session button.
- Admin/status view:
 - provider status;
 - sessions table;
 - active counts;
 - container status;
 - startup time / idle age where available.

### 9. Docs

- `README.md`
- `ARCHITECTURE.md`
- `SECURITY.md`
- `SCALING.md`
- `ASSUMPTIONS.md`
- `AI_USAGE.md`

### 10. Verification

- Backend unit tests for session lifecycle and cleanup decisions.
- Integration tests with fake Docker command output where useful.
- Optional Docker smoke script:
 - health;
 - DB schema initialization;
 - Docker availability;
 - OpenClaw image check;
 - create session;
 - chat readiness if provider configured.
- Demo command transcript and optional short video/GIF.

## Implementation Priorities

1. Session lifecycle + DB.
2. Docker start/stop/reconciliation.
3. OpenClaw readiness.
4. Chat adapter.
5. Frontend chat/status.
6. Cleanup/snapshot.
7. Admin/metrics polish.
8. Docs and smoke evidence.

## Risk Controls

- If OpenClaw Gateway protocol differs from docs, keep adapter minimal and document discovered behavior.
- If provider check is slow, make it manual in admin and avoid running it on every page load.
- Run the backend on the host for the local demo so it can manage Docker directly; document why production should use runtime-local networking plus a bridge/gateway layer.
