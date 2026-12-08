# 데이터 모델과 무결성

[전체 문서 개요](../README.md)로 돌아간다.
현재 SQL 정의는 [Flyway migration](schema-migration.md)이 소유한다.
목표 관계는 [PRD 6절](../01_feature/PRD.md)의 제안을 기능 무결성 요구와 함께 검토한다.

## 실제 저장 구조

| 테이블 | 핵심 데이터 | 보호·무결성 |
|---|---|---|
| dim_users | 이메일·이름·Argon2id 해시·인증 시각·상태·세션 버전 | 이메일 유일성, 회원 상태 확인 |
| dim_workspaces | 소유자·revision·JSON payload | 사용자 FK, 소유자별 하나, SQL 조건부 갱신 |
| dim_auth_tokens | 토큰 해시·소유자·용도·만료·사용 시각 | 사용자 FK, 용도·만료·일회용 검사 |
| dim_auth_devices | 소유자·브라우저 쿠키 해시·최근 로그인 | 사용자 FK와 복합 PK |
| dim_spaces | owner·ID·이름·색상·position·revision·deleted_group | workspace FK·복합 PK |
| dim_pages | owner·ID·space·parent·본문/JSON·revision·position·삭제 그룹 | owner/space 부모 FK·조건부 갱신 |
| dim_page_revisions | 페이지별 revision·JSON·시각 | 페이지 FK·복합 PK·동일 트랜잭션 |
| dim_page_tags | 페이지별 정규화 태그 | 페이지 FK·복합 PK |
| dim_page_visits | 최근 방문 시각 | 페이지 FK·소유자별 최근 20개 조회 |
| dim_reminders | 소유자·전달 키·대상·발생·UTC 예약/다음 시도·상태·실패 횟수 | workspace FK·복합 PK·행 잠금 |
| dim_notifications | 소유자·알림 JSON·예약 참조·생성/읽음 시각 | workspace/예약 복합 FK·예약별 유일성 |
| dim_audit | 동작·소유자·시각 | 본문·비밀값 기록 제외 |

워크스페이스 payload의 schemaVersion은 1이며 전환 프로토콜은 pages_protocol로 별도 관리한다.
페이지 protocol 2 전환 직후에는 tasks·events·notifications·vault 및 UI 연결 데이터가 payload에 남는다.
일정 API의 calendarProtocol/notificationProtocol 전환 후 notifications는 관계형 원본으로 이동한다.
페이지 JSON schemaVersion은 1이며 Tiptap 지원 노드·속성을 검증한다.
제목은 200자, 본문은 1,000,000자, 문서 JSON은 1,500,000자 이하이며 태그는 소문자 정규화 후 80자씩 최대 30개다.
페이지의 owner·space·parent는 본문 PATCH로 교체할 수 없고 구조 API에서만 갱신한다.
연결 업무·일정의 page는 metadata 저장 시 활성 소유 페이지로 검사한다.
내부 링크는 안정적 페이지 ID를 사용하며 다른 사용자 대상 링크 생성을 거부한다.
삭제된 본인 페이지의 기존 링크는 유지되며 열 때 404다.
메타데이터 객체 전체의 관계형 FK·일정 고유성은 후속 도메인 이행 대상이다.

## 데이터 이행과 생명주기

현재 스키마 버전과 기존 H2·MariaDB 보존 이행은 [스키마 이행](schema-migration.md)을 따른다.
기본 워크스페이스는 가입 트랜잭션에서 서버가 생성하고 기본 스페이스와 빈 도메인 컬렉션을 저장한다.
보관함 v1·v2 암호문 형식은 서버에서 검사한다.

개별 페이지·도메인 이행은 [전환 경계](../03_architecture/data-evolution-design.md)를 따른다.
예약/알림의 운영 보존·내보내기 만료·운영 백업 모델은 후속 설계가 필요하다.
사용자 삭제 시 인증·감사·백업의 보존 규칙도 확정해야 한다.

## 업무 전환과 연결

