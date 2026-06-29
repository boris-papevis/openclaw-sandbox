# Architecture

## Purpose

This prototype proves one path: a browser user starts a private OpenClaw runtime and chats with it without seeing runtime credentials or container details.

It is intentionally a small local system. Production concerns are documented as scale paths only when they affect the prototype design.

## Shape

```text
Browser UI
  -> Kotlin control plane
  -> SQLite metadata
  -> Docker-managed OpenClaw runtime
```

The control plane owns session lifecycle. OpenClaw owns agent behavior.

## Main components

### Browser UI

- Landing page with one start action.
- Session status and embedded chat.
- Small admin/status view for local review.

The browser talks only to the backend.

### Kotlin control plane

Responsibilities:

- create or return the active session for a browser client;
- start and stop one OpenClaw runtime per session;
- check runtime and chat readiness;
- adapt browser chat messages to OpenClaw's Gateway HTTP chat-completions endpoint;
- record lifecycle events without message content;
- expire idle or over-TTL sessions.

### SQLite metadata

SQLite stores only local control-plane state:

- sessions;
- lifecycle events.

It does not store provider secrets or chat contents.

### OpenClaw runtime

Each active session gets:

- one OpenClaw container;
- one workspace directory;
- one backend-held OpenClaw Gateway token.

Isolation is provided by the container, workspace, and backend session boundary.

## Key decisions

### Backend OpenClaw adapter

The browser sends chat messages to the backend. The backend forwards them to OpenClaw and returns the assistant response.

This keeps OpenClaw gateway tokens, container ports, and runtime network details out of the browser. It also gives the backend one place to check session ownership, record activity, and stop requests to expired sessions.

The prototype uses OpenClaw's real Gateway HTTP chat-completions endpoint. This verifies the real runtime boundary with the real agent path. Trade-off: responses are returned as complete messages; token streaming is deferred. At higher concurrency, this path moves naturally to a dedicated chat gateway or runtime-local bridge so the control plane stays mostly lifecycle-focused.

### Docker runtime management

Docker is enough to prove per-session runtime isolation on a local machine. Kubernetes or another local orchestrator would add setup risk for reviewers without proving a different security boundary in this prototype.

### Cold start only

Cold start keeps runtime ownership obvious. Warm pools are a later latency optimization because they need careful late binding of workspace, auth, and state.

### Environment-only provider secrets

Provider secrets come from environment variables.

## Runtime lifecycle

```text
new session
  -> create workspace
  -> start OpenClaw container
  -> wait for gateway/chat readiness
  -> chat
  -> idle TTL or hard TTL
  -> best-effort snapshot workspace
  -> stop container
```

Startup reconciliation uses container labels to find previously managed containers after backend restart.

## Non-goals

- Billing.
- Real accounts.
- Social integrations.
- Production manifests.
- Warm pool.
- Resume from snapshot.
- Full OpenClaw Control UI clone.
