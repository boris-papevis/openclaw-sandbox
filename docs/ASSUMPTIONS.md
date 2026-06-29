# Assumptions — OpenClaw Sandbox

## Product assumptions

- The browser app target is the functional core flow. Pixel-perfect product UI is out of scope.
- The core evaluated path is: start private runtime → wait until ready → chat in browser.
- Browser chat is enough; Telegram, WhatsApp, Slack, billing, and OAuth are out of scope.
- One browser client gets one active session. Parallel sessions are supported via different browser clients/incognito windows and global backend limits.

## Runtime assumptions

- A session maps to one isolated OpenClaw container.
- Each container has its own workspace directory.
- OpenClaw's `openclaw/default` chat-completions target is enough because each container/workspace already provides isolation.

## Provider assumptions

- Provider secrets are configured by environment variables only.
- The default demo model is `openrouter/deepseek/deepseek-chat` via `OPENCLAW_MODEL`; override it if OpenRouter availability changes.
- Admin UI can check provider/runtime status but does not store provider secrets.
- If no provider is configured, backend starts and explains setup; session start is disabled/fails clearly.

## Networking assumptions

- Frontend talks only to the Kotlin backend.
- Backend hides OpenClaw Gateway token and runtime network details.
- MVP may use local Docker networking or host port allocation, depending on what works reliably in local Docker.
- Localhost-mapped runtime ports are acceptable for the prototype. Production networking is covered in [Scaling](SCALING.md).

## Cleanup assumptions

- Prototype idle cleanup is based on backend-observed activity, primarily session creation and user chat messages.
- OpenClaw may have background tasks or cron-like work. The prototype uses control-plane activity as the cleanup signal and documents runtime leases as a scale-path improvement.
- Snapshot restore/resume is out of scope. Snapshot creation is best effort: stop and cleanup paths attempt to archive the workspace, record the snapshot result, and still stop the runtime if local tar/workspace access fails.

## Scale assumptions

- Docker-per-session and SQLite are appropriate for a local prototype.
- Chat through the backend is acceptable for the prototype.
- Production scale paths are described in [Scaling](SCALING.md).

## Security assumptions

- Backend Docker control permissions are acceptable for the local prototype.
- Admin/setup is frictionless on localhost. Non-local admin behavior is described in [Security](SECURITY.md).
- Chat message content is not stored in control-plane lifecycle events.
