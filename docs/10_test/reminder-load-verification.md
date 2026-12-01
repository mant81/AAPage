# 대규모 앱 내 알림 계획·전달 검증

[테스트 개요](README.md)에 속한다. 검증일은 2026-12-01 KST다.
지정 로컬 기능·검사는 **완료**, Phase 3 전체와 운영 알림 지연 수용은 **미완료**다.
작업자 설정은 [예약 작업자](../06_iac/README.md#예약-작업자), 조건/남은 부하는
[성능 기준](../08_nonfunctional/performance-baseline.md), 전체 상태는 [Phase 3 결과](../00_project/phase-three-status.md)가 소유한다.

## 후보·변경 범위

Git HEAD가 없는 work 작업 트리이며 전체 소스·docs가 기존부터 untracked다. 단일 작성자가 기존 작업을 보존했다.
변경은 ReminderWorker의 제한된 배치 설정과 반복 방지·관련 단위 검사·합성 부하 fixture/runner·명령/CI·문서다.
기본 실행당 1배치와 100건 조회는 유지한다. 새로운 max-batches 설정으로 한 번의 계획 스캔 뒤 여러 배치를 처리할 수 있다.
UI·소유권 정책·DB 스키마는 변경하지 않았고 V12를 유지한다. 실제 키·운영자 등록·실제 회원 조작·운영 배포·커밋/push는 수행하지 않았다.

- 소스 SHA-256: `064f4f019db87d6efbb9e563213be8a893a78cba5438a403f90639718d65d067`
- JAR SHA-256: `854dd74ead93121be7143bf4e815bf2bb74a18b7ccccb2dc7031956a06ea3e1c`
- 소스 식별 방식은 [해시 규칙](backup-recovery-verification.md#후보와-환경)의 경로순 정렬/NUL 구분 방식과 같다. 문서와 data는 제외한다.
- JAR의 main 클래스 85개와 자원 41개가 현재 산출물/소스와 바이트 일치한다.
- 관리형 Linux·Java 25·Node 24·H2·Chromium. 부하 프로세스는 최대 힙 768MiB다.

## 실행과 관찰

저장소 루트에서 scripts/cloud-env.sh를 적용했다.

| 명령 | 결과·범위 |
|---|---|
| `bash scripts/test-mariadb.sh bootJar` | 전체 서버 H2/격리 MariaDB 209건, 실패/오류/건너뜀 0, 최종 JAR 생성 |
| `./gradlew testClasses --no-daemon --max-workers=2` | 독립 fixture의 최종 소스 컴파일 |
| `npm run test:performance:reminders` | 실제 작업자/트랜잭션 서비스로 활성 비율 1/10/100% 전체 전달·취소·중복/비공개 제목 검사 통과 |
| `npm run check` | 제품 JS 구문 검사 통과 |
| `node --check tests/phase-three-reminder-load.mjs` | 새 runner 구문 검사 통과 |
| `./node_modules/.bin/prettier --check tests/phase-three-reminder-load.mjs` | 형식 통과 |
| `npm run test:browser:calendar` | 최종 JAR의 반복 CRUD·재시작 후 예약 전달·프라이버시/격리·읽기/미루기/취소·모바일/DST 회귀 통과 |
| `npm run test:browser:admin` | 최종 JAR의 관리자/MFA·권한 거부·회원 상태/감사·운영 화면 회귀 통과 |
| `npm run test:backup:cli` | 최종 JAR의 비웹 읽기 전용 사본/별도 원장·새 격리 복구·인증 초기화·기존 대상 거부·정리 계획 보호 통과 |
| `node harness/tools/check-docs.mjs AGENTS.md README.md docs` | 60개 Markdown, 오류 0·경고 0 |

서버 결과는 build/test-results/test와 build/reports/tests/test다. 새 ReminderWorkerTest 4건은 배치 상한과 다음 실행,
빈 배치 종료, 전달/재시도 상태 쓰기 실패 시 같은 실행 내 반복 방지와 실패 기록, 잘못된 설정 거부를 확인한다.
기존 CalendarDomainTest/MariaDB 검사는 실제 트랜잭션 실패 롤백·backoff 보존·5회 실패·수동 재시도·만료와 동시 전달 유일성을 다시 통과했다.

원본 로그는 /tmp/dimpage-reminder-full.log, /tmp/dimpage-reminder-fixture-compile.log,
/tmp/dimpage-reminder-load.log, /tmp/dimpage-reminder-calendar.log, /tmp/dimpage-reminder-admin.log, /tmp/dimpage-reminder-cli.log다.
/tmp 로그는 환경 재생성 시 사라지며 버전 관리되는 runner와 fixture로 재현한다.
원격 CI에는 새 명령을 연결했으나 실제 원격 실행은 하지 않았다.

## 부하 모델과 결과

각 비율마다 별도의 새 임시 H2에 회원/워크스페이스/페이지 각 10,000개를 생성했다.
활성 비율은 알림을 설정한 회원 비율이다. 나머지 회원도 계획 스캔 대상인 ACTIVE 계정이다.
활성 회원마다 업무·일정 각 1개를 두고 동일한 기한에 총 200/2,000/20,000건이 도래한다.
전체 계획 수·아직 도래하지 않은 알림 0건·반복 계획 후 예약 중복 0건을 확인했다.
계획 후 업무 완료 1건·페이지 삭제에 따른 2건·회원 정지에 따른 2건을 취소하도록 데이터를 변경했다.
이는 합성 fixture만의 변경이며 실제 회원·개발 DB는 사용하지 않았다.

실제 Spring 비웹 context에서 예약 스케줄러를 끄고 작업자의 run을 호출했다.
테스트 전용 Clock으로 기한을 동시에 도래시키고 이후 nanoTime에 따른 경과를 진행한다.
max-batches=100을 사용하며 미처리 예약이 없어질 때까지 주기 대기 없이 다음 run을 호출한다.
계획 시간은 첫 전체 스캔, 처리 지연은 공통 기한부터 알림 DB 생성까지다. 원격 푸시/사용자 표시/기본 15초 대기는 포함하지 않는다.

| 알림 설정 회원 | 계획 예약 | 전달 알림 | 취소 | 첫 계획 | 대기 생략 전체 처리 | run 횟수 | 생성 지연 p50/p95/최대 |
|---|---|---|---|---|---|---|---|
| 1%: 100명 | 200 | 195 | 5 | 1,813.60ms | 693.63ms | 1 | 648 / 689 / 692ms |
| 10%: 1,000명 | 2,000 | 1,995 | 5 | 1,810.22ms | 1,054.94ms | 1 | 857 / 1,035 / 1,052ms |
| 100%: 10,000명 | 20,000 | 19,995 | 5 | 2,944.41ms | 7,023.06ms | 2 | 3,920 / 6,874 / 7,022ms |

100%의 두 run은 3,920.77ms와 3,097.27ms였으며 실행당 최대 전달은 10,000건이었다.
모든 비율에서 예기치 않은 재시도와 중복 알림은 0건이었다.
전달 상태/알림 수·회원별 분포·알림과 예약의 복합 소유자 키/ID·취소 대상 제외·기본 비공개 제목을 검증했다.
전달 후 작업자를 다시 실행해 알림 수가 증가하지 않는지도 확인했다.

최종 JAR를 dev/file·포트 3000으로 재기동했고 기존 V12 유지·추가 이행 없음을 확인했다.
공개 홈/로그인/CSS는 200, 익명 페이지/워크스페이스 API는 401이었다. 실제 관리자/MFA/푸시 키는 등록하지 않았다.

## 수용 한계와 남은 작업

기본 max-batches=1은 유지되므로 운영 설정 없이 위 처리량을 얻는다고 해석하면 안 된다.
한 번에 100건인 기본값에서 약 2만 예약을 처리하려면 약 200회의 run이 필요하며,
기본 fixed-delay 15초의 run 사이 대기만 약 49분 45초다. 이는 설정/상한에 따른 계산이며 기본 설정을 50분간 실측한 결과가 아니다.
max-batches=100도 실제 실행에는 run 종료 후 대기·첫 실행까지 지연과 DB/서버 경합이 더해진다.
이 검사는 앱 내 알림의 제한된 처리 경로이며 실제 15초 스케줄·재시작 중 대량 복구·여러 인스턴스/운영 MariaDB·동시 사용자 부하는 미완료다.
대규모 장애 주입/재시도 부하는 실행하지 않았다. 실제 실패/backoff/최대 5회는 서버 도메인 검사에서 별도로 확인했다.

이전 [동시 저장/검색](phase-three-load-verification.md)의 결과는 당시 조건의 근거로 유지한다.
이번에 해당 성능 수치를 재측정하거나 기존 전체 브라우저 11개/암호 유틸리티 17개를 새로 실행하지 않았다.
UI/암호 코드와 자원이 불변인 범위의 과거 근거를 재사용하며 이번 작업자 회귀는 전체 서버·일정/관리자 브라우저·비웹 CLI로 확인한다.
운영 부하 목표·장시간/DB 잠금·대량 페이지 UI·운영 백업/독립 원장·수동 접근성·외부 보안 수용은 남아 있다.
