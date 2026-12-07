FROM node:24-alpine AS build
WORKDIR /workspace
RUN corepack enable
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml .npmrc turbo.json ./
COPY packages packages
COPY apps/web apps/web
RUN pnpm install --frozen-lockfile --ignore-scripts --filter "@solidariaplus/web..." \
    && pnpm turbo run build --filter "@solidariaplus/web..."

# Serves the single page application from the same origin as /auth and /api (the invoke URL of the
# HTTP API). Runs as a non-root user on port 8080 with a read-only root file system.
FROM nginxinc/nginx-unprivileged:1.29-alpine
COPY apps/web/nginx.conf /etc/nginx/nginx.conf
COPY --from=build /workspace/apps/web/dist /usr/share/nginx/html
EXPOSE 8080
