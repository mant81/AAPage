# 일정·예약 알림 검증

[테스트 개요](README.md)에 속하며 [Phase 2 결과](../00_project/phase-two-status.md)에 연결한다.
기준은 2026-11-26 KST의 미커밋 DIMPage 후보다.
제품·테스트 입력 SHA-256은 `b8710fb738e55522d9abd4899ac4db3b0a768c191ca176e61200f101cec4e276`다.
계산 범위는 src·frontend·tests·scripts·.github/workflows·gradle 아래 파일과
build.gradle·settings.gradle·package.json·package-lock.json·gradlew·gradlew.bat다.
상대 경로·NUL·파일 바이트·NUL을 경로 순으로 연결한다.

## 완료 여부

일정·반복·시간대·예약 작업자·앱 내 알림의 지정된 로컬 구현/검증은 **완료**다.
STATIC_VERIFIED·INTEGRATION_VERIFIED·BROWSER_VERIFIED의 아래 범위를 확인했다.
실제 Gmail·브라우저 푸시·운영 배포·원격 CI·고객 수용·전체 Phase 2 완료는 포함하지 않는다.

## 서버·DB 검증

관리형 Linux·JDK 25·Node.js 24·H2 및 격리 MariaDB 11.4 계열에서 수행했다.

| 서버 테스트 | 실행 | 실패 | 건너뜀 |
|---|---|---|---|
| DatabaseMigrationTest | 5 | 0 | 0 |
| CalendarDomainTest | 12 | 0 | 0 |
| CalendarDomainMariaDbTest | 12 | 0 | 0 |
| PageDomainTest | 11 | 0 | 0 |
| PageDomainMariaDbTest | 11 | 0 | 0 |
| TaskDomainTest | 7 | 0 | 0 |
| TaskDomainMariaDbTest | 7 | 0 | 0 |
| WorkspaceSecurityTest | 11 | 0 | 0 |
| GmailProfileTest | 1 | 0 | 0 |
| GmailTransportTest | 6 | 0 | 0 |
| LoginRateLimitFilterTest | 1 | 0 | 0 |
| ProductionSettingsTest | 2 | 0 | 0 |
| VaultEnvelopeTest | 3 | 0 | 0 |
| 합계 | 89 | 0 | 0 |

원본은 build/test-results/test 및 build/reports/tests/test에 있다.
MariaDB는 고정 digest의 자체 컨테이너·DB를 생성/정리하는 scripts/test-mariadb.sh로 실행한다.
DB 환경 변수가 없는 일반 Gradle 실행은 MariaDB 전용 32개를 건너뛰므로 결과를 구분한다.
Node 암호 테스트 7개도 실패·건너뜀 없이 통과했다.

[CalendarDomainTest](../../src/test/java/com/dimpage/CalendarDomainTest.java)와
[동일 MariaDB 사례](../../src/test/java/com/dimpage/CalendarDomainMariaDbTest.java)에서 확인했다.

- 신규/기존 Flyway V4·반복 실행·기존 일정/알림 ID·시각·읽음 보존 및 잘못된 원본/중복 ID의 전체 롤백.
- DST 결손 직접 입력 거부, 반복의 결손 이동·중복 시각 첫 오프셋, 종일 23시간 날짜와 다른 표시 시간대.
- 월말 31일 조정·일/주 간격·포함 종료일·횟수·종료 조건 충돌, 조회 범위 제한.
- 단일 발생의 다른 범위로 이동·삭제, 전체 제목 변경의 예외 유지·반복 변경의 초기화.
- 발생의 연결 페이지 삭제 시 숨김/예약 취소와 복원, 소유권·개별 revision·직접 생성 재시도.
- 동시 전달의 알림 한 건, 알림 INSERT 직후 실패의 DB 롤백, 재시도/백오프의 계획 보충 후 유지.
- 실패 5회·명시적 재시도·7일 초과 미발송 만료, 읽음·프라이버시 재적용.
- 스누즈 멱등 키·계획 보충 후 예약 유지·실제 전달·삭제 시 취소, 타 회원 스누즈/재시도/읽음 거부.
- 업무 완료·재개·문서 휴지통/복원의 실제 예약 취소/재활성화.

