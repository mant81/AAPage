# 현재 재개 위치

[프로젝트 관리](README.md)에 속한다. 2026-12-01 KST 기준이다.

## 기준과 미커밋 상태

검증 시작 시 HEAD가 없던 work 브랜치의 전체 untracked 작업을 보존했다. 단일 작성자가 구현/검증했으며 Git 전달 대상은 origin의 main이다. 현재 커밋/원격 상태는 Git 기록으로 확인한다.
현재 소스/JAR 식별과 실행 근거는 [Phase 3 통합 검증](../10_test/phase-three-completion-verification.md)이 소유한다.
스키마는 V12이며 실제 데이터/회원/역할/키를 테스트에 사용하지 않았다.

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

개발 앱은 최종 JAR로 JDK 25·dev/file·포트 3000에 재기동해 health/공개 자산 200·익명 API 401을 확인했다. 최종 기동 근거는 [통합 검증](../10_test/phase-three-completion-verification.md)을 따른다.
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
