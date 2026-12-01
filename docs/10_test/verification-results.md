# 현재 검증 근거

[테스트 개요](README.md)에 속한다.
이 문서는 문서 정리 기준의 이전 근거와 관찰 한계를 보존한다.
이후 기반·인증 검증은 [Phase 0 검증](phase-zero-verification.md),
핵심 페이지 검증은 [Phase 1 검증](phase-one-verification.md)에 연결한다.
현재 후보와 통합 검증은 [Phase 3 통합 검증](phase-three-completion-verification.md)이 소유한다.
기존 제품/회귀 근거의 재사용 범위와 한계도 해당 문서에서 확인한다.

## 서버 자동 검증

기존 실행은 저장소 루트의 Gradle test bootJar이며 관리형 Linux·JDK 25·별도 메모리 H2에서 수행했다.
보존된 JUnit XML의 최근 실행 시각은 2026-11-26 00:26 UTC, 2026-11-26 09:26 KST다.
[WorkspaceSecurityTest](../../src/test/java/com/dimpage/WorkspaceSecurityTest.java)의 8개와
[LoginRateLimitFilterTest](../../src/test/java/com/dimpage/LoginRateLimitFilterTest.java)의 1개가 실패·건너뜀 없이 통과했다.
원본 결과 경로는 build/test-results/test, HTML 보고서는 build/reports/tests/test다.
이 산출물은 Git 제외 대상이므로 새 환경에서 재실행할 수 있다.

검증된 범위는 인증·CSRF·로그아웃, 회원 간 워크스페이스 격리·소유자 위조 무시,
revision 충돌·트리 검사, 인증 링크 재사용·재발송·만료,
재설정·변경 후 기존 세션 무효화, 메일 실패 가입 롤백, 시도 제한이다.
메일은 mock이며 실제 SMTP·MariaDB·개별 페이지 API·운영 침투 검증은 포함하지 않는다.

## 기존 브라우저 관찰

기존 Chromium·Playwright 관찰에서 페이지·하위 페이지·업무·일정 생성,
보관함 잠금·암호화 왕복·잘못된 비밀번호 거부,
한국어 본문·표 저장 후 새로고침 복원,
QA 검색·접수·상태 변경과 프로젝트 문서 이동을 확인했다.
1672×941 참조 화면과 390px 모바일 홈에서 가로 넘침·pageerror가 없었다.

인증 흐름에서는 비밀번호 불일치, 가입·개발 메일 생성·인증·로그인,
재설정·다른 기기 세션 종료·비밀번호 변경·재로그인·전체 로그아웃을 확인했다.
브라우저용 임시 스크립트와 캡처는 /tmp/dimpage-browser 및 /tmp/dimpage-*.png에 있었으며 버전 관리되지 않는다.
이번 정리에서 이 흐름을 다시 실행하지 않았다.
따라서 재현 가능한 현재 전체 브라우저 수용 완료로 집계하지 않고 과거 관찰 근거로 유지한다.

## 이번 문서 작업의 검증

하네스 사본 일치, PRD 원문 보존, 문서 링크·앵커,
필수 소유 폴더와 요구사항 추적 누락을 확인한다.
실제 실행 결과와 남은 인계 사항은 미커밋 동안 [현재 위치](../00_project/current-work.md)에 둔다.
문서 검증의 통과가 제품 출시·외부 연계의 통과를 뜻하지 않는다.
