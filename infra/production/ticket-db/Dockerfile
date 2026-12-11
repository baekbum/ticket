FROM postgres:16-bookworm
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl python3-venv \
    && python3 -m venv /opt/patroni \
    && /opt/patroni/bin/pip install --no-cache-dir 'patroni[etcd3,psycopg3]==4.1.3' \
    && rm -rf /var/lib/apt/lists/*
ENV PATH="/opt/patroni/bin:${PATH}"
COPY patroni.yml bootstrap.sh /etc/ticksy/
RUN chmod 755 /etc/ticksy/bootstrap.sh
USER postgres
ENTRYPOINT ["patroni", "/etc/ticksy/patroni.yml"]
CMD []
