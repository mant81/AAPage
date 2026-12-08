# 현재 재개 위치

[프로젝트 관리](README.md)에 속한다. 2026-12-08 KST 기준이다.

## 기준과 미커밋 상태

검증 시작 시 HEAD가 없던 work 브랜치의 전체 untracked 작업을 보존했다. 단일 작성자가 구현/검증했으며 Git 전달 대상은 origin의 main이다. 현재 커밋/원격 상태는 Git 기록으로 확인한다.
현재 변경은 fb70c17 이후의 단일 작성자 작업 트리다. 최신 소스/앱 후보와 검토 결함 수정은 [일정 검토 결함 검증](../10_test/calendar-review-fixes-verification.md)이 소유한다. 이전 화면 기본값 개선은 [범위 화면 검증](../10_test/calendar-scope-improvement-verification.md)을 따른다. 개발 사본 도구의 검증은 [도구 검증](../10_test/development-checkpoint-verification.md), 기존 기능 범위는 [반복·가져오기 후속 검증](../10_test/phase-four-refinement-verification.md)을 따른다. 기존 담당자/통계 검사는 [계정 검증](../10_test/customer-qa-accounts-verification.md)을 재사용한다. 이전 Phase 3 부하/운영 근거는 [통합 검증](../10_test/phase-three-completion-verification.md)에 보존한다.
스키마는 V14이다. 실제 데이터/회원/역할/키를 테스트에 사용하지 않았으며 V12→V13 전 닫힌 개발 사본을 보존했다.

## 읽기와 다음 작업

