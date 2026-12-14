# Ticksy GitHub Actions 및 Docker Hub 발행 정책

[CI 워크플로](../.github/workflows/ci.yml)는 GitHub Actions에서 코드와 배포 설정을 검증하고, `main`에 푸시된 커밋의 운영 이미지를 Docker Hub에 올립니다. 운영 서버에 이미지를 적용하는 배포는 별도 절차로 진행합니다.

## 실행 조건

| 이벤트 | 검증 | Docker Hub 발행 |
| --- | --- | --- |
| `develop` 대상 PR을 열거나 다시 열거나 새 커밋으로 갱신 | 실행 | 건너뜀 |
| `main`에 Push | 실행 | 검증이 모두 통과하고 빌드 대상이 있으면 실행 |
| `main` 외 브랜치에 Push | 건너뜀 | 건너뜀 |
| `develop` 외 브랜치를 대상으로 한 PR | 건너뜀 | 건너뜀 |

- 백엔드는 Java 21과 Gradle Wrapper로 `test`를 실행합니다. 별도 PostgreSQL·Redis 환경값을 요구하는 테스트는 해당 값이 있을 때 실행됩니다.
- Ticksy와 관리자 프런트엔드는 Node.js 24에서 각각 `npm ci`, 테스트, `npm run build`를 실행합니다.
- `production`과 `production-local`의 모든 Compose 프로필을 테스트용 환경값으로 검사하고, Docker Buildx Bake의 운영 이미지 정의를 확인합니다.

## 변경에 따른 빌드 대상

`main`에서 이전에 성공한 Push 워크플로의 커밋 중 현재 커밋의 조상인 가장 최근 커밋을 기준으로 비교합니다. 처음 발행하거나 비교할 커밋을 찾을 수 없으면 운영 이미지 11개를 모두 빌드합니다. 실패한 실행은 다음 비교 기준에서 제외되므로, 다음 발행에서 그 변경을 함께 확인합니다.

| 비교 범위에서 바뀐 파일 | 빌드·발행 대상 |
| --- | --- |
| `ticket-service/` 등 Spring 서비스 디렉터리 | 해당 서비스 이미지 |
| `common/`, 루트 Gradle 설정, Gradle Wrapper, 운영 JVM Dockerfile 또는 해당 `.dockerignore` | Spring 서비스 이미지 8개 |
| `client-service/`, 운영 Ingress Nginx 템플릿 | `ingress` |
| `admin-client-service/`, 운영 관리자 Nginx 설정 | `admin-client-service` |
| 운영 웹 Dockerfile 또는 해당 `.dockerignore` | `ingress`, `admin-client-service` |
| 운영 Ticket DB의 Dockerfile·Patroni 설정·부트스트랩 스크립트 | `patroni-pg16` |
| 운영 이미지 Bake 정의 | 운영 이미지 11개 |
| 문서나 로컬 운영 설정만 변경 | 이미지 빌드 없이 검증 실행 |

[변경 감지 스크립트](../.github/scripts/production-image-targets.sh)는 여러 서비스에 변경이 있으면 해당 대상을 함께 선택합니다. [Bake 정의](production/docker-bake.hcl)는 Spring 서비스 8개, Ticksy가 포함된 Ingress, 관리자 화면, Patroni PostgreSQL을 `linux/amd64`용으로 빌드합니다. PostgreSQL, Redis, Kafka, etcd 등 기존 배포에서 가져다 쓰는 외부 이미지는 발행 대상에서 제외됩니다.

## Docker Hub 자격 증명

GitHub 저장소의 **Settings → Secrets and variables → Actions**에서 저장소 단위로 등록합니다.

| 종류 | 이름 | 값 |
| --- | --- | --- |
| Repository variable | `DOCKERHUB_USERNAME` | Docker Hub 사용자명 |
| Repository secret | `DOCKERHUB_ACCESS_TOKEN_FOR_TICKSY` | Docker Hub의 **Repo Read & Write** 토큰 |

워크플로는 발행할 이미지가 있을 때만 Docker Hub에 로그인합니다. 첫 발행 전에 Docker Hub에서 각 저장소의 공개 범위를 정합니다.

## 태그와 보관

- 새로 빌드한 이미지는 `<사용자명>/ticksy-<서비스명>:sha-<전체 커밋 SHA>`로 발행합니다. 변경되지 않은 서비스는 이전에 발행한 태그를 계속 사용하므로, 한 번의 배포에서도 서비스마다 이미지의 커밋 SHA가 다를 수 있습니다.
- [수동 릴리스 워크플로](../.github/workflows/release.yml)로 기존 SHA 이미지에 `v1.0.0` 같은 버전 태그를 추가합니다.
- 실행 중인 배포와 롤백에 쓰는 태그는 보관합니다. 더 이상 쓰지 않는 태그는 Docker Hub에서 직접 삭제할 수 있으며, 현재 발행 워크플로는 태그 삭제를 실행하지 않습니다.

## 수동 릴리스

1. 워크플로가 기본 브랜치에 들어간 뒤 **Actions → Release Ticksy images → Run workflow**를 엽니다.
2. `version`에 `v1.0.0`을 입력하고, 이미지 11개의 입력란에 각각 Docker Hub의 `sha-<전체 커밋 SHA>` 또는 전체 커밋 SHA를 입력합니다. 이번에 빌드하지 않은 서비스에는 이전에 발행된 SHA를 지정합니다.
3. 워크플로는 모든 원본의 다이제스트와 대상 버전 태그를 확인한 후, 검증한 다이제스트에 버전 태그를 붙입니다. 원본을 확인할 수 없거나 대상 태그가 이미 다른 이미지를 가리키면 태그를 추가하기 전에 중단합니다.
4. 실행 요약에서 이미지별 원본 SHA와 다이제스트를 확인합니다. 발행 도중 네트워크 오류가 나면 같은 입력으로 다시 실행합니다. 이미 올바른 다이제스트를 가리키는 태그는 건너뜁니다.
