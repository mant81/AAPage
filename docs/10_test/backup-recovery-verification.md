# 백업·격리 복구·초기 성능 검증

[테스트 개요](README.md)에 속한다. 검증일은 2026-11-30 KST다.
지정 로컬 구현·검증은 완료이며 Phase 3 전체·운영 수용은 미완료다.
실행 계약은 [백업·복구](../06_iac/backup-recovery.md), 측정 조건과 남은 부하는
[성능 기준](../08_nonfunctional/performance-baseline.md), 전체 상태는 [Phase 3 결과](../00_project/phase-three-status.md)가 소유한다.

현재 후보와 추가 동시 부하는 [동시 부하 검증](phase-three-load-verification.md)에 연결한다. 아래 소스 식별과 측정은 당시 지정 범위의 근거로 보존한다.

## 후보와 환경

Git HEAD가 없는 work 작업 트리이며 전체 제품이 기존부터 untracked다. 커밋·push·원격 CI·운영 배포는 수행하지 않았다.
관리형 Linux·Java 25·Node 24·Gradle 9.8.0·Chromium에서 검증했다. 현재 DB 스키마는 V12이며 이번에 이행을 추가하지 않았다.

- 소스 SHA-256: `0bb300e3c150c843aba79150efda1d1c193859921ae31dcb4104196210934119`
- JAR SHA-256: `6dc7bccb2f98c1fb08adb45925a8fd7d24cb27d80b62dcae534b8f6631be6a41`
- 소스 식별은 src/frontend/tests/scripts/.github/workflows/gradle 아래 파일과 build.gradle/settings.gradle/package.json/package-lock.json/gradlew/gradlew.bat를 상대 경로순으로 정렬해, 각 `경로 UTF-8 + NUL + 파일 바이트 + NUL`을 이어 SHA-256으로 계산했다. 문서·data·빌드 산출물은 제외한다.
- 최종 JAR의 main 클래스 85개와 컴파일 산출물, 변경 자원과 소스의 일치를 확인했다.

## 실행과 결과

아래 명령은 저장소 루트에서 scripts/cloud-env.sh 환경을 적용해 실행했다. 테스트 DB·키·회원은 합성 fixture만 사용했다.

| 검사 | 명령 | 관찰 결과·범위 |
|---|---|---|
| 전체 서버·H2/MariaDB | `bash scripts/test-mariadb.sh` | 205건, 실패/오류/건너뜀 0; build/test-results/test와 build/reports/tests/test |
| 실행 산출물 | `./gradlew bootJar --no-daemon --max-workers=2` | 최종 JAR 생성 완료 |
| JS 구문/정적 확인 | `npm run check` | 통과 |
| 암호 유틸리티 | `npm run test:crypto` | 17건 통과 |
| 실제 JAR CLI | `npm run test:backup:cli` | 별도 Java 프로세스로 키/저장소 생성·원본 읽기 전용 FULL/LEDGER·새 H2 복구·기존 대상 거부·verify/prune 계획 보호, HTTP 미기동 확인 |
| 브라우저 회귀 | AGENTS.md의 11개 `test:browser` 계열 명령 | 인증·페이지·업무·일정·보관함/포스트잇·데이터 이동·품질·관리자·웹 개선·공유/첨부·회원 MFA 모두 통과 |
| 초기 API 측정 | `npm run test:performance` | 아래 조건의 저장 p95 목표 통과·다른 회원 접근/검색 거부 확인 |
| 문서 | `node harness/tools/check-docs.mjs AGENTS.md README.md docs` | 58개 Markdown, 오류 0·경고 0 |

서버 205건에는 BackupStore 4건, BackupService H2 6건, MariaDB 7건, 읽기 전용 이행 검사 1건이 포함된다.
MariaDB의 7번째 검사는 비어 있지 않은 합성 비밀번호를 환경으로 전달한 별도 maintenance main 프로세스에서 MariaDB 사본→새 H2 복구를 확인한다.
이 검사는 Gradle main runtime classpath를 사용하며 실제 JAR 실행은 별도 CLI 검사에서 확인했다.

## 백업과 복구의 확인 범위