[Phase 3 결과](phase-three-status.md)와 [외부 게이트](../10_test/phase-three-completion-verification.md#외부-게이트와-인계)를 읽는다.
Phase 0~2와 지정 Phase 4 웹 기능을 보존하면서 대량 계층 UI·대비/QA 표·가입 동의/고지·자동 사본/선택 복구·키 회전·지표/health·로컬 배포를 보완했다.
완료된 로컬 검사와 추가 브라우저/실제 보조공학·외부 보안/운영 수용을 구분한다. 전체 Phase 3·4는 미완료다.
탈퇴는 즉시 차단·7일 본 삭제·백업 최대 35일, 공유는 수락한 회원의 선택 페이지 열람/편집·충돌 초안 보존·보관함 공유 금지다.
운영 주체 최석순·대한민국·mant@nate.com을 반영했으며 실제 법적 검토/수탁·국외 이전은 남아 있다.
AI·연동·네이티브는 별도 사양, 배포는 로컬 우선이다. Gmail 실계정 테스트는 계정 등록 시점으로 이연한다.

## 미확정 항목

| 항목 | 다음 조치·영향 |
|---|---|
| Firefox/WebKit 다운로드 | Cloud 설정 초안의 cdn.playwright.dev / playwright.download.prss.microsoft.com 허용을 검토/저장/게시 후 설치·실제 engine runner 실행. 현재 403 차단 |
| 실제 보조공학/장치·외부 보안 수용 | OS IME·화면 읽기·장기 키/복구·독립 침투 검토 결과 필요 |
| 운영 키/감사·백업·연속 독립 원장 | 실제 매체/키·35일 만료·RPO/RTO·실제 원본 상실 복구와 장기 관측 필요 |
| 공개 고지·운영 환경/배포·CI·고객 수용 | 실제 처리/수탁·라이선스 검토·인프라/TLS·권한/수용 근거 필요, 로컬 우선 유지 |
| Gmail/외부 푸시 | 계정 추가 후 실제 메일/브라우저 전달 확인 |

## 인계와 확인

개발 앱은 최종 JAR로 JDK 25·dev/file·포트 3000에 재기동해 health/공개 자산 200·익명 API 401을 확인했다. 최종 기동 근거는 [일정 검토 결함 검증](../10_test/calendar-review-fixes-verification.md#개발-실행과-남은-범위)을 따른다.
실제 관리자 역할·관리자/회원 MFA·VAPID/저장/백업 키를 등록하지 않았다.
새 로컬 키/configtree와 운영/복구 명령은 [운영 절차](../06_iac/operations-runbook.md)가 소유한다.
프로세스는 환경 재시작 후 다시 시작해야 하며 실행 중인 JAR를 재빌드하지 않는다.
페이지·일정·알림의 원본 전환은 각 API 첫 접근에서 수행한다.

백업 도구 도입 전 닫힌 V12 사본은 data/backups/pre-backup-maintenance-closed-1796021586이다.
이 사본은 새 관리형 암호화 저장소가 아닌 기존 수동 개발 사본으로 별도 보관한다.
V12 도입 전 닫힌 V11 백업은 data/backups/pre-web-push-closed-1796019199이다.
V7~V11 도입 전 닫힌 개발 DB 백업은 data/backups/pre-phase-three-four-closed-1796017081이다.
기존 V6 닫힌 개발 DB 백업은 data/backups/admin-operations-v6-closed-1796006440다.
V6 이행 전 기준은 기존 V5 닫힌 백업 data/backups/pre-interaction-quality-closed-1796003360다.
새 이행 전 사본 시도의 잠금 오류로 별도 pre-admin 백업은 생성하지 않았으며 이를 이행 전 백업으로 주장하지 않는다.
데이터 이동 도입 이전 백업은 data/backups/pre-data-transfer-closed-1796001421다.
보관함/포스트잇 도입 이전 백업은 data/backups/pre-private-workspace-closed-1795682149다.
일정 도입 이전 백업은 data/backups/pre-calendar-closed-1795680209다.
업무 연결 이전 백업은 data/backups/pre-task-linking-closed-1795677549다.
Phase 1 이전 백업은 data/backups/pre-phase-one-closed-1795671008이다.
기존 닫힌 DB 백업은 data/backups/pre-flyway-closed-1795656767이다.
unverified-open-db-copy 접두사의 사본은 복구 기준에서 제외한다.

## 로그인 진입·고객 QA 포털

지정 로컬 구현/검증은 [완료 근거](../10_test/customer-portal-verification.md)를 따른다. 비로그인 샘플 화면을 제거했고 프로젝트별 URL·수락한 고객의 접수/조회·소유자 상태/초대 관리와 A/B 서버 격리를 추가했다.
개인 페이지/보관함 정책은 유지한다. 실제 개발 DB는 닫힌 V12 DB/JAR 사본 data/backups/pre-customer-portals-closed-1796172523을 보존한 뒤 V13으로 기동했다.
현재 커밋 여부는 Git 상태로 확인한다. 다음은 기존 외부 Phase 3 게이트 또는 별도 확정한 기능 범위를 진행한다.

## 고객 담당자 계정·요청자 통계 보완

지정 로컬 기능과 검증은 **완료**다. 여러 담당자 이메일 일괄 초대·본인 가입/인증·이름/이메일 확인·소유자 전용 기간/상태/유형/일별 통계와 요청자 목록 필터를 제공한다.
최종 후보/259건 서버·브라우저·백업/기동 근거는 [계정·통계 검증](../10_test/customer-qa-accounts-verification.md)에 연결한다. 기존 개인/프로젝트 격리와 탈퇴 정책은 유지한다.
V14로 dev/file·3000 기동을 확인했다. 닫힌 V13 DB 사본은 data/backups/pre-qa-accounts-closed-1796178015이며 해당 사본에는 이전 V13 실행 JAR가 없다. 복구 시 실행물/스키마 대응 검증이 필요하다.
실제 초대는 앱 내 목록/전용 URL이며 Gmail 실발송은 기존 계정 등록 시점의 이연을 유지한다.

## 반복·가져오기 후속 범위

이후 발생부터 수정/삭제·월말/DST 기준/이전 예외 보존·잔여 횟수·전달 표식 계승, 가져오기 개별/전체 선택/일괄 정책·100개 분할 표시·혼합 참조/전체 롤백의 지정 로컬 범위는 [후속 검증](../10_test/phase-four-refinement-verification.md)을 따른다.
빌드 전 V14 닫힌 DB와 기존 JAR를 함께 보존한 사본은 data/backups/pre-phase-four-refinement-closed-1796600288이다. 기존 V13 사본의 실행물 누락을 소급 해소한 것은 아니다.
새 구간 JSON을 이전 JAR에서 해석하도록 보장하지 않는다. 되돌릴 때는 대응하는 DB/JAR를 함께 격리 검증해야 한다.
전체 Phase 3·4는 외부 게이트와 별도 사양 범위가 남아 미완료다. 현재 범위의 남은 인계는 [실행 계획](phase-four-refinement-plan.md)을 따른다.

## 개발 사본 도구

닫힌 H2와 JAR의 신규 사본 생성/검증 CLI는 [운영 계약](../06_iac/backup-recovery.md#개발-사본-cli)·[검증](../10_test/development-checkpoint-verification.md)을 따른다. 도구 검사에 실제 개발 DB/키를 사용하지 않는다. 운영 경계는 [도구 인계](development-checkpoint-plan.md)와 기존 외부 게이트를 따른다.

## 일정 검토 결함 수정

시간대/시각 전체 수정의 구간 경계 보존·반복 규칙 변경의 구간 첫 발생 기준·종일 미입력 종료일 보완과 직접 입력 보존은 [현재 검증](../10_test/calendar-review-fixes-verification.md)을 따른다. 최근 빌드 전 DB/JAR 사본은 data/backups/pre-following-month-phase-closed-1796730000이다. 이후 범위의 시각/기간/시간대 변경도 원래 월말 위상을 보존한다. 다음 재개 범위는 [결함 수정 인계](calendar-review-fixes-plan.md)와 기존 WBS다.