정상 HTTP에서도 일정 생성·캘린더/알림 조회, 타 회원 일정 조회와 DELETE CSRF 차단,
새 calendar.js 정적 자산의 미인증 로딩을 확인했다.
Gmail 테스트는 설정 연결 및 로컬 TLS fixture이며 실제 계정 송수신이 아니다.

## 실제 브라우저 검증

[일정·알림 흐름](../../tests/calendar-reminders.browser.mjs)은 임시 앱·H2 파일·개발 메일을 사용한다.
1365×1000 및 390×844 Chromium에서 다음을 확인했다.

- 실제 UI의 반복 일정 생성·이 발생 수정/삭제, 월/주/일 전환, 업무 마감 표시, IANA 표시 시간대.
- 종일 여러 날 일정과 종료 제외 날짜, 다른 시간대에서도 종일 날짜 유지.
- 두 창의 같은 반복 수정 충돌에서 실패 폼의 제목 보존.
- 실제 미래 예약을 만든 뒤 앱 프로세스를 종료·동일 H2 파일로 재시작하고 재로그인.
- 재시작 후 같은 예약 ID 유지와 실제 서버 스케줄러의 앱 내 전달, 제목 일반화·읽음·원본 이동.
- 다시 알림 예약·예약 상태 조회·일정 삭제 시 스누즈 취소.
- 모바일 월/주의 카드 내부 가로 탐색과 문서 가로 넘침 없음, 일 뷰·DST 오류 입력 보존.

알림 전달용 우회 API 없이 실제 시간과 서버 작업자로 확인했다.
fixture에서만 주기를 1초로 줄였으며 기본 앱 주기는 15초다.
[인증·보관함](../../tests/phase-zero.browser.mjs), [핵심 페이지](../../tests/phase-one.browser.mjs),
[업무 연결](../../tests/task-linking.browser.mjs)의 기존 흐름도 통과했다.
네 흐름의 pageerror는 0이다. 스크립트는 자체 프로세스·DB·메일을 정리한다.
대표 캡처는 /tmp/dimpage-calendar.png이며 영구 재현 근거는 버전 관리한 스크립트와 입력 식별값이다.

## 실행과 개발 환경

명령은 npm run check, npm run test:crypto, ./gradlew test bootJar --no-daemon --max-workers=2,
bash scripts/test-mariadb.sh, npm run test:browser, npm run test:browser:pages,
npm run test:browser:tasks, npm run test:browser:calendar 및 문서 checker다.
편집기 번들은 기존 원본과 의존성이 바뀌지 않았으며 새 UI는 static/calendar.js로 배치한다.

닫힌 개발 H2 백업은 data/backups/pre-calendar-closed-1795680209다.
개발 DB의 V3→V4 DDL 적용, JDK 25·dev·file 메일·포트 3000 시작을 확인했다.
실제 개발 계정의 일정/알림 원본 전환은 해당 계정의 첫 정상 일정 API 접근에 수행한다.
홈 200·미인증 캘린더 API 401과 서비스 정적 JS 원본 일치를 확인한다.
H2 2.4.240에 대한 Flyway upstream 검증 범위 경고는 기존 Phase 0 기록과 함께 유지한다.

## 한계

일정/업무 정의는 JSON 저장을 유지하며 예약 계획 보충은 활성 workspace를 순회한다.
대용량 사용자/발생/이력의 부하·보존 기간·운영 관측·다중 프로세스 장애 주입·운영 복구 훈련은 별도 검증 대상이다.
동시 작업자는 두 DB 트랜잭션으로, 실제 재시작은 격리 H2 앱 프로세스로 확인했다.
운영 MariaDB 재시작·전체 접근성·다른 브라우저·실제 OS 한글 입력기는 포함하지 않는다.
브라우저 푸시와 SMTP 발송은 이 앱 내 전달 경로가 아니며 Gmail 실제 테스트는 계정 등록 시점까지 이연한다.
