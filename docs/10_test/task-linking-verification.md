# 업무 연결 검증

[테스트 개요](README.md)에 속하며 [Phase 2 결과](../00_project/phase-two-status.md)에 연결한다.
기준은 2026-11-26 KST 미커밋 후보다.
제품·테스트 입력 SHA-256은 `912dc4aed692d0011402f9b0f1a8f2729c1389d1c976c37584bc7342dcd3c74a`다.
계산 범위는 src·frontend·tests·scripts·.github/workflows·gradle 아래 파일과
build.gradle·settings.gradle·package.json·package-lock.json·gradlew·gradlew.bat다.
상대 경로·NUL·파일 바이트·NUL을 경로 순으로 연결한다.

## 서버·정적 검증

완료 여부: **완료**. JDK 25, Node.js 24, H2·격리 MariaDB 11.4에서 지정 범위를 확인했다.
[TaskDomainTest](../../src/test/java/com/dimpage/TaskDomainTest.java) 7개와
[MariaDB 동일 사례](../../src/test/java/com/dimpage/TaskDomainMariaDbTest.java) 7개를 포함해
서버 전체 65개가 실패·오류·건너뜀 없이 통과했다.
MariaDB 변수 없는 일반 Gradle 실행에서는 DB 전용 20개를 건너뛰므로 해당 결과와 구분한다.
전체 개별 결과는 build/test-results/test 및 build/reports/tests/test에 생성한다.

확인한 범위는 기존 업무 전환의 ID·내용·알 수 없는 완료 시각 보존,
잘못된 중복 기존 ID의 원본 보존/전환 거부, 전환 후 전체 배열 교체 차단,
동시 중복 등록 멱등성·사용자 격리·개별 revision·필드 검증,
문서 제목/체크와 업무 상태의 동기화·완료 시각·재개,
원본 삭제 시 독립 업무 유지·업무 삭제 시 원본 유지,
문서 복제·휴지통 복원·버전 복원과 오래된 업무 revision 거부다.
완료·삭제의 미확인 task-reminder 취소와 읽은 기록/일반 활동 유지도 확인했다.
4개 이상의 백틱으로 둘러싼 코드 블록의 체크 예시를 보존하며 실제 항목만 바꾸는 사례를 확인했다.

정상 HTTP 경로에서는 업무 생성·수정, 타 회원 업무 조회 차단, DELETE의 CSRF 차단을 확인했다.
Node 암호 회귀 7개, JavaScript 문법·편집기 번들·문서 링크 검사도 통과했다.

명령은 npm run check, npm run build:editor, npm run test:crypto,
./gradlew test bootJar --no-daemon --max-workers=2, bash scripts/test-mariadb.sh,
세 브라우저 명령과 node harness/tools/check-docs.mjs AGENTS.md README.md docs다.

## 브라우저 검증

[업무 흐름](../../tests/task-linking.browser.mjs)은 임시 H2·앱·파일 메일·실제 Chromium을 사용한다.
1365×1000 및 390×844에서 다음을 확인했다.

- 실제 체크리스트 작성→업무 등록·동일 항목 재등록의 동일 ID 반환.
- 문서 체크→업무 완료, 업무 재개/완료→원본 체크 상태 반영과 새로고침 보존.
- 설명·우선순위·마감·세부 체크리스트, 원본 제목 변경의 업무 화면 반영.
- 업무 삭제 후 원본 보존·재등록, 원본 항목 제거 후 독립 업무 수정·직접 업무 생성.
- 마감 없는 업무의 수정에서 빈 마감 보존, 모바일 모달 편집.
- 두 창의 같은 업무 수정 충돌에서 실패한 폼 입력 보존과 서버의 먼저 저장한 내용 유지.

[인증·보관함 회귀](../../tests/phase-zero.browser.mjs)와
[핵심 페이지 회귀](../../tests/phase-one.browser.mjs)도 통과했다.
세 흐름의 pageerror는 0이며 실제 SMTP 계정·메일을 사용하지 않았다.
임시 서버·DB·메일은 스크립트가 정리한다. 대표 캡처는 /tmp/dimpage-tasks.png다.

## 개발 환경과 한계

개발 H2의 닫힌 파일 백업은 data/backups/pre-task-linking-closed-1795677549다.
새 Flyway DDL은 필요하지 않으며 taskProtocol 전환은 인증된 업무 API의 첫 접근에 수행한다.
개발 서버는 JDK 25·dev·file 메일·포트 3000을 사용한다.

업무는 JSON 저장을 유지하므로 관계형 FK·대용량 성능과 데이터 보존 운영은 후속 개선 대상이다.
문서 본문과 블록 JSON은 기존 페이지 계약을 사용하며 앱이 생성하는 Markdown/JSON 조합에서 동기화한다.
실제 예약 알림 작업자·발송/취소 연계·SMTP·원격 CI·운영 배포·고객 수용은 **미완료**다.
실제 OS 입력기·다른 브라우저·전체 접근성/침투·운영 복구는 이 로컬 검증에 포함하지 않는다.
