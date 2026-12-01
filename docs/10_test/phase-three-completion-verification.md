# Phase 3 통합 후보 검증

[테스트 개요](README.md)에 속한다. 기준일은 2026-12-01 KST다.
**지정 로컬 구현·검증은 완료, Phase 3 공개 출시 전체는 미완료**다.
실제 운영 서비스나 고객 수용을 합성 fixture로 대체하지 않는다.

## 후보와 재현

아래 제품 검증은 HEAD가 없는 단일 미커밋 작업 트리에서 수행했다. 기존 작업을 보존했고 이후 Git 전달 시 코드 식별값이 일치하는지 확인한다.
실제 개발 데이터는 V12를 유지하고 테스트는 새 H2·loopback MariaDB/임시 키·별도 Docker 볼륨만 사용했다.

| 대상 | SHA-256 |
|---|---|
| 소스·fixture·빌드 입력 207개 | `7d708bcf24fa79d591fd86a32f360f496af054b464c20e9dde5af4aadea1b195` |
| build/libs/DIMPage-0.1.0.jar | `a5718339a6db83456e171205b120fa779b5b90be818a0a8f14934b7e5b275e36` |
| .dockerignore | `75c1310d7cb752a00c5241f035cd9cdcf08a4298c567cb8bdbcf601c09b1968b` |
| docs/06_iac/Dockerfile | `3117c43c3027400e5531d1322755024c34b604e78633a9ef747b8f13f986e04e` |
| docs/06_iac/compose.yml | `16678e49b34584c0f9708072722a8ffa389143203f212ce98bcf5d4926dd3e6e` |

소스 식별은 src/frontend/tests/scripts/.github/workflows/gradle의 모든 파일과
build.gradle/settings.gradle/package.json/package-lock.json/gradlew/gradlew.bat를 경로순으로 정렬하고
각 `상대 경로 UTF-8 + NUL + 파일 바이트 + NUL`을 연결해 계산했다. docs/data/build는 이 값에서 제외한다.
JAR의 BOOT-INF/classes와 실제 main classes/resources 136개 바이트가 일치했다.
관리형 Linux·JDK 25·Node 24·Gradle 9.8·Chromium/Playwright와 고정 digest MariaDB를 사용했다.
무거운 검사는 순차 실행한다. [진입 지침](../../AGENTS.md)의 명령과 각 tests runner가 입력/기준을 소유한다.
로그와 JUnit XML/자동 접근성 상세는 로컬 `build/release-evidence`에 보존한다. Git 제외 산출물이므로 새 환경에서는 재실행한다.

## 서버·암호·공개 고지

| 실제 명령/범위 | 결과 | 수준·한계 |
|---|---|---|
| npm run build:editor / check | 완료 | 편집기 번들·프런트 76개 런타임 LICENSE/NOTICE 생성·문법 검사 |
| npm run test:crypto | 완료, 17건·실패/건너뜀 0 | 보관함·백업·첨부·푸시 암호 계약 |
| bash scripts/test-mariadb.sh bootJar | 완료, 233건·실패/오류/건너뜀 0, 46 suite | INTEGRATION_VERIFIED, H2와 격리 MariaDB의 실제 JDBC·이행·복구·HTTP·키 회전 |
| npm run test:browser:legal | 완료 | BROWSER_VERIFIED, 1365/390px 약관/개인정보·연락처·제목·넘침·자동 axe, 익명 라이선스 고지 200 |

HttpBoundaryTest와 HttpBoundaryMariaDbTest는 각각 실제 랜덤 포트에서 비공개 method/route 85개의 익명 401,
변경 method/route 57개의 CSRF 누락 403, 타 회원 자원 34개 404, 목록 11개의 타 회원 비밀/능력 토큰 제외,
일반 회원 관리자 5개 403을 확인했다. 소유자 위조 무시와 실제 owner 접근도 함께 검사했다.
이는 payload별 자동 회귀이며 독립 외부 침투 점검을 뜻하지 않는다.
가입은 약관/개인정보 개별 필수 동의·버전 일치와 감사 기록을 한 트랜잭션으로 처리한다.
운영 주체 최석순·대한민국·mant@nate.com은 [정책](../09_security/privacy-policy.md)에 반영했다.
공개 개시 전 실제 위탁/국외 이전·처리 환경 및 법적 검토는 남아 있다.
[라이선스 검토 목록](../09_security/dependency-licenses.md)은 서버 JAR 75개와 프런트 고지의 범위를 구분한다.

## 브라우저·접근성

기존 11개 브라우저 runner(인증·페이지·업무·일정·보관함·이동·품질·관리자·웹 개선·공동 작업/첨부·회원 MFA)를 이 통합 작업에서 실행해 통과했다.
대비/QA 표 보완 후 quality·enhancements·calendar·tasks를 다시 통과했고, 마지막 공개 고지 변경은 legal runner로 확인했다.
그 외 흐름은 동일 인증/도메인/브라우저 코드에 대한 통과 근거를 재사용하며 라이선스 자산 추가만으로 다시 전체 실행했다고 표시하지 않는다.

