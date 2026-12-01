# 요구사항별 구현·검증 추적 보고서

[단계별 진척도 보고서](IMPLEMENTATION.md)와 같은 기준의 보존 보고 산출물이다.
현재 Phase 3의 NFR-01~10·FR-AUTH-06/FR-DATA-04~05·운영 경계 판정은
[Phase 3 결과](phase-three-status.md)와 [통합 검증](../10_test/phase-three-completion-verification.md)에 연결한다.
Phase 2 후속 판정은 [Phase 2 결과](phase-two-status.md)와
[내보내기·가져오기 검증](../10_test/data-transfer-verification.md)을 따른다.
아래 표는 기존 기준 시점의 보존 보고이며 최신 완료 판정으로 합산하지 않는다.

원문 [PRD](../01_feature/PRD.md)의 FR 식별자별로 현재 구현과 남은 WBS를 연결한다.
설계 링크는 현재 개요·관찰 계약이며 상세 설계가 미확정인 부분은 [WBS](wbs.md)와 [미확정 항목](current-work.md#미확정-항목)을 따른다.

구현됨은 구현의 존재를 뜻하며 해당 요구사항 전체의 DONE·고객 수용·운영 배포 판정을 포함하지 않는다.
검증 열의 부분 통합 근거는 [기존 서버 테스트](../10_test/verification-results.md#서버-자동-검증)의 제한된 범위다.
그 밖의 구현은 이번 코드 확인과 기존 관찰을 근거로 하며 필수 검증이 남아 있다.

| PRD 요구사항 | 단계 | 구현 분류 | 소유 설계·계약 | 남은 WBS | 검증 범위 |
|---|---|---|---|---|---|
| FR-AUTH-01 | Phase 0 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#smtp) | 부분 통합 근거 |
| FR-AUTH-02 | Phase 0 | 구현됨 | [소유 정의](../09_security/README.md) | [작업](wbs.md#auth) | 부분 통합 근거 |
| FR-AUTH-03 | Phase 0 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#auth) | 부분 통합 근거 |
| FR-AUTH-04 | Phase 0 | 구현됨 | [소유 정의](../09_security/README.md) | [작업](wbs.md#auth) | 부분 통합 근거 |
| FR-AUTH-05 | Phase 0 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#auth) | 부분 통합 근거 |
| FR-AUTH-06 | Phase 3 | 로컬 기능 완료 | [탈퇴 계약](../01_feature/account-retention.md) | [검증](../10_test/web-enhancement-verification.md) | 법적/백업 운영 검증 남음 |
| FR-AUTH-07 | Phase 0 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#auth) | 부분 통합 근거 |
| FR-AUTH-08 | Phase 0 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#auth) | 필수 검증 남음 |
| FR-ISO-01 | Phase 0 | 구현됨 | [소유 정의](../09_security/README.md) | [작업](wbs.md#auth) | 부분 통합 근거 |
| FR-ISO-02 | Phase 0 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#auth) | 부분 통합 근거 |
| FR-ISO-03 | Phase 0 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#auth) | 부분 통합 근거 |
| FR-ISO-04 | Phase 3 | 로컬 기능 완료 | [운영자 접근](../09_security/admin-access.md) | [결과](../10_test/admin-operations-verification.md) | 실제 운영자/키 운영·외부 검증 남음 |
| FR-ISO-05 | Phase 0 | 범위 준수 | [소유 정의](../09_security/README.md) | [작업](wbs.md#auth) | 범위 정책 확인 |
| FR-PAGE-01 | Phase 1 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#spaces) | 필수 검증 남음 |
| FR-PAGE-02 | Phase 1 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#spaces) | 필수 검증 남음 |
| FR-PAGE-03 | Phase 1 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#spaces) | 필수 검증 남음 |
| FR-PAGE-04 | Phase 1 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#spaces) | 필수 검증 남음 |
| FR-PAGE-05 | Phase 1 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#spaces) | 부분 통합 근거 |
| FR-PAGE-06 | Phase 1 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#spaces) | 필수 검증 남음 |
| FR-PAGE-07 | Phase 1 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#spaces) | 필수 검증 남음 |
| FR-EDIT-01 | Phase 1 | 부분 구현 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#editor) | 필수 검증 남음 |
| FR-EDIT-02 | Phase 1 | 부분 구현 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#revision) | 부분 통합 근거 |
| FR-EDIT-03 | Phase 1 | 부분 구현 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#revision) | 필수 검증 남음 |
| FR-EDIT-04 | Phase 1 | 부분 구현 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#search) | 필수 검증 남음 |
| FR-EDIT-05 | Phase 1 | 부분 구현 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#editor) | 필수 검증 남음 |
| FR-TASK-01 | Phase 2 | 부분 구현 | [소유 정의](../05_api/README.md) | [작업](wbs.md#tasks) | 필수 검증 남음 |
| FR-TASK-02 | Phase 2 | 미착수 | [소유 정의](../05_api/README.md) | [작업](wbs.md#tasks) | 필수 검증 남음 |
| FR-TASK-03 | Phase 2 | 구현됨 | [소유 정의](../05_api/README.md) | [작업](wbs.md#tasks) | 필수 검증 남음 |
| FR-TASK-04 | Phase 2 | 미착수 | [소유 정의](../05_api/README.md) | [작업](wbs.md#tasks) | 필수 검증 남음 |
| FR-CAL-01 | Phase 2 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#calendar) | 필수 검증 남음 |
| FR-CAL-02 | Phase 2 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#calendar) | 필수 검증 남음 |
| FR-CAL-03 | Phase 2 | 미착수 | [소유 정의](../04_data/README.md) | [작업](wbs.md#calendar) | 필수 검증 남음 |
| FR-CAL-04 | Phase 2 | 미착수 | [소유 정의](../04_data/README.md) | [작업](wbs.md#calendar) | 필수 검증 남음 |
| FR-VAULT-01 | Phase 2 | 구현됨 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-VAULT-02 | Phase 2 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-VAULT-03 | Phase 2 | 구현됨 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-VAULT-04 | Phase 2 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-VAULT-05 | Phase 2 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-VAULT-06 | Phase 2 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-VAULT-07 | Phase 2 | 미착수 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-VAULT-08 | Phase 2 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-VAULT-09 | Phase 2 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-VAULT-10 | Phase 2 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-VAULT-11 | Phase 2 | 부분 구현 | [소유 정의](../09_security/README.md) | [작업](wbs.md#vault) | 필수 검증 남음 |
| FR-STICKY-01 | Phase 2 | 구현됨 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#sticky) | 필수 검증 남음 |
| FR-STICKY-02 | Phase 2 | 구현됨 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#sticky) | 필수 검증 남음 |
| FR-STICKY-03 | Phase 2 | 부분 구현 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#sticky) | 필수 검증 남음 |
| FR-STICKY-04 | Phase 2 | 부분 구현 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#sticky) | 필수 검증 남음 |
| FR-STICKY-05 | Phase 2 | 구현됨 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#sticky) | 필수 검증 남음 |
| FR-STICKY-06 | Phase 2 | 범위 준수 | [소유 정의](../02_screen/README.md) | [작업](wbs.md#sticky) | 범위 정책 확인 |
| FR-NOTI-01 | Phase 2 | 미착수 | [소유 정의](../03_architecture/README.md) | [작업](wbs.md#reminders) | 필수 검증 남음 |
| FR-NOTI-02 | Phase 2 | 부분 구현 | [소유 정의](../03_architecture/README.md) | [작업](wbs.md#inbox) | 필수 검증 남음 |
| FR-NOTI-03 | Phase 4 | 후속 P1 | [소유 정의](../03_architecture/README.md) | [작업](wbs.md#push) | 필수 검증 남음 |
| FR-NOTI-04 | Phase 4 | 후속 P1 | [소유 정의](../03_architecture/README.md) | [작업](wbs.md#push) | 필수 검증 남음 |
| FR-NOTI-05 | Phase 2 | 부분 구현 | [소유 정의](../03_architecture/README.md) | [작업](wbs.md#inbox) | 필수 검증 남음 |
| FR-NOTI-06 | Phase 2 | 미착수 | [소유 정의](../03_architecture/README.md) | [작업](wbs.md#reminders) | 필수 검증 남음 |
| FR-SEARCH-01 | Phase 1 | 부분 구현 | [소유 정의](../03_architecture/README.md) | [작업](wbs.md#search) | 필수 검증 남음 |
| FR-SEARCH-02 | Phase 1 | 부분 구현 | [소유 정의](../03_architecture/README.md) | [작업](wbs.md#search) | 필수 검증 남음 |
| FR-SEARCH-03 | Phase 1 | 부분 구현 | [소유 정의](../03_architecture/README.md) | [작업](wbs.md#search) | 필수 검증 남음 |
| FR-SEARCH-04 | Phase 1 | 부분 구현 | [소유 정의](../03_architecture/README.md) | [작업](wbs.md#search) | 필수 검증 남음 |
| FR-DATA-01 | Phase 2 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#export) | 필수 검증 남음 |
| FR-DATA-02 | Phase 2 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#export) | 필수 검증 남음 |
| FR-DATA-03 | Phase 2 | 부분 구현 | [소유 정의](../04_data/README.md) | [작업](wbs.md#export) | 필수 검증 남음 |
| FR-DATA-04 | Phase 3 | 로컬 기능 완료 | [탈퇴 계약](../01_feature/account-retention.md) | [검증](../10_test/web-enhancement-verification.md) | 법적 검토·외부 백업 만료 남음 |
| FR-DATA-05 | Phase 3 | 로컬 CLI 완료·운영 미완료 | [백업/복구 계약](../06_iac/backup-recovery.md) | [검증](../10_test/backup-recovery-verification.md) | 주기·별도 매체/연속 원장·실제 키/운영 복구 남음 |

Phase 1 이후 페이지 요구사항의 현재 근거는 [핵심 페이지 검증](../10_test/phase-one-verification.md)에서 확인한다.

## NFR와 사용자 시나리오

NFR-01~10의 목표와 계획은 [비기능 정의](../08_nonfunctional/README.md)에 연결한다.
NFR-02/03/06의 지정 로컬 저장/검색·동시 CAS·초안 복구 근거는 [동시 부하 검증](../10_test/phase-three-load-verification.md)에 연결하며 전체 수용으로 확장하지 않는다.
NFR-03/09의 활성 비율별 앱 내 알림/배치 설정·취소·중복 근거는 [알림 부하 검증](../10_test/reminder-load-verification.md)에 연결하며 운영 주기/장애 부하·외부 전달은 미완료다.
UC-01~09의 통합 완료 기준은 [출시 검증 계획](../10_test/release-verification-plan.md)에 연결한다.
현재 어느 UC에도 전체 공개 출시 검증·고객 수용 완료 판정을 부여하지 않았다.
