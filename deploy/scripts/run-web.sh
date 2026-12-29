#!/usr/bin/env bash
set -euo pipefail

export NODE_ENV=production
cd /app/web
exec node scripts/next-with-node-runtime.mjs start --hostname 127.0.0.1 --port 3000
