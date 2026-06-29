#!/usr/bin/env bash
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT" || exit 1

BACKEND_LOG="${TMPDIR:-/tmp}/openclaw-sandbox-backend.log"
FRONTEND_LOG="${TMPDIR:-/tmp}/openclaw-sandbox-frontend.log"
BACKEND_PORT="${PORT:-8080}"
FRONTEND_PORT="5173"
BACKEND_PID=""
FRONTEND_PID=""

fail() {
  echo "Demo failed: $*" >&2
  [[ -f "$BACKEND_LOG" ]] && { echo; echo "Backend log tail:" >&2; tail -80 "$BACKEND_LOG" >&2; }
  [[ -f "$FRONTEND_LOG" ]] && { echo; echo "Frontend log tail:" >&2; tail -80 "$FRONTEND_LOG" >&2; }
  cleanup
  exit 1
}

cleanup() {
  [[ -n "$BACKEND_PID" ]] && kill "$BACKEND_PID" 2>/dev/null || true
  [[ -n "$FRONTEND_PID" ]] && kill "$FRONTEND_PID" 2>/dev/null || true
  [[ -n "$BACKEND_PID$FRONTEND_PID" ]] && wait $BACKEND_PID $FRONTEND_PID 2>/dev/null || true
}
trap 'echo; echo "Stopping demo..."; cleanup' INT TERM EXIT

load_env() {
  [[ -f .env ]] || return 0
  while IFS='=' read -r key value; do
    [[ "$key" =~ ^[A-Za-z_][A-Za-z0-9_]*$ ]] || continue
    [[ -z "${!key:-}" ]] || continue
    export "$key=$value"
  done < <(grep -vE '^\s*(#|$)' .env || true)
}

port_pids() {
  netstat -ano 2>/dev/null | awk -v p=":$1" '$0 ~ p && $0 ~ /LISTENING/ {print $NF}' | sort -u
}

free_port() {
  local port="$1"
  local pids
  pids="$(port_pids "$port")"
  if [[ -n "$pids" ]]; then
    echo "Port $port is in use; stopping old process(es): $pids"
    for pid in $pids; do
      taskkill //PID "$pid" //T //F >/dev/null 2>&1 || kill -9 "$pid" 2>/dev/null || true
    done
  fi
  for _ in {1..20}; do
    [[ -z "$(port_pids "$port")" ]] && return 0
    sleep 0.5
  done
  fail "port $port is still in use by: $(port_pids "$port")"
}

wait_for_url() {
  local url="$1"
  local name="$2"
  local pid="$3"
  local log="$4"
  for _ in {1..90}; do
    curl -fsS "$url" >/dev/null 2>&1 && return 0
    if ! kill -0 "$pid" 2>/dev/null; then
      echo "$name exited while starting." >&2
      tail -100 "$log" >&2 2>/dev/null || true
      return 1
    fi
    sleep 1
  done
  echo "$name did not become ready at $url" >&2
  tail -100 "$log" >&2 2>/dev/null || true
  return 1
}

echo "OpenClaw Sandbox demo"
echo "Project: $ROOT"

load_env
command -v npm >/dev/null 2>&1 || fail "npm command not found"
[[ -x ./gradlew ]] || fail "./gradlew not found or not executable"

make_docker_shim() {
  local docker_exe="$1"
  DOCKER_SHIM_DIR="$(mktemp -d)"
  cat >"$DOCKER_SHIM_DIR/docker" <<EOF
#!/usr/bin/env bash
exec "$docker_exe" "\$@"
EOF
  chmod +x "$DOCKER_SHIM_DIR/docker"
  export PATH="$DOCKER_SHIM_DIR:$PATH"
}

find_docker_exe() {
  if command -v docker.exe >/dev/null 2>&1; then
    command -v docker.exe
  elif [[ -x "/mnt/c/Program Files/Docker/Docker/resources/bin/docker.exe" ]]; then
    printf '%s\n' "/mnt/c/Program Files/Docker/Docker/resources/bin/docker.exe"
  elif [[ -x "/c/Program Files/Docker/Docker/resources/bin/docker.exe" ]]; then
    printf '%s\n' "/c/Program Files/Docker/Docker/resources/bin/docker.exe"
  fi
}

echo "Checking Docker..."
DOCKER_CHECK_LOG="${TMPDIR:-/tmp}/openclaw-sandbox-docker-check.log"
if ! docker info >"$DOCKER_CHECK_LOG" 2>&1; then
  docker_exe="$(find_docker_exe)"
  if [[ -n "$docker_exe" ]]; then
    make_docker_shim "$docker_exe"
  fi
fi
if ! docker info >"$DOCKER_CHECK_LOG" 2>&1; then
  echo "Docker check failed:" >&2
  cat "$DOCKER_CHECK_LOG" >&2
  fail "Docker daemon is not available to this shell"
fi

free_port "$BACKEND_PORT"
free_port "$FRONTEND_PORT"

if [[ ! -d frontend/node_modules ]]; then
  echo "Installing frontend dependencies..."
  npm --prefix frontend ci || fail "npm ci failed"
fi

# Google Drive/Windows can leave Gradle output files locked between runs.
# Clearing only transient outputs keeps the demo start deterministic.
./gradlew --stop >/dev/null 2>&1 || true
rm -rf \
  backend/build/kotlin/compileKotlin \
  backend/build/kotlin/compileTestKotlin \
  backend/build/classes/kotlin/main \
  backend/build/classes/kotlin/test \
  backend/build/reports/tests/test \
  backend/build/test-results/test 2>/dev/null || true

: >"$BACKEND_LOG"
: >"$FRONTEND_LOG"

echo "Starting backend: http://127.0.0.1:$BACKEND_PORT"
HOST=127.0.0.1 PORT="$BACKEND_PORT" ./gradlew :backend:run --no-daemon --console=plain >"$BACKEND_LOG" 2>&1 &
BACKEND_PID=$!
wait_for_url "http://127.0.0.1:$BACKEND_PORT/healthz" "Backend" "$BACKEND_PID" "$BACKEND_LOG" || fail "backend failed to start"

echo "Starting frontend: http://127.0.0.1:$FRONTEND_PORT"
npm --prefix frontend run dev -- --host 127.0.0.1 --port "$FRONTEND_PORT" >"$FRONTEND_LOG" 2>&1 &
FRONTEND_PID=$!
wait_for_url "http://127.0.0.1:$FRONTEND_PORT/" "Frontend" "$FRONTEND_PID" "$FRONTEND_LOG" || fail "frontend failed to start"

cat <<EOF

Demo is running.

User UI:  http://127.0.0.1:$FRONTEND_PORT
Admin UI: http://127.0.0.1:$FRONTEND_PORT/admin
Backend:  http://127.0.0.1:$BACKEND_PORT

Logs:
Backend:  $BACKEND_LOG
Frontend: $FRONTEND_LOG

Press any key in this terminal to stop the demo.
EOF

while true; do
  kill -0 "$BACKEND_PID" 2>/dev/null || fail "backend stopped unexpectedly"
  kill -0 "$FRONTEND_PID" 2>/dev/null || fail "frontend stopped unexpectedly"
  if read -r -s -n 1 -t 1 _; then
    exit 0
  fi
done
