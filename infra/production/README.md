# Ticksy 운영 배포

단일 Linux Docker 호스트에서 Docker Engine과 Compose v2를 사용합니다. 운영 진입점은 `infra/production/compose.yml`입니다. 개발용 Compose는 기존 방식대로 사용할 수 있습니다.

## 구성 변화

| 구간 | 이전 | 현재 |
| --- | --- | --- |
| 외부 Ticksy 및 관리자 화면 | Ingress HTTPS | Ingress HTTPS 443 |
| Ingress 업스트림, 서비스 간 API, 헬스체크, 모니터링 | 개별 HTTPS 인증서와 JVM 신뢰 저장소 | `ticket-network`에서 HTTP 및 서비스 DNS |
| Ticket DB | PostgreSQL 16 단일 인스턴스 | PostgreSQL 16 3대, Patroni, etcd 3대, HAProxy |
| Auth, User, Admin, Audit, Support, Payment Gateway DB | 서비스별 PostgreSQL 16 | 서비스별 PostgreSQL 16 |

Ingress만 `edge-network`와 `ticket-network`에 함께 연결됩니다. 외부에서 접근하는 `/admin/`과 관리자 API는 기존 서버의 인증·역할 검사를 사용합니다. HTTPS 응답과 리디렉션에 필요한 전달 헤더는 Ingress에서 설정합니다. 큐 3대, 티켓 2대, 서비스별 Redis, Kafka, 티켓 공용 업로드와 소명 업로드 볼륨을 유지합니다. 내부 HTTP에는 서비스별 인증 토큰을 계속 사용하므로 Docker 및 `ticket-network` 접근 권한은 운영자와 신뢰된 컨테이너로 제한합니다.

## 신규 설치

1. `production.env.example`을 복사해 Git에서 제외된 `.env`에 비밀값을 입력합니다. 서로 다른 값은 `openssl rand -hex 32`로 생성합니다. 기존 암호화 데이터의 환불 계좌·PG 통보 토큰 복호화 키와 기존 Kafka 볼륨의 `KAFKA_CLUSTER_ID`는 계속 사용합니다. PG 가맹점과 키는 [가맹점 발급 절차](../../docs/payment-gateway-merchant-authentication.md)를 따릅니다.
2. `infra/infra-ingress/certs/localhost.pem`과 `localhost-key.pem`을 기존 위치에 둡니다. `TICKSY_INGRESS_CA_FILE`에는 이 인증서를 발급한 CA의 **공개 PEM** 절대 경로를 입력합니다. 해당 PEM의 DNS SAN은 `localhost`이며 IP SAN은 `127.0.0.1`, `::1`입니다. 기본 검증 주소는 `https://localhost`입니다. 다른 도메인으로 공개하기 위해서는 해당 도메인과 일치하는 서버 인증서를 별도로 준비해야 합니다. 클라이언트에서 발급 CA를 신뢰하고, 현재 인증서와 키는 Ingress에 읽기 전용으로 제공하세요.
3. 새 환경에서는 `TICKET_DB_INITIALIZE_SCHEMA=true`를 사용합니다. 기존 데이터가 있으면 아래 이관 절차를 먼저 진행합니다. 443만 공개하고 `https://localhost/admin/`에서 관리자 화면을 엽니다.

다음 명령은 `infra/production`에서 실행합니다.

```sh
docker compose config --quiet
docker compose up -d
docker compose up -d --build
docker compose ps
docker compose logs --tail 50 ingress ticket-service ticket-db-proxy
docker compose down
```

`down`은 명명 볼륨을 보존합니다. 인증서가 갱신되면 호스트 경로의 파일을 교체하고 `docker compose up -d --no-deps --force-recreate ingress`로 읽기 전용 마운트를 다시 엽니다. 기존 CA로 새 인증서를 검증할 수 없는 경우 CA 파일과 클라이언트 신뢰도 함께 갱신합니다. 개인 키와 런타임 환경 파일은 별도 저장소에서 관리합니다.

Quay에 접근하기 어려운 경우 같은 etcd 릴리스를 제공하는 공식 레지스트리 `gcr.io/etcd-development/etcd:v3.5.21`를 `TICKSY_ETCD_IMAGE`에 지정할 수 있습니다.

내부 트레이싱이 필요하면 `MANAGEMENT_TRACING_ENABLED=true`를 입력하고 기동 명령에 `--profile tracing`을 추가합니다. 기본 수집기는 `http://otel-collector:4318/v1/traces`에서 OTLP를 받고 수집 요약을 로그에 기록합니다. 장기 보관이 필요하면 수집기 설정에서 실제 트레이싱 저장소로 보내도록 구성합니다.

