# 빌드·업로드·재기동 빠른 가이드

기준일: 2026-12-12. 이미 배포된 서버의 반복 작업용 문서다. 최초 서버 구성과 상세 설명은 [Lightsail 운영 배포 명세서](lightsail-prod.md)를 따른다.

| 대상 | 현재 값 |
|---|---|
| 서비스 | `https://tinydays.party` |
| 서버 고정 IP | `54.116.111.183` |
| Spring 프로필 / 서비스 이름 | `prod` / `tinydays` |
| Mac 프로젝트 경로 | `/Users/okerry/Desktop/okerry/project/tiny-days` |
| SSH 개인 키 | `~/Downloads/LightsailDefaultKey-ap-northeast-2.pem` |

경로·IP·버전은 실제 환경에 맞춰 바꾼다. Mac 명령과 서버 명령을 구분해 실행하고, 오류가 나면 다음 단계로 넘어가지 않는다. 비밀번호·비밀 키는 문서·Git·EXE에 넣지 않는다.

## 0. cmux에서 서버 접속·로그 확인

Mac의 cmux에서 새 터미널을 열고 실행한다. 일반 Mac 터미널에서도 같은 명령을 사용한다.

```bash
# 최초 한 번 설정. 키 파일 권한 오류가 날 때도 확인
chmod 600 ~/Downloads/LightsailDefaultKey-ap-northeast-2.pem
ssh -i ~/Downloads/LightsailDefaultKey-ap-northeast-2.pem ubuntu@54.116.111.183
```

접속 후 `ubuntu@...` 프롬프트가 나오면 아래부터는 **서버에서** 실행한다. 처음 접속할 때 호스트 키 확인이 나오면 Lightsail 브라우저 SSH에서 `sudo ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub`로 확인한 지문과 일치하는지 비교한 후 승인한다.

```bash
# 백엔드 최근 100줄
sudo journalctl -u tinydays -n 100 --no-pager

# 실시간 로그: 켜둔 상태에서 앱의 Google 로그인을 다시 시도
sudo journalctl -u tinydays -f
```

실시간 로그 보기는 **Control+C**로 종료한다. 로그 보기만 종료되며 서버는 계속 실행된다. 이후 필요한 명령을 실행한다.

```bash
# 최근 10분 로그
sudo journalctl -u tinydays --since "10 minutes ago" --no-pager

# 서비스 상태
sudo systemctl status tinydays --no-pager

# SSH 연결 종료 후 Mac 터미널로 돌아가기
exit
```

접속이 시간 초과되면 현재 공인 IPv4가 Lightsail 네트워킹의 SSH(TCP 22) 허용 IP(`/32`)와 같은지 확인한다. 인터넷·VPN이 바뀌면 허용 IP도 갱신해야 할 수 있다. 문제 해결을 위해 SSH를 전체 IP에 개방하지 않는다. `Permission denied (publickey)`라면 사용자 `ubuntu`, 키 경로, 인스턴스에 맞는 키인지 확인한다.

OAuth 콜백까지 도달한 로그인 실패는 `Google login failed` 로그에서 `stage`(처리 단계), `reason`(허용된 오류 분류), 세션·앱 로그인 시도 존재 여부를 확인한다. 이메일·토큰·인증 코드·공급자 오류 원문·세션 식별자는 기록하지 않는다. Google 화면에서 차단되어 서버로 돌아오지 않으면 이 로그가 없을 수 있으므로 브라우저·앱의 오류 문구도 함께 확인한다. 로그를 공유할 때 토큰·인증 코드·비밀번호·이메일 등 개인정보는 가린다.

## 1. 백엔드 빌드 — Mac 터미널

Java 21이 필요하다. 아래는 프로젝트 루트가 아닌 `backend`에서 실행한다.

```bash
cd /Users/okerry/Desktop/okerry/project/tiny-days/backend
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
bash ./gradlew --no-daemon bootJar
```

결과물: `backend/build/libs/backend-0.0.1-SNAPSHOT.jar`. 버전을 변경하면 파일명도 달라질 수 있다. `bootJar`는 서버를 실행하거나 데이터를 이관하지 않는다. 백엔드 코드를 변경했다면 변경에 맞는 테스트도 수행한다.

```bash
# backend 디렉터리에서 백엔드 테스트 실행
bash ./gradlew --no-daemon test
```

업로드 전 로컬 해시를 확인한다. 해시는 빌드마다 다시 구한다.

```bash
shasum -a 256 build/libs/backend-0.0.1-SNAPSHOT.jar
```

Windows에서 백엔드를 빌드하는 경우에는 JDK 21을 준비하고 `backend`에서 `.\gradlew.bat bootJar`를 사용한다.

## 2. JAR 업로드 — Mac 터미널

최초 한 번 키 파일 권한을 설정한다.

```bash
chmod 600 ~/Downloads/LightsailDefaultKey-ap-northeast-2.pem
```

새 JAR를 서버의 임시 위치에 업로드한다. 실행 중인 JAR에 직접 덮어쓰지 않는다.

