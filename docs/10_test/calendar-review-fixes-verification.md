# 반복 구간·종일 전환 검토 결함 검증

[테스트 개요](README.md)에 속한다. 2026-12-08 KST 기준이며 [검토 결함 수정](../00_project/calendar-review-fixes-plan.md)의 구간 경계와 종일 종료일 보존을 소유한다.
기존 미커밋 작업을 보존했다. CalendarService·calendar.js와 서버/브라우저 회귀·소유 문서를 변경하며 DDL은 V14를 유지한다.

## 수정 계약

- 분리 구간의 전체 시간대/같은 날짜의 시각 수정은 firstOccurrence와 기존 월말 위상을 유지한다. 유형/간격을 바꾸면 해당 구간의 첫 발생에서 새 반복을 시작한다. 명시적인 시작 날짜 이동은 그 날짜로 반영한다. 이전 구간의 revision/발생은 바꾸지 않는다.
- 이후 수정에서 날짜/반복 규칙을 바꾸지 않은 시각·기간·시간대·종일 변경은 편집한 발생 값을 원래 기준일에 반영해 월말 위상을 유지한다. 2월 말 발생의 시각을 바꿔도 다음은 3/31·4/30이다. 같은 구간의 반복 수정과 다음 구간 분리도 같은 규칙을 따른다.
- 종일 전환과 범위 변경 후 손대지 않은 종료일이 시작일 이하이면 다음 날로 보완한다. 직접 입력한 종료일은 덮어쓰지 않고 기존 서버 검증으로 거부/수정하도록 한다.
- 과거 재현의 중복 날짜 `[1/1,1/1,1/2,1/2,1/3]`와 종일 시작/종료일 동일 저장 오류는 새 회귀 사례의 입력으로 사용한다. 실제 개발 회원/운영 키를 테스트에 사용하지 않는다.

## 검증 결과

**지정 결함 수정·검증 완료.** JDK 25·Node 24·격리 H2/MariaDB·Chromium에서 검사했다.

| 명령 | 결과 |
|---|---|
| ./gradlew test --tests com.dimpage.CalendarDomainTest --no-daemon --max-workers=2 | 완료, 신규 시간대/시각·월말/반복 변경·종일/명시 이동 검사 포함 |
| bash scripts/test-mariadb.sh bootJar | 완료, 287건·50 suite, 실패/오류/건너뜀 0. 월말 시각/종료·기간/시간대·명시적 날짜/규칙 변경 3개 추가 사례를 H2/MariaDB 각각 실행 |
| npm run check | 완료, JS 문법 |
| npm run test:browser:refinement | 완료, 전체 구간 시간대 왕복 후 firstOccurrence 보존·종일 종료일 자동 보완/저장·직접 입력한 잘못된 종료일 보존/서버 거부/수정 저장·발생 수/날짜 보존·실제 월말 달력에서 시각/종료·시간대 수정 후 2월 말/3월31일/4월30일 유지, 기존 6회 다중 창 충돌·111개 혼합 정책·모바일 axe 위반 0 |
| npm run test:browser:calendar / npm run test:browser:transfer | 완료, 기존 일정/알림 재시작·종일/시간대/모바일/DST·데이터 왕복/예외·암호화 보관함·멱등/복구 회귀 |
| 문서/링크·git diff --check | 완료, 78개 문서 오류/경고 0 |

기존 암호화 모듈/운영 도구는 바뀌지 않아 [이전 범위](calendar-scope-improvement-verification.md)의 근거를 재사용한다. 새 서버/화면 검사는 이번 실행물로 수행했다. 원격 CI나 전체 외부 운영 수용을 재실행했다고 주장하지 않는다.

## 후보와 증거

| 대상 | SHA-256 |
|---|---|
| 소스/fixture/빌드 입력 223개 | `d26c1ace89bd9c7a101d2e098f4ed9034621a308149bbfb911c1e6c7b2c67b1f` |
| build/libs/DIMPage-0.1.0.jar | `5bf5ab286a4cc054c80cab5a1284229e8a45ec22d63c656751e38b3cafcf414a` |

[경로순 입력 식별](phase-three-completion-verification.md#후보와-재현) 방식을 사용했다. main 클래스/자원 141개가 최종 JAR와 바이트 일치했다.
로그·JUnit 결과·수정 전 재현 JSON·1365/390px 충돌 화면은 build/following-month-phase-evidence에 보존한다.

## 개발 실행과 남은 범위

환경 재시작 후 DIMPage 프로세스와 포트 3000의 미실행을 확인하고 data/backups/pre-following-month-phase-closed-1796730000에 변경 전 DB/JAR를 생성·검증했다. READY/VERIFIED 후에만 전체 서버 검사/bootJar를 실행했다.
이 원시 개발 사본은 [사본 CLI 계약](../06_iac/backup-recovery.md#개발-사본-cli)의 범위이며 관리형 암호화/원장/실제 운영 복구를 대신하지 않는다.
Phase 3·4의 [외부 게이트](phase-three-completion-verification.md#외부-게이트와-인계)·별도 사양 범위는 유지한다.

최종 JAR를 dev/file·3000으로 재기동했다. /health/ready·live UP/200, 루트·calendar.js 200, 익명 me/workspace API 401을 확인했다. 실제 개발 DB는 V14이며 운영 키/역할/테스트 회원을 추가하지 않았다. 환경 재시작 뒤에는 앱을 다시 실행해야 한다.
