#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -f .env ]]; then set -a; source .env; set +a; fi
if [[ "${RIDECIRCLE_DB_URL:-}" == jdbc:mysql://127.0.0.1:33308/ridecircle_fresh\?* && -f scripts/start-demo-db.sh ]]; then
  bash scripts/start-demo-db.sh
fi
if command -v mvn >/dev/null 2>&1; then MAVEN_CMD=mvn
else MAVEN_CMD="$HOME/.m2/wrapper/dists/apache-maven-3.9.9/bin/mvn"; fi
"$MAVEN_CMD" -q -DskipTests compile
JAVAFX_PATH=$(find "$HOME/.m2/repository/org/openjfx" -name '*-linux.jar' -printf '%p:' | sed 's/:$//')
MYSQL_JAR=$(find "$HOME/.m2/repository/com/mysql/mysql-connector-j" -name '*.jar' | head -1)
java --module-path "$JAVAFX_PATH" --add-modules javafx.controls -cp "target/classes:$MYSQL_JAR" frontend.RideCircleApp
