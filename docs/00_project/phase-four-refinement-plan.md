# 반복 일정·가져오기 후속 인계

[프로젝트 관리](README.md)에 속한다. 확정한 범위는 [이후 일정 계약](../01_feature/calendar-reminders.md#이후-일정-범위)과 [충돌 정책](../01_feature/data-transfer.md#충돌-항목의-개별일괄-정책), 완료 판정/실행물은 [후속 검증](../10_test/phase-four-refinement-verification.md)이 소유한다. 미커밋 변경을 보존하고 단일 작성자로 진행한다.

## 남은 작업

- [외부 게이트](../10_test/phase-three-completion-verification.md#외부-게이트와-인계)의 실제 브라우저/장치·운영/수용 근거가 준비되면 해당 후보를 검증한다. Gmail 실계정은 기존 이연을 유지한다.
- AI/연동/네이티브·조직/실시간 병합 등은 [후속 WBS](wbs.md#후속-개선)의 별도 사양을 확정한 뒤 구현한다.

DDL은 V14이며 일정 JSON 구간 확장을 이전 실행물이 해석하지 못한다. 대응 DB/JAR를 함께 보존·격리 확인하는 [복구 경계](../06_iac/backup-recovery.md#반복-구간과-대응-실행물)를 유지한다. 전체 Phase 3·4 완료나 공개 운영 승인을 로컬 완료로 대신하지 않는다.
