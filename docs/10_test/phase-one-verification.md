# Phase 1 핵심 페이지 검증

[테스트 개요](README.md)에 속하며 [구현 결과](../00_project/phase-one-status.md)에 연결한다.
후보는 2026-11-26 KST의 미커밋 작업 트리다.
제품·테스트 입력 SHA-256은 `9807c88f0de26bb52e67574e94986f9511579259ce1509da714737910593a7ce`다.
계산 범위는 src·frontend·tests·scripts·.github/workflows·gradle 아래 파일과
build.gradle·settings.gradle·package.json·package-lock.json·gradlew·gradlew.bat다.
상대 경로·NUL·파일 바이트·NUL을 경로 순으로 연결한다.
문서와 실행 데이터는 입력 해시에 포함하지 않는다.

## 자동 검증과 범위

관리형 Linux, JDK 25.0.5.1, Node.js 24, H2 및 격리 MariaDB 11.4 계열에서 확인했다.
구현과 지정된 정적·통합·브라우저 확인을 완료했다. 고객 수용·CLOSED·운영 배포 판정은 아니다.

| 서버 테스트 | 실행 | 실패 | 건너뜀 |
|---|---|---|---|
| DatabaseMigrationTest | 5 | 0 | 0 |
| GmailProfileTest | 1 | 0 | 0 |
| GmailTransportTest | 6 | 0 | 0 |
| LoginRateLimitFilterTest | 1 | 0 | 0 |
| PageDomainTest | 11 | 0 | 0 |
| PageDomainMariaDbTest | 11 | 0 | 0 |
| ProductionSettingsTest | 2 | 0 | 0 |
| VaultEnvelopeTest | 3 | 0 | 0 |
| WorkspaceSecurityTest | 11 | 0 | 0 |
| 합계 | 51 | 0 | 0 |

원본은 build/test-results/test 및 build/reports/tests/test에 있다.
MariaDB는 [격리 스크립트](../../scripts/test-mariadb.sh)의 고정 digest로 만들고 자체 자원만 정리한다.
MariaDB 환경 변수가 없는 일반 Gradle 실행은 해당 DB의 13개를 건너뛴다.

실행 명령은 npm run check, npm run test:crypto, npm run build:editor,
./gradlew test bootJar --no-daemon --max-workers=2, bash scripts/test-mariadb.sh,
npm run test:browser, npm run test:browser:pages와 문서 checker다.
Node 암호 테스트 7개도 실패·건너뜀 없이 통과했다.
Java PATH 보정 후 bash -n scripts/cloud-env.sh 및 java -version으로 JDK 25 활성화를 확인했다.

H2·MariaDB 통합에서는 다음을 확인했다.

- 신규/기존 Flyway V3, 반복 이행, 페이지 ID·본문·서버 이력·휴지통·연결 객체·암호문 보존.
- 잘못된 legacy 트리의 전체 롤백과 protocol/payload 보존, 역순으로 저장된 80단계 트리의 이행·이동.
- 다른 페이지의 동시 저장 성공, 같은 페이지 동시 저장의 한 번 성공/한 번 409 및 이력 원자성.
- 사용자 격리·순환/다른 스페이스 부모 거부·메타데이터의 타 회원 참조 차단·구형 전체 PUT 차단.
- 하위 문서 이동·복제·새 버전 복원, 스페이스 원자적 순서 변경과 오래된 revision 거부.
- 휴지통의 연결 객체 보존·선행 스페이스 복원·부모 부재 시 루트 복원·반복 복원의 중복 방지.
- 검색의 소유자·종류·태그·스페이스·수정일·와일드카드 문자 처리와 휴지통/보관함 제외.
- 동일 생성 ID 재시도, metadata CAS, 악성 문서 노드·javascript 링크·큰 제목·HTML 식별자 거부.

정상 HTTP 경로에서도 로그인·CSRF·타 회원 페이지/이력 접근·페이지 revision과 구형 PUT을 확인했다.
GmailProfileTest는 전송하지 않으며 GmailTransportTest는 로컬 TLS fixture만 사용한다.

## 브라우저 검증

[Phase 1 흐름](../../tests/phase-one.browser.mjs)과
[Phase 0 회귀](../../tests/phase-zero.browser.mjs)를 각각 자체 임시 앱·H2·파일 메일함으로 실행했다.
두 흐름 모두 통과했고 pageerror는 0이다. 실제 계정·외부 SMTP는 사용하지 않는다.

Phase 1은 1365×1000과 390×844 Chromium에서 다음을 확인했다.

- 첫 페이지 온보딩·상위/하위 작성, 태그·즐겨찾기·슬래시 검색/키보드 선택.
- Chromium CDP 조합 입력, HTML 표 붙여넣기, 700행 한국어 문서 저장·새로고침 복원.
- 서버 버전 비교·새 버전 복원, 이름/부모/스페이스 변경 후 안정적 내부 링크 이동.
- 스페이스 생성·이름/색상 변경·위로 정렬·하위 트리 이동·복제·휴지통·스페이스 전체 복원.
- 스페이스/유형 필터 검색과 원본 이동, 제목·검색 결과의 HTML 비실행.
- 두 탭의 다른 페이지 저장 성공, 같은 페이지 충돌의 로컬 초안 보존·최신 내용 불러오기.
- 키보드 트리 너비 조절의 새로고침 복원과 모바일 트리 열기/문서 선택.
- Markdown 전체 지원 블록의 가져오기·저장·복원·MD 내보내기, TXT의 서식/HTML 비실행.
- 전송을 강제 중단한 저장 실패의 로컬 제목 보존과 자동 재시도 후 실제 저장 성공.

Phase 0 회귀는 가입·인증·로그인·표 저장과 보관함 암호화·복구·재발급·잠금,
비밀번호 재설정·세션 무효화·전체 기기 로그아웃을 확인했다.
브라우저 스크립트는 임시 서버와 파일을 정리한다. /tmp/dimpage-phase1-desktop.png는
대표 문서 화면 캡처이며 영구 증거는 실행 스크립트와 이 입력 식별값이다.

## 개발 환경 확인

닫힌 기존 H2를 data/backups/pre-phase-one-closed-1795671008에 복사한 뒤
JDK 25·dev·file 메일 모드로 앱을 시작했다. V2에서 V3 DDL 적용과 포트 3000 시작을 확인했다.
홈 200·미인증 workspace API 401, 서비스 app.js와 현재 원본의 바이트 일치를 확인했다.
실제 개발 계정의 페이지 backfill은 해당 계정의 첫 정상 접근에서 수행한다.
현재 H2 2.4.240에 대한 Flyway의 upstream 검증 범위 경고는 [Phase 0 기록](phase-zero-verification.md)에 유지한다.

## 한계와 별도 확인

Chromium CDP 조합은 실제 OS 한글 입력기·다른 브라우저 수용을 대신하지 않는다.
표·긴 문서는 해당 fixture 크기·버전의 검증이며 전체 접근성 감사나 부하 목표의 PASS가 아니다.
요청의 15초 기한은 구현했고 실패 보존/재시도는 전송 강제 중단으로 확인했다.
스냅샷·이력·검색 후보를 메모리로 읽으므로 대규모 사용자 성능과 이력 보존/페이지네이션은 별도 개선 대상이다.
실제 Gmail·원격 GitHub job·운영 배포·고객 수용·운영 백업 복구 훈련은 포함하지 않는다.
