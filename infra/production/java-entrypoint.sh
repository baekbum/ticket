#!/bin/sh
set -eu

umask 077
truststore="$(mktemp)"
cp "$JAVA_HOME/lib/security/cacerts" "$truststore"
keytool -importcert -noprompt -alias ticksy-internal-ca -file /run/ticksy/ca.crt \
    -keystore "$truststore" -storepass changeit >/dev/null

exec java -XX:MaxRAMPercentage=75.0 -Dfile.encoding=UTF-8 \
    -Djavax.net.ssl.trustStore="$truststore" -Djavax.net.ssl.trustStorePassword=changeit \
    -jar /app/app.jar "$@"
