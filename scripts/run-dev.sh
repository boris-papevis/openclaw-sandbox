#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

if [[ -f .env ]]; then
  set -a
  # shellcheck disable=SC1091
  source .env
  set +a
else
  echo "No .env found; using defaults. Copy .env.example to .env when configuring providers."
fi

run_backend() {
  echo "Starting backend on ${HOST:-127.0.0.1}:${PORT:-8080}"
  if [[ -x ./gradlew ]]; then
    ./gradlew :backend:run --no-daemon --console=plain
  else
    gradle :backend:run --no-daemon --console=plain
  fi
}

run_frontend() {
  echo "Starting frontend on http://127.0.0.1:5173"
  if [[ ! -d frontend/node_modules ]]; then
    npm --prefix frontend install
  fi
  npm --prefix frontend run dev -- --host 127.0.0.1
}

case "${1:-all}" in
  backend)
    run_backend
    ;;
  frontend)
    run_frontend
    ;;
  all)
    run_backend &
    backend_pid=$!
    run_frontend &
    frontend_pid=$!
    trap 'kill "$backend_pid" "$frontend_pid" 2>/dev/null || true' INT TERM EXIT
    wait -n "$backend_pid" "$frontend_pid"
    ;;
  *)
    echo "Usage: $0 [backend|frontend|all]" >&2
    exit 2
    ;;
esac
