# Phase 3 백업·복구 실행

[프로젝트 관리](README.md)에 속한다. 입력은 [백업/복구 계약](../06_iac/backup-recovery.md)과 [WBS](wbs.md#backup)다.
현재 Git HEAD가 없고 전체 소스·docs·하네스가 이전부터 untracked인 단일 작성자 작업 트리다. 기존 구현을 보존한다.

구현 범위는 별도 CLI의 암호화 전체 DB/원장 사본·35일 보존 계획/삭제·새 격리 DB 복원과 보안 재초기화다.
기존 개발 DB/사본 삭제·실제 키 읽기/등록·실제 회원 복구·운영 배포는 수행하지 않는다.
Spring 비웹 maintenance 모드에서 HTTP와 예약 작업을 끄고 현재 인증/페이지/UI 동작은 유지한다.
수정 경로는 Java 백업/codec/CLI·보안 chain 조건/스케줄 구성·Gradle mainClass·관련 docs/검증·실행 wrapper다.
DB 마이그레이션이나 기존 테이블 변경은 필요하지 않다.

순서는 암호문 저장소/무결성 → 일관된 데이터 codec → 빈 대상 복구/삭제 원장/보안 초기화 → CLI → 지정 검증/문서 갱신이다.
검증은 Gradle H2/격리 MariaDB에서 실제 행/관계·기한·키/변조·트랜잭션 롤백·원장 최신성·사전 계획과 소유권 거부를 관찰한다.
CLI는 실제 JAR/새 fixture DB로 실행해 웹 서버/예약 작업 없음과 원본 DB 보호를 확인한다.
서버/브라우저 변경 영향은 비웹 구성이 기존 HTTP 인증·관리자/MFA·탈퇴·개인 UI를 바꾸지 않는지 기존 검사를 재사용한다.

완료는 지정 로컬 기능/검증만 뜻한다. 연속/별도 매체 원장·운영 키/백업 주기·RPO/RTO·외부 수용은 별도로 미완료다.


## 완료 범위와 다음 실행

현재 로컬 기능/지정 검증은 [검증 결과](../10_test/backup-recovery-verification.md)에 연결한다.
로컬 자동 주기/상태·회원 선택 격리 복구는 [통합 검증](../10_test/phase-three-completion-verification.md)에서 완료했다. 실제 독립 매체·연속 원장·키 운영·개인 단위 운영 복구는 미완료다. 다음 실행은 [WBS](wbs.md#backup)의 운영 범위를 구체화한다.
추가 초기 성능 측정은 [조건과 후속 부하](../08_nonfunctional/performance-baseline.md)를 따르며 전체 성능 수용으로 확장하지 않는다.
