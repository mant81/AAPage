# 보관함·포스트잇 검증

[테스트 개요](README.md)에 속하며 [Phase 2 결과](../00_project/phase-two-status.md)에 연결한다.
기준은 2026-11-26 KST의 미커밋 DIMPage 후보다.
제품·테스트 입력 SHA-256은 `e44deefa826f31401eb44088baadddf28523a1bc1249a4bcfc00a532ed8bf672`다.
계산 범위는 src·frontend·tests·scripts·.github/workflows·gradle 아래 파일과
build.gradle·settings.gradle·package.json·package-lock.json·gradlew·gradlew.bat다.
상대 경로·NUL·파일 바이트·NUL을 경로 순으로 연결한다.

## 완료 여부와 범위

[보관함·포스트잇 기능 계약](../01_feature/private-workspace.md)의 로컬 개발·지정 검증은 **완료**다.
STATIC_VERIFIED·INTEGRATION_VERIFIED·BROWSER_VERIFIED의 아래 범위만 판정한다.
전체 Phase 2·통합 내보내기·운영 보안 수용·실제 Gmail·원격 CI·배포·고객 수용은 포함하지 않는다.

## 서버와 암호 검증

관리형 Linux·JDK 25·Node.js 24·H2 및 격리 MariaDB 11.4 계열에서 실행했다.
`source scripts/cloud-env.sh` 후 `bash scripts/test-mariadb.sh`로 서버 91개를 실행했고
실패·오류·건너뜀은 모두 0이다. PageDomainTest와 MariaDB 상속 실행은 각 12개다.
그 밖의 테스트 분류는 [이전 검증](calendar-reminder-verification.md#서버db-검증)과 같다.

새 참조 검증은 중복 UUID 제거, 최대 개수/형식/이름 객체 거부, 타 회원 404,
revision 충돌, 실패 시 이력 불변, 버전·복사·휴지통 복원 시 ID 보존을 확인했다.
DDL은 V4를 유지한다. 기존 페이지는 vaultRefs 누락을 빈 배열로 취급한다.

`npm run test:crypto`는 9개 통과, 실패·건너뜀 0이다.
기존 변조·복구·nonce·v1 이행·재발급 7개에 더해 마스터 변경의 새 salt·이전 마스터 거부,
복구 래핑/본문 불변·잘못된 현재 키·변조 거부와 난수 생성 길이/문자 집합을 확인했다.

## 브라우저 검증

`npm run test:browser:private`는 임시 H2·임시 file 메일·임의 포트·실제 Chromium을 사용한다.
인증 fixture를 만들고 종료 시 자체 프로세스·디렉터리를 정리한다. 실제 회원 데이터·SMTP는 사용하지 않는다.

- 포스트잇 체크 완료→연결 업무 완료→주 편집기 체크의 동기화.
- 포스트잇 실제 텍스트 입력 후 표·코드·굵게·링크·체크 항목의 JSON 보존.
- 실제 드래그/크기 조절·색상 저장·새로고침 복원·복원 끄기·닫기·모바일 경계.
- 보관함 SSH/API 범주·사용자 필드·생성·수정·마스터 변경·이전 마스터 거부.
- 서버 snapshot에 필드 이름/비밀 평문 제외·검색 제외·페이지에는 UUID만 저장.
- 사용자 필드 이름의 HTML을 문자로 표시하고 DOM/스크립트 실행 차단.
- 표시 기본 마스킹·명시적 표시·잠금 후 비밀 입력/참조 이름 삭제.
- 권한을 허용한 Chromium 클립보드의 30초 삭제와 이후 다른 값 보존.
- 지연시킨 암호화 도중 잠금 후 기존 서버 캡슐 불변·모달 비밀 제거.
- 항목 삭제 후 끊어진 참조 표시·연결 해제·로그아웃 시 포스트잇 제거.

인증·핵심 페이지·업무 브라우저 회귀도 각각 `npm run test:browser`,
`npm run test:browser:pages`, `npm run test:browser:tasks`로 통과했다.
`npm run test:browser:calendar`의 실제 앱 재시작 후 예약 알림 전달도 통과했다.
브라우저 검증은 5개 흐름 모두 통과했다. 빌드 파일 교체와 겹친 페이지/일정 실행은
무효로 처리하고 새 JAR 재실행의 통과 결과로 교체했다.
2026-11-30 KST 재개 시 보존된 로그·서버 XML 결과·동일 소스 식별값을 대조했다.

## 정적·개발 환경 확인

`npm run check`, `npm run build:editor`, `./gradlew bootJar --no-daemon --max-workers=2`를 통과했다.
CI 정의에 private 브라우저 명령을 추가했으며 원격 CI 실행을 의미하지 않는다.
개발 앱은 dev/file 메일·포트 3000에서 root 200, 5개 정적 파일의 소스 바이트 일치,
미인증 workspace/pages/events API 401을 확인했다. H2 버전에 대한 Flyway upstream 경고는 유지한다.
닫힌 DB 백업·재개 위치는 [현재 작업](../00_project/current-work.md)이 소유한다.

## 한계

클립보드 검증은 권한을 허용한 Chromium 한정이며 OS 기록 삭제·권한 거부 환경의 자동 삭제를 보장하지 않는다.
JS 문자열·브라우저 내부 메모리의 완전 삭제, 모든 브라우저·OS 한글 입력기·전체 접근성·장기 nonce 사용량,
다중 장치 키 운영·외부 보안 점검·운영 복구는 별도 출시 검증 대상이다.
참조 ID의 실체는 서버가 판독할 수 없고 잠금 해제한 본인 payload에서만 해석한다.
통합 내보내기·복구 동의·재인증·미리보기는 다음 개발 범위다.