`test:browser:quality`의 실제 27개 상태에서 자동 WCAG 위반은 0이다. 자동 판정 불가를 통과 수로 합산하지 않았다.
`test:contrast`는 실제 computed CSS·알파 합성·단조 linear gradient 끝점 범위로 28개 대비 그룹 중 26개의 AA 하한을 확인했다.
남은 conic donut 2개는 실제 캡처 `build/quality-dashboard.png`와 CSS `.reference-donut:before`의 흰 원판·텍스트 겹침을 직접 검토했다.
원판 위 strong(16,17,22) 대비는 18.85:1(기준 3), small(99,107,128)은 5.32:1(기준 4.5)이다.
이는 해당 캡처/크기의 수동 대비 판정이며 conic 전체 배경을 텍스트 배경으로 오인한 자동 수치와 구분한다.

수동 검토에서 실제 대비 미달 6종(연결 업무 수·일반/일요일 요일·donut 보조 글자·선택 업무 수·검증 대기 문구)을 발견해 기존 색조를 유지하며 보완했다.
QA 표는 이름/열 머리글 범위·비어 있음 행을 명시했다. +/×의 label-content-name-mismatch는 하위 추가·탭 닫기·사용자 필드 제거의 실제 접근 가능한 이름과 키보드 동작을 확인했다.
아이콘은 언어 텍스트가 아니며 전체 스크린리더 수용을 주장하지 않는다.
업무 원본 제거 fixture는 선택이 없는 DOM fill 대신 실제 Ctrl+A/Backspace와 본문 JSON 확인을 사용해 잘못된 목록 토글을 방지했다. 원본 연결 보존/해제 assertion은 유지했다.

추가 Firefox/WebKit runner는 작성·문법 확인했지만 바이너리 설치가 cdn.playwright.dev와 playwright.download.prss.microsoft.com의 403 Domain forbidden으로 차단됐다.
필요 도메인·브라우저 캐시와 install_script/start_skill을 Cloud 설정 초안에 저장했다. 저장은 적용/게시가 아니며 현재 검사는 Chromium 범위다.
실제 OS 한국어 IME·스크린리더/보조공학·다중 장치 장기 복구는 미완료다.

## 부하 결과

최종 후보 측정은 아래에 기록한다. 합성 1만 회원은 동시 접속 1만 명을 뜻하지 않는다.
API 부하와 브라우저 자동 저장의 debounce 포함 지연을 구분하며 장시간 운영 SLA로 확대하지 않는다.

| 실제 명령/조건 | 측정 결과 |
|---|---|
| test:performance, H2 1만 회원/페이지·동시 1 | 저장/검색 각각 50건, p95 17.1/9.7ms |
| test:performance:concurrent, 5명 | 저장/검색 각각 250건, p95 26.41/23.53ms, 예상 밖 오류 0 |
| test:performance:concurrent, 20명 | 저장/검색 각각 1000건, p95 33.27/31.19ms, 예상 밖 오류 0 |
| test:performance:ui, 소유 1,001페이지 | 초기 선택 페이지 267.32ms·마지막 구간 2행, 입력→저장 p95 684.03ms(10회), 계층/태그/키보드 통과 |
| test:performance:ui, 소유 10,001페이지 | 초기 선택 페이지 930.73ms·마지막 구간 2행, 입력→저장 p95 652.02ms(10회), 계층/태그/키보드 통과 |
| test:performance:soak, 실제 MariaDB 180초·5명·1만 회원/2.1만 페이지 | 저장/검색 각각 13,603건, 일반 요청 p95 15.63/10.04ms |
| 같은 soak의 실제 주기 작업/경합 | 알림 200건·중복 0, full 3/ledger 15, 관측 잠금 대기 1건·차단 쓰기 2014.41ms |
| 같은 soak의 자원 | 서버 CPU 93.43초·표본 RSS 최대 701.04MiB |

동일 revision 5/20명 경쟁은 각각 3회 승인 3건·예상 충돌 12/57건이며 승인 내용/이력과 실제 브라우저 초안 사본을 확인했다.
한 회원 1천/1만 검색 API와 CAS 승인/충돌은 일반 독립 부하와 분리했다.
2초 실제 DB 행 잠금으로 지연된 쓰기는 정상 요청 p95에 섞어 숨기지 않고 위 차단 쓰기로 별도 기록했다.

| test:performance:reminders 활성 비율 | 계획/전달/취소 | 계획 시간 / 가속 drain | 중복 |
|---|---|---|---|
| 1% | 200/195/5 | 1563.03/620.68ms | 0 |
| 10% | 2,000/1,995/5 | 2009.47/1138.09ms | 0 |
| 100% | 20,000/19,995/5 | 3956.33/8321.95ms | 0 |

reminders는 실제 트랜잭션이지만 주기 대기를 생략한 max-batches=100 비웹 검사이며 외부 전달은 포함하지 않는다.
soak는 실제 앱 스케줄러/자동 사본과 사용자 요청이 함께 실행된다. 설정은 알림/원장 poll 1초·full 60초이며 기본 운영 주기나 트랜잭션별 독립 원장 보장을 검증하지 않는다.

