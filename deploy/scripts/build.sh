#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
BACKEND_DIR="$ROOT_DIR/swyBigdataSystem"
FRONTEND_DIR="$ROOT_DIR/swyBigdataWeb"
DEPLOY_DIR="$ROOT_DIR/deploy"

echo "==> 构建后端 (Java 8 / Maven)"
cd "$BACKEND_DIR"
mvn -B clean package -DskipTests

echo "==> 构建前端 (Vue 3 / Vite)"
cd "$FRONTEND_DIR"
npm ci
npm run build

echo "==> 复制前端产物到 Nginx 构建上下文"
rm -rf "$DEPLOY_DIR/nginx/html"
mkdir -p "$DEPLOY_DIR/nginx/html"
cp -r "$FRONTEND_DIR/dist/." "$DEPLOY_DIR/nginx/html/"

echo "==> 构建并启动 Docker Compose"
cd "$DEPLOY_DIR"
docker compose build
docker compose up -d

echo "==> 等待后端健康"
for i in $(seq 1 60); do
  if curl -fsS http://127.0.0.1:${BACKEND_HOST_PORT:-8080}/api/health >/dev/null 2>&1; then
    echo "后端已就绪"
    break
  fi
  sleep 2
done

echo "==> 部署完成"
echo "访问地址：http://<宿主机地址>/"
echo "默认账号：admin/admin123、teacher/teacher123、student/student123"
docker compose ps
