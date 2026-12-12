# 윈도우 exe 빌드와 설치

Tiny Days는 React·Phaser 화면을 Electron으로 실행하는 데스크톱 앱이다. Windows에서는 electron-builder로 NSIS 설치 파일을 만든다. 설정과 명령은 프로젝트 루트의 `package.json`에서 관리한다.

## 준비

- Windows 개발 PC와 Node.js 22.12 이상, npm이 필요하다.
- 처음 의존성을 설치하거나 캐시에 없는 Electron·NSIS 도구를 받으려면 인터넷 연결이 필요하다.
- 아래 명령은 PowerShell에서 실행한다. 빌드 중에는 소스 파일을 수정하거나 다른 빌드를 동시에 실행하지 않는다.
- 이전 `release/win-unpacked`에서 실행한 앱은 트레이 메뉴의 **종료**로 닫는다. 창의 X 버튼은 앱을 트레이로 숨길 수 있다.

## 운영용 설치 파일 만들기

프로젝트 루트로 이동하고, 처음 빌드하거나 의존성이 바뀌었다면 잠금 파일 기준으로 설치한다.

```powershell
Set-Location D:\cyh\tiny-days
npm ci
```

설치 파일을 생성한다. 의존성이 준비되어 있다면 이후에는 이 명령만 실행하면 된다.

```powershell
npm run dist:win
```

명령은 다음 순서로 진행된다.

1. `tsc --noEmit`으로 타입을 검사한다.
2. Vite로 화면과 정적 리소스를 `dist`에 빌드한다.
3. Electron 실행 환경과 앱 파일을 `release/win-unpacked`에 패키징한다.
4. `afterPack`에 등록된 `scripts/verify-package.cjs`로 `app.asar` 내부 파일의 SHA-256과 앱 진입점을 검사한다.
5. 검사를 통과하면 Windows x64용 NSIS 설치 파일을 만든다.

터미널에 오류가 없고 명령이 정상 종료됐는지 확인한다. `Verified … packaged files and app entry point.` 메시지는 내부 파일 검사를 통과했다는 뜻이며, 설치 후 실제 실행 확인도 필요하다.

현재 버전 `0.1.1`의 결과물은 다음과 같다. 버전을 변경하면 설치 파일 이름도 바뀐다.

```text
release/
├─ Tiny Days Setup 0.1.1.exe  # 사용자에게 전달할 설치 파일
├─ win-unpacked/             # 설치 없이 실행·확인할 수 있는 앱 전체
│  ├─ Tiny Days.exe
│  ├─ resources/app.asar
│  └─ 기타 실행 파일·라이브러리
└─ 빌드 메타데이터 등
```

## API 주소와 백엔드 실행

패키징한 Electron 앱의 기본 API는 `https://tinydays.party/api/client`다. `npm run dist:win`으로 Windows x64 설치본을 만들면 운영 서버에 연결한다. `electron/runtime-config.cjs`에서 공개 주소를 관리하고 `electron/main.cjs`가 `app.isPackaged`로 선택한다.

패키징하지 않은 로컬 개발 실행은 `http://localhost:8080/api/client`를 사용한다. 이 경우에만 같은 PC의 Spring 백엔드가 필요하다. 백엔드를 EXE 빌드 과정에서 실행할 필요는 없다. 로컬 DB·저장소·Google 로그인 설정과 JDK 21 준비는 [백엔드 실행 문서](../../backend/README.md)를 따른다. 로컬 실행은 설정을 준비한 별도 PowerShell에서 진행한다.

```powershell
Set-Location D:\cyh\tiny-days\backend
$env:SPRING_PROFILES_ACTIVE = 'local'
.\gradlew.bat bootRun
```

백엔드와 DB는 exe에 포함되지 않는다. 사용자는 Electron 앱을 실행하기 위해 Node.js나 Java를 별도로 설치할 필요가 없지만, 이 로컬 테스트에서는 백엔드를 실행하는 PC에 JDK가 필요하다.

`TINY_DAYS_API_BASE_URL`은 Electron **실행 시** 읽는 환경 변수다. 빌드 터미널에서 이 값을 지정해도 설치 파일의 기본 주소로 저장되지 않는다. 별도 값이 설정돼 있다면 실행 시 기본 로컬 주소보다 우선한다. `VITE_API_BASE_URL`은 브라우저용 설정이므로 Electron API 주소 설정과 구분한다.

운영 주소를 변경하면 runtime-config·CSP와 백엔드·Google 로그인 콜백을 함께 확인하고 다시 패키징한다. 비밀 키와 DB 비밀번호는 백엔드에서 관리한다. 소개 페이지 다운로드에 넣는 방법은 [배포 명령 가이드](../deploy/commands.md)를 따른다.

