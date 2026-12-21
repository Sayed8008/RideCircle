#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -e .env ]; then
  echo '.env already exists. Keeping existing database credentials; setup was not rerun.' >&2
  exit 2
fi
mysql_args=(-u root)
if [ -n "${RIDECIRCLE_MYSQL_SOCKET:-}" ]; then
  mysql_args+=(--socket="$RIDECIRCLE_MYSQL_SOCKET")
elif [ -n "${RIDECIRCLE_MYSQL_PORT:-}" ]; then
  mysql_args+=(--protocol=TCP --host=127.0.0.1 --port="$RIDECIRCLE_MYSQL_PORT")
fi
if [ "${RIDECIRCLE_MYSQL_NO_ROOT_PASSWORD:-0}" != 1 ]; then
  read -rsp 'MySQL root password: ' root_password
  echo
  export MYSQL_PWD="$root_password"
  unset root_password
fi
if ! mysql "${mysql_args[@]}" -Nse 'SELECT 1' >/dev/null; then
  echo 'Cannot connect as the MySQL administrator.' >&2
  exit 2
fi
if [ -n "$(mysql "${mysql_args[@]}" -Nse "SHOW DATABASES LIKE 'ridecircle_fresh%'")" ]; then
  echo 'A ridecircle_fresh database already exists on this server; setup requires empty names.' >&2
  exit 2
fi
password=$(python3 -c 'import secrets; print(secrets.token_hex(24))')
admin_hash=$(python3 - <<'PY'
import base64, hashlib, secrets
salt = secrets.token_bytes(16)
print('pbkdf2:210000:' + base64.b64encode(salt).decode() + ':' +
      base64.b64encode(hashlib.pbkdf2_hmac('sha256', b'admin1234', salt, 210000, 32)).decode())
PY
)
mysql "${mysql_args[@]}" <<SQL
SOURCE database/create_databases.sql
USE ridecircle_fresh;
SOURCE database/schema.sql
SOURCE database/seed.sql
USE ridecircle_fresh_test;
SOURCE database/schema.sql
CREATE USER 'ridecircle_fresh'@'localhost' IDENTIFIED BY '$password';
CREATE USER 'ridecircle_fresh'@'127.0.0.1' IDENTIFIED BY '$password';
GRANT SELECT, INSERT, UPDATE, DELETE ON ridecircle_fresh.* TO 'ridecircle_fresh'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE ON ridecircle_fresh.* TO 'ridecircle_fresh'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON ridecircle_fresh_test.* TO 'ridecircle_fresh'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE ON ridecircle_fresh_test.* TO 'ridecircle_fresh'@'127.0.0.1';
SQL
umask 077
db_port="${RIDECIRCLE_MYSQL_PORT:-3306}"
cat > .env <<ENVFILE
RIDECIRCLE_DB_URL='jdbc:mysql://127.0.0.1:$db_port/ridecircle_fresh?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true'
RIDECIRCLE_DB_USER='ridecircle_fresh'
RIDECIRCLE_DB_PASSWORD='$password'
RIDECIRCLE_ADMIN_EMAIL='admin'
RIDECIRCLE_ADMIN_PASSWORD_HASH='$admin_hash'
ENVFILE
echo 'Created new demo/test databases and a local app user. Credentials are in .env (not tracked).'
