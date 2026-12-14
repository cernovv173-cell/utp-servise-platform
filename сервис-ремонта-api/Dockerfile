# syntax=docker/dockerfile:1.7
ARG AMAZI_RUNTIME_BASE_IMAGE=node:22-alpine
FROM ${AMAZI_RUNTIME_BASE_IMAGE} AS development

ENV HOME=/tmp/project-home
ENV NODE_ENV=development

WORKDIR /app

RUN corepack enable

USER 65532:65532

CMD ["sh", "-c", "pnpm install --ignore-scripts --store-dir /tmp/pnpm-store && pnpm exec prisma generate && pnpm db:migrate && exec pnpm run dev"]

FROM ${AMAZI_RUNTIME_BASE_IMAGE} AS build

WORKDIR /app

# The build context is the repository root, so every path starts with the app directory.
ARG APP_DIR=сервис-ремонта-api

COPY ${APP_DIR}/package.json \
     ${APP_DIR}/pnpm-lock.yaml \
     ${APP_DIR}/pnpm-workspace.yaml \
     ${APP_DIR}/prisma.config.ts \
     ./
COPY ${APP_DIR}/prisma ./prisma

RUN corepack enable \
  && pnpm install --frozen-lockfile

COPY ${APP_DIR}/ ./

ARG AMAZI_BUILD_REVISION=local

RUN set -eu; \
  test -n "$AMAZI_BUILD_REVISION"; \
  rm -rf dist src/generated/prisma; \
  pnpm exec prisma generate; \
  pnpm run build; \
  pnpm prune --prod --ignore-scripts

FROM ${AMAZI_RUNTIME_BASE_IMAGE} AS production

ENV COREPACK_HOME=/opt/corepack
ENV NODE_ENV=production
ENV PORT=3000

WORKDIR /app

RUN mkdir -p "$COREPACK_HOME" \
  && corepack enable \
  && corepack prepare pnpm@11.7.0 --activate \
  && chmod -R a=rX "$COREPACK_HOME"

COPY --from=build --chown=65532:65532 /app /app

USER 65532:65532

EXPOSE 3000

CMD ["pnpm", "start"]
