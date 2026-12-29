#!/usr/bin/env bash
set -euo pipefail

export HOME="${HOME:-/data}"
mkdir -p "${RIGHT_HAND_PROFILE:-/data/profile}" "${RIGHT_HAND_PREVIZ_SOURCE_ROOT:-/data/previz}" "${LOG_PATH:-/data/logs}"

JAVA_OPTS="${JAVA_OPTS:--XX:MaxRAMPercentage=70.0 -Duser.timezone=${TZ:-Asia/Shanghai} -Dfile.encoding=UTF-8 -DLOG_PATH=${LOG_PATH:-/data/logs}}"

# Keep the backend on loopback; nginx is the only public listener.
exec java ${JAVA_OPTS} -jar /app/backend/app.jar --server.port=18080 --server.address=127.0.0.1
