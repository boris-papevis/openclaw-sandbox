#!/usr/bin/env bash
set -euo pipefail

# Real end-to-end smoke: backend -> Docker -> OpenClaw -> provider -> backend chat WS.
# Requires Docker daemon and OPENROUTER_API_KEY (or another configured provider/model env).

cd "$(dirname "$0")/.."

: "${OPENROUTER_API_KEY:?set OPENROUTER_API_KEY for the real OpenClaw/provider e2e}"

docker info >/dev/null

PORT="${PORT:-18080}"
BASE_URL="http://127.0.0.1:$PORT"
DATA_DIR="${OPENCLAW_SANDBOX_E2E_DATA_DIR:-$(mktemp -d)}"
COOKIE_JAR="$(mktemp)"
BACKEND_PID=""
SESSION_ID=""
CONTAINER_ID=""
BACKEND_LOG="/tmp/openclaw-sandbox-e2e-backend.log"

fail() {
  echo "[e2e] FAIL: $*" >&2
  echo "[e2e] backend log tail:" >&2
  tail -120 "$BACKEND_LOG" >&2 || true
  exit 1
}

cleanup() {
  [[ -n "$BACKEND_PID" ]] && kill "$BACKEND_PID" 2>/dev/null || true
  [[ -n "$CONTAINER_ID" ]] && docker rm -f "$CONTAINER_ID" >/dev/null 2>&1 || true
  [[ -n "$SESSION_ID" ]] && docker rm -f "openclaw-sandbox-session-$SESSION_ID" >/dev/null 2>&1 || true
  rm -f "$COOKIE_JAR"
  [[ -z "${OPENCLAW_SANDBOX_E2E_DATA_DIR:-}" ]] && rm -rf "$DATA_DIR"
}
trap cleanup EXIT

OPENCLAW_SANDBOX_DATA_DIR="$DATA_DIR" \
PORT="$PORT" \
HOST=127.0.0.1 \
MAX_ACTIVE_SESSIONS=1 \
OPENROUTER_API_KEY="$OPENROUTER_API_KEY" \
./gradlew :backend:run --no-daemon --console=plain >"$BACKEND_LOG" 2>&1 &
BACKEND_PID=$!

for _ in {1..90}; do
  if curl -fsS "$BASE_URL/readyz" >/dev/null 2>&1; then break; fi
  sleep 1
done
curl -fsS "$BASE_URL/readyz" >/dev/null

echo "[e2e] creating real session"
SESSION_RESPONSE="$(mktemp)"
SESSION_STATUS="$(curl -sS -w '%{http_code}' -o "$SESSION_RESPONSE" -c "$COOKIE_JAR" -b "$COOKIE_JAR" -X POST "$BASE_URL/api/sessions/current")"
SESSION_JSON="$(cat "$SESSION_RESPONSE")"
rm -f "$SESSION_RESPONSE"
[[ "$SESSION_STATUS" == "201" || "$SESSION_STATUS" == "200" ]] || fail "POST /api/sessions/current returned $SESSION_STATUS: $SESSION_JSON"
SESSION_ID="$(printf '%s' "$SESSION_JSON" | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')"
CONTAINER_ID="$(printf '%s' "$SESSION_JSON" | python3 -c 'import json,sys; print(json.load(sys.stdin).get("containerId") or "")')"
printf '%s\n' "$SESSION_JSON" | python3 -m json.tool

if [[ -z "$SESSION_ID" || -z "$CONTAINER_ID" ]]; then
  echo "[e2e] session did not return id/container" >&2
  exit 1
fi

if ! docker inspect -f '{{.State.Running}} {{.Config.Labels}}' "$CONTAINER_ID" | grep -q '^true .*openclaw_sandbox.managed:true'; then
  echo "[e2e] managed OpenClaw container is not running" >&2
  exit 1
fi

echo "[e2e] sending browser chat over backend websocket"
COOKIE_VALUE="$(awk '/client_id/ {print $NF}' "$COOKIE_JAR")"
SESSION_ID="$SESSION_ID" COOKIE_VALUE="$COOKIE_VALUE" PORT="$PORT" node <<'NODE'
const sessionId = process.env.SESSION_ID;
const cookie = process.env.COOKIE_VALUE;
const port = process.env.PORT;
const ws = new WebSocket(`ws://127.0.0.1:${port}/api/sessions/${sessionId}/chat`, {
  headers: { Cookie: `client_id=${cookie}` },
});
const timeout = setTimeout(() => {
  console.error('[e2e] chat timed out');
  process.exit(2);
}, 180000);
ws.onopen = () => ws.send(JSON.stringify({ type: 'send', text: 'Reply exactly OK' }));
ws.onmessage = (event) => {
  console.log(event.data);
  const payload = JSON.parse(String(event.data));
  if (payload.type === 'error') {
    console.error('[e2e] chat error:', payload.message);
    process.exit(1);
  }
  const text = String(payload.text || '').trim();
  if (!text) {
    console.error('[e2e] empty assistant response');
    process.exit(1);
  }
  if (text.startsWith('OpenClaw error ')) {
    console.error('[e2e] OpenClaw fallback response:', text);
    process.exit(1);
  }
  clearTimeout(timeout);
  ws.close();
};
ws.onerror = (event) => {
  console.error('[e2e] websocket error', event.message || event);
  clearTimeout(timeout);
  process.exit(1);
};
NODE

echo "[e2e] checking admin/status"
ADMIN_JSON="$(curl -fsS "$BASE_URL/api/admin/status")"
ADMIN_JSON="$ADMIN_JSON" python3 - <<'PY'
import json, os
status = json.loads(os.environ['ADMIN_JSON'])
assert status['activeSessions'] == 1, status
assert len(status.get('containers') or []) == 1, status
PY

echo "[e2e] stopping session"
curl -fsS -b "$COOKIE_JAR" -X POST "$BASE_URL/api/sessions/$SESSION_ID/stop" >/dev/null
sleep 2
if docker ps -q --filter "name=openclaw-sandbox-session-$SESSION_ID" | grep -q .; then
  echo "[e2e] container still running after stop" >&2
  exit 1
fi

echo "[e2e] PASS real Docker/OpenClaw/provider smoke"
