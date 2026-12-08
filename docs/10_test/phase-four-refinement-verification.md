# 반복 일정·가져오기 후속 검증

[테스트 개요](README.md)에 속한다. 2026-12-07 KST 기준이며 [이후 일정](../01_feature/calendar-reminders.md#이후-일정-범위)과 [충돌 정책](../01_feature/data-transfer.md#충돌-항목의-개별일괄-정책)의 지정 로컬 범위를 소유한다.
시작 기준은 fb70c1703f3e80f20812a81dfe88335fe8f6c407이며 변경은 작업 트리에 있다. 커밋/원격 전달 여부는 Git으로 확인한다.

## 판정과 범위

**지정 로컬 구현·검증: 완료. Phase 3 전체·Phase 4 전체: 미완료.**

- 반복 일정의 ‘이 발생 및 이후’ 수정/삭제, 원래 월말/DST 위상·이전 발생/예외 보존, 이후 예외 초기화와 잔여 횟수, 시작일/반복 기준 명시 변경을 구현했다. 중간 수정은 새 ID, 구간 첫 수정은 기존 ID를 사용한다.
- firstOccurrence는 구간의 첫 원래 발생일이다. 전달 완료 발생의 INHERITED 표식으로 분리 후 중복 전달/알림 건수 증가를 억제한다. 보류 중 다시 알림은 기존 대상 유효성 규칙을 따른다.
- 가져오기 기본 정책에 도메인/원본 ID별 copy/skip/replace 예외를 추가했다. 충돌은 100개씩 표시하고 전체 페이지 선택/해제·일괄 적용·개별 수정·페이지 이동 후 보존을 지원한다.
- 사본 ID/공간/부모/링크/업무/일정 예외의 참조를 재연결한다. 미리보기는 실제 적용 후 전체 롤백하며 확정은 기존 지문/토큰/트랜잭션과 재시도 계약을 사용한다.
- 기존 회원·개인/프로젝트 접근 경계와 V14 스키마를 유지한다. 실제 회원 계정/운영 키·외부 메일을 검사에 사용하지 않았다.

## 실행과 결과

JDK 25·Node 24·격리 H2/MariaDB·설치된 Chromium에서 실행했다. fixture는 합성 계정·DB·파일 메일을 만들고 종료 후 제거한다.

| 명령 | 결과·관측 범위 |
|---|---|
| bash scripts/test-mariadb.sh bootJar / 최종 bash scripts/test-mariadb.sh | 완료, 최종 275건·50 suite, 실패/오류/건너뜀 0. 기존 259건에 CalendarDomainTest 5건·TransferDomainTest 3건을 H2/MariaDB 각각 추가 |
| ./gradlew bootJar --no-daemon --max-workers=2 | 완료, 최종 브라우저 자원 반영 |
| npm run check / npm run test:crypto | 완료, JS 문법·암호/작업자 17건 실패 0 |
| npm run test:browser:refinement | 완료, 이후 범위 UI/잔여 횟수·전체/단일/이후 전환, 독립 로그인 2개 창의 같은 revision 경쟁 6회·승인 내용/충돌 폼 보존, 정확한 발생 수, 111개 충돌의 분할/전체 선택/일괄·개별 정책·미리보기 롤백·혼합 참조·확정, 다른 창 변경 후 409/쓰기 없음 |
| npm run test:browser:calendar | 완료, 기존 개별/전체 일정·알림/다시 알림·재시작 지속·프라이버시·모바일·DST 회귀 |
| npm run test:browser:transfer | 완료, JSON/ZIP·암호화 보관함·다른 계정/트리·체크 항목/링크/업무/예외·기본 3정책·응답 상실 재시도·복구 사본 회귀 |
| npm run test:browser:quality / npm run test:contrast | 완료, 기존 접근성/키보드/세션·오프라인/503·저장 응답 상실·충돌 복구. 대비 27개 그룹 중 계산 하한 25개, 배경 수동 검토 대상 2개는 기존 근거 재사용 |
| npm run test:browser:enhancements | 완료, PWA/공개 자산만 캐시·오프라인 비공개·템플릿·탈퇴/세션 회수 회귀 |
| npm run test:backup:cli | 완료, 실제 JAR의 격리 full/ledger·회원 선택 복구·원장/비밀번호 초기화·기존 대상 거부·변조/정리 계획 보호 |

서버 추가 검사는 월말/중간/첫 구간·반복 분리/삭제·종일 격주 종료일 포함·명시 시작일 변경·잘못된 종료일 전체 롤백·DST·ID 충돌/타 회원·알림 중복 억제, 혼합 참조/잘못된 정책/원본 외 ID/잘못된 그래프 전체 롤백·지문 충돌, 분리된 반복 구간 JSON/ZIP 왕복을 포함한다.
문서 검사 `node harness/tools/check-docs.mjs AGENTS.md README.md docs`는 73개 파일·오류/경고 0이며 `git diff --check`도 통과했다.
브라우저 새 일정 폼과 1365px/390px 충돌 화면의 axe 자동 위반은 0이다. 모바일 모달의 가로 넘침도 없다. 요약 스크롤 영역에 키보드 초점/이름을 제공했다.
기존 일정 runner의 날짜 기준을 앱의 한국 날짜와 일치시켜 UTC 자정 전후 오판을 제거했다. 접근성 검사에서 발견한 요약 스크롤 문제는 수정 후 재검증했다.

## 후보와 재사용

| 대상 | SHA-256 |
|---|---|
| 소스/fixture/빌드 입력 220개 | `d371b572b2fc2a24cf1ee703c8125ad0918620e70d579590499a79dee24d8501` |
| build/libs/DIMPage-0.1.0.jar | `2a07d43680805b9694395bc35b87c99a076b6be6492029c5e9dfb07fd836c1b2` |

[기존 식별 방식](phase-three-completion-verification.md#후보와-재현)의 경로순 UTF-8/NUL/바이트 연결을 사용했다. main 클래스/자원 141개가 JAR와 바이트 일치했다.
최종 서버 코드는 전체 서버 검사와 동일하다. 이후 브라우저 자원 변경은 최종 JAR에 반영하고 영향 브라우저 검사를 실행했다.
실제 로그·JUnit XML·충돌 화면 1365/390px 캡처와 사본 점검 스크립트는 build/phase-four-refinement-evidence에 보존한다.
기존 고객 QA/계정·HTTP 접근 경계·부하·컨테이너/키 운영은 해당 코드가 바뀌지 않은 [계정 검증](customer-qa-accounts-verification.md)·[Phase 3 통합 검증](phase-three-completion-verification.md)의 범위 안에서 재사용한다. 전체 부하·추가 브라우저·원격 CI를 재실행했다고 주장하지 않는다.

## 대응 실행물과 닫힌 DB 사본

빌드 전 포트 3000과 DIMPage 실행 종료를 확인하고 V14 DB/기존 JAR를 data/backups/pre-phase-four-refinement-closed-1796600288에 보존했다. 디렉터리 0700·파일 0600이며 manifest.json의 해시와 실제 바이트를 확인했다.

| 보존 파일 | SHA-256 |
|---|---|
| dimpage.mv.db | `df2b5a9ae67179a000e4c16d3e4392a3431cfac65723bf4c8e2d89f456021c17` |
| DIMPage-0.1.0.jar | `13b66af079ff3fb09f2c9e98ecf80ca85324def2681866c4bd1fb99494a7907b` |

`python3 build/phase-four-refinement-evidence/check-checkpoint.py`로 소유자 전용 임시 경로에 DB를 복제해 보존 JAR/임의 루프백 포트·예약 작업 비활성으로 기동했다. /health/ready·/health/live 200/UP, 사본 원본 해시 불변·임시 복제본 제거를 확인했다. 로그인·API 데이터 조회/회원/키 등록은 하지 않았다.
이는 대응 사본의 격리 기동 검사이며 업무 데이터의 실제 복구 수용이나 관리형 암호화/독립 매체 백업이 아니다. 과거 V13 사본의 JAR 누락은 [기존 한계](customer-qa-accounts-verification.md#개발-db와-빌드-순서)대로 남는다.
같은 V14여도 새 firstOccurrence를 이전 JAR에서 해석하도록 보장하지 않는다. 롤백은 대응 DB/JAR를 함께 격리 검증한다.

## 실제 개발 기동

최종 JAR를 dev/file·3000으로 재기동했다. /health/live·/health/ready 200/UP, 루트·로그인·수정 JS·공개 자산 200, 익명 개인/고객 API 401을 확인했다. 실제 개발 DB는 V14이며 운영 키/역할/실제 고객 계정을 추가하지 않았다. 환경이 재시작되면 앱도 다시 시작해야 한다.
기동/HTTP·새 익명 브라우저 확인 로그는 위 증거 디렉터리에 둔다.

## 남은 경계

Firefox/WebKit 다운로드 허용 설정 적용과 실제 engine 검사, OS IME·스크린리더/장기 장치·독립 보안, 실제 운영 키/오프사이트·연속 원장·RPO/RTO·35일 실보존·법적/라이선스 수용·원격 CI/공개 배포/고객 수용은 [외부 게이트](phase-three-completion-verification.md#외부-게이트와-인계)대로 미완료다.
Gmail은 계정 추가 시점으로 이연한다. 외부 푸시 실전달, AI/연동/네이티브 및 조직·실시간 병합 등 별도 사양은 [Phase 4 결과](../00_project/phase-four-status.md)를 따른다.
