# syntax=docker/dockerfile:1
# Image du frontend. Contexte de build : racine du dépôt (comme les autres services).
#   docker build -f frontend/Dockerfile -t tracechain/frontend .

# ---------- Étape 1 : build Vite (Node LTS) ----------
FROM node:24-alpine AS build
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY frontend/ ./
# Tests et lint en CI ; ici : contrôle de types + build de production
RUN npm run build

# ---------- Étape 2 : service statique (nginx non-root, port 8080) ----------
FROM nginxinc/nginx-unprivileged:1.29-alpine
COPY frontend/nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --chmod=0755 frontend/nginx/40-runtime-config.sh /docker-entrypoint.d/40-runtime-config.sh
COPY --from=build /app/dist /usr/share/nginx/html
# Utilisateur non-root fourni par l'image (uid 101)
USER 101
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --retries=6 \
    CMD wget -qO /dev/null http://127.0.0.1:8080/ || exit 1