### 기존 PG 통보 주소 전환

`payment_gateway.merchant_notification_endpoints`의 등록 주소 중 티켓 가맹점 행을 확인합니다. 기존 내부 주소의 호스트와 경로가 일치하는 항목만 다음 두 주소로 전환합니다. 가맹점 ID와 `APP_PG_MERCHANT_ID`가 일치해야 합니다.

- `http://ticket-service:8080/api/v1/payments/internal/gateway/notifications`
- `http://ticket-service:8080/api/v1/payments/internal/gateway/card/notifications`

등록 토큰 암호문과 대상 키는 유지합니다. 외부 가맹점 통보는 HTTPS를 계속 요구합니다.

## Ticket DB 복제와 장애 전환

Patroni가 etcd 멤버 3대 중 과반수의 합의로 리더 잠금을 관리합니다. `ticket-db-1/2/3` 중 한 대가 Primary이며 다른 두 대는 PostgreSQL Streaming Replication으로 WAL을 받습니다. DB 3대와 etcd 3대에 각각 별도의 볼륨을 사용합니다. 클러스터 최초 리더에서 스키마를 한 번 적용한 뒤 복제본은 베이스 백업으로 초기화합니다.

- **쓰기와 최신 조회**는 `ticket-db-proxy:5000`을 사용합니다. HAProxy는 Patroni의 `/primary`가 성공하는 노드에만 연결합니다. 예매·결제·쿠폰·좌석 검증, 직후 조회, Outbox, 스케줄러 및 락, 멱등성 확인을 여기에 유지합니다.
- **일반 조회**는 `ticket-db-proxy:5001`을 사용합니다. `/replica?lag=16MB`가 성공하는 복제본에 새 연결을 라운드 로빈으로 보내며 모두 부적격이면 Primary로 연결합니다. 이 값은 Patroni에서 계산한 WAL 위치 차이 기준입니다. 카드 목록과 공연 검색만 `@ReplicaRead`로 허용했습니다. 예매 상세, 좌석 수량이 포함되는 이벤트 상세 및 예매 이력은 최신 상태가 필요한 기존 경로와 함께 Primary에 둡니다.
- 티켓의 Hikari 풀은 인스턴스당 쓰기 10개, 읽기 6개가 기본입니다. 애플리케이션 두 대에서 최대 32개이며, 읽기 fallback 중에는 이 연결이 Primary에 모일 수 있습니다. PostgreSQL의 노드당 100개 한도에는 관리·모니터링·복제 연결도 포함됩니다. 쓰기 풀은 스케줄러가 별도 세션을 쓰므로 크기를 2 이상으로 유지합니다. 읽기 풀 연결 수명은 2분이며, 라운드 로빈은 개별 SQL이 아닌 연결에 적용됩니다.
- Spring은 기존 JPA 트랜잭션을 유지합니다. 읽기 전용 트랜잭션의 첫 실제 JDBC 연결 획득 시 명시적으로 표시된 조회만 Replica 풀을 선택합니다. 외부 트랜잭션이 이미 있으면 내부 메서드의 표시가 해당 트랜잭션의 데이터 소스를 바꾸지 않습니다.
- **동기 복제 정책**은 `synchronous_mode=true`, `synchronous_mode_strict=true`, `synchronous_node_count=1`과 `synchronous_commit=on`입니다. Primary와 동기 Replica가 WAL을 디스크에 기록해야 커밋을 확인합니다. 다른 Replica가 비동기로 따라가며 동기 대상에 장애가 나면 Patroni가 적절한 대상을 다시 선택합니다. 모든 Replica가 중단되면 기존 데이터 조회는 가능한 동안 계속되고, 새 쓰기의 커밋 확인은 동기 Replica가 돌아올 때까지 대기합니다. 비동기 방식으로 운영하면 쓰기 지연을 줄일 수 있으나 장애 직전 승인한 변경이 승격 대상으로 전달되지 않았을 수 있습니다.
- Primary가 중단되면 Patroni가 리더 잠금, 타임라인과 복제 상태를 확인한 후 적격 Replica를 승격합니다. HAProxy가 이전 백엔드의 세션을 닫으면 Hikari는 다음 DB 작업에서 새 연결을 얻습니다. JDBC 연결 획득 4초, 접속 3초, 소켓 읽기 20초를 기본으로 적용합니다. 연결이 끊긴 쓰기는 커밋 성공 여부가 불확실할 수 있으므로 자동 재시도하지 않습니다. 예약이나 결제 상태와 기존 멱등 키로 결과를 확인합니다.
- 기존 Primary는 새로운 타임라인에 `pg_rewind`로 합류합니다. 체크섬과 `wal_log_hints`를 활성화했고 자동 데이터 디렉터리 삭제는 비활성화했습니다. rewind가 불가능하면 기존 볼륨을 백업하고 리더, 타임라인, 복구 기준을 확인한 뒤 승인된 점검 시간에 운영자가 해당 복제본을 재초기화합니다. 슬롯의 WAL 보관을 2GiB로 제한하므로 오래 중단된 Replica는 새 베이스 백업이 필요할 수 있습니다.

