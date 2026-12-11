#!/bin/sh

(
    set -eu

    for service in auth user ticket audit admin support payment_gateway; do
        secret="$(printf '%s_DB_PASSWORD' "$service" | tr '[:lower:]' '[:upper:]')"
        if [ -z "$(printenv "$secret")" ]; then
            printf '%s 환경 변수가 필요합니다.\n' "$secret" >&2
            exit 1
        fi
    done

    # 모든 서비스 스키마와 계정을 단일 트랜잭션에서 초기화한다.
    {
        printf 'BEGIN;\n'
        for service in auth user ticket audit admin support payment_gateway; do
            secret="$(printf '%s_DB_PASSWORD' "$service" | tr '[:lower:]' '[:upper:]')"
            outbox=true
            case "$service" in
                audit|support) outbox=false ;;
            esac

            printf '\\set app_schema ticksy_%s\n' "$service"
            printf '\\set app_role %s_app\n' "$service"
            printf '\\set schema_path /opt/ticksy/%s.sql\n' "$service"
            printf '\\getenv app_password %s\n' "$secret"
            printf '\\set include_outbox %s\n' "$outbox"
            printf '\\i /opt/ticksy/init-service.psql\n'
        done
        printf 'COMMIT;\n'
    } | psql -X -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -f -
)
