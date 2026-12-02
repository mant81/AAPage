# 시스템·모듈 구조

[전체 문서 개요](../README.md)로 돌아간다.
실행 기술은 [프로젝트 진입 지침](../../AGENTS.md), 목표 기능은 [PRD](../01_feature/PRD.md)를 따른다.

## 기술 참조 기준

기술 참조는 mant81/AAStudio의 `2fe9246bfbf364a5bdf1323a518690268f2bc6db` 커밋이다.
Java·Spring Boot·MyBatis XML·Thymeleaf·H2/MariaDB 구성을 적용했다.
실제 버전과 실행 명령은 프로젝트 진입 지침에서 관리한다.
원문 PRD의 Next.js·PostgreSQL 구성은 제안으로 보존하며 현재 실행 구성은 위 기준을 따른다.

## 현재 구현 경계

브라우저 → Thymeleaf 진입·정적 JavaScript → Spring Security → Controller·Service → MyBatis XML → DB로 연결한다.
인증은 사용자·인증 토큰·브라우저 기기 해시·감사 테이블과 Flyway migration을 사용한다.
페이지·스페이스·이력·태그·최근 방문은 관계형 테이블에 저장한다.
업무·일정·보관함은 사용자별 워크스페이스 JSON 메타데이터를 사용한다.
예약과 앱 내 알림은 관계형 원본을 사용한다.
서버는 요청의 소유자 입력을 권한 근거로 사용하지 않고 인증 principal에서 소유자를 결정한다.

| 경계 | 구현 위치 | 현재 책임 |
|---|---|---|
| 인증·메일 | AuthController, AuthService, MailDelivery | 가입·인증·비밀번호·메일 생성/전송 |
| 세션·보안 | SecurityConfig, AccountPrincipal, AccountStatusFilter, LoginRateLimitFilter | CSRF·세션 버전·시도 제한 |
| 워크스페이스 | WorkspaceController, WorkspaceMapper | 소유권·프로토콜 전환·메타데이터 CAS |
| 일정·알림 | CalendarService, CalendarRules, ReminderEngine, ReminderDelivery, ReminderWorker | 반복 발생·영속 예약·원자적 전달·재시도/중복 방지 |
| 업무 연결 | TaskController, TaskService, TaskLinks | 개별 업무 CAS·문서와 상태 동기화·기존 업무 전환 |
| 페이지 | PageController, PageService, PageMapper | 페이지별 CAS·서버 이력·트리·검색·연결 삭제/복원 |
| 편집·도메인 UI | app.js, frontend/editor.js | 편집·화면 상태·업무·일정·검색·브라우저 암호화 |

상세 계약은 [API](../05_api/README.md), [데이터](../04_data/README.md),
[보안](../09_security/README.md)에 둔다.

## 남은 구조 설계

업무·일정 도메인의 관계형 무결성, 내보내기 만료·운영 백업과 예약 작업자의 대규모 부하/운영 관측 검증이 필요하다.
기존 스냅샷의 보존과 개별 엔터티 전환 경계는 [데이터 이행 설계](data-evolution-design.md)를 따른다.
페이지 원본의 사용자별 backfill과 읽기/쓰기 전환은 해당 경계대로 구현한다.

