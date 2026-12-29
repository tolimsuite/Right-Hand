#!/usr/bin/env bash
set -euo pipefail

/usr/local/bin/wait-for-port.sh 18080 180
/usr/local/bin/wait-for-port.sh 3000 180

install -m 0644 /etc/nginx/templates/http.conf.template /etc/nginx/conf.d/default.conf
nginx -t
exec nginx -g 'daemon off;'