AES-GCM 무작위 암호문·평문 미노출·다른 키/변조 거부, 인증된 시각 기준 35일 만료와 mtime 무시,
정리 계획 digest 변경 거부·symlink/권한/덮어쓰기 거부·실패 시 완료 파일 미게시를 확인했다.
24개 테이블의 명시적 허용 목록과 현재 메타데이터를 비교하고, 미등록 새 테이블을 조용히 누락하지 않고 거부한다.
복구는 트랜잭션으로 행·부모 관계·이력·암호화 첨부를 보존하며 잘못된 인증 본문은 롤백한다.
최신 별도 삭제 원장을 병합해 기한 전 탈퇴 차단·기한 후 본 삭제를 적용하고 기존 형식의 회원 ID도 처리한다.
기존 대상·오래된 원장·같은 저장소를 거부하며 세션/토큰/기기/푸시·임시 전송 회수, 활성 비밀번호 재설정·관리자 비활성화를 확인했다.

실제 개발 DB의 관리형 백업/복구·정리 삭제·실제 키 등록은 실행하지 않았다.
닫힌 개발 DB의 수동 사본 경로는 [재개 위치](../00_project/current-work.md#인계와-확인)에 보존한다.
이는 새 암호화 저장소의 자동 백업 근거가 아니다. 합성 fixture의 원본 파일/데이터 불변을 확인했다.

## 취소 회귀와 브라우저 품질

데이터 이동 회귀에서 모달 닫기와 암호화 완료가 겹치면 다운로드가 발생하는 결함을 발견해 수정했다.
비동기 완료 시 기존 폼의 연결 상태와 열린 모달을 함께 검사한다.
회귀 검사는 암호화를 미리 완료한 뒤 같은 JavaScript 작업 안에서 모달을 닫고 결과를 해제해 다운로드 0건을 확인한다.
[이전 데이터 이동 검증](data-transfer-verification.md)의 일반화된 취소 PASS는 철회하며 현재 재현 검사가 해당 보완의 근거다.

품질 검사에서는 실제 native 파일 선택을 키보드 Enter/전경 페이지로 실행하고,
자동 접근성 검사 뒤 저장 flush를 마친 후 응답 유실 fault를 설치해 의도한 위치/크기 요청을 가로채는지 확인하도록 fixture를 정리했다.
기존 복구·위치/크기 수용 assertion은 유지했다. 최종 품질 검사는 지정 27개 상태에서 자동 접근성 위반 0건과 키보드·초점·응답 유실/충돌/세션 복구를 통과했다.
실제 스크린리더·자동 판정 불가 항목·전체 브라우저/IME 수용은 별도 미완료다.

## 초기 성능 결과

격리 H2에 합성 회원 10,000명·페이지 10,000건을 두고 동시 요청 1개로 측정했다.
저장/검색 각각 예열 10회·측정 50회, 브라우저 fetch 시작→JSON 수신 시간이며 알림/푸시/탈퇴 작업은 껐다.

| 요청 | p50 | p95 | 최대 |
|---|---|---|---|
| 저장 | 10.0ms | 16.1ms | 20.5ms |
| 검색 | 8.9ms | 12.9ms | 16.5ms |

저장 revision/최종 본문, 본인 검색 결과, 다른 회원 페이지 404·검색 결과 0을 함께 확인했다.
저장 p95 1초 초기 목표를 만족하지만 UI debounce·WAN·MariaDB·다중 동시 사용자·대규모 알림·장시간 수용량 근거는 아니다.

최종 JAR를 dev/file 모드로 포트 3000에 재기동했다. 공개 홈/로그인/CSS는 200, 익명 페이지/워크스페이스 API는 401이었다.
기동 로그에서 기존 V12 유지·추가 이행 없음도 확인했다. 실제 관리자/MFA/푸시 키를 등록하지 않았다.

## 남은 수용 경계

자동 주기 실행/외부 매체·독립 연속 삭제 원장·실제 키 운영·RPO/RTO와 운영 복구 훈련은 미완료다.
복구 시 원장 내보내기 이후 쓰기/탈퇴 중단과 최신 출처 확보가 필요하며 이 도구가 연속 원장 보관을 보장하지 않는다.
전체 침투/외부 보안·법적 고지·수동 접근성·대규모 동시 부하·고객 수용·운영 배포는 완료로 집계하지 않는다.
Gmail 실계정 검증은 계정 추가 시점까지 이연한다.