업무는 아직 workspace payload.tasks에 저장하며 첫 업무 API 접근에 taskProtocol=2로 전환한다.
기존 ID·내용·알려지지 않은 이전 필드를 보존하고 revision·설명·체크리스트 등의 기본 필드를 추가한다.
과거 완료 시각이 없는 완료 업무는 completedAt=null을 유지한다. 중복된 이전 ID는 원본을 바꾸지 않고 전환을 거부한다.
업무 CRUD는 owner workspace 잠금과 업무별 revision을 적용한다.
전환 후 metadata PUT으로 업무 원본이나 전환 표시를 바꿀 수 없다.
전체 메타데이터의 2,000,000자 제한을 업무 API와 문서 연결 갱신에도 적용한다.

체크 항목의 itemId는 문서 JSON에 저장한다. 새 항목·붙여넣기의 중복/유효하지 않은 ID는 편집기에서 새 ID로 바꾼다.
같은 문서의 중복 itemId는 서버에서 거부하며 동일 page/itemId에 업무는 하나만 등록한다.
상태·제목 동기화, 원본 삭제·업무 삭제·휴지통 복원은 [업무 규칙](../01_feature/task-linking.md)을 따른다.
업무 관계형 테이블과 DB FK·확장 가능한 색인은 후속 데이터 개선 대상이다.

## 일정과 예약 원본

일정 정의·개별 발생 예외는 payload.events에서 개별 revision으로 관리한다.
firstOccurrence는 반복 기준 localStart와 별개인 구간의 첫 원래 발생 날짜다. 없는 기존 항목은 startDate를 사용한다. count는 이 구간에서 센다. 중간 분리는 원본 종료/예외를 줄이고 이후 구간을 새 ID로 추가한다. JSON 확장이며 DDL은 V14를 유지한다.
분리 전 DELIVERED/INHERITED 예약의 해당 발생은 새 구간에 INHERITED 표식으로 계승한다. 표식은 재발송/전달 건수 증가 없이 유지하며 알림 행을 복제하지 않는다.
calendarProtocol=2·notificationProtocol=2는 일정 API에서 사용자별 원본 전환을 표시한다.
기존 알림의 JSON·ID·읽음 상태를 보존하며 시각이 불명확하면 원본의 미확정 상태를 유지한다.
중복 ID·잘못된 원본은 전체 트랜잭션을 취소한다.
예약의 발생/예약/다음 시도, 알림의 생성/읽음 시각은 UTC epoch milliseconds BIGINT로 저장해 DB 세션 시간대 차이를 피한다.
예약 대상은 JSON 리소스이므로 서비스에서 소유권·활성 페이지·현재 발생을 다시 검증한다.
전달 상태와 알림 삽입은 한 트랜잭션이며 owner/reminder_id 유일성으로 재시작·동시 작업자의 중복을 막는다.
잠금 순서는 workspace→예약이다. 전달된 알림·예약의 운영 보존 기간은 출시 전 별도 결정 대상이다.

## 보관함 참조와 포스트잇

페이지 JSON과 페이지 이력의 vaultRefs는 최대 50개의 소문자 UUID 배열이다.
항목 메타데이터·범주·사용자 필드·UUID의 실체는 암호화된 vault payload에만 존재한다.
서버는 불투명 참조 형식만 검사하며 다른 소유자의 보관함을 조회하지 않는다.
기존 페이지에 필드가 없으면 빈 배열로 취급한다. DDL 버전은 V4를 유지한다.
페이지 복사·휴지통 복원·버전 복원은 참조 ID를 보존하며 항목을 복제하지 않는다.
stickyView는 page·x·y·width·height·color·restore를 저장한다. 본문·비밀값은 포함하지 않는다.

## 이동식 사본과 임시 처리 상태

