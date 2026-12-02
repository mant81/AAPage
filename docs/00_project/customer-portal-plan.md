# 로그인 진입·프로젝트별 고객 QA 실행

[프로젝트 관리](README.md)에 속한다. 기준은 [고객 QA 계약](../01_feature/customer-qa-portals.md)과 비로그인 화면의 인증 경계다.
지정 로컬 구현과 검증은 **완료**이며 [검증 결과](../10_test/customer-portal-verification.md)에 인계했다.

변경 범위는 app.js/app.css·service-worker·진입 템플릿/보안 allowlist·고객 포털 Java/SQL V13·탈퇴/사본·브라우저/HTTP·CI 및 소유 문서다.
단일 작성자로 기존 작업을 보존했고 실제 고객 계정/키를 테스트에 사용하지 않았다.
V13 이행 전 정지 상태의 개발 DB와 V12 JAR를 data/backups/pre-customer-portals-closed-1796172523에 바이트 검증해 보존했다.
격리 H2/MariaDB 검증 후 최종 JAR로 실제 로컬 앱을 dev/file·3000에 기동했다.

## 다음 적용

실제 프로젝트 소유자는 고객 QA 포털 메뉴에서 자신의 프로젝트를 개설하고 여러 담당자의 개인 이메일을 초대한다. 미가입자는 본인 가입/인증 후 수락한다. 실제 고객 수락·운영 수용은 제품 사용자/책임자가 확인한다.
고객 QA의 실메일 알림·첨부/조직 기능을 개인 공유와 자동 연결하지 않는다. 추가 범위가 필요하면 권한/보존/수용 계약을 별도로 정한다.
기존 Phase 3 외부 게이트는 [WBS](wbs.md#공개-출시-준비)를 유지하며 이 로컬 기능 완료로 외부 보안/법적/운영 수용을 대체하지 않는다.

담당자 다중 초대·요청자 통계의 현재 구현/검증은 [후속 결과](../10_test/customer-qa-accounts-verification.md)에 인계했다.
