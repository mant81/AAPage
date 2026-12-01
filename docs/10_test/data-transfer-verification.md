# 내보내기·가져오기 검증

후속 Phase 3에서 닫힘 이벤트가 지연되는 경우 취소한 내보내기가 내려받아지는 결함을 발견했다.
당시의 close 이벤트/세대 검사만으로 취소 타이밍 전반을 보장한다는 판정은 철회한다.
원래 폼/창의 동기 상태 검사와 같은 작업 내 닫기/완료 재현 검증으로 수정한 결과는
[백업·초기 성능 검증](backup-recovery-verification.md)이 소유한다. 나머지 범위는 아래 당시 후보의 근거로 유지한다.

[테스트 개요](README.md)에 속하며 [데이터 이동](../01_feature/data-transfer.md)과
[Phase 2 결과](../00_project/phase-two-status.md)를 연결한다.
기준은 2026-11-30 KST의 미커밋 DIMPage 후보다.
제품·테스트 입력 SHA-256은 `f4f8f66af0c8311630c3dd279a89450ad0653a3ab2b54e18288f2365bf81ea35`다.
계산 범위는 src·frontend·tests·scripts·.github/workflows·gradle 아래 파일과
build.gradle·settings.gradle·package.json·package-lock.json·gradlew·gradlew.bat다.
상대 경로·NUL·파일 바이트·NUL을 경로 순으로 연결한다.

## 완료 여부

지정된 내보내기·가져오기 및 Phase 2 로컬 기능/변경 영향 검증은 **완료**다.
STATIC_VERIFIED·INTEGRATION_VERIFIED·BROWSER_VERIFIED의 아래 범위만 판정한다.
운영 백업·실제 Gmail·원격 CI·외부 보안 수용·운영 배포·고객 수용은 미완료다.

## 서버·DB

관리형 Linux·JDK 25·Node.js 24·H2 및 격리 MariaDB 11.4 계열에서
`source scripts/cloud-env.sh` 후 `bash scripts/test-mariadb.sh`를 실행했다.

| 테스트 | 실행 | 실패/오류 | 건너뜀 |
|---|---|---|---|
| DatabaseMigrationTest | 5 | 0 | 0 |
| CalendarDomainTest / MariaDbTest | 24 | 0 | 0 |
| PageDomainTest / MariaDbTest | 24 | 0 | 0 |
| TaskDomainTest / MariaDbTest | 14 | 0 | 0 |
| TransferDomainTest / MariaDbTest | 22 | 0 | 0 |
| WorkspaceSecurityTest | 11 | 0 | 0 |
| GmailProfileTest | 1 | 0 | 0 |
| GmailTransportTest | 6 | 0 | 0 |
| LoginRateLimitFilterTest | 1 | 0 | 0 |
| ProductionSettingsTest | 2 | 0 | 0 |
| VaultEnvelopeTest | 3 | 0 | 0 |
| 합계 | 113 | 0 | 0 |

새 도메인 검증은 다음을 확인했다.

- 로그인 재확인·보관함 동의·원시 토큰/본문의 기록 제외·사용자별 조회.
- 다운로드의 다른 소유자/잘못된 토큰 거부·한 번만 소비·본문 제거.
- 미리보기 후 페이지/이력/메타데이터 불변과 최종 적용 영수증의 멱등성.
- 사본 ID와 트리·문서 링크·연결 업무·반복 예외의 페이지 ID 재매핑.
- 건너뛰기·교체·별도 문서 보존·이력 추가·계층 역전/공간 이동의 복합 FK 정합성.
- 잘못된 일정 등 뒤쪽 항목 실패 시 공간/페이지/업무 전체 롤백.
- 대상 변경 409·실패 기록·새 미리보기 후 재시도.
- 외부 부모/순환/휴지통 충돌 거부·외부 페이지 링크 제거·코드 안 링크 리터럴 보존.
- 토큰 만료·타 회원 확정 거부·정리 작업의 임시 본문/기간 경과 기록 제거.
- 중복 도메인 ID·지원하지 않는 버전·ZIP 경로·manifest/Markdown 불일치·크기 초과 거부.
- 보관함 기본 유지/동의 교체·암호문 보존·불일치 참조 제거·파일 owner/삭제 그룹의 권한 무효화.

