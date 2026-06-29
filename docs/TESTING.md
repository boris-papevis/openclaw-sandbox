# Testing Notes

## Current checks

```bash
gradle :backend:test --no-daemon --console=plain
npm --prefix frontend ci
npm --prefix frontend run build
docker --version
```

Backend tests cover config parsing, cleanup policy, SQLite session lifecycle basics, OpenClaw readiness error messages, OpenClaw response parsing, and session security boundaries. Frontend currently uses TypeScript build as its guardrail.

## Real backend/Docker/OpenClaw smoke

Prefer the real smoke script when Docker and provider credentials are available:

```bash
export OPENROUTER_API_KEY=...
./scripts/test-e2e-real.sh
```

This starts a temporary backend on `127.0.0.1:${PORT:-18080}`, creates a real session, launches a real Docker OpenClaw container, sends a chat message through the backend WebSocket, checks admin status, then stops the session/container. It does not drive the browser UI.

It is intentionally opt-in because it spends provider tokens and requires Docker Desktop/daemon. No fake OpenClaw is used in this smoke.

## Coverage gaps

- Ktor route tests for admin auth.
- Docker CLI wrapper tests around command failure parsing.
- Chat bridge tests around OpenClaw HTTP failures and response parsing.
- Frontend component tests are intentionally omitted for the prototype.
