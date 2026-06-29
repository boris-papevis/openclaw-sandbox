# OpenClaw Sandbox

## Goal

Build a functional browser-based prototype: a user opens a web app, starts a private OpenClaw runtime, and chats with it in the browser.

The prototype focuses on the runtime/chat flow. Pixel-perfect product UI is out of scope.

## Target User Flow

1. User opens the landing page.
2. User clicks **Start session** in the status card.
3. Backend creates or returns the active session for this browser client.
4. Backend starts an isolated OpenClaw container.
5. Backend verifies OpenClaw Gateway chat readiness.
6. User chats through embedded browser UI.
7. Session expires by hard TTL or idle TTL.
8. Backend attempts a best-effort workspace snapshot, then stops the container.

## Scope

### In Scope

- React browser UI with landing, session status, chat, and simple admin view.
- Kotlin/Ktor control plane.
- SQLite metadata store for sessions and lifecycle events.
- Docker-managed OpenClaw runtime per active session.
- OpenClaw Gateway chat adapter in backend.
- Provider status view that shows which provider environment variables are configured.
- Container limits and basic hardening.
- Health, readiness, and metrics endpoints.
- TTL cleanup and startup reconciliation by Docker labels.
- Architecture, security, scaling, assumptions, and AI usage docs.

### Out of Scope

- Pixel-perfect product UI.
- Billing/pricing.
- Real user accounts, OAuth, or SSO.
- Social/messenger integrations.
- Production orchestration manifests.
- Warm pool implementation.
- Resume from snapshot.
- Full OpenClaw Control UI parity.

## Acceptance Criteria

**AC-1.** A local reviewer can start the app from README instructions.

**AC-2.** The app exposes a landing page with clear session controls.

**AC-3.** One browser client has at most one active session; repeated Start returns the active session.

**AC-4.** Different browser clients/incognito sessions can create parallel isolated sessions up to a configured global limit.

**AC-5.** Each active session maps to a separate OpenClaw container and workspace directory.

**AC-6.** The frontend never receives provider secrets or OpenClaw Gateway tokens.

**AC-7.** The backend verifies OpenClaw Gateway chat readiness before marking a session chat-ready.

**AC-8.** The embedded chat can send a user message to OpenClaw and render assistant output/events.

**AC-9.** Admin/status UI shows active sessions, statuses, age/idle age, container status, and provider check status.

**AC-10.** Stop and cleanup paths attempt a best-effort tar.gz workspace snapshot before removing the runtime.

**AC-11.** Backend exposes `/healthz`, `/readyz`, and `/metrics`.

**AC-12.** Lifecycle events are recorded without storing chat message content.

**AC-13.** Documentation explains architecture, scale path, security trade-offs, assumptions, and AI usage.

## Technology Choices

- Frontend: React + Vite + TypeScript + simple CSS.
- Backend: Kotlin + Ktor.
- Persistence: SQLite with a tiny explicit schema initializer and plain JDBC.
- Runtime orchestration: Docker CLI via Kotlin `ProcessBuilder`.
- Runtime: OpenClaw Docker image configured by environment, defaulting to a pinned image digest.
- Chat transport: browser WebSocket to backend; backend adapter to OpenClaw Gateway HTTP chat-completions endpoint.

## Key Decisions

### Kotlin/Ktor control plane

Chosen to align with a Kotlin-based control plane while keeping the prototype small.

### Docker runtime management

Docker is enough to demonstrate session isolation locally. Production can move the same runtime lifecycle to managed container orchestration.

### Backend OpenClaw adapter for MVP

The backend hides tokens, validates the boundary, records activity, and keeps the frontend independent from OpenClaw internals. It uses OpenClaw's real Gateway HTTP chat-completions endpoint. At production scale, the chat hot path should move to a dedicated chat gateway tier and/or a runtime-local bridge process. The architectural point is to keep the control plane out of the high-volume chat path.

### SQLite for prototype metadata

SQLite keeps local setup deterministic. At larger scale, session metadata needs storage chosen for write volume, consistency needs, and the number of backend/runtime nodes. If chat history is stored, keep it on a separate append-only path with batching, retention, and a store chosen for the expected read/write pattern.

### Cold start only

Warm pools are important for production latency but add assignment/auth/state complexity. This prototype documents the warm-pool path without implementing it.

## Provider Configuration

Provider secrets are read only from environment variables:

- `OPENAI_API_KEY`
- `ANTHROPIC_API_KEY`
- `OPENROUTER_API_KEY`

The admin page can check provider/runtime readiness but does not save secrets.

## Security Notes

- Admin/setup is open from localhost.
- Backend binds to localhost by default.
- When configured for non-local access, startup requires `ADMIN_TOKEN`, and non-local admin requests require a matching `X-Admin-Token` header.
- OpenClaw containers get CPU, memory, and process limits.
- OpenClaw containers do not receive the Docker socket.

## Scale Path

Prototype mapping to production:

| Prototype | Production path |
| --- | --- |
| Docker container per session | managed container runtime pool |
| SQLite metadata | session metadata storage chosen for write volume and consistency needs |
| local snapshots | object storage |
| backend chat adapter | dedicated chat gateway + runtime-local bridge |
| cold start | warm pool with late binding |
| single host | sharded runtime nodes / multi-cluster |
