# syntax=docker/dockerfile:1.7
ARG AMAZI_RUNTIME_BASE_IMAGE=node:22-alpine
FROM ${AMAZI_RUNTIME_BASE_IMAGE} AS development

ENV HOME=/tmp/project-home
ENV NODE_ENV=development

WORKDIR /app

RUN corepack enable

USER 65532:65532
CMD ["sh", "-c", "pnpm install --ignore-scripts --store-dir /tmp/pnpm-store && exec pnpm run dev"]

FROM ${AMAZI_RUNTIME_BASE_IMAGE} AS build

WORKDIR /app

# The build context is the repository root, so every path starts with the app directory.
ARG APP_DIR=сервис-ремонта-web

COPY ${APP_DIR}/package.json \
     ${APP_DIR}/pnpm-lock.yaml \
     ${APP_DIR}/pnpm-workspace.yaml \
     ./

RUN corepack enable \
  && pnpm install --frozen-lockfile

COPY ${APP_DIR}/ ./

ARG AMAZI_BUILD_REVISION=local

RUN --mount=type=secret,id=application_environment,required=false \
  set -eu; \
  test -n "$AMAZI_BUILD_REVISION"; \
  if [ -f /run/secrets/application_environment ]; then \
    cp /run/secrets/application_environment .env.production.local; \
  fi; \
  rm -rf dist; \
  pnpm run lint; \
  pnpm run build; \
  rm -f .env.production.local

FROM ghcr.io/static-web-server/static-web-server:2.41.0-alpine@sha256:58e12f1502be7b68cf492e27582a81634583f3389005e94ce44729cc1464a941 AS server

# The published image must expose exactly one TCP port, so start from a clean
# image configuration: the server image itself declares 80/tcp, which the
# unprivileged process cannot bind.
FROM scratch AS production

COPY --from=server / /

ENV PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
ENV PORT=8080

ENV SERVER_FALLBACK_PAGE=/app/dist/index.html
ENV SERVER_HEALTH=true
ENV SERVER_HOST=0.0.0.0
ENV SERVER_ROOT=/app/dist
ENV SERVER_CONFIG_FILE=/app/sws.toml

COPY --from=build --chown=65532:65532 /app/dist /app/dist
COPY --from=build --chown=65532:65532 /app/sws.toml /app/sws.toml

USER 65532:65532

EXPOSE 8080

CMD ["sh", "-c", "exec static-web-server --port \"$PORT\""]
