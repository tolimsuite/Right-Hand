#!/usr/bin/env bash
set -euo pipefail

backend_url="http://127.0.0.1:18080/apis/right-hand.tolim.cn/v1/auth/public-config"

if ! curl -fsS --max-time 5 -o /dev/null -X POST -H 'Content-Type: application/json' -d '{}' "${backend_url}"; then
  echo "backend healthcheck failed" >&2
  exit 1
fi

if ! curl -fsS --max-time 5 -o /dev/null http://127.0.0.1:3000/; then
  echo "web healthcheck failed" >&2
  exit 1
fi

if ! curl -fsS --max-time 5 -o /dev/null http://127.0.0.1:8080/healthz; then
  echo "nginx healthcheck failed" >&2
  exit 1
fi
