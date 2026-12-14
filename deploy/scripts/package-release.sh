#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
JAR="$ROOT_DIR/swyBigdataSystem/target/swy-bigdata-system.jar"
HTML="$ROOT_DIR/deploy/nginx/html/index.html"
STAMP="$(date +%Y%m%d-%H%M%S)"
OUT_DIR="$ROOT_DIR/release"
OUT="$OUT_DIR/swybigdata-release-$STAMP.tar.gz"

if [ ! -f "$JAR" ]; then
  echo "缺少后端 jar：$JAR"
  echo "请先执行 cd swyBigdataSystem && mvn clean package -DskipTests"
  exit 1
fi
if [ ! -f "$HTML" ]; then
  echo "缺少前端构建产物：$HTML"
  echo "请先执行 cd swyBigdataWeb && npm ci && npm run build，并把 dist 复制到 deploy/nginx/html"
  exit 1
fi

mkdir -p "$OUT_DIR"
cd "$ROOT_DIR"
tar -czf "$OUT" \
  README.md \
  docs \
  deploy \
  swyBigdataSystem/Dockerfile \
  swyBigdataSystem/target/swy-bigdata-system.jar \
  swyBigdataSystem/src/main/resources/db \
  swyBigdataSystem/certs

echo "发布包已生成：$OUT"
echo "上传到正式服务器后："
echo "  mkdir -p /opt/swybigdata && tar -xzf $OUT -C /opt/swybigdata"
echo "  cd /opt/swybigdata/deploy && cp .env.example .env && vi .env"
echo "  docker compose up -d --build"
