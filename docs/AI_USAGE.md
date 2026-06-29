# AI Usage

## Summary

AI was used as an engineering assistant for research, brainstorming, planning, implementation support, and review. The human kept product and architecture decisions.

## Where AI helped

- Parsed the prototype brief into a narrow vertical slice.
- Compared implementation options and rejected overbuilt paths.
- Researched OpenClaw Gateway/WebChat behavior enough to define the backend adapter boundary.
- Drafted acceptance criteria, assumptions, and implementation order.
- Reviewed the plan for bloat using a minimal-scope pass.

## Human decisions

- Build the functional core flow. Pixel-perfect product UI is out of scope.
- Use Kotlin/Ktor to match the expected backend style while keeping the code small.
- Use local Docker runtime management for the prototype.
- Use SQLite for prototype metadata.
- Keep provider secrets in environment variables only.
- Implement the backend OpenClaw adapter for MVP and document the future chat-gateway/runtime-bridge split.
- Do not add fake agent mode.

## Verification approach

AI-generated suggestions are treated as drafts. The project still needs runnable checks:

- backend compile/test;
- frontend build;
- health/readiness/metrics smoke;
- Docker availability check;
- session lifecycle smoke;
- OpenClaw chat readiness when provider credentials are configured.

## Deliberately excluded

No full transcript is included. The useful evidence is the resulting scope, decisions, code, and validation output.
