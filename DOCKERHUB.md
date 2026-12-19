# 입금내역 API 이미지 게시

| 브랜치 | Spring 프로필 | Watchtower 태그 | 해당 서버에서만 지정할 변수 |
|---|---|---|---|
| develop | dev | `:dev` | `DEV_DB_URL`, `DEV_DB_USERNAME`, `DEV_DB_PASSWORD` |
| product | prod | `:prod` | `PROD_DB_URL`, `PROD_DB_USERNAME`, `PROD_DB_PASSWORD` |

## GitHub Actions 설정

저장소의 Settings → Secrets and variables → Actions → Secrets에서 아래 세 항목을 Repository secrets로 등록한다.

| 종류 | 이름 | 값 |
|---|---|---|
| Secret | DOCKERHUB_IMAGE | Docker Hub의 `namespace/repository`. 레지스트리 주소와 태그는 생략한다. |
| Secret | DOCKERHUB_USERNAME | Docker Hub 로그인 아이디 |
| Secret | DOCKERHUB_PASSWORD | 대상 저장소에 쓰기 권한이 있는 Docker Hub 개인 액세스 토큰(PAT). 2단계 인증을 쓰는 계정은 토큰이 필요하다. |

개발과 운영 브랜치의 쓰기 권한을 제한한다. GitHub Environments에서 dev는 develop, prod는 product 브랜치만 허용하고 필요하면 운영 승인자를 지정한다. DB 값은 이 워크플로에 전달하지 않는다.

## 서버에서만 설정할 값

각 서버에서 해당 프로필의 세 변수만 지정한다. URL은 호스트, 내부 포트, DB명과 필요한 옵션을 포함한 JDBC 주소 전체다. URL 안에 계정이나 암호를 넣지 않는다. 파일은 저장소 및 Docker 빌드 경로 밖에 두고 소유자만 읽을 수 있게 설정한다. 아래는 값이 비어 있는 작성 양식이다. 빈 값으로 실행하지 않는다.

개발 서버의 `/etc/accounting-api/dev.env`

```dotenv
DEV_DB_URL=
DEV_DB_USERNAME=
DEV_DB_PASSWORD=
```

운영 서버의 `/etc/accounting-api/prod.env`

```dotenv
PROD_DB_URL=
PROD_DB_USERNAME=
PROD_DB_PASSWORD=
```

기존 Compose 파일의 API 서비스에 해당 서버 경로를 연결한다. 아래는 개발 예시다. 운영에서는 prod.env만 연결한다. Compose 자동 치환용 .env 파일을 생성하는 것만으로는 컨테이너에 값이 전달되지 않을 수 있다.

```yaml
services:
  api:
    env_file:
      - /etc/accounting-api/dev.env
```

기존 컨테이너의 SPRING_DATASOURCE_* 및 SPRING_PROFILES_ACTIVE 재정의가 이미지 설정과 충돌하지 않도록 확인한다. 컨테이너가 접근하는 DB 포트는 Docker 네트워크 안의 실제 수신 포트다. 개발 계정은 개발 DB에만 권한을 부여한다. 환경변수를 관리할 때 컨테이너 조회 권한도 제한한다. 비밀번호가 있는 env 파일과 조회 결과를 로그나 Git에 남기지 않는다.

## 게시와 전환 순서

1. 서버에 환경변수와 Compose 설정을 먼저 준비한다. 기존 Watchtower가 이미 태그를 감시한다면 새 이미지가 게시될 때 즉시 교체될 수 있다. 최초 설정 변경은 컨테이너를 다시 생성해 반영한다.
2. 개발 브랜치를 먼저 게시한다. `git push -u origin develop` 이후 개발 환경을 확인한다.
3. 운영 전환 시점에 `git push -u origin product`를 사용한다. main에 푸시해도 이미지는 게시되지 않는다.

각 브랜치에서 Java 21과 H2로 테스트한다. CI가 JAR 안의 프로필, DB 환경변수 참조, env 파일 유무를 검사한 후 linux/amd64와 linux/arm64용 이미지를 Docker Hub에 게시한다. 환경별 태그 외에 `dev-<커밋 SHA>`, `prod-<커밋 SHA>` 태그도 생성한다. 워크플로는 서버에 접속하거나 DB를 생성하지 않는다.
