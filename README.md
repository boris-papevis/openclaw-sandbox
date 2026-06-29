# OpenClaw Sandbox

Functional browser-based prototype: start a private OpenClaw runtime and chat with it in the browser.

## Status

Working vertical slice:

- Kotlin/Ktor backend starts one Docker-isolated OpenClaw runtime per browser session.
- SQLite records session/runtime lifecycle metadata. Chat contents and provider secrets stay out of the database.
- React/Vite UI starts a session and chats through the backend.
- Backend holds OpenClaw Gateway credentials; the browser never sees runtime tokens or ports.
- OpenClaw uses `openrouter/deepseek/deepseek-chat` by default via `OPENROUTER_API_KEY`.

## Local run

```bash
cp .env.example .env
# edit .env and set OPENROUTER_API_KEY, or export a provider key in your shell
./scripts/demo.sh
```

The demo script starts backend and frontend, prints the local URLs, and stops both processes when you press any key in that terminal.

Open http://127.0.0.1:5173, start a session from the status card, then send a chat message.

Admin/status view: http://127.0.0.1:5173/admin

Prereqs: Docker daemon, Java 17+, Node 20+, Gradle.

## Smoke evidence

Last local smoke test:

```text
POST /api/sessions/current -> READY
OpenClaw container -> healthy
Browser WS /api/sessions/{id}/chat -> {"type":"assistant","text":"OK","final":true}
```

Checks run:

```bash
gradle :backend:test --no-daemon --console=plain
npm --prefix frontend ci
npm --prefix frontend run build
docker --version
```

Real backend/Docker/OpenClaw/provider smoke, when Docker and a provider key are available:

```bash
export OPENROUTER_API_KEY=...
./scripts/test-e2e-real.sh
```

## Docs

- [Spec](docs/SPEC.md)
- [Implementation plan](docs/IMPLEMENTATION_PLAN.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Assumptions](docs/ASSUMPTIONS.md)
- [Security](docs/SECURITY.md)
- [Scaling](docs/SCALING.md)
- [AI usage](docs/AI_USAGE.md)
- [Testing notes](docs/TESTING.md)

## Scope

In: isolated runtime per session, browser chat, status/admin view, cleanup, docs.

Out: billing, real accounts, social integrations, production orchestration manifests, warm pool, resume.
