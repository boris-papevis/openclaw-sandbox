# Agent Rules — OpenClaw Sandbox

## Goal

Build the smallest working prototype that satisfies the prototype: start an isolated OpenClaw runtime and chat with it in the browser.

## Local rules

- Keep the core flow working before adding polish.
- Prefer deleting existing code before adding abstractions.
- Do not add production-looking infrastructure unless it runs locally and helps the demo.
- Keep public docs concise and reviewer-facing.
- Put private/conductor notes under `docs/internal/` only; this path is gitignored.
- Do not store provider secrets in files or SQLite. Use environment variables.
- Do not expose OpenClaw tokens to the browser.

## Planned stack

- Backend: Kotlin/Ktor.
- Frontend: React/Vite/TypeScript.
- Metadata: SQLite.
- Runtime: Docker-managed OpenClaw container per active session.

## Checks before handoff

- App starts from README commands.
- `/healthz`, `/readyz`, `/metrics` respond.
- Session lifecycle works or failure is explicit.
- Docs explain any deliberate shortcut.
