#!/usr/bin/env bash
set -euo pipefail

env_file=${1:?Usage: apply-db-upgrade.sh ENV_FILE SERVICE VERSION SQL_FILE}
service=${2:?Set the database service}
version=${3:?Set a migration version}
migration=${4:?Set a reviewed SQL file}

case "$service" in
    auth|user|ticket|admin|audit|support|payment-gateway) ;;
    *) printf '%s\n' 'Unknown database service.' >&2; exit 1 ;;
esac
[[ "$version" =~ ^[0-9]{4,}$ ]] || { printf '%s\n' 'Use a numeric migration version with at least four digits.' >&2; exit 1; }
[[ -s "$migration" ]] || { printf '%s\n' 'The migration must be a nonempty SQL file.' >&2; exit 1; }
if grep -Eq '^[[:space:]]*(\\|([Bb][Ee][Gg][Ii][Nn]|[Cc][Oo][Mm][Mm][Ii][Tt]|[Rr][Oo][Ll][Ll][Bb][Aa][Cc][Kk])[[:space:]]*;)' "$migration"; then
    printf '%s\n' 'Use transactional SQL without psql commands or transaction boundaries.' >&2
    exit 1
fi

checksum=$(openssl dgst -sha256 -r "$migration")
checksum=${checksum%% *}
compose_file="$(cd "$(dirname "${BASH_SOURCE[0]}")" && (pwd -W 2>/dev/null || pwd -P))/compose.yml"
if [[ "$service" == ticket ]]; then
    db_service=ticket-db-1
    db_command='PGPASSWORD="$TICKET_DB_PASSWORD" exec psql -X -v ON_ERROR_STOP=1 -v "version=$1" -v "checksum=$2" -h ticket-db-proxy -p 5000 -U ticket_app -d ticket'
else
    db_service="$service-db"
    db_command='exec psql -X -v ON_ERROR_STOP=1 -v "version=$1" -v "checksum=$2" -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
fi
{
    cat <<'SQL'
BEGIN;
SELECT pg_advisory_xact_lock(hashtext('ticksy-schema-upgrade'));
CREATE TABLE IF NOT EXISTS ticksy_schema_migrations (
    version text PRIMARY KEY,
    checksum text NOT NULL,
    applied_at timestamptz NOT NULL DEFAULT now()
);
SELECT NOT EXISTS (SELECT FROM ticksy_schema_migrations WHERE version = :'version') AS pending,
       NOT EXISTS (SELECT FROM ticksy_schema_migrations
                   WHERE version = :'version' AND checksum <> :'checksum') AS matches
\gset
\if :matches
\if :pending
SQL
    cat "$migration"
    printf '\n'
    cat <<'SQL'
INSERT INTO ticksy_schema_migrations(version, checksum) VALUES (:'version', :'checksum');
\else
\echo The identical migration is already applied.
\endif
\else
DO $$ BEGIN RAISE EXCEPTION 'This migration version has a different checksum'; END $$;
\endif
COMMIT;
SQL
} | docker compose --env-file "$env_file" -f "$compose_file" exec -T "$db_service" \
    sh -ec "$db_command" _ "$version" "$checksum"