## 기존 Ticket DB 이관

실제 전환은 승인 후 실행합니다. 격리된 복원 리허설에서 원본 schema, 데이터, 시퀀스, 기존 첨부와 파일을 먼저 검증합니다.

1. 기존 티켓 레플리카와 DB를 쓰는 작업을 모두 중지합니다. 이전 운영 컨테이너와 `ticket-db-data` 볼륨은 보존합니다. 아래 `OLD_TICKET_DB_CONTAINER`를 기존 프로젝트에서 Compose 서비스 라벨이 `ticket-db`인 단일 컨테이너 이름으로 설정합니다.
2. DB와 업로드 볼륨을 별도 저장소에 백업합니다. 배포 서버의 Linux 셸에서 커스텀 형식 덤프를 만들고 목록을 확인합니다.

```sh
umask 077
docker exec "$OLD_TICKET_DB_CONTAINER" sh -ec \
  'exec pg_dump -Fc -U "$POSTGRES_USER" -d "$POSTGRES_DB"' > ticket-before-ha.dump
docker exec -i "$OLD_TICKET_DB_CONTAINER" pg_restore --list < ticket-before-ha.dump
```

3. 새 Ticket DB 볼륨에 처음 부팅할 때만 `TICKET_DB_INITIALIZE_SCHEMA=false`를 설정합니다. 기존 데이터베이스가 쓰일 수 있는 애플리케이션은 중지한 상태로 아래 DB 인프라만 기동합니다.

```sh
docker compose up --build -d --wait --wait-timeout 300 ticket-etcd-1 ticket-etcd-2 ticket-etcd-3 \
  ticket-db-1 ticket-db-2 ticket-db-3 ticket-db-proxy
docker compose exec -T ticket-db-1 patronictl -c /etc/ticksy/patroni.yml list
```

4. Primary와 동기 Replica가 준비된 것을 확인합니다. 목적지 `ticket` DB에 사용자 오브젝트가 없음을 확인하고, **빈 DB에 한 번만** 복원합니다. `ticket-db-1`은 클라이언트 도구를 실행하는 컨테이너이며 현재 쓰기 대상은 HAProxy가 결정합니다.

```sh
docker compose exec -T ticket-db-1 sh -ec \
  'PGPASSWORD="$TICKET_DB_PASSWORD" exec psql -h ticket-db-proxy -p 5000 -U ticket_app -d ticket -c "\\dt"'
docker compose exec -T ticket-db-1 sh -ec \
  'PGPASSWORD="$TICKET_DB_PASSWORD" exec pg_restore --exit-on-error --single-transaction --no-owner --no-privileges -h ticket-db-proxy -p 5000 -U ticket_app -d ticket' \
  < ticket-before-ha.dump
```

5. 소스와 목적지의 행 수, 시퀀스, 예약·결제 관계, 미발행 Outbox와 최근 거래를 비교합니다. 운영 파일 경로를 실제 요청으로 확인하고 Replica에서 WAL 적용을 확인합니다. 필요한 스키마 업그레이드는 검토된 파일로 적용하고 `docker compose up -d --wait`로 앱을 시작합니다. 새 DB로 쓰기를 받기 전까지는 앱을 중지하고 이전 Compose와 이전 볼륨으로 복귀할 수 있습니다. 전환 이후 롤백은 새 DB의 쓰기를 중단하고 최신 변경을 다시 이관하는 별도 계획이 필요합니다.

기존 DB 업그레이드에는 이력과 체크섬을 기록하는 스크립트를 사용합니다. Ticket 대상의 스키마 변경은 쓰기 포트에서 한 번 실행되고 WAL로 복제됩니다.

```sh
bash infra/production/apply-db-upgrade.sh infra/production/.env ticket 0002 infra/production/db/0002-notification-outbox.sql
bash infra/production/apply-db-upgrade.sh infra/production/.env audit 0001 infra/production/db/0001-audit-attachment-storage.sql
```

