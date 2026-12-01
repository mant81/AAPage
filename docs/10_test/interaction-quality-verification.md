# 키보드·저장 복구 검증

[테스트 개요](README.md)에 속하며 [상호작용 품질 계약](../08_nonfunctional/interaction-quality.md)과
[Phase 3 결과](../00_project/phase-three-status.md)를 연결한다.
기준은 2026-11-30 KST의 미커밋 DIMPage 후보다.
제품·테스트 입력 SHA-256은 `5a405167b7389dbb87550601e5930cf975fe48c8f80fced623194f25d7f36f44`다.
계산은 src·frontend·tests·scripts·.github/workflows·gradle 아래 파일과
build.gradle·settings.gradle·package.json·package-lock.json·gradlew·gradlew.bat를
상대 경로·NUL·파일 바이트·NUL 순서로, 경로 정렬해 연결한다.

## 완료 여부

지정 Chromium 자동 검사 실행·발견된 위반 수정·기본 키보드와 저장 장애 복구 검증은 **완료**다.
STATIC_VERIFIED·INTEGRATION_VERIFIED·BROWSER_VERIFIED의 아래 범위만 판정한다.
전체 WCAG 적합성·실제 스크린리더·추가 브라우저/OS 입력기·성능/운영 장애 검증은 **미완료**다.
Phase 3 전체·출시·외부 보안 수용·실제 Gmail·원격 CI·운영 배포·고객 수용도 미완료다.

## 접근성 자동 검사

`npm run test:browser:quality`는 임시 H2·file 메일·임의 포트·fixture 회원·실제 Chromium을 사용했다.
도구는 개발 의존성 @axe-core/playwright 4.14.1이며 WCAG 2 A/AA·2.1 A/AA 태그를 검사했다.
규칙을 비활성화하거나 위반 대상을 제외하지 않았다.
axe의 결과 집계용 임시 탭 이후 검증 페이지를 다시 활성화해 실제 키보드/파일 선택 조건을 유지했다.

총 **27개 화면 상태**, 자동 판정 위반 **0건**이다.

- 공개 대시보드·로그인·가입·비밀번호 재설정 요청.
- 페이지 본문·정보 패널·업무 편집·포스트잇.
- 회원 대시보드·프로젝트·업무·캘린더·알림·설정.
- 일정 편집·백업 내보내기/가져오기.
- 보관함 잠금·해제·복구키·사용자 필드 편집.
- 모바일 페이지·재인증 오류·포스트잇 위치/크기·오프라인 복구 컨트롤·세션 만료·갱신된 알림.

명암, 아이콘 이름, 검색 표시/접근 이름, 분리기 ARIA 값, 오류/저장 상태를 보완했다.
공개 대시보드의 1365×1000 렌더를 확인했고 원래의 측면 메뉴·카드·고객 포털 배치를 유지했다.
원시 검사 결과는 실행 시 build/interaction-audit.json, 공개 화면은 build/quality-dashboard.png에 생성한다.
이는 자동 생성된 원본 진단 산출물이며 Git에 포함하지 않는다.

## 자동 판정 불가와 미완료 범위

같은 검사에서 incomplete도 보존했다. 화면별 반복을 포함한 node 관측 수이며 고유 결함 수가 아니다.

| 규칙 | 자동 판정 불가 node 관측 |
|---|---|
| color-contrast | 304 |
| label-content-name-mismatch | 12 |
| th-has-data-cells | 1 |

이를 PASS나 0건으로 합산하지 않는다. 배경/아이콘/한글 이름/표 연관성의 전체 수동 판정,
실제 스크린리더와 모든 기능·브라우저·뷰포트의 WCAG 적합성 확인은 남아 있다.
이번 결과는 지정된 자동 위반과 아래 실제 조작의 확인으로 제한한다.

## 실제 키보드와 장애 흐름

