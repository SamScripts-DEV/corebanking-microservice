#!/usr/bin/env bash
set -euo pipefail

create_database() {
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    -v database="$1" -v owner="$2" -v password="$3" <<'EOSQL'
CREATE ROLE :"owner" LOGIN PASSWORD :'password';
CREATE DATABASE :"database" OWNER :"owner";
REVOKE ALL ON DATABASE :"database" FROM PUBLIC;
EOSQL
}

create_database customer_db "$CUSTOMER_DB_USER" "$CUSTOMER_DB_PASSWORD"
create_database account_db "$ACCOUNT_DB_USER" "$ACCOUNT_DB_PASSWORD"
