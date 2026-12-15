# Ticksy 로컬 운영 테스트

`infra/production-local/compose.yml`은 8GB급 단일 PC에서 운영 설정으로 기능을 확인하기 위한 Compose 진입점입니다. 같은 디렉터리의 `services.yml`에서 서비스 설정을 읽으며 Dockerfile, Nginx, 모니터링, DB 초기화 설정과 스모크 스크립트도 이 디렉터리에서 관리합니다. Docker 빌드는 저장소의 애플리케이션 소스를 사용하며 외부 연결은 루프백의 HTTPS 포트로만 받습니다.

| 대상 | 로컬 구성 |
| --- | --- |
| 티켓·대기열 | 서비스당 1개 |
| PostgreSQL | `shared-db` 컨테이너와 `ticksy` 데이터베이스 각각 하나 |
| DB 스키마 | DB를 사용하는 7개 서비스가 `ticksy_auth`, `ticksy_user`, `ticksy_ticket`, `ticksy_admin`, `ticksy_audit`, `ticksy_support`, `ticksy_payment_gateway`와 자기 전용 계정을 사용 |
| 영속화 | `shared-db-data`, Redis, Kafka, Prometheus, 티켓·지원 업로드에 프로젝트별 명명 볼륨 사용 |
| JVM·Kafka | 일반 앱 컨테이너당 384MiB, 티켓 컨테이너 640MiB와 최대 힙 256MiB, DB 풀 4개, Kafka 최대 힙 384MiB |
| 모니터링 | Prometheus가 앱의 Actuator 메트릭 수집. OTLP는 `tracing` 프로필에서 사용 |

빈 공유 DB 볼륨을 처음 기동하면 기존 서비스별 초기화 SQL을 각자의 스키마에 적용합니다. 서비스 계정은 자기 스키마에 접근합니다. 초기화가 끝난 후 비밀번호를 바꿀 때는 환경 파일과 이미 생성된 DB 계정의 비밀번호를 함께 수정해야 합니다. 이 프로젝트의 볼륨은 새로 생성되며 기존 운영·개발 DB 데이터를 읽거나 자동으로 이관하지 않습니다.

## 수동 시작과 종료

새 환경에서는 `production-local.env.example`을 같은 디렉터리의 `.env`로 복사하고 런타임 값을 입력합니다. 기존 `localhost.pem`과 `localhost-key.pem`을 사용하며, `TICKSY_INGRESS_CA_FILE`에는 해당 인증서를 발급한 mkcert 공개 루트 PEM의 절대 경로를 입력합니다.

일반 기동 명령은 `infra/production-local`에서 실행합니다. 기존 볼륨을 연결하는 호스트별 `compose.override.yml`이 있으면 Compose가 함께 읽습니다.

```sh
docker compose up -d
docker compose up -d --build
docker compose ps
docker compose stop
```

티켓 서비스만 조정할 때는 `.env`의 `TICKSY_TICKET_MEMORY_LIMIT`과 `TICKSY_TICKET_MAX_HEAP`을 사용합니다. 실행 중인 환경에는 `docker compose up -d --no-deps ticket-service`로 적용합니다.

분리된 스모크 환경을 새로 만들 때는 저장소 루트에서 다음 명령을 실행합니다.

```sh
bash infra/production-local/prepare-smoke.sh tmp/ticksy-production-local 18444 /path/to/mkcert/rootCA.pem
smoke() { docker compose --env-file tmp/ticksy-production-local/smoke.env -f infra/production-local/compose.yml "$@"; }
COMPOSE_PARALLEL_LIMIT=1 smoke build
COMPOSE_PARALLEL_LIMIT=1 smoke up -d --wait --wait-timeout 900
smoke ps
```

`prepare-smoke.sh`는 테스트용 비밀번호와 분리된 프로젝트 이름이 담긴 환경 파일을 생성합니다. 첫 빌드의 병렬 작업 수는 위 명령에서 1로 제한합니다.

- Ticksy 웹은 `https://localhost:18444/`, 관리자는 `https://localhost:18444/admin/`입니다.
- 별칭을 사용할 때는 `.env`의 `TICKSY_CUSTOMER_HOST`와 `TICKSY_ADMIN_HOST`에 각 호스트 이름을 설정합니다. 두 이름을 Windows `hosts`에서 `127.0.0.1`에 연결하고 인증서에도 포함합니다. 관리자 호스트의 루트는 `/admin/`으로 이동합니다. 별칭을 처음 적용하거나 변경하면 `docker compose up -d --build --no-deps admin-client-service`로 관리자 화면의 Ticksy 링크를 갱신한 다음 `docker compose up -d --no-deps --force-recreate ingress`를 실행합니다.
- 테스트를 마치면 `smoke stop`으로 중지하고, 생성한 컨테이너를 다시 사용할 때는 `smoke start`를 실행합니다.
- `smoke down`은 컨테이너와 네트워크를 정리하고 명명 볼륨을 보존합니다. 다음에 시작할 때는 `smoke up -d`를 실행합니다.
- 모든 서비스의 재시작 정책은 `no`입니다. Docker Desktop을 다시 켜도 직접 시작할 때까지 중지 상태에 있습니다.

## Docker Hub 릴리스 실행

릴리스 기록이 갱신된 `main`을 받은 뒤, Docker Desktop을 켜고 저장소 루트의 PowerShell에서 실행합니다.

```powershell
.\infra\production-local\deploy-local.ps1 -Version v1.0.1 -CheckOnly
.\infra\production-local\deploy-local.ps1 -Version v1.0.1
```

스크립트는 `infra/image-manifests/releases/<버전>.yml`에서 서비스별 이미지 태그를 읽습니다. `compose.yml`과 로컬의 `compose.override.yml`을 함께 사용하므로 현재 프로젝트와 DB·업로드 볼륨 연결을 유지합니다. Docker Hub의 앱 이미지 10개를 실행하며, 공유 DB는 기존의 PostgreSQL 이미지를 사용합니다. 이전 릴리스로 돌아가려면 같은 명령에 이전 버전을 지정합니다.

## 스모크 검증

```sh
node infra/production-local/smoke.mjs tmp/ticksy-production-local/smoke.env
```

검증 스크립트는 사용자가 시작한 서비스에 요청을 보내 로그인, 대기열, 좌석 점유, 예약, 감사 로그 및 파일 조회를 확인합니다. 로컬 검증은 단일 인스턴스에서 진행되며 컨테이너를 중지하거나 재생성하지 않습니다.
