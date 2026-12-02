# 로그인 진입·고객 QA 포털 검증

[테스트 개요](README.md)에 속한다. 2026-12-02 KST, 시작 커밋은 58ead5a다.
[고객 QA 기능](../01_feature/customer-qa-portals.md)과 [실행 범위](../00_project/customer-portal-plan.md)의 로컬 완료 여부를 판정한다.

## 변경과 검증 경계

비로그인 기본값의 샘플 데이터·김지훈 프로필과 자동 대시보드 표시를 제거하고 로그인 전용 안내로 바꿨다.
문제는 실제 계정 자동 인증이 아니라 익명 상태의 샘플 화면이었다. 기존 익명 /api/me와 /api/workspace의 401은 유지한다.
로그인 창을 닫아도 개인 메뉴·단축키 검색을 열지 않으며 유효한 기존 세션은 그대로 유지한다.

새 고객 포털은 개인 워크스페이스 내부 QA와 별도다. /portal/{id}의 HTML은 일반 로그인 진입용이며 모든 고객 QA API는 인증·서버 권한 검사를 수행한다.
프로젝트별 수락한 고객은 해당 포털의 접수/조회만 할 수 있다. 소유자는 고객 관리와 revision 조건 상태 변경을 수행한다.
기존 내부 QA/페이지/보관함/첨부를 자동 공개하지 않는다.

## 실행 결과

**로그인 진입 수정·프로젝트별 고객 QA의 지정 로컬 구현/검증: 완료.**
서버·브라우저는 실제 제품 JAR와 새 H2/격리 MariaDB·별도 쿠키 세션/합성 계정을 사용했다.

| 대상/명령 | 결과·검증 수준 |
|---|---|
| npm run check | 완료, 새 고객 JS를 포함한 문법 확인 |
| npm run test:crypto | 완료, 17건·실패/건너뜀 0; 기존 암호 경계 회귀 |
| bash scripts/test-mariadb.sh bootJar | 완료, 253건·실패/오류/건너뜀 0·50 suite, INTEGRATION_VERIFIED |
| CustomerPortalTest/MariaDbTest | 각각 5건: A/B·무관/수락 전·만료/철회·정지·동시 접수번호·상태 CAS·검색/커서·작성자 삭제 |
| CustomerPortalHttpTest/MariaDbTest | 각각 3건: 실제 HTTP 로그인/CSRF·A/B 자원 ID/QA 혼합·상태 권한·철회·익명 거부와 상속 경계 회귀 |
| 실제 mapped API 경계 | H2/MariaDB 각각 비공개 method/route 96개 익명 401, 변경 63개 CSRF 누락 403 |
| DatabaseMigrationTest | V12→V13·기존 private payload/revision 보존·내부 QA 자동 공개 없음, H2/MariaDB |
| BackupServiceTest/MariaDbTest | 고객 자료 전체 복구·멤버십 초기화·단일 회원 제외·최신 원장의 타 프로젝트 작성자 삭제 재적용 |
| npm run test:browser:entry | 완료, BROWSER_VERIFIED: 익명 root/deep link·Escape/단축키·기존/독립 세션·로그아웃·1365/390px·자동 axe |
| npm run test:browser:customer-portals | 완료, BROWSER_VERIFIED: 실제 UI 프로젝트 개설/초대/수락·A/B 독립 번호·접수/조회/상태/검색·고객 상태 변경 UI 없음·철회·텍스트 XSS 방지·1365/390px 자동 axe |
| npm run test:browser / test:browser:mfa | 완료, 기존 가입/인증·문서/보관함·복구·세션과 회원 MFA, V13 통합 JAR |
| npm run test:browser:quality | 완료, 27개 상태 자동 위반 0·기존 키보드/초점/저장 실패/충돌·세션 만료 복구 |
| npm run test:contrast | 완료, 27개 그룹 중 25개 AA 계산 하한·2개 donut 수동 배경. 기존 흰 원판/색상 기하와 수동 판정은 [통합 근거](phase-three-completion-verification.md#브라우저접근성)를 재사용 |
| npm run test:browser:enhancements | 완료, PWA·정적 캐시/오프라인 비공개·템플릿·탈퇴 회귀 |
| npm run test:backup:cli | 완료, 실제 V13 JAR의 전체/회원 복구·검증·원장/정리 경계 |

초기 진입 회귀는 기존 JAR에서 로그인 창 부재로 실패함을 재현했다. 수정 후 같은 검사를 통과했다.
모바일에서 숨긴 사이드바 프로필을 기다리던 fixture는 데스크톱 전환 후 실제 프로필을 확인하도록 고쳤다.
새 화면의 모달 opener/복귀 초점도 실제 키보드 검사로 보완했다. 전용 URL에서 로그인한 뒤 같은 프로젝트로 진입하는 흐름과 동일 고객의 두 세션 모두 철회 후 차단되는 흐름도 추가 검증했다. 승인된 서버 코드 이후 마지막 공용 초점/CSS 자산은 최종 JAR에서 entry/customer-portals/quality/contrast/PWA를 재검증했다.
서버/인증/MFA/CLI는 동일 서버 클래스의 통과 근거를 재사용하며 변경하지 않은 부하·모든 브라우저를 다시 실행했다고 합산하지 않는다.

## 최종 후보 식별과 산출물

| 대상 | SHA-256 |
|---|---|
| 소스/fixture/빌드 입력 217개 | `f7dc846e5df667562efa22e9909e5525f5e2e52fab7a22b156b9c6e660751f8f` |
| build/libs/DIMPage-0.1.0.jar | `0fe02b834fdc98d0aa288a7bae2480607eac199effc2b6c275ee87f6a5a7e9ce` |

계산 경로/방식은 [기존 후보 정의](phase-three-completion-verification.md#후보와-재현)와 같다. 최종 JAR의 main 클래스/자원 140개가 빌드 결과와 바이트 일치했다.
최종 사용자 흐름 캡처는 build/customer-portal-1365.png·customer-portal-390.png·auth-entry-final.png다. 실제 화면을 열어 프로젝트별 헤더/조회·모바일 표 내부 스크롤과 로그인 화면을 확인했다.
실행 로그·JUnit XML/HTML·자동 접근성 상세·캡처는 로컬 build/customer-portal-evidence에 보존했다. Git 제외 산출물이므로 다른 환경에서는 제공된 runner로 재실행한다.

## 실제 개발 기동

최종 JAR로 dev/file·3000을 기동했다. V13 한 건의 이행 성공과 health ready UP·root/login/고객 JS·포털 로그인용 HTML 200, 익명 /api/me·/api/customer-portals 401을 확인했다.
실제 개발 포트의 새 Chromium 쿠키 컨텍스트에서도 로그인 창이 열리고 가상 프로필/사이드바가 없음을 확인했다. 실제 회원/프로젝트/고객 초대는 fixture로 만들지 않았다.

## 운영·한계

폐쇄 V12 개발 DB/JAR 사본은 data/backups/pre-customer-portals-closed-1796172523이다. 실제 고객/프로젝트/초대는 fixture로 만들지 않는다.
전체 복구는 고객 QA 자료를 보존하되 멤버십을 초기화해 재초대를 요구한다. 단일 회원 복구는 고객 포털/관계/QA를 제외한다.
7일 본 삭제와 최신 원장 재적용은 해당 회원의 타 프로젝트 접수도 제거한다.
원격 CI·Gmail 실발송·외부 보안/실제 보조공학·운영 배포/고객 수용은 이 로컬 판정에 포함하지 않는다.
