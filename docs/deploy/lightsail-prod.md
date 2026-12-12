# Lightsail 운영 백엔드 배포 명세서

작성일: 2026-12-12 (한국 시간). 최초 배포 소스: `e13154f`.

이 문서는 Tiny Days의 Spring 백엔드를 Lightsail에 배포한 설정과 재현 절차다. 로컬 JAR 빌드는 작업 환경에서 확인했고, 서버·콘솔 결과는 사용자가 전달한 출력과 화면을 근거로 기록했다. 현재 서버를 직접 재조회한 결과는 아니다.

**백엔드·EXE 최초 배포 후 공개 정책과 새 문의 주소·EXE 0.1.1을 추가 배포했다.** 최신 검증은 [정책·연락처 배포 기록](release-2026-12-12-policy.md)을 참조하고, [최초 배포 기록](release-2026-12-12.md)은 이전 0.1.0 산출물의 이력으로 보존한다. 기존 데이터 이관, Windows 실제 설치·Google 로그인 검증과 나머지 공개 준비를 완료한 것은 아니다. 개발 서버를 별도로 만들지 않고 현재 인스턴스를 `prod`로 사용한다.

## 1. 현재 구성과 확인 상태

| 항목 | 설정 / 확인 상태 |
|---|---|
| AWS 리전 | 서울, `ap-northeast-2` |
| Lightsail 플랜 | Linux, 공인 IPv4 포함, RAM 2GB, 월 $12 플랜 선택 |
| 인스턴스 이름 | 최초 생성 시 `tiny-days-dev`로 안내. 실제 이름은 콘솔에서 확인. 이름이 dev여도 실행 프로필은 prod |
| OS / Java | Ubuntu 24.04 / OpenJDK 21 설치 확인 |
| 고정 IPv4 | `54.116.111.183` |
| 도메인 / DNS | Cloudflare Registrar / Cloudflare DNS, `tinydays.party` |
| DNS 레코드 | A / `@` / 고정 IP / DNS 전용(회색 구름) |
| HTTPS | Nginx + Let's Encrypt / Certbot Snap |
| 인증서 | 발급 당시 만료일 2027-03-12. 자동 갱신되므로 이후 만료일은 서버에서 확인 |
| 인증서 갱신 | `renew --dry-run` 성공, `snap.certbot.renew.timer` 확인 |
| 외부 요청 | HTTPS 443 → Nginx → `127.0.0.1:8080` Spring |
| Spring 프로필 | `prod` |
| DB / 이미지 | 운영 Supabase 프로젝트 `buizbkzmmnyfiuodnevz` |
| 실행 사용자 | `tinydays` 서비스 전용 사용자 |
| JAR | `/opt/tinydays/backend.jar` |
| 비밀 설정 | `/etc/tinydays/backend.env`, `600 root:root` 확인 |
| 서비스 | `/etc/systemd/system/tinydays.service`, `active (running)` 확인 |
| API | `https://tinydays.party/api/client/policies` HTTP 200 확인 |
| 부팅 자동 시작 | EXE 포함 JAR 재배포 시 `enabled` 직접 확인 |
| Google OAuth | `Tiny Days Production` 웹 클라이언트 생성 완료, 실제 로그인은 미검증 |
| 최초 관리자 | 환경변수로 새로 만들지 않음. 기존 관리자 계정을 나중에 이관하기로 결정 |
| 기존 게임 데이터 | 이번 배포에서 복사하지 않음 |
| AWS 비용 알림 | 사용자가 월 $5로 설정했다고 확인. 자동 과금 차단 아님 |

외부 IP나 도메인이 바뀌면 아래 명령어와 DNS·Google 콜백·클라이언트 주소도 함께 갱신한다. SSH 키 이름의 리전도 확인한다.

## 2. 명령어 실행 위치

- **Mac 터미널**: JAR 빌드, 키 권한 설정, `scp` 업로드.
- **Lightsail SSH 터미널**: Ubuntu 패키지 설치, 설정 편집, 서비스 관리, 로그 확인.
- **브라우저 콘솔**: AWS, Cloudflare, Google Cloud, Supabase 설정.

