#!/usr/bin/env bash
set -euo pipefail
umask 077
export MSYS2_ARG_CONV_EXCL=/CN=

directory=${1:?Usage: prepare-smoke.sh OUTPUT_DIRECTORY [HOST_PORT]}
port=${2:-18443}
mkdir -p "$directory"
directory="$(cd "$directory" && pwd -P)"
# A new CA and isolated Compose identity for every smoke environment.
if [[ -e "$directory/smoke.env" || -e "$directory/tls" ]]; then
    printf '%s\n' 'Choose a new output directory.' >&2
    exit 1
fi
mkdir "$directory/tls"
project="ticksy-smoke-$(openssl rand -hex 4)"
tls="$(cd "$directory/tls" && (pwd -W 2>/dev/null || pwd -P))"

openssl req -x509 -newkey rsa:2048 -sha256 -nodes -days 2 \
    -subj '/CN=Ticksy Smoke CA' -addext 'basicConstraints=critical,CA:TRUE' \
    -keyout "$tls/ca.key" -out "$tls/ca.crt" 2>/dev/null

issue_certificate() {
    local name="$1" dns="$2"
    openssl req -newkey rsa:2048 -sha256 -nodes -subj "/CN=$dns" \
        -addext "subjectAltName=DNS:$dns" -addext 'extendedKeyUsage=serverAuth' \
        -keyout "$tls/$name.key" -out "$tls/$name.csr" 2>/dev/null
    openssl x509 -req -sha256 -days 2 -copy_extensions copy \
        -in "$tls/$name.csr" -CA "$tls/ca.crt" -CAkey "$tls/ca.key" \
        -CAcreateserial -out "$tls/$name.crt" 2>/dev/null
    rm "$tls/$name.csr"
}
for service in auth user ticket queue audit admin support payment-gateway admin-client; do
    issue_certificate "$service-service" "$service-service"
done
issue_certificate prometheus prometheus
issue_certificate public ticksy.test
cp "$tls/ca.crt" "$tls/public-ca.crt"
# Smoke keys are inside a private, ephemeral directory and must be readable by UID 10001.
chmod 644 "$tls"/*.crt "$tls"/*-service.key "$tls/prometheus.key"
chmod 755 "$directory/tls"

cat > "$directory/smoke.env" <<EOF
TICKSY_PROJECT_NAME=$project
TICKSY_INTERNAL_NETWORK=$project-internal
TICKSY_EDGE_NETWORK=$project-edge
TICKSY_PUBLIC_HOST=ticksy.test
TICKSY_TLS_DIR=$tls
TICKSY_HTTPS_BIND=127.0.0.1
TICKSY_HTTPS_PORT=$port
TICKSY_APP_MEMORY_LIMIT=512m
KAFKA_CLUSTER_ID=MkU3OEVBNTcwNTJENDM2Qk
APP_PG_CREDENTIAL_KEY=smoke_$(openssl rand -hex 32)
EOF
for key in TOKEN_SECRET APP_INTERNAL_SERVICE_TOKEN APP_EXPLANATION_STORAGE_TOKEN \
        APP_REFUND_ACCOUNT_ENCRYPTION_KEY APP_PAYMENT_PROVIDER_TOKEN APP_PG_CHECKOUT_SIGNING_KEY \
        APP_FINANCIAL_SIMULATION_TOKEN AUTH_DB_PASSWORD USER_DB_PASSWORD TICKET_DB_PASSWORD \
        ADMIN_DB_PASSWORD AUDIT_DB_PASSWORD SUPPORT_DB_PASSWORD PAYMENT_GATEWAY_DB_PASSWORD \
        REFRESH_REDIS_PASSWORD SEAT_REDIS_PASSWORD QUEUE_REDIS_PASSWORD; do
    printf '%s=%s\n' "$key" "$(openssl rand -hex 32)" >> "$directory/smoke.env"
done
printf '%s\n' "$directory/smoke.env"
