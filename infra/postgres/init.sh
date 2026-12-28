#!/bin/sh
# Every service gets its own database and its own login, so none can read another's tables.
set -e
for service in auth product inventory order payment notification; do
  psql -v ON_ERROR_STOP=1 -v password="$DB_PASSWORD" --username "$POSTGRES_USER" <<SQL
CREATE ROLE "$service" LOGIN PASSWORD :'password';
CREATE DATABASE "$service" OWNER "$service";
REVOKE CONNECT ON DATABASE "$service" FROM PUBLIC;
SQL
done