## 설치와 실행 확인

1. `Tiny Days Setup 0.1.1.exe`를 실행한다.
2. 설치 위치를 선택한다. 빌드 출력과 섞이지 않도록 프로젝트의 `release` 밖에 설치하는 것을 권장한다.
3. 선택한 위치에 `Tiny Days.exe`, `resources`와 실행에 필요한 파일이 설치된다.
4. 바탕화면·시작 메뉴의 바로가기 또는 설치 폴더의 `Tiny Days.exe`로 실행한다.
5. 대시보드 표시, 운영 백엔드 연결, Google 로그인, 농장 열기를 확인한다. 로컬 서버를 대상으로 테스트하려면 실행 시 `TINY_DAYS_API_BASE_URL`로 명시한다.
6. 앱을 완전히 닫을 때는 트레이 메뉴에서 **종료**를 선택한다.

현재 설치 파일은 코드 서명이 설정되어 있지 않다. 공개 배포를 준비할 때 게시자·서명과 업데이트 배포를 별도로 구성한다.

## 용량과 파일 정리

설치 exe는 압축된 배포 파일이고 `win-unpacked`는 압축이 풀린 실행 파일 모음이다. 두 항목이 함께 있으면 디스크 사용량이 합산된다. Electron은 Chromium·Node.js 실행 환경을 포함하므로 앱 자체 코드 외에도 수백 MB의 실행 파일·라이브러리가 들어간다. 실제 크기는 리소스와 버전에 따라 달라진다.

- 일반 사용자에게 직접 전달할 때는 **설치용 exe 하나**면 된다.
- 빌드가 끝난 뒤 `release`의 빌드 산출물 중 설치용 exe만 남겨도 재설치할 수 있다. 나머지 산출물은 다시 빌드하면 생성된다.
- **설치된 앱 폴더**에서는 `Tiny Days.exe`만 남기고 지우면 안 된다. 함께 설치된 리소스와 라이브러리가 실행에 필요하다.
- 앱 제거는 **Windows 설정 → 앱 → 설치된 앱 → Tiny Days → 제거**를 사용한다. 서버의 계정·농장 데이터는 앱 제거와 별개이며, 로컬 사용자 설정도 남을 수 있다.
- 프로젝트 소스와 백엔드는 빌드 산출물과 구분해서 보관한다.

Steam 배포에서는 설치용 exe 대신 실행 파일·리소스를 포함한 `win-unpacked` 전체를 게임 콘텐츠로 업로드하고 실행 파일을 지정한다. Steam 등록·업로드 설정은 별도 작업이다.

## 실행되지 않거나 빌드가 실패할 때

### 패키지 내부 파일 손상

이전에 설치 패키지 내부 파일이 손상되어 앱이 실행 직후 종료된 사례가 있어 자동 무결성 검사를 추가했다. `Packaged file is corrupt` 오류가 나오면 소스 변경과 중복 빌드를 멈추고 다시 빌드한다. 실패한 빌드 뒤 남아 있는 예전 exe를 새 결과물로 오인하지 않도록 정상 종료와 파일 수정 시각을 확인한다.

검사를 수동으로 실행할 수도 있다.

```powershell
node scripts/verify-package.cjs release/win-unpacked/resources/app.asar
```

설치된 버전을 확인하려면 마지막 인수를 해당 설치 폴더의 `resources/app.asar` 절대 경로로 바꾸고, 공백이 있으면 따옴표로 감싼다. 새 설치 파일을 만든 뒤에도 기존 설치본에 손상된 파일이 남아 있다면 Windows 앱 제거 기능으로 제거하고 새 파일로 재설치한다.

### 도구 다운로드 실패

`getaddrinfo ENOTFOUND github.com` 등은 패키징 도구 다운로드 단계의 네트워크 오류다. 네트워크·DNS·프록시와 실행 환경의 네트워크 권한을 확인한 뒤 다시 빌드한다.

### 앱은 열리지만 서버 연결 실패

같은 PC의 백엔드가 8080 포트에서 실행 중인지 확인한다. 실제 로그인에는 구글 OAuth 설정이 필요하다. 패키지 검사 통과는 서버 연결이나 로그인 성공을 보장하지 않는다.

## 관련 명령

| 명령 | 용도 |
|---|---|
| `npm run dev` | Vite와 Electron 개발 실행 |
| `npm run build` | 타입 검사와 화면 빌드. 설치 파일은 만들지 않음 |
| `npm start` | 빌드된 화면으로 소스 체크아웃의 Electron 실행 |
| `npm run pack` | `win-unpacked` 앱 폴더 생성과 무결성 검사 |
| `npm run dist:win` | 앱 폴더와 Windows 설치 exe 생성 |