## 백업·키·배포

실제 JAR의 `test:backup:cli`, `test:keys:cli`, 새 configtree를 연결한 `test:local-runtime`과 실제 Docker `test:deployment`가 통과했다.
마지막 라이선스 공개 자산 추가가 이 CLI/키·컨테이너 실행 코드를 바꾸지 않아 근거를 재사용한다.

- 자동 full/ledger·인증된 35일 정리·상태 HEALTHY/STALE/FAILED와 겹침 방지, 회원 1명 격리 복구/타 회원·공유 제외를 검사했다.
- 변경 중 쓰기와 5개 사본의 행/JSON/revision/이력 일관성은 H2/MariaDB에서 검증했다.
- MFA admin/member dry-run·apply·기존 TOTP 보존·세션 회수·대기 취소·오류 전체 롤백을 검증했다. 실제 키 바인딩/운영 계정은 변경하지 않았다.
- 새 전용 0700 경로/0600 키·재초기화 거부·준비 상태와 관리자 자동 승격 없음이 확인됐다.
- 고정 Temurin digest·UID 10001·read-only root·권한 제거·가입/인증/저장·재시작 후 데이터 유지·이전 세션 거부·실패 설정 후보 롤백을 검증했다.
- readiness는 DB SELECT 1 성공/실패의 200/503이며 외부에는 상태만 제공한다. 관리자 요청 지표는 본문/경로/토큰을 보관하지 않는다.

주기 원장은 트랜잭션별 독립 연속 복제가 아니며 같은 디스크의 별도 경로는 오프사이트 매체가 아니다.
복구 후 기본 상태는 격리이며 최신 삭제 요청 출처를 확보하기 전에 개방하지 않는다.
개발 H2의 원본·수동 사본을 삭제하거나 운영 대상에 fixture를 적용하지 않았다.
실제 명령/키 전환·장애 대응·복구/롤백은 [운영 절차](../06_iac/operations-runbook.md)와 [키 절차](../09_security/operator-key-operations.md)를 따른다.

## 최종 개발 실행

최종 JAR로 dev/file·포트 3000의 실제 개발 앱을 재기동했다.
/health/live와 /health/ready는 200/UP, /·/login·app.js·app.css·editor.js·약관·개인정보·라이선스 고지는 200,
익명 /api/pages는 401을 확인했다. 검사 로그는 `build/release-evidence/dimpage-final-startup.log`다.
원본 DB는 V12이고 실제 관리자/MFA·푸시/백업 키 등록은 수행하지 않았다. 프로세스는 환경 재시작 시 다시 시작해야 한다.
Cloud install_script/start_skill과 다운로드 도메인/캐시 요구는 설정 초안에 저장됐으며 requires_publish=true다.
사용자가 환경 설정에서 검토·저장하고 게시해야 한다. 새 task 복원과 차단된 엔진 설치 성공은 아직 확인하지 않았다.
문서 검사 `node harness/tools/check-docs.mjs AGENTS.md README.md docs`는 67개 파일·오류/경고 0이다.

## 외부 게이트와 인계

| 미완료 항목 | 구체적으로 필요한 조치/근거 | 담당 |
|---|---|---|
| 추가 브라우저 | 환경 설정 초안 검토/저장/게시 후 Firefox/WebKit 설치·test:browser:engines 실행 | 환경 관리·QA |
| 실제 IME·스크린리더/다중 장치 | 한국어 OS 입력기·화면 읽기·초점/읽기 순서·보관함 복구/잠금의 실제 장치 결과 | QA·보안 |
| 독립 보안 점검 | [PRD 암호화 전제](../01_feature/PRD.md)의 외부 점검: XSS/단말 위협·키/복구·공유 철회·HTTP 85 경로와 능력 토큰·로그/캐시 누출 | 외부 보안 담당 |
| 운영 키/백업/장애 | 실제 주체/매체·연속 독립 삭제 원장·키 분리·35일 만료·원본 상실·RPO/RTO와 장기 관측 | 서비스 책임자·운영 |
| 법적/배포 의존성 검토 | 실제 호스팅·수탁/국외 이전·처리 환경·고지/라이선스 의무 확정 | 최석순·법무/운영 |
| 외부 메일/푸시 | Gmail 계정 등록 시 수신/재설정 확인(이연됨), 실제 브라우저 푸시 구독·발송 | 운영·QA |
| 공개 배포/원격 CI/수용 | 현재 로컬 우선. 실제 인프라·도메인/TLS·권한·커밋/push 후 CI·후보 고객 수용 | 서비스 책임자·고객 |

이 목록은 미완료 판정을 유지하며 문서 작성이나 로컬 통과로 승인/외부 효과를 대신하지 않는다.
다음 실행은 외부 조건이 제공된 행부터 같은 후보 또는 변경 영향 검증을 마친 새 후보에 대해 수행한다.