```bash
scp -i ~/Downloads/LightsailDefaultKey-ap-northeast-2.pem \
  /Users/okerry/Desktop/okerry/project/tiny-days/backend/build/libs/backend-0.0.1-SNAPSHOT.jar \
  ubuntu@54.116.111.183:~/backend-next.jar
```

100% 완료 후 서버에 접속한다. Lightsail의 브라우저 SSH를 사용해도 된다.

```bash
ssh -i ~/Downloads/LightsailDefaultKey-ap-northeast-2.pem ubuntu@54.116.111.183
```

## 3. 교체·재기동 — 서버 SSH 터미널

먼저 임시 배치하고 **1절의 로컬 해시와 일치하는지** 확인한다.

```bash
sudo install -o root -g tinydays -m 640 ~/backend-next.jar /opt/tinydays/backend-next.jar
sudo sha256sum /opt/tinydays/backend-next.jar
```

일치하면 아래를 순서대로 실행한다. 잠깐 서비스가 중단된다. 이전 JAR 백업은 매번 최신 직전 버전으로 교체된다.

```bash
sudo systemctl stop tinydays
sudo cp -a /opt/tinydays/backend.jar /opt/tinydays/backend-previous.jar
sudo mv /opt/tinydays/backend-next.jar /opt/tinydays/backend.jar
sudo systemctl start tinydays
sudo journalctl -u tinydays -n 100 -f --no-pager
```

`Started BackendApplication`을 확인하고 Control+C로 로그 보기만 종료한다. 이후 상태와 API를 확인한다.

```bash
sudo systemctl status tinydays --no-pager
curl -i https://tinydays.party/api/client/policies
```

`active (running)`과 HTTP 200이 기대 결과다. 관리자·Google 로그인은 별도로 확인한다. 재시작이 반복되면 `sudo systemctl stop tinydays`로 멈추고 로그에서 원인을 찾는다.

**prod는 시작할 때 Flyway 테이블 생성·변경을 자동 적용한다.** 기존 데이터 복사는 별도이며, DB 변경이 있는 배포는 백업·호환성을 먼저 확인한다. 이전 JAR로 되돌려도 DB 변경은 되돌아가지 않는다.

## 4. 서버의 중요 파일과 관리 명령

| 파일·경로 | 역할 / 수정 후 조치 |
|---|---|
| `/opt/tinydays/backend.jar` | 실행 JAR. `640 root:tinydays`. 교체 후 서비스 시작 |
| `/opt/tinydays/backend-previous.jar` | 직전 JAR 백업. DB까지 복구하는 파일은 아님 |
| `/etc/tinydays/backend.env` | 운영 DB·S3·Google 인증정보, prod 프로필, 내부 바인딩. `600 root:root`. 수정 후 restart |
| `/etc/systemd/system/tinydays.service` | Java 명령·실행 사용자·힙·재시작·보안 설정. 수정 후 verify → daemon-reload → restart |
| `/etc/nginx/sites-available/tinydays.party` | HTTPS와 내부 `127.0.0.1:8080` 전달. 수정 전 백업, 수정 후 nginx -t → reload |
| `/etc/nginx/sites-enabled/tinydays.party` | 위 Nginx 설정의 활성화 심볼릭 링크 |
| `/etc/letsencrypt/live/tinydays.party/` | `fullchain.pem` 인증서, `privkey.pem` 개인 키. 직접 편집·공유하지 않음 |
| `/etc/letsencrypt/renewal/tinydays.party.conf` | Certbot 갱신 설정. 갱신은 Certbot으로 관리 |
| `/var/log/nginx/error.log` | Nginx 오류 로그 |
| systemd journal | Spring 로그. `journalctl -u tinydays`로 조회 |
| 저장소 `backend/src/main/resources/application-prod.properties` | prod 기본값. 소스 변경 시 JAR를 다시 빌드·배포 |

환경변수 수정과 재기동:

```bash
sudo nano /etc/tinydays/backend.env
sudo systemctl restart tinydays
sudo journalctl -u tinydays -n 100 --no-pager
```

Nano 저장: Control+O → Enter, 종료: Control+X. 환경변수 파일을 처음 만들 때 사용한 `install -m 600 /dev/null ...` 명령은 다시 실행하면 파일을 비우므로 수정 시 사용하지 않는다.

서비스 파일 수정 후:

```bash
sudo systemd-analyze verify /etc/systemd/system/tinydays.service
# 검사 성공 후 실행
sudo systemctl daemon-reload
sudo systemctl restart tinydays
```

Nginx 설정 수정 후:

```bash
sudo nginx -t
# 검사 성공 후 실행
sudo systemctl reload nginx
```

그 외 관리 명령:

```bash
sudo systemctl restart tinydays             # 단순 재기동
sudo systemctl stop tinydays                # 앱 중지. Lightsail 과금은 계속됨
sudo systemctl start tinydays               # 앱 시작
sudo systemctl enable tinydays              # 부팅 자동 실행 등록
systemctl is-enabled tinydays               # enabled 확인
sudo journalctl -u tinydays -n 100 --no-pager # 최근 로그
sudo /snap/bin/certbot renew --dry-run       # 인증서 갱신 테스트
systemctl list-timers --all | grep certbot   # 갱신 타이머
```