실제 HTTP 검증은 미인증 401·CSRF 403·재인증 403·타 회원 404·재소비 410,
다운로드 no-store와 다른 회원 처리 기록 비노출을 기존 WorkspaceSecurityTest에 포함한다.
기존 30회 인증 제한을 완화하지 않고 같은 인증 fixture 안에서 검증한다.
V5 신규 설치·기존 스키마 이행·반복 실행은 DatabaseMigrationTest의 두 DB 범위에 포함한다.

## 암호

`npm run test:crypto`는 13개 통과, 실패·건너뜀 0이다.
기존 보관함 9개와 별도 백업 암호 4개를 실행했다.
전체 JSON/ZIP 바이트 왕복·메타데이터 평문 제외·잘못된 암호·ciphertext/IV/salt/mediaType 변조 거부,
고정 KDF/길이/크기 검사·독립 난수·큰 Base64 청크 처리를 확인했다.

## 브라우저

Chromium과 임시 H2·file 메일·임의 포트를 사용한 6개 흐름을 모두 통과했다.
실제 회원·Gmail 계정을 사용하지 않았으며 각 실행은 자체 앱/파일을 정리한다.

| 명령 | 확인 범위 | 결과 |
|---|---|---|
| npm run test:browser:transfer | JSON/Markdown ZIP·비밀 포함 전체 암호화·다른 계정 복원·미리보기·충돌 모드·실패 기록·응답 유실 멱등 재시도 | 통과 |
| npm run test:browser | 가입·인증·보관함·복구·세션 회귀 | 통과 |
| npm run test:browser:pages | 페이지·서식·검색·이력·탭/충돌·모바일 회귀 | 통과 |
| npm run test:browser:tasks | 체크리스트 연결·업무 양방향 동기화·CRUD 회귀 | 통과 |
| npm run test:browser:private | 보관함·페이지 참조·잠금 경쟁·포스트잇 회귀 | 통과 |
| npm run test:browser:calendar | 일정/반복/DST·실제 앱 재시작 후 예약 전달·알림 회귀 | 통과 |

새 흐름은 복원 전 도메인 불변·페이지 링크/부모/업무/예외 연결 보존·보관함 원본 캡슐 일치와
원래 마스터로 실제 재해제를 확인했다. 응답을 한 번 유실시킨 확정 요청은 재시도 후에도 한 번만 생성했다.
다른 창의 변경은 전체 취소·실패 기록으로, 잘못된 파일 암호는 폼 내 오류로 안내했다.
기존 미저장 복구용 사본은 보관함 기본 제외로 유지했다.
지연시킨 파일 암호화 도중 취소하면 늦은 다운로드가 없고 로그아웃은 열린 복원 폼을 지웠다.

## 정적·개발 환경

`npm run check`, `npm run build:editor`, `./gradlew bootJar --no-daemon --max-workers=2`를 통과했다.
CI 정의에 transfer 브라우저 검증을 추가했으며 실제 원격 CI 결과는 아니다.
개발 DB는 닫힌 사본을 보관한 뒤 V4→V5를 적용하고 dev/file·포트 3000에서 재시작했다.
root 200·6개 정적 파일의 실제 바이트 일치·workspace/pages/events/data-transfers 미인증 401을 확인했다.
백업 경로와 재개 위치는 [현재 작업](../00_project/current-work.md)이 소유한다.
H2 2.4.240에 대한 Flyway upstream 검증 범위 경고는 유지하며 검증을 비활성화하지 않았다.

## 한계

파일/개수 상한은 [기능 계약](../01_feature/data-transfer.md)에 따른다. 대규모 계정의 분할 백업·대용량 부하 검증은 포함하지 않는다.
복원은 활성 현재본만 대상으로 하며 과거 버전·휴지통·알림·회원 설정을 복구하지 않는다.
파일 암호 분실, 내부 마스터/복구키 동시 분실은 복구할 수 없다. 암호문 payload의 진위는 해제하는 브라우저에서 검증한다.
DB 전체 운영 백업·격리 복구·운영 키 관리·외부 침투·모든 브라우저/OS 입력기·전체 접근성은 별도 출시 범위다.
