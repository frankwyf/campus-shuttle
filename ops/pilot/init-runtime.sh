#!/bin/sh
set -eu
# Hex-only passwords keep SQL quoting unambiguous in this initialization script.
case "${MYSQL_RUNTIME_PASSWORD:-}" in
  ""|*[!a-fA-F0-9]*) echo "Runtime password must be hexadecimal" >&2; exit 1 ;;
esac
[ "${#MYSQL_RUNTIME_PASSWORD}" -ge 32 ] || exit 1
MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot <<SQL
CREATE USER 'shuttle_runtime'@'%' IDENTIFIED BY '$MYSQL_RUNTIME_PASSWORD';
GRANT SELECT, INSERT, UPDATE, DELETE ON shuttle.* TO 'shuttle_runtime'@'%';
SQL