파일 계약은 [내 데이터 이동](../01_feature/data-transfer.md)이 소유한다.
JSON manifest의 data는 활성 spaces/pages/tasks/events와 선택적 암호문 vault다.
페이지 과거 버전·휴지통·회원·알림·환경 설정은 복원 원본에 포함하지 않는다.
참조 재매핑은 사본 모드의 공간/페이지/업무/일정 ID와 반복 예외의 페이지 ID에 적용한다.
문서 체크 항목 itemId는 페이지 내부 식별자로 유지한다. 혼합 정책은 컬렉션/원본 ID별 사본 매핑과 건너뛴 수를 준비하고 서버 임시 payload에 저장한다. 구간 반복 firstOccurrence도 이동식 사본에 보존한다.

Flyway V5의 dim_data_transfers는 owner_id/id 복합 PK와 workspace FK를 갖는다.
kind/state·토큰 SHA-256·생성/만료 UTC epoch ms·대상 버전 SHA-256·임시 payload·영수증 JSON을 저장한다.
대상 지문은 workspace revision 및 활성/휴지통 공간·페이지 ID/revision/group을 포함하고
방문 시각·알림 전달 기록은 제외한다. 페이지/업무/일정/보관함/설정 변경은 지문에 반영된다.
원시 토큰·로그인 비밀번호·파일 암호·복호화한 보관함 항목은 저장하지 않는다.
READY는 준비됨, DOWNLOADED는 소비된 내보내기, APPLIED는 성공한 복원,
FAILED는 검증/확정 실패, EXPIRED는 만료다. 소비/실패는 payload를 비우고 만료 청소는 최대 60초 간격이다.
영수증은 재시도와 실패 확인을 위해 7일 보관하며 최근 조회는 사용자별 최대 20건이다.

## 운영 권한과 MFA

Flyway V6는 dim_users.status_revision을 추가하며 기존 사용자는 0에서 시작한다.
정지/재활성화는 해당 버전 CAS와 session_version 증가를 같은 트랜잭션으로 처리한다.
dim_admin_roles는 owner_id PK/FK, 역할/enabled/revision, 활성·등록 대기 MFA 암호문,
대기 세션 해시/만료, 마지막 counter, 실패 횟수/잠금 만료와 생성 시각을 갖는다.
마이그레이션은 실제 운영자 행을 생성하지 않는다.
dim_admin_recovery는 owner_id/code_hash 복합 PK와 역할 FK 및 used_ms로 일회용 사용을 추적한다.
dim_admin_audit는 UUID, actor/target ID, 고정 action/outcome/reason_code, UTC epoch ms만 기록한다.
감사에는 본문·검색어·비밀번호·MFA seed/암호문·원시 복구 코드를 저장하지 않는다.
대상 회원 상태 작업은 회원 행→역할 행 순서로 잠그고 운영자 대상 변경을 재확인한다.
역할 행과 복구 코드의 향후 삭제는 별도 탈퇴/보존 정책 확정 시 함께 다뤄야 한다.
암호·키 및 운영 미확정 사항은 [운영자 접근](../09_security/admin-access.md)을 따른다.

## 탈퇴·웹 개선 스키마

- V7 dim_deletion_ledger: 회원 UUID PK, 요청/삭제 예정/실제 삭제 epoch ms. FK 없이 별도 보존하며 본 데이터 복원 뒤 재적용한다.
- V8 dim_templates: owner/id PK와 workspace FK, revision·허용 사본 JSON·updated_ms. 원본 페이지/보관함 참조를 저장하지 않는다.
- V9 dim_page_shares: UUID PK, owner/page/member 유일성, 페이지 복합 FK·대상 회원 FK, PENDING/ACCEPTED와 생성/만료 시각.
- V10 dim_attachments: owner/id PK·페이지 FK, 일반 label·암호문 JSON/digest/byte_size·생성 시각. 원본 이름과 내용은 암호문 안에 있다.
- V11 dim_member_mfa/recovery: 회원 FK, 활성/등록 대기 암호문·세션 해시·counter·실패/잠금과 코드 해시·사용 시각.

