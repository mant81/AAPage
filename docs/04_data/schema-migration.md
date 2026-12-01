# 스키마 버전 관리와 데이터 보존

[데이터 모델](README.md)에 속한다.
현재 스키마의 원본은 [Flyway V1](../../src/main/resources/db/migration/V1__initial_schema.sql),
[Flyway V2](../../src/main/resources/db/migration/V2__authentication_devices.sql),
[Flyway V3](../../src/main/resources/db/migration/V3__page_domain.sql),
[Flyway V4](../../src/main/resources/db/migration/V4__calendar_reminders.sql)다.

## 시작과 이행

[DatabaseMigration](../../src/main/java/com/dimpage/DatabaseMigration.java)은 빈 DB에 순차 migration을 적용한다.
기존 Flyway 이력이 있으면 checksum과 적용 이력을 검사한다.
기존 앱 스키마는 dim_users·dim_workspaces를 포함하고 알려진 앱 테이블만 있을 때 버전 0으로 baseline한다.
사용자·워크스페이스의 필수 열 계약도 확인한다.
알 수 없는 기존 테이블·열 계약은 자동 이행을 거부하고 백업·검토를 요구한다.

V1은 기존 인증·워크스페이스 내용을 유지하며 누락된 인증 필드를 추가한다.
V2는 브라우저 기기 해시 테이블과 인증·감사 조회 인덱스를 추가한다.
기존 사용자 ID·이메일·해시·워크스페이스 payload·revision을 변경하지 않는다.
V3는 페이지·스페이스·이력·태그·방문 테이블과 pages_protocol을 추가한다.
DDL은 기존 payload를 보존하며 실제 사용자별 원본 전환은 [첫 접근 이행](../03_architecture/data-evolution-design.md#첫-접근-이행)에서 수행한다.

V4는 사용자별 예약·앱 내 알림 테이블을 추가한다. DDL은 기존 일정/알림 JSON을 바꾸지 않는다.
실제 원본 전환은 [일정·알림 계약](../01_feature/calendar-reminders.md)의 첫 일정 API 접근에서 수행한다.

## 실행과 재실행

Spring SQL 자동 초기화를 Flyway로 전환했다.
checksum 검증을 유지하며 자동 clean을 비활성화한다.
적용된 migration의 내용을 수정하거나 자동 repair로 실패를 덮지 않는다.
수정은 새 migration과 데이터 영향 검토로 진행한다.

새 H2·기존 H2와 격리 MariaDB 11.4에서 초기화·반복 실행·기존 한글 본문·revision·암호문 보존을 검증한다.
관리형 Linux에서는 [격리 검증 스크립트](../../scripts/test-mariadb.sh)를 사용한다.
스크립트는 고정 digest의 테스트 DB를 만들고 자체 생성한 자원만 정리한다.

## 백업과 되돌리기

DDL 적용 전 앱 쓰기를 중지하고 개발 H2는 닫힌 DB 파일을 복사한다.
실제 DB는 일관된 DB 백업·복구 절차를 준비한 뒤 적용한다.
실패 시 자동 삭제나 downgrade를 수행하지 않는다.
복구는 함께 검증한 앱·DB 백업 쌍을 사용해야 하며 보관함 v2를 읽지 못하는 이전 클라이언트와의 조합을 피한다.
실제 운영 암호화 백업·복구 훈련은 [출시 계획](../10_test/release-verification-plan.md)의 대상이다.
