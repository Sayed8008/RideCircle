#!/usr/bin/env bash
set -e
APP_DIR="/home/sayed/Projects/RideCircle"
cd "$APP_DIR"

# Start MySQL container if not running
if ! docker ps --format '{{.Names}}' | grep -qx 'ridecircle-mysql'; then
  docker compose up -d >/dev/null 2>&1 || true
  for i in {1..15}; do
    docker exec ridecircle-mysql mysqladmin ping -h localhost --silent >/dev/null 2>&1 && break
    sleep 1
  done
fi

exec java -jar "$APP_DIR/frontend/target/ridecircle-0.1.0.jar"
