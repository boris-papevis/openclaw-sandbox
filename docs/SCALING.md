# Scaling

## Prototype ceiling

The local prototype is intentionally small:

- one backend process;
- SQLite metadata;
- one Docker container per active session;
- cold starts;
- backend on the chat streaming path.

This is enough to validate the architecture and demo isolation. The final scale model is documented below as growth paths.

## Scale pressure points

### Runtime startup latency

Cold starts are simple but slow. A larger system can keep a pool of unassigned warm runtimes and bind user state only when a session is allocated.

### Streaming path

The MVP backend adapts browser chat to OpenClaw chat. At high concurrency, chat traffic can move to a dedicated chat gateway and/or runtime-local bridge so lifecycle APIs stay focused on session management.

### Metadata store

SQLite is fine for local metadata. At larger scale, session metadata needs storage chosen for write volume, consistency needs, and the number of backend/runtime nodes. If chat history is stored, keep it on a separate append-only path with batching, retention, and a store chosen for the expected read/write pattern.

### State storage
The prototype writes local workspace snapshots. A larger system can put snapshots in object storage and make restore explicit.

### Runtime placement

A single host eventually runs out of CPU, memory, ports, and disk. Runtime allocation can move to a managed container runtime pool with shard-aware placement and per-node cleanup.

## What stays the same

The important boundaries stay the same:

```text
control plane creates sessions
runtime plane runs OpenClaw
chat path keeps runtime secrets server-side
workspace/state is per session
```

## Metrics that matter first

- active sessions;
- sessions starting;
- failed starts;
- average startup time;
- expired/cleaned sessions;
- chat-ready failures;
- cleanup failures.

Avoid per-session metric labels. Use logs or lifecycle events for per-session debugging.

## Deferred production work

- Warm pool.
- Runtime resume.
- Multi-node scheduler.
- Dedicated chat gateway.
- Runtime-local bridge.

These are documented future steps. The local demo does not require them.