아래 최초 배포 절차는 새 서버를 만드는 경우의 순서다. 현재 서버를 다시 배포할 때는 [재배포 절차](#12-jar-재배포)를 사용한다. 초기화·설정 파일 생성 명령을 운영 서버에서 무작정 반복하지 않는다.

## 3. AWS 계정과 인스턴스

1. AWS에 로그인하고 루트 계정 MFA를 설정한다. 이번 작업에서는 기존 MFA 설정을 확인했다.
2. 작업용 로그인은 별도 준비를 권장한다. 이번 배포에서는 사용자가 IAM 생성을 보류하고 루트로 진행하기로 했다. 루트 계정 사용이 필수인 것은 아니다.
3. Billing and Cost Management → Budgets → 예산 생성 → 간소화 템플릿 → 월별 비용 예산으로 이동한다.
4. 비용 알림 금액과 수신 이메일을 설정한다. 이번에는 월 $5를 선택했다. 다른 AWS 서비스 비용도 발생할 수 있으며 비용 알림에는 집계 지연이 있다.
5. Lightsail → 인스턴스 생성에서 서울 / Linux·Unix / OS 전용 / Ubuntu 24.04 LTS / 듀얼 스택 / RAM 2GB·월 $12를 선택한다.
6. 시작 스크립트는 비우고 서울 기본 SSH 키를 사용한다. 자동 스냅샷은 이번 설정에서 켜지 않았다. 백업 정책은 별도 준비한다.

Lightsail은 삭제할 때까지 시간 단위로 비용이 발생하며 중지 상태에도 과금된다. 월 $12 플랜을 14일 사용하면 서버 비용은 대략 $5.5 수준이지만 세금·초과 전송·추가 리소스·혜택 적용은 별도다. 실제 청구는 당시 요금표와 계정에서 확인한다. 도메인은 별도 연 단위 등록 비용이다.

## 4. 고정 IP와 방화벽

인스턴스 → 네트워킹 → 고정 IP 연결에서 서울 리전에 고정 IP를 생성해 해당 인스턴스에 연결한다. 이번 주소는 `54.116.111.183`이다.

| 규칙 | 포트 | 소스 |
|---|---|---|
| SSH | TCP 22 | 관리 PC 공인 IPv4 `/32` + Lightsail 브라우저 SSH IPv4 |
| HTTP | TCP 80 | 모든 IPv4, `0.0.0.0/0` |
| HTTPS | TCP 443 | 모든 IPv4, `0.0.0.0/0` |

현재 UI의 SSH 규칙 편집 방법:

1. SSH 규칙 편집 → 소스 프리셋을 사용자 지정으로 변경한다.
2. 관리 PC의 공인 IP 뒤에 `/32`를 붙여 입력한다. 서버 고정 IP나 `192.168.*` 같은 내부 IP를 넣지 않는다.
3. 소스 `Anywhere IPv6` / `::/0` 행은 제거한다.
4. Lightsail 브라우저 SSH 클라이언트는 IPv4 활성화를 유지하고 IPv6는 해제한다.
5. 저장 후 브라우저 SSH로 접속 가능한지 확인한다.

Mac에서 공인 IPv4 확인:

```bash
curl -4 https://checkip.amazonaws.com
```

같은 공유기 사용자는 공인 IP를 공유할 수 있다. IP 제한만으로 사람을 식별하지 않으며 직접 SSH 접속에는 개인 키도 필요하다. 관리 PC의 공인 IP가 바뀌면 허용 소스를 갱신한다. 브라우저 SSH는 AWS 권한과 MFA로 보호한다.

8080·5432는 인터넷에 열지 않는다. Supabase 접속은 서버의 외부 방향 연결이다. IPv6를 나중에 사용한다면 별도 소스·포트 정책과 AAAA 레코드·접속 검증이 필요하다.

## 5. Ubuntu와 Java 설치

Lightsail의 연결 → SSH를 사용하여 연결을 연다. 아래는 서버 터미널 명령이다.

```bash
cat /etc/os-release
sudo apt update
sudo apt upgrade -y
sudo apt install -y openjdk-21-jre-headless ca-certificates curl nginx
java -version
sudo systemctl enable --now nginx
systemctl is-active nginx
```

각 명령이 끝난 후 다음을 실행한다. 업데이트 중 설정 선택이나 재부팅 요구가 나오면 내용을 확인해 처리한다. Java 출력은 21, Nginx는 `active`인지 확인한다.

## 6. 도메인 연결

Cloudflare → `tinydays.party` → DNS → 레코드 추가:

| 항목 | 값 |
|---|---|
| 유형 | A |
| 이름 | `@` |
| IPv4 | `54.116.111.183` |
| 프록시 | DNS 전용, 회색 구름 |
| TTL | 자동 |

같은 이름의 레코드가 이미 있다면 중복 추가하지 말고 확인·수정한다. dev 주소는 이번 운영 배포에 사용하지 않는다.

서버에서 확인:

```bash
getent ahostsv4 tinydays.party
```

고정 IP가 STREAM·DGRAM·RAW로 반복되어도 정상이다. 출력이 없다면 레코드 저장, 도메인 활성화·등록자 이메일 인증, DNS 반영을 확인한다.

브라우저에서 `http://tinydays.party`의 Nginx 환영 페이지를 확인한다. 이 시점에는 HTTPS 설정 전이다.

## 7. HTTPS 최초 설정

**새 서버에 처음 만드는 설정이다. 인증서 적용을 마친 기존 파일을 이 초기 설정으로 덮어쓰지 않는다.**

서버에서 실행:

```bash
sudo tee /etc/nginx/sites-available/tinydays.party > /dev/null <<'EOF'
server {
    listen 80;
    server_name tinydays.party;

    root /var/www/html;
    index index.nginx-debian.html index.html;

    location / {
        try_files $uri $uri/ =404;
    }
}
EOF
```

설정 활성화와 검사:

```bash
sudo ln -s /etc/nginx/sites-available/tinydays.party /etc/nginx/sites-enabled/tinydays.party
sudo nginx -t
```

`syntax is ok`, `test is successful`을 확인한 뒤 적용한다. 링크가 이미 있다는 오류는 기존 연결 대상을 확인하고 처리한다.

```bash
sudo systemctl reload nginx
sudo snap install --classic certbot
sudo /snap/bin/certbot --nginx -d tinydays.party --redirect
```

Certbot 안내에 따라 이메일을 입력하고 약관을 확인해 동의한다. 이번 발급은 이메일을 생략하고 성공했다. 선택적 소식 수신 동의는 필요에 따라 결정한다.

인증서와 개인 키 경로:

```text
/etc/letsencrypt/live/tinydays.party/fullchain.pem
/etc/letsencrypt/live/tinydays.party/privkey.pem
```

개인 키는 공개하거나 저장소에 복사하지 않는다. 브라우저에서 HTTPS 인증서 경고 없이 접속되는지 확인하고 갱신을 검사한다.

```bash
sudo /snap/bin/certbot renew --dry-run
systemctl list-timers --all | grep certbot
```

이번에는 모의 갱신 성공과 `snap.certbot.renew.timer`를 확인했다. DNS 전용 상태를 유지한다. Cloudflare 프록시를 켜면 전달 IP 신뢰·SSL 모드·캐시 등을 별도 검토해야 한다.

## 8. Google OAuth 운영 클라이언트

1. Google Cloud Console에서 Tiny Days의 기존 프로젝트를 선택한다.
2. Google Auth Platform → 클라이언트 → 클라이언트 만들기로 이동한다.
3. 유형은 **웹 애플리케이션**, 이름은 `Tiny Days Production`으로 설정한다. Electron 앱이지만 콜백은 Spring 서버가 받는 구조다.
4. 승인된 리디렉션 URI에 아래 주소를 등록한다. 끝에 `/`를 추가하지 않는다.

```text
https://tinydays.party/login/oauth2/code/google
```

현재 서버 OAuth 방식에는 승인된 JavaScript 원본을 추가하지 않았다. 클라이언트 ID와 Client secret은 안전한 비밀 저장소에 보관하고 서버 환경변수에 입력한다.

**클라이언트 생성만 완료됐고 실제 Google 로그인 성공·게시 상태·브랜드 검증은 확인되지 않았다.** 정책·홈페이지·지원 이메일·도메인 소유권과 대상 사용자 설정은 공개 전에 따로 검증한다. 게시 상태를 임의로 공개로 변경하지 않는다.

## 9. 운영 환경변수와 서비스 사용자

### 9.1 비밀 파일 최초 생성

서버에서 실행한다. `install ... /dev/null`은 기존 파일을 비우므로 **최초 생성 시에만** 사용한다. 수정할 때는 `nano`만 사용한다.

```bash
sudo install -d -m 700 /etc/tinydays
sudo install -m 600 /dev/null /etc/tinydays/backend.env
sudo nano /etc/tinydays/backend.env
```

아래는 양식이다. `<...>` 부분을 실제 값으로 교체하고 비밀 값은 채팅·Git에 남기지 않는다.

```ini
SPRING_PROFILES_ACTIVE=prod
SERVER_ADDRESS=127.0.0.1
SERVER_PORT=8080

DB_PASSWORD='<운영 DB 비밀번호>'

SUPABASE_S3_ACCESS_KEY_ID='<운영 S3 Access Key>'
SUPABASE_S3_SECRET_ACCESS_KEY='<운영 S3 Secret Key>'

GOOGLE_CLIENT_ID='<운영 클라이언트 ID>'
GOOGLE_CLIENT_SECRET='<운영 Client secret>'
GOOGLE_REDIRECT_URI=https://tinydays.party/login/oauth2/code/google
CLIENT_ORIGINS=https://tinydays.party

DATA_GO_KR_WEATHER=''

ADMIN_LOGIN_ID=''
ADMIN_PASSWORD=''
ADMIN_NAME='admin'
```

- `prod`의 기본 DB는 운영 Supabase Session pooler, TLS, 포트 5432다. 실제 기본값은 `backend/src/main/resources/application-prod.properties`에서 확인한다.
- DB 비밀번호와 S3 호환 키는 같은 운영 프로젝트의 값을 사용한다. Supabase anon·publishable·service_role 키로 대체하지 않는다.
- 날씨 서비스 키가 있으면 `DATA_GO_KR_WEATHER`에 입력한다. 빈 값일 때 날씨 기능 정상 동작까지 확인된 것은 아니다.
- 관리자 아이디·비밀번호는 빈 값으로 유지하기로 결정했다. 나중에 관리자 레코드와 비밀번호 해시를 이관한 뒤 기존 로그인 정보를 사용한다.
- 최초 관리자 환경변수는 관리자 테이블이 비어 있을 때만 새 계정을 생성한다. 기존 계정을 수정하거나 비밀번호를 초기화하지 않는다.
- `ADMIN_NAME`은 표시 이름이라 `admin`도 가능하다.
- 이 파일은 systemd `EnvironmentFile` 문법이다. shell의 `source`나 `export $(cat ...)`로 읽지 않는다. 작은따옴표가 포함된 비밀 값은 systemd 인용 규칙에 맞춰 별도 작성한다.
- Nano 저장: Control+O → Enter, 종료: Control+X.

권한 확인:

```bash
sudo stat -c '%a %U:%G %n' /etc/tinydays/backend.env
```

기대 결과는 `600 root:root ...`다. 서비스 사용자가 파일을 직접 읽지 못해도 systemd가 읽어 전달하므로 권한을 완화하지 않는다.

### 9.2 실행 사용자와 배포 폴더

새 서버에서 한 번만 생성한다. 이미 존재한다면 삭제·재생성하지 않는다.

```bash
sudo useradd --system --user-group --home-dir /opt/tinydays --shell /usr/sbin/nologin tinydays
sudo install -d -o root -g tinydays -m 750 /opt/tinydays
id tinydays
ls -ld /opt/tinydays
```

사용자·그룹은 `tinydays`, 폴더 권한은 `750 root:tinydays`다. UID·GID 숫자는 서버마다 달라도 된다. 앱은 배포 파일을 읽어 실행하고 해당 폴더를 수정할 수 없다.

## 10. JAR 빌드·업로드·서비스 등록

### 10.1 Mac에서 빌드

Java 21이 설치된 Mac의 프로젝트 루트에서 실행한다. 경로는 실제 checkout 위치에 맞춘다.

```bash
cd /Users/okerry/Desktop/okerry/project/tiny-days/backend
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
bash ./gradlew --no-daemon bootJar
```

최초 작업에서는 프로젝트 `backend/.gradle`을 `GRADLE_USER_HOME`으로 지정해 빌드했다. 다른 환경에서는 기본 Gradle 캐시로 실행해도 된다. `bootJar`는 서버를 시작하지 않으며 기존 데이터를 이관하지 않는다. 이번 배포에서는 소스 변경 없이 패키징했고 테스트 태스크는 실행하지 않았다. 이후 코드 변경 시 관련 테스트를 별도로 수행한다.

출력 파일은 `backend/build/libs/backend-0.0.1-SNAPSHOT.jar`다. 프로젝트 버전이 변경되면 파일명도 달라질 수 있다.

이번 최초 빌드 SHA-256:

```text
e32d9f65b6239cca51ec4822040efd702e277c5bc062333f9d57cbcb1a076593
```

이 값은 **이번 파일에만** 해당한다. 재빌드·재배포 때마다 로컬 해시를 다시 구한다.

```bash
shasum -a 256 /Users/okerry/Desktop/okerry/project/tiny-days/backend/build/libs/backend-0.0.1-SNAPSHOT.jar
```

### 10.2 Mac에서 업로드

Lightsail → 계정 → SSH 키 → 서울 기본 키를 다운로드한다. 키 파일은 서버 로그인 수단이므로 Git·채팅에 첨부하지 않는다.

```bash
chmod 600 ~/Downloads/LightsailDefaultKey-ap-northeast-2.pem
```

```bash
scp -i ~/Downloads/LightsailDefaultKey-ap-northeast-2.pem \
  /Users/okerry/Desktop/okerry/project/tiny-days/backend/build/libs/backend-0.0.1-SNAPSHOT.jar \
  ubuntu@54.116.111.183:~/backend.jar
```

최초 접속 시 서버 신뢰 확인이 나오면 대상과 호스트 키를 확인해 승인한다. 100% 완료를 확인한다. IP나 호스트 키가 바뀌면 원인을 확인하고 처리하며 호스트 키 검사를 끄지 않는다.

### 10.3 서버에 배치

Lightsail SSH 터미널에서 실행:

```bash
sudo install -o root -g tinydays -m 640 ~/backend.jar /opt/tinydays/backend.jar
sudo sha256sum /opt/tinydays/backend.jar
```

로컬 해시와 비교한다. `ubuntu` 사용자는 해당 파일을 직접 읽을 수 없으므로 해시 확인에 `sudo`가 필요하다. Permission denied를 해결하려고 파일을 전체 공개하지 않는다.

### 10.4 systemd 서비스

```bash
sudo tee /etc/systemd/system/tinydays.service > /dev/null <<'EOF'
[Unit]
Description=Tiny Days Spring Backend
Wants=network-online.target
After=network-online.target

[Service]
Type=simple
User=tinydays
Group=tinydays
WorkingDirectory=/opt/tinydays
EnvironmentFile=/etc/tinydays/backend.env
ExecStart=/usr/bin/java -Xms128m -Xmx768m -jar /opt/tinydays/backend.jar

Restart=on-failure
RestartSec=10
TimeoutStopSec=60
SuccessExitStatus=143

UMask=0027
NoNewPrivileges=true
PrivateTmp=true
ProtectSystem=strict
ProtectHome=true

StandardOutput=journal
StandardError=journal
SyslogIdentifier=tinydays

[Install]
WantedBy=multi-user.target
EOF
```

```bash
sudo systemd-analyze verify /etc/systemd/system/tinydays.service
sudo systemctl daemon-reload
sudo systemctl status tinydays --no-pager
```

등록 직후에는 `inactive (dead)` / `disabled`가 정상이다. `-Xmx768m`은 Java 힙 상한이며 프로세스 전체 메모리 상한은 아니다. 로그는 journal에 기록한다. 향후 로컬 쓰기가 필요하면 전용 디렉터리만 허용하도록 설계한다.

## 11. Nginx 연결과 첫 실행

### 11.1 HTTPS에서 Spring으로 전달

인증서가 적용된 설정을 백업하고 연다. 아래 백업은 최초 편집 전에 한 번만 만들고, 다시 편집할 때는 다른 백업 이름을 사용한다.

```bash
sudo cp -a /etc/nginx/sites-available/tinydays.party /etc/nginx/sites-available/tinydays.party.bak
sudo nano /etc/nginx/sites-available/tinydays.party
```

HTTPS server 안의 기존 `location /`만 아래로 교체한다. Certbot이 추가한 인증서·443 설정과 HTTP→HTTPS 리디렉션은 유지한다.

```nginx
location / {
    proxy_pass http://127.0.0.1:8080;

    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $remote_addr;
    proxy_set_header X-Forwarded-Proto $scheme;

    proxy_connect_timeout 10s;
    proxy_read_timeout 60s;
    proxy_send_timeout 60s;

    client_max_body_size 10m;
}
```

`X-Forwarded-For`는 접속 원본 IP로 덮어쓴다. 외부가 보낸 값을 그대로 신뢰하지 않는다. Spring prod 설정은 같은 호스트의 루프백 프록시만 신뢰한다.

```bash
sudo nginx -t
sudo systemctl reload nginx
```

문법 검사가 성공한 경우에만 reload한다. Spring을 아직 실행하지 않은 동안의 502는 이 단계에서는 예상된 결과다.

### 11.2 첫 실행과 DB 처리

이번 결정: **운영 DB의 테이블 생성·변경은 첫 실행에 적용하고, 기존 데이터 복사는 나중에 진행한다.**

- `spring.flyway.enabled=true`. 시작할 때 미적용 마이그레이션을 실행한다.
- JPA는 `ddl-auto=validate`. 스키마를 자동 생성·수정하지 않는다.
- Flyway clean은 비활성화한다. 적용된 SQL을 수정하지 않고 새 버전을 추가한다.
- 기존 데이터가 있는 DB를 변경할 때는 사전 백업과 복원 절차를 준비한다. 이번 작업에서 백업 취득·복원 검증 결과는 확인하지 않았다.
- 나중에 이관할 때 `flyway_schema_history`나 스키마를 무계획하게 덮어쓰지 않는다. 현재 스키마에 맞는 데이터·FK·식별자·관련 이미지·시퀀스를 다루는 별도 계획이 필요하다.

```bash
sudo systemctl start tinydays
sudo journalctl -u tinydays -n 100 -f --no-pager
```

Flyway 완료와 `Started BackendApplication`을 확인한다. Control+C는 로그 보기만 종료한다.

```bash
sudo systemctl status tinydays --no-pager
curl -i https://tinydays.party/api/client/policies
```

`active (running)`과 HTTP 200·정책 JSON을 확인한다. 이 API는 인증이 필요 없으므로 관리자·Google 로그인 정상 동작까지 검증하는 것은 아니다.

성공 후 자동 실행을 설정하고 확인한다.

```bash
sudo systemctl enable tinydays
systemctl is-enabled tinydays
```

기대 결과는 `enabled`다. 이번 사용자 출력에서 확인된 것은 running과 API 200까지다.

## 12. JAR 재배포

재배포는 이 절부터 진행한다. 환경변수·인증서·사용자를 초기화하지 않는다. 새 버전의 마이그레이션을 확인하고 필요한 DB 백업과 관련 테스트를 먼저 수행한다.

1. 로컬에서 변경에 맞는 테스트와 `bootJar`를 실행하고 커밋·버전·JAR 해시를 기록한다.
2. Mac에서 새 파일명으로 업로드한다.

```bash
scp -i ~/Downloads/LightsailDefaultKey-ap-northeast-2.pem \
  /Users/okerry/Desktop/okerry/project/tiny-days/backend/build/libs/backend-0.0.1-SNAPSHOT.jar \
  ubuntu@54.116.111.183:~/backend-next.jar
```

3. 서버에서 임시 배치하고 해시를 비교한다.

```bash
sudo install -o root -g tinydays -m 640 ~/backend-next.jar /opt/tinydays/backend-next.jar
sudo sha256sum /opt/tinydays/backend-next.jar
```

4. 해시가 일치하면 중지·백업·교체한다. 단일 인스턴스이므로 잠깐 중단된다.

```bash
sudo systemctl stop tinydays
sudo cp -a /opt/tinydays/backend.jar /opt/tinydays/backend-previous.jar
sudo mv /opt/tinydays/backend-next.jar /opt/tinydays/backend.jar
sudo systemctl start tinydays
sudo journalctl -u tinydays -n 100 --no-pager
```

5. 시작 로그·running·HTTPS API를 확인한다. 환경변수만 바꿔도 restart가 필요하다. service 파일을 바꾸면 verify와 daemon-reload를 먼저 실행한다.

애플리케이션만 이전 버전으로 되돌릴 수 있다고 판단한 경우의 복구:

```bash
sudo systemctl stop tinydays
sudo cp -a /opt/tinydays/backend-previous.jar /opt/tinydays/backend.jar
sudo systemctl start tinydays
```

**JAR를 되돌려도 적용된 DB 마이그레이션은 되돌아가지 않는다.** 이전 코드와 스키마가 호환되지 않으면 중지 상태를 유지하고 백업·추가 수정 등을 포함한 복구 절차를 판단한다. DB 초기화로 해결하지 않는다.

## 13. 일상 운영과 장애 확인

### 자주 쓰는 명령어 — 서버 터미널

```bash
sudo systemctl status tinydays --no-pager
sudo journalctl -u tinydays -n 100 --no-pager
sudo journalctl -u tinydays -f
sudo systemctl restart tinydays
sudo systemctl stop tinydays
sudo systemctl start tinydays
sudo nginx -t
sudo tail -n 50 /var/log/nginx/error.log
free -h
df -h
sudo ss -ltnp
```

`ss`에서는 Spring이 `127.0.0.1:8080`으로 대기하는지 확인한다. 로그·접속 기록의 보유기간, 용량 제한, 권한, 백업은 공개 전에 정한다. `PrivateTmp`의 임시 파일을 영구 저장소로 사용하지 않는다.

| 증상 | 확인·대응 |
|---|---|
| JAR 해시 확인 시 Permission denied | `sudo sha256sum`을 사용한다. chmod 777로 바꾸지 않는다 |
| SSH timeout | 관리 PC 공인 IP 변경, 22 소스 제한, 인스턴스 상태를 확인. 브라우저 SSH IPv4 허용 유지 |
| `getent` 출력 없음 | DNS 레코드, 도메인 활성화, 반영 여부 확인 |
| HTTPS 접속 불가 | 443 규칙, DNS, Nginx 상태, 인증서 확인 |
| 502 | Spring 상태, journal, 8080 대기를 확인. 8080을 외부에 열지 않는다 |
| Spring 재시작 반복 | `sudo systemctl stop tinydays`로 멈추고 직전 로그 확인 |
| DB 연결·Flyway 실패 | 운영 인증정보, 접속 대상, Session pooler, 적용 이력, 네트워크 확인. clean/repair를 임의 실행하지 않는다 |
| 관리자 로그인 불가 | 이관 전이면 관리자 계정이 없을 수 있다. 환경변수로 기존 비밀번호가 갱신되지는 않는다 |
| Google `redirect_uri_mismatch` | Google·환경변수 URI 완전 일치, 사용 Client ID, restart 여부 확인 |
| EXE가 localhost로 연결 | 오래된 설치본인지, 실행 환경의 `TINY_DAYS_API_BASE_URL`이 덮어쓰는지 확인. 현재 패키징 기본값은 운영 주소 |

인증서 현재 상태와 갱신 재검사:

```bash
sudo /snap/bin/certbot certificates
sudo /snap/bin/certbot renew --dry-run
systemctl list-timers --all | grep certbot
```

## 14. 종료·삭제 절차

1. 이용자가 있으면 종료일·데이터 처리·문의 방법을 미리 안내한다.
2. 필요한 백업, 보유기간과 삭제 계획을 확인한다. 백업이 필요하면 복원 가능성도 확인한다.
3. Lightsail 인스턴스를 삭제한다. **중지만 하면 과금이 계속된다.**
4. 불필요한 고정 IP, 수동 스냅샷, 추가 디스크, 로드밸런서도 삭제한다. 다른 사용자·서비스의 리소스는 삭제하지 않는다.
5. Cloudflare A 레코드를 삭제하거나 적절하게 변경한다. 삭제한 서버 IP를 계속 가리키게 두지 않는다.
6. Supabase는 별도 서비스다. 서버를 삭제해도 DB·이미지·이용자 데이터는 삭제되지 않는다. 백업을 포함한 별도 종료 처리가 필요하다.
7. 불필요한 OAuth 클라이언트·키를 정리하고 청구 화면에서 잔존 리소스와 비용을 확인한다. 사용한 요금은 삭제 후에도 청구된다.
8. 도메인을 유지할지 결정하고 불필요하면 자동 갱신을 해제한다. 등록 기간의 비용이 서버 삭제로 줄어드는 것은 아니다.

## 15. 전체 공개까지 남은 작업

- [x] `systemctl is-enabled tinydays` 결과 `enabled` 확인.
- [ ] DB·이미지·기존 관리자 데이터 이관 계획과 실행. FK, 소유권, 탈퇴 정보의 재유입 방지를 포함해 검증.
- [ ] 운영 관리자 로그인 확인. 필요한 관리 경로 제한과 인증 보호 확인.
- [ ] Google 대상 사용자·게시 설정·도메인 소유권·브랜드 검증 등을 확인하고 실제 로그인·가입·중단·재시도를 검증.
- [x] EXE 기본 API를 `https://tinydays.party/api/client`로 적용. `electron/runtime-config.cjs`에서 패키징·로컬 개발 기본값을 구분.
- [ ] Electron 정책 링크·외부 링크 허용·CSP 등을 실제 운영 URL에 맞춰 검증.
- [ ] Windows EXE 빌드, 배포물·서명 방침·라이선스 고지·업데이트 방법·실제 설치 확인.
- [x] `/privacy`·`/terms` 공개 버전 `2026-12-12.1` 게시, 새 문의 주소·시행일·확인한 인프라와 운영 범위 반영. 외부 법률 적합성 심사 완료를 뜻하지 않음.
- [ ] 홈페이지, 다운로드 파일, 지원 OS, 문의 경로, 공개 파일 해시 확인.
- [ ] 게임 공개에 필요한 등급분류·면제·등록 등의 적용 여부 확인과 필요한 절차 완료.
- [ ] 백업·복원, 로그 보유, 비밀 키 관리, 보안 업데이트, 장애 대응 설정과 검증.
- [ ] 가입·저장·재접속·세션 만료·회원탈퇴·동일 Google 계정의 새 계정 재가입을 실기기로 확인.

상세 내용은 [전체 공개 가이드](../deployment-steps.md)와 [공개 준비 체크리스트](../deployment-readiness.md)를 따른다. prod 설정만으로 전체 공개가 완료됐다고 판단하지 않는다.

## 16. 공식 자료

- [Lightsail 요금](https://aws.amazon.com/lightsail/pricing/)
- [Lightsail 과금과 중지·삭제](https://docs.aws.amazon.com/lightsail/latest/userguide/amazon-lightsail-frequently-asked-questions-faq-billing-and-account-management.html)
- [Lightsail 고정 IP](https://docs.aws.amazon.com/lightsail/latest/userguide/lightsail-create-static-ip.html)
- [Lightsail 방화벽](https://docs.aws.amazon.com/lightsail/latest/userguide/amazon-lightsail-editing-firewall-rules.html)
- [AWS 루트 사용자 보호](https://docs.aws.amazon.com/IAM/latest/UserGuide/root-user-best-practices.html)
- [AWS Budgets 템플릿](https://docs.aws.amazon.com/cost-management/latest/userguide/budget-templates.html)
- [Cloudflare DNS 레코드](https://developers.cloudflare.com/dns/manage-dns-records/how-to/create-dns-records/)
- [Certbot Nginx / Snap](https://certbot.eff.org/instructions?os=snap&tab=standard&ws=nginx)
- [Google OAuth 인증정보](https://developers.google.com/workspace/guides/create-credentials)

요금, 콘솔 UI, OAuth 정책은 바뀔 수 있으므로 다음 작업 시 공식 자료를 다시 확인한다.
