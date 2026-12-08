# API 계약

[전체 문서 개요](../README.md)로 돌아간다.
현재 계약은 [AuthController](../../src/main/java/com/dimpage/AuthController.java),
[WorkspaceController](../../src/main/java/com/dimpage/WorkspaceController.java),
[PageController](../../src/main/java/com/dimpage/PageController.java),
[SecurityConfig](../../src/main/java/com/dimpage/SecurityConfig.java)를 기준으로 정리한다.

## 인증

| 메서드·경로 | 요청 | 성공 응답 |
|---|---|---|
| GET /api/csrf | 없음 | token, headerName |
| GET /api/auth/config | 없음 | emailVerificationRequired, delivery |
| POST /api/register | JSON name, email, password | 202, requiresVerification |
| POST /api/login | Form username, password | 200, 세션 쿠키 |
| POST /api/auth/verify | JSON token | 200, status |
| POST /api/auth/resend | JSON email | 202 |
| POST /api/auth/forgot-password | JSON email | 202 |
| POST /api/auth/reset-password | JSON token, password | 200, status |
| POST /api/auth/change-password | JSON currentPassword, newPassword | 204 |
| POST /api/auth/revoke-sessions | 없음 | 204 |
| GET /api/auth/events | 없음 | 본인 최근 보안 이벤트 최대 50개 |
| POST /api/logout | 없음 | 204 |
| GET /api/me | 없음 | 본인 id, name, email |

가입·로그인·인증·메일 복구 관련 공개 경로 외에는 인증된 세션이 필요하다.
상태 변경 요청에는 GET /api/csrf에서 받은 헤더 이름과 토큰을 적용한다.
확인용 비밀번호 입력은 브라우저에서 대조하고 서버는 실제 비밀번호 정책을 검증한다.

## 워크스페이스

| 메서드·경로 | 계약 |
|---|---|
| GET /api/workspace | 본인 revision·protocolVersion=2·data(페이지 원본 투영) 반환 |
| PUT /api/workspace | protocolVersion=2, revision, data(메타데이터만)를 조건부 갱신 |

소유자는 principal에서 결정한다. 요청에 owner_id가 있어도 다른 사용자의 저장 권한을 부여하지 않는다.
payload는 현재 직렬화 문자열 2,000,000자 이하로 제한한다.
가입 시 기본 스페이스와 빈 페이지·업무·일정 등의 컬렉션을 서버에서 저장한다.
보관함은 v1·v2의 허용 필드·KDF·IV·salt·암호문 길이를 검사하고 평문 필드 저장을 거부한다.
전환 이후 pages·spaces·trash·recentPages를 PUT data에 넣으면 409다.
페이지 PATCH는 페이지별 revision, 메타데이터 PUT은 workspace revision을 사용한다.
구형 전체 PUT은 전환 전 데이터에만 허용되며 첫 GET으로 전환된 이후에는 409다.

## 페이지·스페이스·검색

| 메서드·경로 | 요청·응답 |
|---|---|
| GET /api/spaces | 활성 본인 스페이스 목록 |
| POST /api/spaces | name, color, 선택 id·position → 스페이스 |
| PATCH /api/spaces/{id} | revision, name·color·position → 새 revision |
| DELETE /api/spaces/{id} | revision → 휴지통 그룹 |
| GET /api/pages | 활성 본인 페이지 목록 |
| POST /api/pages | space, 선택 id·parent·title·body·content·tags·favorite·position → 페이지 |
| GET /api/pages/{id} | 페이지 반환 및 최근 방문 기록 |
| PATCH /api/pages/{id} | revision, title·body·content·tags·favorite·schemaVersion → 새 revision |
| DELETE /api/pages/{id} | revision → 하위 문서와 연결 객체의 휴지통 그룹 |
| POST /api/pages/{id}/move | revision, space, parent(null=루트), position → 이동한 페이지 |
| POST /api/pages/{id}/duplicate | revision → 복제 트리의 루트 |
| GET /api/pages/{id}/revisions | revision·time 내림차순 목록 |
| GET /api/pages/{id}/revisions/{version} | page 스냅샷·time |
| POST /api/pages/{id}/restore | 현재 revision, 과거 version → 새 revision의 페이지 |
| POST /api/trash/{id}/restore | 그룹 복원 → restored 페이지 수 |
| GET /api/search | q, space, type, tag, modifiedAfter, offset → items·total·offset·limit |