탈퇴 요청은 DELETION_PENDING과 session/status 버전을 갱신하며 공유·인증 토큰·임시 전송을 즉시 제거한다.
본 삭제는 회원→삭제 원장 잠금 뒤 회원 MFA/복구 코드·첨부·템플릿·공유·알림/예약·전송·방문/태그/버전·
페이지 부모 관계 해제·페이지/스페이스·workspace·인증 기기/토큰·해당 감사·회원 순서로 같은 트랜잭션에서 처리한다.
기한 전 복원 원장은 접근 차단을 재적용하고 기한 이후는 본 삭제를 재적용한다.
명시적 공유 권한은 페이지/스페이스 휴지통 이동 시 삭제하며 복원하지 않는다.

V12 dim_push_subscriptions는 owner/id PK·회원 FK·전역 endpoint_hash 유일성·AES-GCM capsule·생성 시각을 갖는다.
dim_push_jobs는 owner/id PK·알림/구독 조합 유일성·state/due/lease/attempts와 구독/알림 복합 FK를 갖는다.
구독·앱 내 알림 삭제는 해당 작업을 ON DELETE CASCADE로 제거한다. 소유자가 다른 알림과 연결할 수 없다.
비공개 endpoint/키는 DTO·감사·로그에서 제외한다. 현재 작업 상태/구독 수만 운영 통계에 집계한다.

## 전체 DB 사본 형식

[백업/복구](../06_iac/backup-recovery.md)의 FULL 사본은 현재 24개 DIMPage 테이블을 포함한다.
Flyway 이력은 행 사본으로 복원하지 않고 현재 migration의 빈 스키마를 먼저 만든다. 현재 DB 버전은 V12로 유지한다.
버전 1 스트림은 인증된 시각/종류/스키마/저장소/키 식별자 header, 허용 테이블/필드와 타입/nullable 값, 종료 표식을 갖는다.
문자열은 UTF-8 길이 제한, 정수/boolean·TIMESTAMP는 고정 타입으로 처리하며 백업의 식별자를 SQL로 직접 사용하지 않는다.
페이지 부모는 모든 페이지 삽입 후 복원한다. 원장 병합·권한 초기화와 함께 실패 시 같은 트랜잭션을 롤백한다.
FULL은 당시 전체 데이터 사본이지만 실제 격리 복구에서는 인증 토큰·기기·임시 전송·푸시 권한을 폐기하고 회원 비밀번호 재설정/관리자 비활성화를 적용한다.
LEDGER는 dim_deletion_ledger만 별도 저장소에 암호화한 사본이다. 최신성을 보장할 전환 운영은 별도 필요하다.

## 고객 QA 포털 V13

V13은 dim_customer_portals·dim_portal_members·dim_portal_qas를 추가한다. 기존 프로젝트/내부 QA payload는 변경하거나 고객에게 자동 공개하지 않는다.
포털은 owner/project 유일, 멤버십은 portal/member 유일, QA 접수번호는 portal/sequence 유일이다. portal/owner 복합 FK로 프로젝트 소유 경계를 보존한다.
서버는 사용자 행을 ID순으로 잠근 후 포털 행을 잠가 수락/철회·접수번호를 직렬화한다. QA 상태 변경은 revision CAS로 충돌을 거부한다.
고객 탈퇴의 삭제 원장은 소유 데이터와 reporter_id의 타 프로젝트 접수도 삭제한다. 전체 사본은 세 테이블을 포함하지만 복구 시 멤버십을 초기화한다.

V14의 dim_portal_email_invites는 아직 가입/이메일 인증하지 않은 담당자의 초대만 보관한다. portal/email 유일·portal/owner 복합 FK를 적용하고 7일 후 만료한다.
수락 시 본인 이메일/활성·인증 상태를 확인하고 같은 초대 ID로 멤버십을 전환한다. 전체 복구와 단일 회원 복구는 가입 대기 초대를 다시 활성화하지 않는다.
요청자는 기존 dim_portal_qas.reporter_id를 사용하며 통계는 계정 ID로 묶는다. 이름/이메일은 현재 사용자 행에서 소유자에게만 조인하고 통계용 개인정보 사본을 별도 저장하지 않는다.
