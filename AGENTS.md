# DIMPage 프로젝트 진입 지침

Codex는 작업 전에 [하네스 정책](harness/AGENTS.md)과 [Codex 어댑터](harness/CODEX_START_PROMPT.md)를 읽고 적용한다.
하네스 사본은 `harness/`에 있으며 원본은 mant81/project_harness의
`ea9af1df892702d80752c6ce4b80e5d92dba2cf2` 커밋이다. 사본은 수정 없이 유지한다.

## 시작 위치

[문서 개요](docs/README.md), [현재 재개 위치](docs/00_project/current-work.md),
[WBS](docs/00_project/wbs.md)를 순서대로 확인한다.
프로젝트 문서는 docs의 지정된 11개 소유 폴더에 작성한다. 각 폴더의 README가 담당 정의를 소유한다.
새 일반 문서명은 의미 있는 소문자 영문 이름을 사용한다. 기존 PRD.md와 IMPLEMENTATION.md의 이름은 유지한다.

## 실행 기준

Java 25, Spring Boot 4.1.1, Gradle 9.8.0, MyBatis 4.1.0, Thymeleaf, Tiptap 3을 사용한다.
기본 DB는 H2이며 MariaDB 프로필과 Flyway 버전 관리를 제공한다. 편집기 번들에는 Node.js 24 이상을 사용한다.

저장소 루트에서 실행한다.

```bash
source scripts/cloud-env.sh
npm ci
npm run build:editor
npm run check
npm run test:crypto
./gradlew test bootJar --no-daemon --max-workers=2
node harness/tools/check-docs.mjs AGENTS.md README.md docs
```

`cloud-env.sh`는 이 관리형 클라우드의 Java·프록시·캐시를 활성화한다.
일반 개발 PC에서는 JDK 25를 활성화하고 해당 source 명령을 생략한다.
브라우저 통합은 JAR 생성 후 `npm run test:browser`, `npm run test:browser:pages`, `npm run test:browser:tasks`, `npm run test:browser:calendar`, `npm run test:browser:private`, `npm run test:browser:transfer`, `npm run test:browser:quality`, `npm run test:browser:admin`, `npm run test:browser:enhancements`, `npm run test:browser:collaboration`, `npm run test:browser:mfa`로 실행한다. Chromium 또는 Chrome 설치가 필요하다.
격리 백업 CLI 검증은 JAR와 테스트 클래스 생성 후 `npm run test:backup:cli`로 실행한다.
동시 5/20 클라이언트·충돌·1천/1만 소유 페이지와 초안 복구는 `npm run test:performance:concurrent`로 검사한다. 측정 조건은 docs/08_nonfunctional/performance-baseline.md가 소유한다.
대규모 앱 내 알림 계획/전달은 `npm run test:performance:reminders`로 1만 합성 회원의 활성 비율 1/10/100%를 검사한다. 실제 주기 대기를 생략한 작업자 처리 측정이며 외부 푸시/운영 지연 수용은 아니다.
초기 API 성능은 `npm run test:performance`로 합성 1만 회원/페이지·동시성 1·H2 조건에서 측정한다. 운영 수용량 결과가 아니다.
키/운영 파일 경계와 명령은 [백업/복구 안내](docs/06_iac/backup-recovery.md)를 따른다. 실제 개발 DB로 검증하지 않는다.
격리 MariaDB 검증은 관리형 Linux에서 `bash scripts/test-mariadb.sh`로 실행한다.
개발 실행은 `./gradlew bootRun` 또는 빌드한 JAR 실행을 사용한다. 기본 포트는 3000이다.
실행 중인 JAR를 다시 빌드할 때는 해당 DIMPage 프로세스를 먼저 종료하고 재시작한다.

## 코드 배치

- 서버와 접근 제어는 src/main/java/com/dimpage에 둔다.
- MyBatis XML, SQL, 설정은 src/main/resources에 둔다.
- Thymeleaf는 templates, 브라우저 코드는 static에 둔다. 일정·알림 UI는 static/calendar.js, 보관함·포스트잇 UI는 static/private-workspace.js, 관리자 UI는 static/admin.js, 후속 설정/PWA·공유·첨부·회원 MFA는 static/enhancements.js·collaboration.js·attachments.js·member-mfa.js, 백업 UI는 static/data-transfer.js에서 관리한다.
- 편집기 원본은 frontend/editor.js, 자동 테스트는 src/test/java에 둔다.
- 개발 DB와 메일은 data에 생성하며 Git에 포함하지 않는다.

기존 작업과 미커밋 파일을 보존한다. 동시에 같은 작업 트리를 수정하는 작성자는 한 명으로 한다.
검증 수준과 고객 수용·배포 상태는 [품질 게이트](docs/10_test/README.md)를 따른다.
모델 고정과 별도 협업 브랜치 정책은 현재 지정되어 있지 않다.

## Phase 3 추가 검증

대량 계층 UI는 `npm run test:performance:ui`, 격리 MariaDB 180초 혼합 부하는 `npm run test:performance:soak`로 검사한다. 무거운 검사는 순차 실행한다.
배포/롤백은 `npm run test:deployment`, 새 로컬 키 초기화는 `npm run test:local-runtime`, MFA 키 회전은 `npm run test:keys:cli`다. 실제 개발 DB/키를 fixture에 사용하지 않는다.
법적 고지/공개 라이선스는 `npm run test:browser:legal`로 검사한다. `npm run test:browser:quality` 뒤 `npm run test:contrast`는 계산 가능한 대비와 수동 검토 대상을 나눈다.
Firefox/WebKit은 `npm run test:browser:engines`로 검사하며 먼저 해당 Playwright 바이너리가 설치되어야 한다. 미설치/네트워크 차단은 통과가 아니다.
최신 후보/증거와 남은 외부 게이트는 [Phase 3 통합 검증](docs/10_test/phase-three-completion-verification.md)을 따른다.

로그인 진입/세션 격리는 `npm run test:browser:entry`, 프로젝트별 고객 QA는 `npm run test:browser:customer-portals`로 검사한다. 현재 변경 후보는 [고객 QA 검증](docs/10_test/customer-portal-verification.md)이 소유한다.

다중 담당자/가입 대기 초대·요청자 통계는 `npm run test:browser:customer-accounts`로 검증한다. 최신 후보는 [계정·통계 검증](docs/10_test/customer-qa-accounts-verification.md)에 연결한다.

이후 일정·혼합 가져오기와 반복 다중 창 충돌은 `npm run test:browser:refinement`로 검사한다. 최신 변경 후보와 사본/회귀 범위는 [후속 검증](docs/10_test/phase-four-refinement-verification.md)을 따른다.

재빌드 전 닫힌 개발 DB/JAR의 신규 사본·해시/권한·잠금 거부는 [개발 사본 CLI](docs/06_iac/backup-recovery.md#개발-사본-cli)를 따른다. `npm run test:checkpoint:cli`는 실제 개발 데이터를 사용하지 않는 합성 fixture 검사다. 도구 검증만 변경했으면 동일한 앱 클래스/JAR의 기존 서버·브라우저 근거를 재사용하고 새 도구의 영향 검사를 실행한다.
