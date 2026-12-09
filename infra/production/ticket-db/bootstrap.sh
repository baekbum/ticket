#!/bin/sh
set -eu
case "${TICKET_DB_INITIALIZE_SCHEMA:-true}" in
    true|false) ;;
    *) printf '%s\n' 'TICKET_DB_INITIALIZE_SCHEMA에는 true 또는 false를 입력하세요.' >&2; exit 1 ;;
esac
# 클러스터 초기 리더에서만 스키마를 적용합니다. 복제본은 베이스 백업으로 초기화됩니다.
psql -X -v ON_ERROR_STOP=1 "$1" <<'SQL'
\getenv app_password TICKET_DB_PASSWORD
\getenv monitor_password TICKET_DB_MONITOR_PASSWORD
SET synchronous_commit = local;
CREATE ROLE ticket_app LOGIN PASSWORD :'app_password';
CREATE ROLE ticket_monitor LOGIN PASSWORD :'monitor_password';
GRANT pg_monitor TO ticket_monitor;
SELECT 'CREATE DATABASE ticket OWNER ticket_app' \gexec
\connect ticket postgres /var/run/postgresql
SET synchronous_commit = local;
-- 기존 앱 덤프의 public 스키마와 분리해 SQL 실행 시간 통계를 수집한다.
CREATE SCHEMA ticksy_metrics;
CREATE EXTENSION pg_stat_statements WITH SCHEMA ticksy_metrics;
GRANT USAGE ON SCHEMA ticksy_metrics TO ticket_monitor;
ALTER ROLE ticket_monitor IN DATABASE ticket SET search_path = ticksy_metrics, public;
SQL

if [ "${TICKET_DB_INITIALIZE_SCHEMA:-true}" = true ]; then
    psql -X -v ON_ERROR_STOP=1 "$1" <<'SQL'
\connect ticket postgres /var/run/postgresql
BEGIN;
SET LOCAL synchronous_commit = local;
SET LOCAL ROLE ticket_app;
\i /initdb/schema.sql
\i /initdb/outbox.sql
COMMIT;
SQL
fi