반복 일정의 기본 범위, 탈퇴·보존 정책은
[미확정 항목](../00_project/current-work.md#미확정-항목)에서 해당 설계의 선행 조건으로 관리한다.

## 비공개 편집과 표시

보관함·포스트잇 UI는 [private-workspace.js](../../src/main/resources/static/private-workspace.js)에서 관리한다.
보관함 항목 갱신은 새 배열의 암호화 성공 후 캡슐을 교체하며 세대·키·계정·원본 일치를 검사한다.
워크스페이스를 다시 불러와 캡슐이 달라지면 기존 복호화 상태를 잠근다.
포스트잇 편집기는 페이지 객체를 원본으로 사용하며 주 편집기와 emitUpdate=false로 동기화한다.
페이지 저장·업무 동기화·충돌 처리는 기존 서비스 경계를 따른다. 별도 비밀 복제 저장소는 없다.

## 데이터 이동 트랜잭션

TransferController/TransferService는 인증 principal과 기존 도메인 서비스를 사용한다.
파일 해석·ZIP 경로 검사는 TransferFormat, 임시 상태와 영수증은 TransferMapper XML이 소유한다.
미리보기와 확정은 동일 적용 함수를 사용하며 미리보기의 TransactionTemplate은 전체 롤백한다.
확정은 workspace→transfer 순서로 잠그고 DB의 입력/버전 지문을 재확인한다.
페이지 가져오기는 최종 전체 트리를 검증한 후 복합 FK를 유지하도록 대상 부모를 분리·공간 이동·재연결한다.
페이지 이력·태그·업무 연결·일정 예외·예약 조정과 영수증을 한 트랜잭션에 기록한다.
전달된 알림·인증·회원 설정은 가져오기에서 교체하지 않는다.
실제 계약은 [데이터 이동](../01_feature/data-transfer.md)과 [API](../05_api/README.md#데이터-이동)에 둔다.

## 응답 유실 뒤 저장 확인

브라우저 app.js는 원래 revision으로 재시도한 쓰기의 409를 무조건 해제하지 않는다.
현재 서버 페이지/메타데이터가 시도한 초안과 정확히 같을 때만 이미 완료된 저장을 확인한다.
서버의 다른 메타데이터가 바뀌면 workspace revision을 임의 채택하지 않으며,
실제 내용 차이는 기존 충돌/복구용 사본 경로로 보낸다.
서버 API·DB 스키마·이력 쓰기 규칙은 변경하지 않는다.
초점·접근성·네트워크 안내도 app.js와 기존 편집기/포스트잇 모듈에서 관리한다.
규칙은 [상호작용 품질](../08_nonfunctional/interaction-quality.md)이 소유한다.

## 관리자 운영 경계

AdminController는 서버 세션의 추가 인증 권한을 관리하고 AdminService가 TransactionTemplate 안에서
회원/역할 잠금·MFA·인증 실패 횟수·상태 CAS·고정 감사 쓰기를 처리한다.
인증 실패 결과는 DB 커밋 후 HTTP 오류로 바꿔 잠금 횟수가 롤백되지 않게 한다.
AdminMapper는 기본 회원/역할/예약 집계/운영 감사만 조회하며 개인 콘텐츠 저장소를 사용하지 않는다.
개인 API는 기존 principal 소유권 검사를 유지한다. AccountStatusFilter는 현재 역할 해제를 즉시 반영한다.
AdminMfaCipher는 회원 AAD 기반 AES-GCM, AdminTotp는 java-otp 기반 RFC 검증을 담당한다.
ReminderWorker는 계획 스캔 후 한 실행에서 제한된 수의 due 배치를 처리한다. 배치 설정·기본값과 경계는 [예약 작업자](../06_iac/README.md#예약-작업자)가 소유한다.
OperationMonitor는 ReminderWorker의 실제 완료/실패 결과만 현재 프로세스에 기록한다.
클라이언트 admin.js는 계정/화면 세대·요청 세대를 검사해 취소·계정 전환 뒤 늦은 결과를 표시하지 않는다.
QR은 편집기 번들에 포함한 qrcode 라이브러리로 생성한다. 서버 세션의 만료는 클라이언트 표시와 별도로 강제한다.

## 선택 페이지 공유와 웹 개선

기존 PageService/개인 API는 소유권을 유지한다. ShareService가 고정된 owner/page/member 권한과 수락 상태를 재검사한다.
공유 쓰기·철회는 소유자 workspace 잠금에서 직렬화하고 페이지 PATCH의 CAS/이력/연결 업무 처리를 재사용한다.
공유 DTO는 허용 필드만 구성한다. PageService.inspect는 소유자 최근 방문을 바꾸지 않고 현재 활성 페이지를 확인한다.
TemplateService는 workspace 잠금 아래 개인 사본/한도/CAS를 처리하고 새 체크 항목 ID는 새 페이지 ID로부터 결정한다.
AttachmentService는 소유 페이지 잠금과 회원별 한도를 적용하고 첨부 전용 암호문 형식만 저장한다.
브라우저 암호는 attachment-crypto.mjs, 관리 UI는 attachments.js이며 서버가 원본을 복호화하지 않는다.
RetentionService는 요청/기한 삭제와 복원 원장 재적용을 분리한다. 기한 전 복원도 접근 차단부터 재적용한다.
이 작업은 외부 백업을 직접 조작하지 않는다.
MemberMfaFilter는 비밀번호 로그인 뒤 추가 인증 대기 세션의 API 접근을 막고 AccountStatusFilter의 현재 회원 검사를 함께 사용한다.
MemberMfaService는 회원 행/요소 잠금과 실패 횟수 커밋·counter/코드 일회 사용을 강제한다.
서비스 워커는 정적 공개 자산의 명시 목록만 캐시하며 API·개인화 HTML은 network 경로만 사용한다.
공개 CSS/오프라인 자산을 변경해 배포할 때 service-worker.js의 캐시 버전을 올려 기존 공개 캐시를 교체한다.

PushService는 구독 캡슐·대기 작업/lease CAS와 상태 반영을 처리하고 PushWorker가 별도 주기로 실행한다.
예약 전달과 분리해 현재 DB의 신규 미읽음 알림만 스캔하며, 원본 앱 내 알림은 푸시 실패 시 수정하지 않는다.
암호화/서명 준비는 검증된 web-push 라이브러리, 실제 전송은 제한된 JDK HTTP Client의 PushTransport가 담당한다.
외부 네트워크는 트랜잭션 밖에서 호출하며 서명/암호문 준비와 transport stand-in의 상태 기계 검증을 구분한다.
서비스 워커는 푸시 데이터에 포함된 임의 제목/URL을 사용하지 않고 고정 안내와 앱 루트만 표시/연다.

## DB 사본과 비웹 maintenance

BackupStore는 초기화된 전용 저장소·소유자 권한·별도 키·AES-GCM·원자 게시·만료 삭제 계획을 담당한다.
BackupCodec은 허용된 전체 24개 DIMPage 테이블의 이름/필드/타입을 검증하고 바인딩 값만 가져온다.
텍스트 SQL을 백업에서 실행하지 않는다. 읽기 일관성 트랜잭션과 제한된 스트림 형식을 사용하며 새 테이블 누락은 거부한다.
BackupService는 새 빈 대상의 행/페이지 부모를 복원하고 최신 별도 원장을 병합·재적용한 뒤 인증/전송 권한을 초기화한다.
DB 스키마는 현재 migration으로 먼저 만들며 같은 스키마 버전의 사본만 수용한다.
BackupMaintenance는 웹/스케줄을 끈 별도 main이다. 원본의 migration은 validate-only이고 복원은 새 격리 H2 대상만 허용한다.
일반 앱의 SecurityFilterChain은 servlet 환경에서만 만들며 기존 Clock 제공과 스케줄 활성화를 분리한다.
정상 앱의 HTTP·예약 작업 기본값은 유지한다. 관리 화면에 백업 원문 다운로드/DB 덮어쓰기 API를 추가하지 않는다.

## 고객 프로젝트 경계

CustomerPortalController/Service는 기존 개인 JSON 메타데이터 QA와 분리된 포털 도메인이다. /portal/{id}는 인증 안내용 HTML, /api/customer-portals는 서버 권한 경계다.
CustomerPortalService가 활성 소유자/고객·본인 초대 수락 상태와 각 QA의 portal/owner를 검사한다. URL/브라우저 필터를 권한 근거로 사용하지 않는다.
고객 UI는 customer-portal.js가 담당하며 개인 워크스페이스 메뉴·본문을 고객 포털 화면에 렌더링하지 않는다.
