# syntax=docker/dockerfile:1
# Build context is the repository root. This image is the `edge` service: nginx with both single-page apps,
# the client app at / and the admin panel at /admin/.

FROM node:24.14.0-alpine AS web-ui-build
WORKDIR /workspace
COPY web-ui/package.json web-ui/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY web-ui/ ./
ARG VITE_HOST_ORIGINS=
ENV VITE_HOST_ORIGINS=$VITE_HOST_ORIGINS
# Type check, tests and bundle: an image is never built from code whose tests fail.
RUN npm run typecheck && npm test && npm run build

FROM node:24.14.0-alpine AS admin-ui-build
WORKDIR /workspace
COPY admin-ui/package.json admin-ui/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY admin-ui/ ./
RUN npm run typecheck && npm test && npm run build

FROM nginx:1.30.8-alpine
COPY edge/nginx.conf /etc/nginx/nginx.conf
COPY --from=web-ui-build /workspace/dist /usr/share/nginx/html
COPY --from=admin-ui-build /workspace/dist /usr/share/nginx/html/admin
# nginx.conf keeps its pid and temp files in /tmp, so the stock unprivileged `nginx` user can run it;
# Docker lets container processes bind port 80 without root.
USER nginx
EXPOSE 80
HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=5 \
    CMD wget -qO- http://127.0.0.1/healthz || exit 1