기존 공유 DB에서 분리할 때는 각 서비스의 `src/main/resources/sql/schema.sql`을 대상 목록으로 사용합니다. 사용자와 인증 데이터, 티켓과 PG 데이터, 지원·감사·관리 데이터 순으로 대조합니다. 각 DB 안에서는 외래 키 부모부터 이관하고 시퀀스, 주요 ID, 상태별 합계를 비교합니다. `notification_outbox`는 `producer` 기준으로 분리합니다. 감사 DB의 기존 BYTEA 소명 첨부는 그대로 조회되며 새 첨부는 지원 서비스의 볼륨에 있습니다.

## 점검과 장애 실험

승인된 별도 테스트 환경에서만 다음 절차를 수행합니다. 임시 Compose 프로젝트와 별도 네트워크를 만들고 기존 서버 인증서와 공개 CA를 사용합니다.

```sh
bash infra/production/prepare-smoke.sh tmp/ticksy-ha 18443 /path/to/mkcert/rootCA.pem
smoke() { docker compose --env-file tmp/ticksy-ha/smoke.env -f infra/production/compose.yml "$@"; }
smoke up --build -d --wait --wait-timeout 900
curl --cacert /path/to/mkcert/rootCA.pem https://localhost:18443/health
curl --cacert /path/to/mkcert/rootCA.pem https://localhost:18443/admin/
node infra/production/smoke.mjs tmp/ticksy-ha/smoke.env
node infra/production/ticket-db/check-ha.mjs tmp/ticksy-ha/smoke.env --app
smoke down
```

스모크 환경의 `TICKSY_RESTART_POLICY=no`는 Docker 엔진을 다시 켜도 테스트 컨테이너가 자동으로 기동하지 않게 합니다. 컨테이너와 볼륨을 유지하면서 중지하려면 `smoke stop`, 중지한 컨테이너를 다시 시작하려면 `smoke start`를 사용합니다. 기존 스모크 환경에 이 설정을 처음 적용할 때는 환경 파일에 `TICKSY_RESTART_POLICY=no`를 추가하고 `smoke up -d`를 실행합니다.

업무 흐름 스모크는 로그인, 대기열, 좌석 점유, 예약, 감사 로그와 업로드를 검증합니다. HA 스크립트는 DML 복제, Replica 쓰기 거절, 분산, 강제 종료와 승격, 기존 리더 재합류, 동기 Replica 재선택, 전체 Replica 장애 시 읽기와 커밋 대기를 검증하고 DB 연결 복구 시간을 출력합니다. `--app`을 붙이면 Primary를 읽는 HTTPS 요청의 복구와 티켓 컨테이너가 재시작하지 않았는지 확인합니다. 외부 호스트에서 443 연결과 80 연결 거절을 별도로 확인합니다.

Prometheus에는 `ticket-patroni`, `ticket-etcd`, `ticket-haproxy`, `ticket-postgresql`과 기존 `ticket-service` 스크레이프가 있습니다. Patroni 역할과 타임라인, HAProxy 백엔드 상태, PostgreSQL 커넥션·WAL·복제 지연, etcd 리더와 쿼럼, 읽기·쓰기 Hikari 풀의 활성 수·획득 시간·타임아웃을 확인합니다. `patroni_primary`를 인스턴스별로 그래프에 표시하면 리더 교체 시점을 확인할 수 있습니다. SQL에서 `pg_stat_replication`의 `sync_state`, `pg_wal_lsn_diff(pg_current_wal_lsn(), replay_lsn)`와 `replay_lag`도 조회할 수 있습니다. SQL 실행 시간과 호출 수는 `pg_stat_statements`를 통해 수집하며 메트릭에 SQL 본문을 넣지 않습니다.

성능을 비교할 때 단일 DB와 복제 구성을 동일한 데이터, 측정 시간, 동시성에서 실행합니다. 각 구성의 TPS, 평균·P95·P99, 노드별 CPU·메모리, DB와 Hikari 커넥션, 복제 지연과 동기 커밋 지연을 수집합니다. 복제 구성은 DB 데이터 사본 3개와 노드별 WAL 여유, etcd 저장 공간, PostgreSQL 및 Patroni 프로세스 3개, HAProxy·Exporter용 자원을 요구합니다. `docker stats --no-stream`과 볼륨 사용량을 기준으로 호스트 용량을 산정합니다.

단일 Docker 호스트의 전원·디스크·엔진 장애는 전체 서비스에 영향을 줍니다. HAProxy 한 대도 단일 장애 지점입니다. Patroni는 etcd 리더 잠금과 갱신 실패 시 강등으로 역할을 조정합니다. 이 구성에는 외부 전원 차단이나 하드웨어 watchdog이 없으므로 호스트 수준 네트워크 분할·프로세스 정지 대응은 별도 장애 도메인과 fencing이 필요합니다. 복제와 별도로 백업을 다른 호스트에 보관하고 복구를 정기적으로 검증합니다.