- 모달 최초 입력 초점, 정·역방향 Tab 순환, Escape 닫기와 호출 동작 복귀.
- 모달 닫힘 이벤트가 늦어도 새로 이동한 초점을 덮어쓰지 않음.
- 제출 오류의 초점/입력 보존, 열린 편집 중 Ctrl+K가 폼을 교체하지 않음.
- 모바일 메뉴/페이지 목록의 키보드 열기/닫기와 펼침 상태, 닫힌 메뉴의 탭 제외.
- 페이지 목록 너비의 방향키 조절, 포스트잇 위치/크기 입력과 저장/초점 복귀.
- 네이티브 파일 선택기를 키보드로 실행해 TXT를 실제 페이지로 가져오기.
- 실제 브라우저 오프라인 동안 제목/본문 보존과 온라인 복귀 뒤 서버 저장.
- 503 응답 뒤 입력 보존과 키보드 저장 재시도.
- 서버가 적용한 페이지/연결 업무·메타데이터의 응답을 각각 유실시킨 뒤 중복 revision 없이 재확인.
- 실제 다른 탭의 다른 내용은 충돌로 유지, 복구 사본에 내 초안 보존, 서버 내용 불변.
- 실제 전체 세션 해제 뒤 미저장 초안과 복구 사본 유지, 보관함 메모리 키/항목 제거, 이탈 경고 뒤 재로그인.
- 알림 필터에 초점이 있을 때 조작을 유지하고, 초점 이동 뒤 보류한 새 알림을 반영.

본문 초점과 기존 알림 갱신 억제 조건의 충돌은 수정 후 실제 예약 알림 회귀로 재검증했다.
미저장 내용의 브라우저/단말 강제 종료 후 영구 복구나 운영 장애 복원은 이번 결과가 아니다.

## 서버·암호·회귀

관리형 Linux·JDK 25·Node.js 24에서 `source scripts/cloud-env.sh` 후
`bash scripts/test-mariadb.sh`로 H2/격리 MariaDB 서버 테스트 **113개**, 실패/오류/건너뜀 **0개**를 확인했다.
분류는 [데이터 이동 검증](data-transfer-verification.md#서버db)과 동일하다.
`npm run test:crypto`는 **13개** 통과, 실패/건너뜀 0개다.

인증·핵심 페이지·업무·보관함/포스트잇·일정·데이터 이동의 기존 **6개 브라우저 흐름**도 통과했다.
명령은 test:browser, test:browser:pages/tasks/private/calendar/transfer다.
일정 회귀에는 실제 앱 재시작 뒤 작업자가 전달한 예약 알림과 모바일/DST를 포함한다.

서버/암호와 6개 회귀는 직전 입력
`1f4f2857614b461be002d4d6d960812e2acc3d816106096bafbf2062cf19a1f0`의 통과 결과를 재사용한다.
이후 제품 차이는 모바일 메뉴의 visibility가 전환 중 초점을 막지 않도록 transition 대상을 transform으로 제한한 CSS 한 줄이다.
마지막 검증 fixture 수정은 axe 집계 탭 뒤 활성 페이지 복원과 초점 확인 대기다.
서버·DB·암호·기존 6개 흐름의 동작은 영향이 없으며, 변경된 메뉴의 실제 키보드 동작과 전체 지정 품질 흐름은 위 최종 후보로 다시 통과했다.
이전 실패를 최종 통과로 숨기지 않고 발견된 메뉴 초점/알림 갱신 결함의 수정 범위를 이렇게 한정한다.

## 정적·개발 환경

`npm run check`, `npm run build:editor`, `./gradlew bootJar --no-daemon --max-workers=2`를 통과했다.
CI에 quality 명령을 추가했으며 원격 실행을 의미하지 않는다.
개발 앱은 JDK 25·dev/file 메일·포트 3000으로 재시작했다. 스키마는 V5를 유지한다.
실제 가동과 정적 자산/인증 경계 확인은 아래 개발 환경 확인을 따른다.
닫힌 DB 백업과 재개 상태는 [현재 작업](../00_project/current-work.md)이 소유한다.
H2 2.4.240에 대한 Flyway upstream 검증 범위 경고는 유지한다.

## 개발 환경 확인

개발 앱 재시작 뒤 root 200, app/calendar/private-workspace/data-transfer/editor JS와 두 CSS의
현재 파일 바이트 일치, 미인증 workspace/pages/events/data-transfers API 401을 확인했다.
이 확인은 운영 배포·실제 SMTP·운영 부하 결과를 뜻하지 않는다.
