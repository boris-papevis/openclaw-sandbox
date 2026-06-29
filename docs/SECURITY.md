# Security

## Security goal

Keep user-controlled OpenClaw runtime activity isolated from other sessions and keep secrets out of the browser.

## Boundaries

```text
Browser
 -> backend API / WebSocket
 -> OpenClaw runtime
```

The browser never talks directly to OpenClaw.

## Controls in the prototype

### Session isolation

- One active session maps to one OpenClaw container.
- Each session has a separate workspace directory.
- A global active-session limit prevents accidental local resource exhaustion.

### Session ownership

- Browser session ownership is represented by an `httpOnly`, `SameSite=Lax` `client_id` cookie.
- Session APIs only return, stop, or attach to sessions whose stored `clientId` matches that cookie.
- Session API responses do not expose OpenClaw Gateway tokens.

The `client_id` cookie is the session bearer credential. If it is stolen, that browser session is stolen. A deployed service should use user authentication and secure cookies over HTTPS.

### Secret handling

- Provider secrets are read from environment variables only.
- Provider secrets are not stored in SQLite.
- Secrets are not returned by admin APIs.
- OpenClaw Gateway tokens are stored in local SQLite for session routing and are never returned to the browser.
- The OpenClaw HTTP chat endpoint is enabled only inside each per-session runtime and is reached through a localhost-mapped port by the backend.

### Admin access

- Localhost admin/setup access is frictionless for this demo.
- When the backend binds to a non-local interface, startup requires `ADMIN_TOKEN`.
- Non-local admin requests are accepted only with a matching `X-Admin-Token` header.

### Runtime permissions

- OpenClaw containers do not receive the Docker socket.
- Containers get CPU, memory, and process limits.
- Workspace writes are scoped to the session workspace.

### Logging

- Lifecycle events are recorded.
- Chat message content is not stored in lifecycle events.
- Error messages are useful to the reviewer and avoid printing secrets.

## Known prototype risk

The backend can control Docker. That is acceptable for a local prototype, but it is too broad for a production control plane.

Provider and gateway secrets are passed to `docker run` as environment arguments in this prototype. A production runtime manager should pass secrets outside process argv, for example through an orchestrator secret mechanism.

A production version would split runtime allocation from the public control plane and enforce narrower runtime-manager permissions at the orchestration layer.

## Deliberate omissions

- No account system.
- No multi-tenant auth model.
- No payment or billing security path.
- No long-term secret store.
- Frontend dependencies are pinned with `package-lock.json`; Gradle dependencies use fixed versions, but Gradle dependency locking/verification is not enabled for this prototype.

Those are out of scope for the prototype and would distract from the isolated-runtime flow.
