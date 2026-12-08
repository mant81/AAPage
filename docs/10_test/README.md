# 테스트·품질 게이트

[전체 문서 개요](../README.md)로 돌아간다.
최신 변경 후보는 [고객 담당자 계정·요청자 통계](customer-qa-accounts-verification.md)가 소유한다. 이전 로그인/프로젝트 격리 근거는 [고객 QA 검증](customer-portal-verification.md)에 보존한다. 이전 통합 부하/운영 근거는 [Phase 3 통합 검증](phase-three-completion-verification.md)에 보존한다. 아래 이전 검증 문서의 후보 식별/실행 결과는 해당 범위의 보존 근거이며 최신 전체 후보로 합산하지 않는다.

- [대규모 앱 내 알림 검증](reminder-load-verification.md)은 현재 후보와 제한된 배치 설정·1만 회원 활성 비율별 계획/전달·변경 영향 검증을 소유한다.
- [동시 부하·대량 페이지 검증](phase-three-load-verification.md)은 현재 후보와 동시 5/20 클라이언트·CAS·1천/1만 검색 페이지·실제 초안 복구의 지정 근거를 소유한다.
- [백업·초기 성능 검증](backup-recovery-verification.md)은 현재 후보와 로컬 암호화 백업/격리 복구·제한된 성능 및 회귀 검증을 소유한다.
- [탈퇴·후속 웹 기능 검증](web-enhancement-verification.md)은 현재 웹 개선/회원 MFA/공유/첨부/푸시와 변경 영향 검증을 소유한다.
- [관리자 운영 검증](admin-operations-verification.md)은 현재 관리자/MFA·상태·운영 화면과 변경 영향 검증을 소유한다.
- [키보드·저장 복구 검증](interaction-quality-verification.md)은 현재 지정 품질 검사와 변경 영향 검증을 소유한다.
- [내보내기·가져오기 검증](data-transfer-verification.md)은 현재 데이터 이동과 전체 변경 영향 검증을 소유한다.
- [보관함·포스트잇 검증](private-workspace-verification.md)은 현재 비공개 UI와 변경 영향 검증을 소유한다.
- [일정·예약 알림 검증](calendar-reminder-verification.md)은 현재 일정·작업자·알림과 변경 영향 검증을 소유한다.
- [업무 연결 검증](task-linking-verification.md)은 현재 Phase 2 업무 범위의 검증을 소유한다.
- [Phase 1 검증](phase-one-verification.md)은 페이지 도메인·UI 후보 검증을 소유한다.
- [Phase 0 검증](phase-zero-verification.md)은 현재 기반·인증·암호·이행 검증을 소유한다.
- [검증 결과](verification-results.md)는 확인된 증거와 재사용 한계를 소유한다.
- [출시 검증 계획](release-verification-plan.md)은 남은 시나리오와 출시 완료 기준을 소유한다.
- 실행 명령과 환경은 [프로젝트 진입 지침](../../AGENTS.md)을 따른다.

## 판정 규칙

구현 상태와 검증 수준을 따로 기록한다.
STATIC_VERIFIED는 코드·문서의 정적 확인,
INTEGRATION_VERIFIED는 명시한 서버·DB 통합 범위,
BROWSER_VERIFIED는 명시한 실제 브라우저 흐름,
LIVE_ENV_VERIFIED는 실제 연계·운영 유사 환경 확인을 뜻한다.
고객 수용과 CLOSED 판정에는 각각 실제 근거가 필요하다.

일부 테스트 통과는 해당 기능·사용자·브라우저·환경·버전에만 적용한다.
미실행·실패·부분 확인·외부 확인 대기를 PASS로 합산하지 않는다.
다음 코드 변경에서 영향받은 결과는 현재성 확인 후 재사용하거나 다시 실행한다.

- [Phase 3 통합 후보 검증](phase-three-completion-verification.md): 최신 후보·로컬 완료 범위·외부 게이트.

- [로그인 진입·프로젝트별 고객 QA 검증](customer-portal-verification.md): 현재 변경의 후보·인증/프로젝트 격리·삭제/복구·브라우저 근거.

- [고객 담당자 계정·요청자 통계](customer-qa-accounts-verification.md): 일괄 초대·미가입자 활성화·소유자 전용 요청자/기간 집계·검증.

- [반복·가져오기 후속 검증](phase-four-refinement-verification.md): 이후 구간·혼합 정책·다중 창 충돌·대응 실행물 사본의 지정 근거.

- [개발 사본 도구 검증](development-checkpoint-verification.md): 원본 잠금·대응 파일 보존·해시/권한·실패 거부 근거.

- [일정 범위 화면 개선](calendar-scope-improvement-verification.md): 예외 기본값 전파 방지·수정 값 보존·가져오기 정책 준비 개선의 현재 후보.

- [일정 검토 결함 검증](calendar-review-fixes-verification.md): 전체 수정 구간·종일 종료일·직접 입력 보존의 현재 후보.
