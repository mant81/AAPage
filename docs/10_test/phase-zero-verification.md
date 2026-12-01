# Phase 0 검증 결과

[테스트 개요](README.md)에 속하며 [Phase 0 결과](../00_project/phase-zero-status.md)에 연결한다.
후보는 2026-11-26 KST의 미커밋 작업 트리다.
제품·테스트 입력 SHA-256은 `592c2812c05545cfdd249992a0c226df42feacbff988674bada87b937dde4496`다.
계산 범위는 src, frontend, tests, scripts, .github/workflows, gradle 아래 파일 및
build.gradle·settings.gradle·package.json·package-lock.json·gradlew·gradlew.bat다.
상대 경로·NUL·파일 바이트·NUL을 경로 순으로 연결했다.

## 자동 검증

관리형 Linux, JDK 25, Node.js 24, 별도 메모리 H2 및 격리 MariaDB 11.4 계열에서 수행했다.
원본 JUnit 결과는 build/test-results/test와 build/reports/tests/test에 있다.
MariaDB 이미지는 [CI workflow](../../.github/workflows/verify.yml)의 고정 digest를 사용했다.

| 서버 테스트 | 실행 | 실패 | 건너뜀 |
|---|---|---|---|
| DatabaseMigrationTest | 5 | 0 | 0 |
| GmailProfileTest | 1 | 0 | 0 |
| GmailTransportTest | 6 | 0 | 0 |
| LoginRateLimitFilterTest | 1 | 0 | 0 |
| ProductionSettingsTest | 2 | 0 | 0 |
| VaultEnvelopeTest | 3 | 0 | 0 |
| WorkspaceSecurityTest | 11 | 0 | 0 |
| 합계 | 29 | 0 | 0 |

실행은 npm ci, npm run check, npm run test:crypto, npm run build:editor,
bash scripts/test-mariadb.sh, Gradle bootJar, npm run test:browser 순서다.
격리 스크립트는 서버 테스트를 실행하고 자체 컨테이너·DB를 정리한다.
Node 암호 테스트 7개도 실패·건너뜀 없이 통과했다.
MariaDB 환경 변수가 없는 일반 Gradle 실행에서는 해당 DB 테스트 2개를 건너뛰므로 결과를 구분해야 한다.

## 브라우저 검증

[재현 스크립트](../../tests/phase-zero.browser.mjs)는 자체 임시 앱·DB·메일함을 만들고 Chromium으로 검증했다.
외부 SMTP 계정·실제 사용자 데이터를 사용하지 않는다.

- 가입 확인 입력·개발 메일 생성·이메일 인증·로그인·기본 스페이스를 확인했다.
- 한국어 문서·표 저장과 새로고침 복원, 실제 저장 완료 표시를 확인했다.
- v2 보관함 생성·저장 payload의 평문 제외·복구·복구키 재발급을 확인했다.
- 가상 시간으로 5분 유휴 잠금과 KDF 완료 지연 중 숨김 이벤트의 잠금 우선 처리를 확인했다.
- 로그인 비밀번호 재설정 후 다른 기기 세션 차단과 보관함 암호문 보존·해제를 확인했다.
- 저장 중 전체 기기 로그아웃의 저장 대기·세션 종료, pageerror 0을 확인했다.

검증 뷰포트는 1365×1000이다. 전 브라우저·모바일·실제 OS 숨김·장시간 사용·전체 IME 수용 검증은 후속 범위다.

## TLS·보안·데이터 보존

로컬 SMTP fixture는 테스트에서 생성한 localhost 인증서만 신뢰하는 별도 클라이언트 신뢰 앵커를 사용한다.
STARTTLS·UTF-8·수신자·인증 성공, 인증 거부·STARTTLS 미지원·호스트 불일치 실패를 확인했다.
앱의 실제 Gmail 인증서 신뢰와 TLS 검증을 우회하지 않았다.
Gmail 프로필의 Spring 연결과 From 기본값도 전송 없이 확인했다.

H2·MariaDB에서 신규/기존 스키마·반복 실행·한글 본문·revision·v1 암호문 보존과
알 수 없는 스키마 거부를 확인했다.
키 래핑·복구·변조·독립 IV·KDF 비용 제한·v1 이행·복구키 교체는 Node 테스트 범위다.
서버는 암호문 외 필드·잘못된 버전·길이·KDF를 거부한다.

## 현재 개발 DB 시작 확인

닫힌 개발 H2 파일을 data/backups/pre-flyway-closed-1795656767에 백업한 뒤
기존 스키마를 버전 0으로 인식하고 V1·V2 이행 및 실제 앱 시작을 확인했다.
기본 dev·file 메일 모드, 미인증 워크스페이스 요청 401을 확인했다.
초기에 만든 unverified-open-db-copy 접두사의 사본은 열려 있던 DB의 미검증 복사본이므로 복구 기준으로 사용하지 않는다.
라이브 프로세스가 DB를 점유한 경우 해당 개발 앱을 종료한 뒤 닫힌 파일로 백업해야 한다.

현재 BOM의 H2 2.4.240에 대해 Flyway는 upstream 확인 범위가 H2 2.3.232까지라는 경고를 출력한다.
이 후보에서는 새/기존 H2·실제 개발 파일의 이행과 반복 실행을 확인했으며,
운영 DB의 호환성과 복구 수용은 지정한 실제 DB 후보에서 추가 검증한다.

## 이연·미실행

실제 Gmail 계정 추가·SMTP 인증·수신은 추후 확인으로 이연했다.
현재 프록시의 smtp.gmail.com:587 CONNECT에서 403을 관찰했으며 도메인 허용 초안을 저장했다.
실제 계정·네트워크가 준비된 시점에 확인한다.
GitHub 원격 CI job·운영 배포·외부 보안 점검·고객 수용은 이번 검증에 포함하지 않는다.
