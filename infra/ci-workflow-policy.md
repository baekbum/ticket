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

`main`에서 마지막으로 이미지 후보를 기록한 CI의 소스 커밋을 비교 기준으로 사용합니다. 첫 후보 기록 전에는 이전에 성공한 `main` CI의 조상 커밋을 사용합니다. 비교할 수 있는 커밋이 없으면 운영 이미지 11개를 모두 빌드합니다. 이미지 발행이 끝나면 빌드한 서비스의 SHA만 `infra/image-manifests/candidates.yml`에 기록합니다.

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
- [수동 릴리스 워크플로](../.github/workflows/release.yml)로 후보 SHA 이미지에 새 릴리스 버전 태그를 붙입니다. 기존 버전 태그의 이미지는 그대로 재사용합니다.
- 실행 중인 배포와 롤백에 쓰는 태그는 보관합니다. 더 이상 쓰지 않는 태그는 Docker Hub에서 직접 삭제할 수 있으며, 현재 발행 워크플로는 태그 삭제를 실행하지 않습니다.

## 수동 릴리스

1. 워크플로가 기본 브랜치에 들어간 뒤 **Actions → Release Ticksy images → Run workflow**를 엽니다.
2. `main`을 선택하고 `version`에 새 버전(예: `v1.0.2`)을 입력합니다. 서비스별 원본은 `candidates.yml`의 새 SHA와 `latest.yml`의 기존 버전에서 선택합니다. 필요할 때만 `overrides`에 `ingress=sha-<전체 커밋 SHA>,ticket-service=v1.0.0`처럼 입력합니다.
3. 워크플로는 모든 원본과 대상 태그를 확인한 뒤 SHA 원본에만 버전 태그를 붙입니다. 원본이 없거나 대상 태그가 다른 다이제스트를 가리키면 발행 전에 중단합니다.
4. 발행에 성공하면 `latest.yml`과 `releases/<버전>.yml`에 전체 이미지 조합을 저장하고, 릴리스한 SHA만 후보에서 제거합니다. 실행 요약에는 이미지별 원본 태그와 확인한 다이제스트가 표시됩니다.

자동 커밋은 `main`의 `infra/image-manifests/`에 저장합니다. 발행 및 릴리스 작업은 같은 대기열에서 순차 실행되며, 저장에는 GitHub Actions의 `GITHUB_TOKEN`과 `contents: write` 권한을 사용합니다. 이 토큰으로 푸시한 커밋은 Push CI를 다시 실행하지 않습니다.

Docker Hub 발행 중 실패한 경우 같은 버전으로 다시 실행할 수 있습니다. 후보가 달라졌다면 이전 실행에서 사용한 SHA를 `overrides`에 지정합니다. 이미 올바른 다이제스트를 가리키는 버전 태그는 재사용합니다.

버전별 로컬 실행은 [production-local 배포 절차](production-local/README.md#docker-hub-릴리스-실행)를 참고합니다.
