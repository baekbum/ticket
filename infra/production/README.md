# Ticksy 운영 배포

단일 Linux Docker 호스트에서 Docker Engine과 Compose v2를 사용합니다. 운영 진입점은 `infra/production/compose.yaml`입니다. 기존 로컬 Compose 설정은 개발에 사용할 수 있습니다. 이 스택이 운영 네트워크와 볼륨을 생성하므로 최초 배포 전에 예전 운영 스택의 네트워크 이름과 충돌하는지 확인하세요.

## 준비와 기동

1. `production.env.example`을 `production.env`로 복사하고 도메인과 비밀값을 입력합니다. `KAFKA_CLUSTER_ID`는 `kafka-storage random-uuid`로 한 번 발급한 값을 계속 사용합니다. PG 가맹점과 인증 키는 기존 [가맹점 발급 절차](../../docs/payment-gateway-merchant-authentication.md)를 따라 두 티켓 레플리카에 동일하게 공급합니다.
2. `TICKSY_TLS_DIR`에 인증서를 준비합니다. `public.crt`는 공개 서버의 전체 체인이고 `public.key`는 대응 개인 키입니다. `public-ca.crt`는 Ingress 헬스체크에서 그 체인을 검증할 신뢰 루트입니다. `ca.crt`는 내부 서비스를 발급하는 신뢰 루트입니다.
3. 내부 서비스마다 Compose 이름과 일치하는 DNS SAN으로 `<서비스 이름>.crt`와 `<서비스 이름>.key`를 발급합니다. 대상은 `auth-service`, `user-service`, `ticket-service`, `queue-service`, `audit-service`, `support-service`, `admin-service`, `payment-gateway-service`, `admin-client-service`입니다. 인증서 파일은 리프와 중간 인증서를 순서대로 포함하고, 키는 비대화식 PEM으로 준비합니다. 앱 키에는 컨테이너 UID/GID `10001`이 읽을 수 있도록 권한을 부여합니다. 발급 CA의 개인 키는 배포 디렉터리와 별도 저장소에 보관합니다.
4. 공인 DNS를 운영 호스트로 연결하고 공개 방화벽에서 TCP `443`을 허용합니다. 관리자 URL은 `https://<공개 도메인>/admin/`입니다. 콘텐츠와 관리자 API는 같은 HTTPS 진입점을 사용하며 인증과 역할 검사는 기존 서버에서 수행합니다.
   기존 운영 환경에서 관리자 계정을 이관하거나 별도의 운영자 계정 발급 절차를 적용합니다. 검증 스크립트가 생성하는 계정은 임시 프로젝트에만 속합니다.
5. 내부 Prometheus에는 DNS SAN `prometheus`로 발급한 `prometheus.crt`와 `prometheus.key`를 제공하고 UID/GID `65534`가 키를 읽을 수 있게 합니다. 기존 PG 통보 주소도 내부 서비스 이름을 사용하는 HTTPS URL로 전환합니다.
   기존 데이터에 암호화된 환불 계좌나 PG 통보 토큰이 있으면 이전 복호화 키를 유지합니다. PG 통보용 전용 키가 있었다면 `APP_MERCHANT_NOTIFICATION_ENCRYPTION_KEY`로 주입합니다.

```sh
docker compose --env-file infra/production/production.env -f infra/production/compose.yaml config --quiet
docker compose --env-file infra/production/production.env -f infra/production/compose.yaml up --build -d --wait --wait-timeout 600
docker compose --env-file infra/production/production.env -f infra/production/compose.yaml ps
docker compose --env-file infra/production/production.env -f infra/production/compose.yaml logs --tail 50 ingress queue-service ticket-service
docker compose --env-file infra/production/production.env -f infra/production/compose.yaml down
```

`down`은 이름 있는 볼륨을 보존합니다. 서비스 DB, 일곱 DB의 계정, Redis 3개, Kafka, 업로드 볼륨은 호스트 내에서 독립적으로 유지됩니다. 티켓의 공용 업로드 볼륨은 단일 호스트를 전제로 합니다. DB 풀은 티켓 레플리카마다 생성되며 스케줄러가 별도의 DB 세션을 잡으므로 `TICKSY_DB_POOL_SIZE`는 2 이상을 유지하세요.

인증서를 교체한 뒤 전체 서비스가 새 파일을 읽도록 영향받는 컨테이너를 재생성합니다. 내부 CA 교체는 새 CA를 신뢰하도록 호출자와 Ingress를 갱신할 때 연결이 끊기지 않도록 계획합니다. JVM은 시작 시 기존 시스템 CA에 `ca.crt`를 추가하고, Nginx는 TLS 업스트림의 인증서와 서비스 이름을 검증합니다.

## DB 초기화, 업그레이드와 공유 DB 이관

각 DB의 `schema.sql`은 새 볼륨의 PostgreSQL 최초 초기화에서 실행됩니다. 앱은 시작 시 `validate`로 엔티티와 DB를 검증합니다. 기존 DB에 적용할 변경은 실제 스키마의 덤프와 새 빈 환경을 비교해 서비스별 차이만 검토한 SQL 파일로 작성하세요. 기존 DB에 이력 테이블과 체크섬을 남기는 실행 예시는 다음과 같습니다.

```sh
bash infra/production/apply-db-upgrade.sh infra/production/production.env audit 0001 infra/production/db/0001-audit-attachment-storage.sql
```