현재 관리자 계정은 나중에 DB로 이관할 예정이므로 `ADMIN_LOGIN_ID=''`, `ADMIN_PASSWORD=''`를 유지한다. `ADMIN_NAME='admin'`은 표시 이름이다. 이 값만으로 계정이 생성되지는 않는다.

## 5. Electron Windows EXE 생성 — Windows PowerShell

Windows 빌드 PC에 Node.js 22.12 이상과 npm을 준비한다. 경로는 실제 checkout에 맞춘다. 실행 중인 이전 Tiny Days는 트레이 메뉴의 **종료**로 닫고, 빌드 중 소스를 수정하지 않는다.

```powershell
Set-Location 'C:\경로\tiny-days'
# 처음 설치하거나 package-lock.json이 바뀐 경우 실행
npm ci
# 앱 코드 변경에 대한 확인
npm test
# 타입 검사 + Vite 빌드 + Electron 패키징 + NSIS 설치 파일 생성
npm run dist:win
```

`dist:win` 안에 화면 빌드가 포함되므로 직전에 `npm run build`를 별도로 실행할 필요는 없다. 백엔드와 DB는 EXE에 포함되지 않으며, EXE 빌드 중 백엔드를 실행할 필요도 없다.

현재 버전 `0.1.1`의 결과물:

```text
release/Tiny Days Setup 0.1.1.exe   # 사용자에게 전달하는 설치 파일
release/win-unpacked/              # 설치 없이 실행 확인할 수 있는 앱 전체
```

`afterPack`의 `scripts/verify-package.cjs`가 ASAR 내부 무결성을 검사한다. 빌드 성공과 실제 Windows 설치·로그인·저장·재실행 확인은 별개다. 실패 후 남은 예전 EXE를 새 결과물로 오인하지 않는다. 서명·자동 업데이트는 아직 운영 구성이 확정되지 않았다.

### 운영 서버 연결 설정

2026-12-12부터 `electron/runtime-config.cjs`와 `electron/main.cjs`가 실행 형태에 맞는 기본 API를 선택한다. `npm run dist:win`으로 생성한 설치본은 별도 환경변수 없이 운영 서버에 연결한다.

- 패키징한 설치본: `https://tinydays.party/api/client`.
- 로컬 개발 실행: `http://localhost:8080/api/client`.
- `TINY_DAYS_API_BASE_URL`은 **앱 실행 시** 읽는다. 빌드 터미널에 설정해도 EXE의 기본값으로 저장되지 않는다.
- `VITE_API_BASE_URL`은 브라우저용 설정이며 Electron 기본 API 설정과 다르다.
- 주소를 바꿀 때는 runtime-config와 CSP를 함께 확인하고 새 설치본을 만든다. 정책 링크는 선택한 API 서버를 기준으로 열리며 실제 Google 로그인도 확인해야 한다.
- DB 비밀번호·S3 키·Google Client secret은 서버에만 둔다.

운영 연결을 임시로 확인하려면 PowerShell에서 다음처럼 실행할 수 있다. 기존 Tiny Days 프로세스를 완전히 종료한 후 실행하고, 이 설정이 일반 사용자의 PC에 자동 적용되는 것은 아님을 구분한다.

```powershell
$env:TINY_DAYS_API_BASE_URL = 'https://tinydays.party/api/client'
& '.\release\win-unpacked\Tiny Days.exe'
```

## 6. 홈페이지에서 EXE를 배포하는 경우

현재 프로젝트는 설치 파일을 백엔드 정적 리소스에 복사해 JAR에 포함하는 방식이다. 검증·서명을 마친 EXE가 있는 **같은 checkout의 프로젝트 루트**에서 실행한다.

```powershell
node scripts/prepare-website-installer.cjs
```

스크립트가 현재 package.json 버전에 해당하는 EXE를 아래로 복사하고 해시를 검사한다.

```text
backend/src/main/resources/static/website/downloads/Tiny-Days-Setup.exe
```

그 후 **백엔드 JAR를 다시 빌드하고 업로드·재기동**해야 새 설치 파일이 서버에 반영된다. EXE 생성 PC와 JAR 빌드 PC가 다르면 먼저 검증한 EXE를 해당 빌드 checkout으로 옮겨야 한다. EXE는 Git에 포함되지 않는다.

공개 경로: `https://tinydays.party/website/downloads/Tiny-Days-Setup.exe`. 배포 후 외부에서 내려받아 파일 버전과 SHA-256이 일치하는지 확인한다. 이번 산출물과 서버 반영 결과는 [2026-12-12 배포 기록](release-2026-12-12.md)에 남긴다.

Windows 빌드 상세·문제 해결: [Windows EXE 빌드 가이드](../tiny_days_wiki/windows-build.md). 전체 공개 준비: [전체 서비스 공개 가이드](../deployment-steps.md).
