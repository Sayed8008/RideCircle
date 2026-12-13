#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -f .env ]]; then set -a; source .env; set +a; fi
if command -v mvn >/dev/null 2>&1; then MAVEN_CMD=mvn
else MAVEN_CMD="$HOME/.m2/wrapper/dists/apache-maven-3.9.9/bin/mvn"; fi
"$MAVEN_CMD" -q -DskipTests compile
if [[ -z "${RIDECIRCLE_DEMO_SEED_PASSWORD:-}" ]]; then
  read -rsp 'Password for RC-DEMO-01: ' RIDECIRCLE_DEMO_SEED_PASSWORD
  printf '\n'
fi
export RIDECIRCLE_DEMO_SEED_PASSWORD
MYSQL_JAR="$HOME/.m2/repository/com/mysql/mysql-connector-j/9.2.0/mysql-connector-j-9.2.0.jar"
java -cp "target/classes:$MYSQL_JAR" edu.ridecircle.service.DemoDataSeed
unset RIDECIRCLE_DEMO_SEED_PASSWORD