모든 경로는 인증 principal로 소유자를 결정하며 다른 사용자 ID는 404다.
검색 type은 all/pages/tasks/events, modifiedAfter는 한국 날짜 YYYY-MM-DD, offset은 0 이상이다.
검색은 50개씩 반환하고 본인 활성 페이지·태그·연결 업무·일정만 포함한다.
보관함은 검색하지 않는다. %, _, !는 일반 검색 문자로 취급한다.
결과는 id·page·title·type·space를 포함하며 본문·비밀값을 반환하지 않는다.
빈 검색은 items=[], total=0이다. 페이지·스페이스 컬렉션과 이력 목록에는 현재 별도 페이지네이션이 없다.

동일 생성 ID의 동일한 최초 내용은 재요청해도 기존 페이지를 반환한다.
ID 충돌·오래된 revision·구형 프로토콜·스페이스 선행 복원 필요는 409다. PATCH 재요청은 새 revision 확인 후 명시적으로 재편집해야 한다.
이미 복원된 휴지통의 반복 복원은 404이며 객체를 중복 생성하지 않는다.
이동·복제·삭제·복원의 원자성과 정책은 [이행 경계](../03_architecture/data-evolution-design.md#구조와-복원-정책)를 따른다.

## 업무

[TaskController](../../src/main/java/com/dimpage/TaskController.java)와
[업무 연결 계약](../01_feature/task-linking.md)을 따른다.

| 메서드·경로 | 요청·응답 |
|---|---|
| GET /api/tasks | 본인 업무 목록, 최초 접근 시 기존 업무 전환 |
| GET /api/tasks/{id} | 본인 활성 업무 |
| POST /api/tasks | page 필수, 선택 id·title·description·status·priority·due·checklist·sourceItem → 업무 |
| PATCH /api/tasks/{id} | revision, 수정 필드 → 새 revision |
| DELETE /api/tasks/{id} | revision → status=deleted |

상태는 예정/진행 중/보류/완료, 우선순위는 낮음/보통/높음, 마감은 YYYY-MM-DD 또는 빈 문자열이다.
제목은 200자, 설명은 10,000자, 체크리스트는 id·text·checked 객체 최대 1,000개이며 항목 text는 2,000자다.
완료 시각 completedAt과 생성/수정 시각은 서버가 관리한다. 제목·연결 페이지는 연결 원본이 있는 업무에서 직접 바꿀 수 없다.
sourceItem은 해당 본인 페이지의 taskItem.itemId이며 같은 항목의 재등록은 현재 업무를 반환한다.
직접 생성은 같은 id·같은 최초 내용의 재요청만 기존 업무를 반환한다. 변경된 id 충돌은 409다.
PATCH의 과거 revision은 409이며 클라이언트는 작성 중인 폼을 유지한다.

GET /api/tasks 이후 taskProtocol=2인 워크스페이스의 metadata PUT은 tasks 교체를 거부한다.
신규 클라이언트는 taskProtocol도 metadata 전송에서 제외한다.
페이지 PATCH·버전 복원 응답에 taskState가 있으면 tasks·fromRevision·revision을 포함한다.
이는 원본 변경에 따른 업무 동기화 결과다. 클라이언트의 workspace revision이 fromRevision과 같을 때만
해당 revision을 적용하며, 다른 메타데이터 변경 충돌을 무시하지 않는다.
문서 본문·서버 이력·업무·알림 정책 갱신은 같은 트랜잭션이다.

## 일정·예약 알림

[CalendarController](../../src/main/java/com/dimpage/CalendarController.java)와
[일정·알림 규칙](../01_feature/calendar-reminders.md)을 따른다.

| 메서드·경로 | 요청·응답 |
|---|---|
| GET /api/events | 본인 일정 정의 목록, 최초 접근 시 일정/알림 원본 전환 |
| POST /api/events | page·title·timezone·시작/종료와 반복/알림 → revision 포함 일정 |
| GET /api/events/{id} | 본인 일정 정의·예외 |
| PATCH /api/events/{id} | revision, scope=all/single/following, 선택 occurrence·newId, 변경 필드 |
| DELETE /api/events/{id} | revision, scope=all/single/following, 선택 occurrence → status=deleted |
| GET /api/calendar | from·to(종료 제외 날짜)·timezone → events·occurrences·deadlines |
| GET /api/notifications | 본인 앱 내 알림·읽음·유형·다시 알림 가능 여부 |
| POST /api/notifications/{id}/read | 본인 알림 읽음 |
| POST /api/notifications/read-all | 본인 알림 모두 읽음 |
| POST /api/notifications/{id}/snooze | minutes, requestId → 지속 저장한 다시 알림 예약 |
| POST /api/notifications/activity | id·title·text·선택 page → 멱등 활동 알림 |
| GET /api/reminders | 본인 예약 상태·예약 시각/다음 시도·실패 횟수 |
| POST /api/reminders/{id}/retry | 활성 FAILED 예약을 명시적으로 재시도 |

시간대는 IANA ID다. 시간 일정은 localStart/localEnd, 종일은 allDay=true와 startDate/endDate를 입력한다.
응답의 start/end는 UTC instant이며 종료는 제외한다. 직접 입력한 DST 결손 시각은 400이다.
frequency=NONE/DAILY/WEEKLY/MONTHLY, interval=1~365, count=0~1,000(0=무제한), until은 포함 종료일이다.
count와 until은 함께 지정할 수 없다. remindMinutes=-1은 알림 없음, 0~10,080은 시작 전 분이다.
조회는 1~94일, 일정 기간은 최대 31일이다. 단일 수정/삭제의 occurrence는 원래 발생 날짜다.
전체 반복/시각 변경은 예외를 초기화한다. 이동한 단일 발생도 새 표시 범위에서 조회한다.
following은 occurrence부터 이후 구간을 수정/삭제한다. 중간 수정은 원본 revision도 증가시키고 새 구간(revision=1)을 반환한다. 선택 newId는 활성/휴지통 충돌 시 409다. 첫 발생 수정은 같은 ID를 유지한다.
전체/이후 수정에서 날짜와 반복 유형/간격을 유지하는 시각·기간·시간대·종일 변경은 원래 반복 위상과 구간 경계를 유지한다. 반복 유형/간격 변경은 현재 구간 첫 발생일에서 시작하며, 명시적인 시작 날짜 변경은 그 날짜로 이동한다.
firstOccurrence는 응답/이동식 파일의 구간 시작이고 일반 생성/PATCH에서 직접 입력하지 않는다. count는 구간 기준이다. 반복 기준을 유지하면 원래 월말/DST 위상을 보존한다. 상세는 [이후 일정 계약](../01_feature/calendar-reminders.md#이후-일정-범위)을 따른다.

업무 API도 remindMinutes·reminderTime(HH:mm 또는 HH:mm:ss)·timezone을 받는다.
마감 날짜는 날짜 값이며 선택한 기준 시각에서 사전 알림을 계산한다.
다시 알림 간격은 5/10/30/60/1,440분이며 같은 requestId의 재요청은 동일 예약을 반환한다.
완료·보류·삭제·알림 해제 대상은 다시 알림을 거부한다. 예약 상태는
PENDING/DELIVERED/CANCELLED/FAILED/EXPIRED/INHERITED이고 attempts는 실패 횟수다.
INHERITED는 분리 전 구간에서 이미 전달한 발생의 중복 억제 표식이며 새 알림/전달 건수를 만들거나 수동 재시도하지 않는다.
스케줄러는 상태·알림 삽입을 한 DB 트랜잭션에서 처리하고 동일 예약의 전달 키를 중복 생성하지 않는다.
notificationPrivacy는 기본 true다. 조회에서도 제목을 일반화해 이전 알림의 제목 노출을 억제한다.

calendarProtocol=2 이후 metadata PUT은 events·notifications 및 두 전환 표시의 교체를 거부한다.
페이지·업무·일정 수정/삭제/복원과 예약 조정은 사용자 workspace 잠금 안에서 함께 적용한다.
소유자 위조/다른 회원 ID는 404이며 모든 변경에는 CSRF가 필요하다.

## 오류

400은 입력·링크·트리 오류, 404는 소유 리소스 없음·삭제된 리소스, 401은 인증 실패·만료, 403은 CSRF·현재 비밀번호 검증 실패,
409는 revision 충돌, 413은 payload 제한, 429는 인증 시도 제한, 503은 메일 준비·발송 실패에 사용한다.
일반 애플리케이션 오류는 message를 반환하며 보안 필터 오류의 응답 형식은 다를 수 있다.
업무·일정·예약의 조건부 변경/재시도와 데이터 이동의 멱등 확정은 위 계약과 아래 데이터 이동 절을 따른다.

[PRD 7절](../01_feature/PRD.md)의 보관함 등 남은 개별 엔드포인트는 후속 계약이다.
현재 워크스페이스 API를 해당 엔드포인트의 구현 완료로 집계하지 않는다.

## 페이지 보관함 참조

페이지 POST/PATCH는 `vaultRefs: ["uuid"]`를 받는다. 중복은 제거하며 최대 50개다.
UUID 이외 문자열·객체·필드명/비밀값은 400으로 거부한다. 변경은 페이지 revision과 이력에 포함한다.
소유 페이지에 대한 인증·CSRF·CAS·타 회원 404 계약을 동일하게 적용한다.
참조의 실제 항목 조회는 현재 브라우저가 해제한 본인 보관함에서만 수행한다.
보관함 암호문과 stickyView 설정은 기존 revision 기반 metadata PUT으로 저장한다.

## 데이터 이동

모든 경로는 인증 principal로 소유자를 결정한다. POST에는 CSRF가 필요하다.

| 경로 | 입력 | 응답/계약 |
|---|---|---|
| POST /api/exports | password, format(json/bundle), includeVault, consent | 5분간 유효한 id/token, 개수·형식·보관함 포함 여부 |
| POST /api/exports/{id}/download | token | 한 번만 JSON/ZIP 바이트, attachment·no-store; 소비/만료 410 |
| POST /api/imports/inspect | multipart file | 검증한 manifest; 도메인 쓰기 없음 |
| POST /api/imports/preview | password, manifest, mode(copy/skip/replace), 선택 decisions, vaultPolicy(keep/replace), consent | READY와 id/token·적용 개수·제거 참조/링크 수, 또는 FAILED·실패 단계/이유 |
| POST /api/imports/{id}/commit | token | APPLIED 영수증; 동일 토큰 재시도는 같은 영수증 |
| GET /api/data-transfers | 없음 | 본인의 최근 처리 기록, 토큰·payload 제외 |

재인증 실패는 403, 다른 사용자/잘못된 토큰은 404, 만료/소비는 410이다.
복원 대상 변경은 409와 실패 기록으로 새 미리보기를 요구한다.
입력/파일 오류는 400, 크기 초과는 413이다. preview 내부 항목 검증 실패는 HTTP 200의 FAILED로
전체 롤백 결과를 반환하고, 재인증/잘못된 모드 등 요청 자체 오류는 HTTP 오류를 사용한다.
decisions는 `{pages:{"source-id":"replace"},tasks:{"source-task":"copy"}}`처럼 spaces/pages/tasks/events별 원본 ID의 예외를 받는다. 컬렉션당 최대 1,000개이며 미등록 ID/도메인/정책은 거부한다. 생략 시 기존 전체 정책을 유지한다.
혼합 결과는 사본 ID/참조를 준비한 뒤 같은 미리보기·전체 트랜잭션으로 적용한다. 영수증 decisionCount는 명시한 예외 수이며 skipped는 실제 건너뛴 활성 충돌 수를 포함한다.
exports·inspect·preview는 기존 IP/경로별 30회/15분 제한을 적용한다.
파일은 10 MiB, multipart 요청은 11 MB, ZIP 해제 총량은 20 MiB다.
백업 파일의 별도 암호화/복호화는 브라우저에서 수행하며 해당 비밀번호는 API 입력이 아니다.
파일 구조·충돌·복구 범위는 [데이터 이동](../01_feature/data-transfer.md)이 소유한다.

## 브라우저의 저장 재확인

페이지 PATCH/metadata PUT은 여전히 오래된 revision에 409를 반환한다.
브라우저는 응답 유실 뒤 동일 초안이 서버에 저장됐는지 GET으로 재확인할 수 있으며,
정확히 일치하는 경우만 완료로 표시한다. 이 동작은 API의 임의 덮어쓰기나 일반 자동 병합이 아니다.
비교·연결 업무/버전 재동기화의 경계는 [상호작용 품질](../08_nonfunctional/interaction-quality.md)을 따른다.

## 관리자 운영

모든 경로는 로그인·현재 OPERATOR 역할이 필요하다. 익명은 401, 일반 회원/회수된 역할은 403이다.
GET도 MFA 권한이 필요한 조회는 권한이 없으면 403이다. 변경은 기존 CSRF 계약을 적용한다.
모든 관리자 응답은 no-store이며 MFA 성공은 서버 세션 ID를 교체한다.

| 경로 | 입력 | 결과 |
|---|---|---|
| GET /api/admin/auth | 없음 | enrolled/keyConfigured/verified/expiresAt/lockedUntil/recoveryRemaining/pending; seed 제외 |
| POST /api/admin/auth/enroll | password | 현재 세션의 5분 등록 대기 secret/otpauth URI/만료; 교체는 기존 추가 인증 필요 |
| POST /api/admin/auth/confirm | code | 대기 seed 확인 후 10분 권한과 한 번 표시하는 recoveryCodes |
| POST /api/admin/auth/verify | password, code 또는 recovery 중 하나 | 10분 권한; 사용한 인증앱 counter/복구 코드 재사용 금지 |
| POST /api/admin/auth/recovery-codes | password, code | 현재 권한·새 TOTP 확인 후 코드 교체 및 권한 갱신 |
| POST /api/admin/auth/lock | 없음 | 해당 세션의 관리자 권한 해제; 개인 로그인 유지 |
| GET /api/admin/overview | 없음 | 회원/예약 집계, 스키마·메일 모드·프로세스 작업 상태·backupStatus |
| GET /api/admin/users | q(최대 200자), status, after | items 최대 25와 next ID; 기본 회원 정보와 상태 버전 |
| PATCH /api/admin/users/{id}/status | password, status, revision, reason | ACTIVE/SUSPENDED 변경과 새 revision; 5분 이내 권한 필요 |
| GET /api/admin/audit | before(epoch ms), beforeId, action | items 최대 25, next(time/id) 또는 null |

상태 검색은 빈 값/ACTIVE/SUSPENDED/DELETED, 사유는 ACCOUNT_REVIEW/USER_REQUEST/ABUSE_REVIEW/SECURITY_INCIDENT다.
회원 상태 충돌·운영자 대상 변경은 409, 없는 대상은 404, 입력 오류는 400, MFA 키 미설정/손상은 503이다.
인증 실패는 403, 5회 실패 후 15분 잠금은 429이며 실패 횟수는 롤백하지 않는다.
인증앱 등록·확인·추가 인증·복구 코드 재발급에는 IP/경로 30회/15분 제한도 적용한다.
개인 데이터 API의 기존 소유자 경계는 관리자에게도 적용된다.
보안 계약은 [운영자 접근](../09_security/admin-access.md), 기능 범위는 [관리자 운영](../01_feature/admin-operations.md)이 소유한다.

## 탈퇴와 보존

GET /api/account/retention은 삭제 대기 7일·백업 상한 35일·앱 취소 불가 정책을 반환한다.
POST /api/account/deletion은 password/confirmation(정확히 `탈퇴`)을 받고 202와 requestedAt/deleteAfter를 반환하며 현재 세션도 종료한다.
상태는 DELETION_PENDING, 모든 기존 로그인·인증 링크·공유 권한·임시 내보내기/가져오기를 회수한다.
비밀번호 오류 403·확인 문구 오류 400·등록된 운영자 409·만료 세션 401이다. CSRF와 IP/경로 30회/15분 제한을 적용한다.
7일은 본 데이터의 삭제 예정 시점이며 실제 처리는 이후 주기 작업에서 수행한다. 외부 백업 만료가 완료됐다는 응답은 아니다.

## 템플릿

GET /api/templates는 기본 3개와 본인 템플릿을 반환한다.
PUT /api/templates/{id}는 name/description/page와 갱신 시 revision을 받으며 원본 페이지의 허용 필드만 사본으로 저장한다.
DELETE /api/templates/{id}는 revision을 요구한다.
POST /api/templates/{id}/pages는 새 페이지 id/space/선택 parent와 템플릿 revision을 받는다.
같은 ID/내용 재시도는 기존 새 페이지를 반환하고, 변경된 페이지나 템플릿은 409다.
다른 회원 템플릿/페이지/스페이스는 404, 기본 템플릿 변경은 409, 형식 오류는 400이다.
개인 템플릿 한도는 100개다. 계약은 [템플릿/PWA](../01_feature/page-templates.md)를 따른다.

## 초대 공동 작업

| 경로 | 입력/결과 |
|---|---|
| GET /api/pages/{page}/shares | 본인 페이지 초대 목록 |
| POST /api/pages/{page}/shares | email; 인증·ACTIVE 회원 초대, id 반환 |
| GET /api/shares | 본인 수신 초대; 수락 전 본문/제목 제외 |
| POST /api/shares/{id}/accept | 7일 이내 본인 초대 수락 |
| GET /api/shares/{id}/page | 수락한 현재 페이지의 제목/본문/블록/revision/수정 시각만 |
| PATCH /api/shares/{id}/page | revision/title/body/content만; 기존 페이지 CAS와 이력 |
| DELETE /api/shares/{id} | 소유자 철회 또는 수신자 나가기 |

다른 회원·미수락·철회·정지·탈퇴·휴지통의 공유 접근은 404, 만료 초대 수락은 410이다.
소유자는 기존 개인 API를 사용한다. 초대 회원에게 기존 개인 API 권한을 부여하지 않는다.
공유 편집의 추가 필드와 개인 페이지 링크 입력은 400이며 충돌은 409다.
상세 격리는 [공동 작업](../01_feature/page-collaboration.md)을 따른다.

## 암호화 첨부

GET /api/pages/{page}/attachments는 본인 페이지 목록만 반환한다.
PUT /api/pages/{page}/attachments/{id}는 일반 label과 전용 envelope를 받으며 동일 ID/암호문은 멱등이다.
GET /api/attachments/{id}는 no-store와 attachment disposition의 암호문 JSON을 반환한다.
DELETE /api/attachments/{id}는 digest를 요구한다. 다른 회원/휴지통은 404, ID/해시 충돌은 409, 한도 초과는 413이다.
암호문 형식/크기를 검사하며 원본 이름·비밀번호·원본 바이트는 입력이 아니다.
한도·다운로드/공유 제외는 [암호화 첨부](../01_feature/encrypted-attachments.md)가 소유한다.

## 회원 MFA

GET /api/mfa는 본인의 enabled/keyConfigured/pending/recoveryRemaining을 반환한다.
POST /api/mfa/enroll은 password로 현재 세션의 5분 등록 secret/URI를 반환하고,
POST /api/mfa/confirm은 code로 활성화하고 recoveryCodes 10개를 한 번 반환한다.
활성 회원의 비밀번호 로그인은 mfaRequired=true와 제한 세션을 만든다.
GET /api/mfa/challenge는 required/expiresAt, POST는 code 또는 recovery 한 가지로 추가 인증한다.
제한 세션에서는 개인/공유 API 428, 역할 없는 관리자 API 403이며 CSRF·challenge·logout만 허용된다.
대기 10분 만료는 세션을 무효화해 401이다. 인증 실패 403·5회 실패 후 15분 제한 429다.
POST /api/mfa/recovery-codes는 password/code로 코드 교체,
POST /api/mfa/disable은 password와 code 또는 recovery로 해제한다.
활성화/재발급/해제는 전 기기 세션을 회수하고 현재 세션도 종료한다. challenge 성공은 세션 ID를 교체한다.
모든 응답은 no-store이며 원시 요소를 보안 기록에 저장하지 않는다. 인증 POST에는 IP/경로 30회/15분 제한도 적용한다.
상세 계약은 [회원 MFA](../01_feature/member-mfa.md)를 따른다.

## 관리자 통계

GET /api/admin/statistics는 기존 역할·추가 인증 검사를 적용한다.
footprint는 페이지/휴지통/템플릿/첨부 개수·암호문 바이트·수락 공유·회원 MFA·탈퇴 대기 수이며,
days는 UTC 최근 7일의 가입/페이지 버전 생성/회원 MFA 실패 수다.
개별 콘텐츠/회원별 통계는 반환하지 않는다. 보존된 현재 DB의 집계로 삭제 후 과거 값도 변할 수 있다.

## 웹 푸시

GET /api/push/config는 configured와 설정된 공개 VAPID 키만 반환한다.
GET /api/push/subscriptions는 본인 id/createdAt/endpointHash만 반환하며 원문 URL/keys/capsule은 제외한다.
POST /api/push/subscriptions는 endpoint와 keys(p256dh/auth)만 받는다. 공식 HTTPS 호스트와 키 형식을 검사한다.
원문은 회원 AAD의 AES-GCM 캡슐에 저장한다. 동일 회원/엔드포인트 재시도는 같은 id를 반환한다.
동일 엔드포인트의 다른 회원 연결은 이전 구독/작업을 제거한 후 새 소유자에게 연결한다.
DELETE /api/push/subscriptions/{id}는 본인 구독/작업만 제거하며 멱등 204다.
미설정 503·형식 400·회원당 5개 초과 409·로그인 401과 MFA 제한 428을 적용한다.
CSRF는 기존 계약을 따른다. 고정 일반 payload·재시도·외부 검증 한계는 [웹 푸시](../01_feature/web-push.md)가 소유한다.

## 전체 DB 백업의 접근 경계

전체 DB/삭제 원장 사본·prune·격리 복구는 HTTP API로 제공하지 않는다.
로컬 명령 계약과 오류/복원 경계는 [maintenance 도구](../06_iac/backup-recovery.md)가 소유한다.
기존 회원별 데이터 내보내기/가져오기 API와 관리자 MFA API의 권한을 확장하지 않는다.

## 가용성·관측과 가입 고지

GET /health/live는 최소 UP, GET /health/ready는 DB SELECT 1 성공 시 200 UP·실패 시 503 DOWN만 반환한다.
익명 점검을 허용하며 DB 주소/버전/오류/회원 값은 노출하지 않는다. 관리자 overview의 backup/requests는 기존 역할/MFA 경계를 따른다.
가입의 버전별 개별 동의 필드는 [가입 계약](../01_feature/registration-consent.md)을 따른다.

## 프로젝트별 고객 QA

[고객 QA 계약](../01_feature/customer-qa-portals.md)의 모든 API는 로그인과 변경 CSRF를 요구한다.
/api/customer-portals GET은 본인 소유/초대 목록, POST(projectId)는 본인 프로젝트의 포털을 만든다.
/{portal} GET은 소유자 또는 수락 고객만, /accept POST는 유효한 본인 초대만 처리한다.
/{portal}/members GET/POST(email), /members/{member} DELETE는 소유자만 사용한다.
/{portal}/qas GET은 search/status/before 커서로 최대 50개와 next·프로젝트 상태별 counts를 반환한다. POST(title/details/kind)는 세션 작성자로 접수한다.
/{portal}/qas/{qa} GET은 해당 프로젝트 QA만, PATCH(status/revision)는 소유자만 변경하며 오래된 revision은 409다.
다른 프로젝트/멤버십/접수 ID는 404, 잘못된 입력/추가 권한 필드는 400이다. 비공개 본문·이메일/작성자 ID는 고객 응답에 포함하지 않는다.
kind는 BUG/IMPROVEMENT/OTHER, status는 RECEIVED/IN_PROGRESS/NEEDS_CONFIRMATION/COMPLETED다.

고객 담당자 확장: /api/customer-portals/{portal}/members/bulk POST {emails:[...]}는 소유자만 최대 50개 주소를 정규화·일괄 초대하고 invited/duplicates/items를 반환한다. 기존 회원과 가입 대기 초대를 함께 처리하며 오류는 전체 롤백한다.
/{portal}/stats GET(from/to)은 소유자 전용이며 Asia/Seoul 날짜 범위의 total/byStatus/byKind/requesters/days를 반환한다. 고객/타 프로젝트 회원은 404다.
QA 목록/상세의 requester {id,name,email}는 소유자 응답에만 포함한다. 고객에게는 mine 여부만 제공한다. 목록 requester 필터도 소유자만 사용한다.
