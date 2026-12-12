# Google 로그인 실패 진단 로그 배포

2026-12-12, 기존 운영 JAR에 실패 단계·고정 오류 분류·세션/로그인 시도 존재 여부만 기록하는 진단을 추가했다. 실제 로그인 실패 원인은 아직 재시도 결과를 기다리는 상태다. 인증정보, 공급자 오류 원문, 개인정보, 세션·회원 식별자는 기록하지 않는다.

- 운영 서비스: `tinydays`, 프로필: `prod`, 공개 API 확인: HTTP 200.
- Google Client ID·Secret의 존재와 앞뒤 공백 없음, 운영 콜백 주소 일치 확인. Google 콘솔의 값과 실제 일치하는지는 미확인.
- JAR SHA-256: `14c6fb3d78e9e6f55200cea11b76bb799c39af851ac4ea41baa9d45c4f01bf33`.
- 이전 JAR 백업: `/opt/tinydays/backend-before-oauth-diagnostics-20261212.jar`.
- EXE는 기존 0.1.1을 유지하며 다시 설치할 필요가 없다. DB 마이그레이션 없음.
- 검증: 진단 개인정보 비노출 테스트 2개, 가입·탈퇴 통합 테스트 8개 통과. 빌드 및 서버 재기동 성공.
- 15:58:40 KST의 `authorization_request_not_found`, `session_present=false`, `attempt_present=false`는 실제 사용자 실패가 아닌, 쿠키 없이 호출한 진단용 콜백 결과다. 실제 로그인 원인의 근거로 사용하지 않는다.

사용자 재시도 후 `sudo journalctl -u tinydays --since "5 minutes ago" --no-pager`로 `Google login failed`를 확인한다. Google 화면에서 요청이 차단되어 콜백에 도달하지 않으면 로그가 없을 수 있으므로 오류 화면을 함께 확인한다.
