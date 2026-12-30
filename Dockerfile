ARG NODE_IMAGE=node:22.22.0-bookworm-slim
ARG JAVA_IMAGE=eclipse-temurin:25-jdk
ARG RUNTIME_IMAGE=eclipse-temurin:25-jre

FROM ${NODE_IMAGE} AS web
WORKDIR /src/right-hand-web/web
COPY right-hand-web/web/package.json right-hand-web/web/package-lock.json right-hand-web/web/.nvmrc ./
COPY right-hand-web/web/scripts/check-node-version.mjs right-hand-web/web/scripts/node-runtime.mjs ./scripts/
RUN npm ci --no-audit --no-fund
COPY right-hand-web/web/ ./
ENV NEXT_TELEMETRY_DISABLED=1 \
    NODE_ENV=production \
    NEXT_PROXY_TARGET=http://127.0.0.1:18080
RUN npm run build \
 && rm -rf .next/cache

FROM ${NODE_IMAGE} AS admin
WORKDIR /src/right-hand-web/admin
COPY right-hand-web/admin/package.json right-hand-web/admin/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY right-hand-web/admin/ ./
ARG RIGHT_HAND_ADMIN_BASE_PATH=/admin/
RUN npm run build -- --base=${RIGHT_HAND_ADMIN_BASE_PATH}

FROM ${JAVA_IMAGE} AS backend
ARG GRADLE_DISTRIBUTION_URL=https://mirrors.huaweicloud.com/gradle/gradle-9.9.3-bin.zip
WORKDIR /src
COPY gradlew gradlew.bat settings.gradle build.gradle gradle.properties VERSIONS ./
COPY gradle ./gradle
COPY right-hand-support ./right-hand-support
COPY right-hand-communal ./right-hand-communal
COPY right-hand-core ./right-hand-core
COPY right-hand-application ./right-hand-application
COPY right-hand-consumer ./right-hand-consumer
COPY right-hand-mgt ./right-hand-mgt
COPY right-hand-apps ./right-hand-apps
COPY api-docs ./api-docs
COPY deploy/gradle/init.gradle /tmp/gradle-init.gradle
RUN --mount=type=cache,target=/root/.gradle \
    sed -i 's/\r$//' gradlew \
 && chmod +x gradlew \
 && sed -i "s|^distributionUrl=.*|distributionUrl=${GRADLE_DISTRIBUTION_URL}|" gradle/wrapper/gradle-wrapper.properties \
 && sed -i 's|^networkTimeout=.*|networkTimeout=60000|' gradle/wrapper/gradle-wrapper.properties \
 && ./gradlew --no-daemon --init-script /tmp/gradle-init.gradle :right-hand-apps:bootJar \
 && mkdir -p /out \
 && cp right-hand-apps/build/libs/right-hand-apps.jar /out/app.jar

FROM ${RUNTIME_IMAGE} AS runtime
ARG RIGHT_HAND_VERSION=0.0.0
ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    HOME=/data \
    NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    NEXT_PROXY_TARGET=http://127.0.0.1:18080 \
    LOG_PATH=/data/logs \
    JAVA_OPTS="-XX:MaxRAMPercentage=70.0 -Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8 -DLOG_PATH=/data/logs"
RUN --mount=type=cache,target=/var/cache/apt,sharing=locked \
    set -eux; \
    export DEBIAN_FRONTEND=noninteractive; \
    apt-get update; \
    apt-get install -y --no-install-recommends \
        nginx gettext-base curl supervisor ca-certificates tzdata ffmpeg fonts-noto-cjk fontconfig libstdc++6 socat; \
    rm -rf /var/lib/apt/lists/* /etc/nginx/sites-enabled/default /etc/supervisor/conf.d/*; \
    mkdir -p /app/backend /app/web /app/admin /app/run/nginx /data/profile /data/previz /data/logs /etc/nginx/templates; \
    sed -i -E \
        -e '/^[[:space:]]*user[[:space:]]+www-data;/d' \
        -e 's|^[[:space:]]*pid[[:space:]]+[^;]*;|pid /app/run/nginx.pid;|' \
        -e 's|^[[:space:]]*error_log[[:space:]]+[^;]*;|error_log /dev/stderr warn;|' \
        -e 's|^[[:space:]]*access_log[[:space:]]+[^;]*;|access_log /dev/stdout;|' \
        /etc/nginx/nginx.conf; \
    groupadd --gid 10001 righthand; \
    useradd --uid 10001 --gid righthand --home-dir /data --no-create-home --shell /usr/sbin/nologin righthand; \
    chown -R righthand:righthand /app /data /var/lib/nginx /var/log/nginx /etc/nginx/conf.d /etc/nginx/templates; \
    chmod 755 /app /data
COPY --from=web /usr/local/bin/node /usr/local/bin/node
RUN node -v | grep -qx 'v22.22.0'
COPY --from=backend --chown=10001:10001 /out/app.jar /app/backend/app.jar
COPY --from=web --chown=10001:10001 /src/right-hand-web/web/ /app/web/
COPY --from=admin --chown=10001:10001 /src/right-hand-web/admin/dist/ /app/admin/
COPY deploy/supervisord.conf /etc/supervisor/supervisord.conf
COPY --chmod=755 deploy/scripts/ /usr/local/bin/
COPY deploy/nginx/ /etc/nginx/templates/
WORKDIR /app
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=180s --retries=5 \
  CMD ["/usr/local/bin/healthcheck.sh"]
USER 10001:10001
LABEL org.opencontainers.image.title="RightHand" \
      org.opencontainers.image.version="${RIGHT_HAND_VERSION}"
CMD ["/usr/bin/supervisord", "-c", "/etc/supervisor/supervisord.conf", "-n"]