기존 DB가 공통 JPA 매핑의 `notification_outbox`를 갖고 있지 않으면 `auth`, `user`, `ticket`, `admin`, `payment-gateway` DB에 `0002-notification-outbox.sql`을 적용합니다. 새 볼륨에는 초기화 단계에서 적용됩니다.

공유 DB 이관은 읽기 전용 덤프와 별도 검증 환경으로 시작합니다. 스키마별 대상 목록은 아래 경로의 `CREATE TABLE`과 제약·시퀀스 정의를 기준으로 삼습니다. 원본과 목적지의 버전 차이가 있으면 열을 명시한 변환을 작성한 뒤 복사합니다.

| 순서 | DB | 서비스별 대상 |
| --- | --- | --- |
| 1 | `user-db`, `auth-db` | `user-service`의 `users`, `user_addresses`, `user_outbox_events`, `user_kafka_event_states`와 `auth-service`의 `auth`, `user_login_locks`, `processed_user_events`, `user_event_versions` |
| 2 | `ticket-db`, `payment-gateway-db` | 각 `sql/schema.sql`에 선언된 공연·구역·좌석·예약·결제·알림·Outbox와 PG 가맹점·거래·금융 시뮬레이션 테이블 |
| 3 | `support-db`, `audit-db`, `admin-db` | 공지·FAQ·문의·응답, 감사·로그인·탐지·소명, DLQ 및 처리 이력. `support`와 `audit`의 `notification_outbox`는 생성한 서비스 기준으로 분리 |

현재 체크아웃의 서비스별 테이블 이름은 다음 명령으로 재현할 수 있습니다.

```sh
for service in auth user ticket admin audit support payment-gateway; do
  printf '\n%s\n' "$service"
  sed -nE 's/^[[:space:]]*CREATE TABLE (IF NOT EXISTS )?([a-z0-9_]+).*/\2/p' \
    "$service-service/src/main/resources/sql/schema.sql"
done
```

`notification_outbox` 행을 나눌 때는 `producer` 컬럼의 값을 확인합니다.

`audit_log` 같은 이름이 여러 파일에 있을 수 있으므로 원본 테이블을 이름만으로 복제하지 마세요. 감사 레코드의 최종 저장 위치는 `audit-db`입니다. 외래 키 부모부터 적재하고 각 ID 시퀀스를 복원한 뒤 행 수, 주요 ID와 상태별 합계, 미발행 Outbox, 예약·결제 연결, 첨부 원본을 대조하세요. 기존 소명 첨부의 BYTEA는 그대로 복원하면 이전 URL에서 조회됩니다. 신규 이미지는 `support-uploads-data`에 쓰고 감사 DB는 메타데이터를 저장합니다. 티켓 업로드와 소명 파일을 DB 덤프와 함께 별도 호스트에 백업한 뒤 복구를 시험하세요. 실제 운영에서 원본 쓰기 중단, 최종 복사, 전환은 별도 승인 후 실행합니다.

소명 파일 저장소 기능이 도입되기 전 버전으로 롤백할 때는 `support:` 키의 파일을 백업에서 읽고 기존 첨부 행의 `content`를 복원한 뒤 이전 앱을 기동합니다.

## 레플리카 검증

큐 상태와 입장 한도는 공유 Redis에서 관리합니다. 각 큐 레플리카가 만료 스캔을 수행할 수 있고, Redis Lua에서 삭제 전에 만료 조건을 다시 확인합니다. 티켓의 예약·결제·Outbox 스케줄 작업은 PostgreSQL 트랜잭션 범위 advisory lock으로 같은 작업의 동시 실행을 막습니다. CAPTCHA 버퍼는 각 레플리카가 보충하고 Redis Lua에서 공용 버퍼의 최대 크기를 확인합니다. Nginx는 Docker DNS를 갱신하고 업스트림 실패를 처리합니다. 요청 분산은 Ingress 로그의 `upstream` 주소로 확인할 수 있습니다.

운영 자격 증명 대신 임시 CA와 독립 프로젝트를 생성해 검증할 수 있습니다. Windows에서 셸 스크립트는 Git Bash로 실행할 수 있습니다.

```sh
bash infra/production/prepare-smoke.sh tmp/ticksy-smoke 18443
docker compose --env-file tmp/ticksy-smoke/smoke.env -f infra/production/compose.yaml up --build -d --wait --wait-timeout 600
curl --cacert tmp/ticksy-smoke/tls/ca.crt --resolve ticksy.test:18443:127.0.0.1 https://ticksy.test:18443/health
curl --cacert tmp/ticksy-smoke/tls/ca.crt --resolve ticksy.test:18443:127.0.0.1 https://ticksy.test:18443/admin/
node infra/production/smoke.mjs tmp/ticksy-smoke/smoke.env
```

브라우저 검증에서는 테스트 CA를 신뢰하도록 설정하고, 테스트 호스트에서 일반 회원과 관리자 계정으로 각각 로그인합니다. 대기열 진입, 좌석 점유, 예약 생성 후 관리 화면에서 감사 로그를 조회합니다. 티켓과 큐의 컨테이너를 각각 하나씩 중지하며 확인하고, 티켓 파일과 소명 이미지를 읽은 다음 DB·업로드 컨테이너를 같은 프로젝트에서 재생성하여 다시 조회합니다. 운영 방화벽 검증은 호스트 밖에서 `443` 접속 성공 및 `80` 접속 실패를 확인합니다. 부하 검증에는 [기존 큐 k6 시나리오](../../queue-service/docs/baseline/README.md)를 활용할 수 있습니다.
