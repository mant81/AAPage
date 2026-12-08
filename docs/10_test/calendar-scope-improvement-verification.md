# 일정 범위·가져오기 화면 개선 검증

[테스트 개요](README.md)에 속한다. 2026-12-07 KST 기준이며 [범위 전환 계약](../01_feature/calendar-reminders.md#이후-일정-범위)의 기본값/입력 보존과 가져오기 정책 준비 개선을 소유한다.
기존 fb70c17 이후 미커밋 작업을 보존한 단일 작성자 변경이다. 수정 대상은 calendar.js·data-transfer.js·기존 브라우저 fixture·소유 문서다. 서버 클래스/DB 계약은 변경하지 않는다.

## 수정 범위

- 개별 발생에만 제목·시간대·종일 설정을 바꾸고 다시 열어 ‘전체/이후’로 전환하면 예외의 설정이 남는 문제를 브라우저에서 재현했다. 이전 실행물에서 제목이 원본 대신 예외 제목인 assertion 실패로 확인했다.
- 손대지 않은 값은 단일 발생이면 해당 예외, 전체/이후이면 반복 원본을 표시한다. 입력뿐 아니라 선택/체크의 직접 변경도 기억하고 범위 전환 시 보존한다. 종일 기본값 전환과 시각/날짜 입력의 활성화도 동기화한다.
- 가져오기 정책을 직렬화할 때 각 항목마다 rows.indexOf를 다시 호출하던 처리를 인덱스가 포함된 순회로 바꿨다. 컬렉션 4개는 고정이며 준비 비용은 항목 수에 비례한다. 서버에 보내는 정책/ID와 일괄/개별 동작은 유지한다. 실제 시간 개선 수치를 측정했다고 주장하지 않는다.

## 검증

**지정 개선 구현·검증 완료.** 수정 전 재현 실패와 수정 후 통과 로그·화면은 build/calendar-scope-improvement-evidence에 보존한다.

| 검사 | 결과 |
|---|---|
| npm run check / ./gradlew bootJar --no-daemon --max-workers=2 | 완료, JS 문법·최종 자원 빌드 |
| npm run test:browser:refinement | 완료, 예외→전체/이후 기본값·단일 복귀·수정한 제목/선택/체크 보존·활성 입력, 기존 6회 다중 창 충돌·111개 혼합 정책·1365/390px axe 위반 0 |
| npm run test:browser:calendar | 완료, 단일/전체 CRUD·종일/시간대·월/주/일·재시작 알림·충돌·모바일·DST |
| npm run test:browser:transfer | 완료, JSON/ZIP·다른 계정/암호화 보관함·트리/링크·3개 기본 정책·멱등·충돌 복구 |
| 문서/링크·git diff --check | 완료, 76개 문서 오류/경고 0 |

## 현재 후보

| 대상 | SHA-256 |
|---|---|
| 소스/fixture/빌드 입력 223개 | `cf898b65822e4301dbcbe78999f0d32f8c2072337ceae8758b4f12cfe1038964` |
| build/libs/DIMPage-0.1.0.jar | `30b781dd12f0b480c8853eff114fab5e948415a65f0e3fd6b644661aa5f11487` |

[경로순 입력 식별 방식](phase-three-completion-verification.md#후보와-재현)을 사용했다. main 클래스/자원 141개가 최종 JAR와 일치하고 서버 클래스는 보존한 변경 전 JAR와 바이트 일치했다.
실제 개발 DB에 테스트 계정을 만들지 않고 격리 Chromium/H2·합성 회원을 사용한다. 서버 코드가 같은 [기존 서버/암호화 검사](phase-four-refinement-verification.md)는 영향 범위 안에서 재사용한다.

## 개발 사본과 실행 경계

개발 앱 PID 13151을 정상 종료하고 포트 3000 종료를 확인한 뒤 [사본 CLI](../06_iac/backup-recovery.md#개발-사본-cli)로 data/backups/pre-calendar-scope-closed-1796640000을 생성/검증했다. READY/VERIFIED 뒤에만 bootJar를 빌드했다. 실제 운영 키/회원/권한은 변경하지 않았다.
이 원시 개발 사본은 관리형 암호화/독립 매체/운영 복구 수용을 대신하지 않는다. 전체 Phase 3·4의 [외부 게이트](phase-three-completion-verification.md#외부-게이트와-인계)는 유지한다.

최종 JAR로 dev/file·3000을 재기동했다. health/live·ready UP/200, 루트/수정 JS 200·익명 me/workspace API 401을 확인했다. DB는 V14이며 실제 계정/운영 키/역할을 추가하지 않았다. 프로세스는 환경 재시작 뒤 다시 시작해야 한다.
