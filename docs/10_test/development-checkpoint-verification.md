# 개발 사본 도구 검증

[테스트 개요](README.md)에 속한다. 2026-12-07 KST 기준이며 [개발 사본 CLI](../06_iac/backup-recovery.md#개발-사본-cli)의 지정 로컬 범위를 소유한다.
기존 반복 일정·혼합 가져오기 작업 트리와 실행 중인 개발 앱을 보존했다. 이 변경은 독립 JDK 도구·합성 검사·실행/CI 안내이며 애플리케이션 클래스/자원·DB 스키마/데이터·실행물을 바꾸지 않는다.

## 판정과 검사

**지정 로컬 도구 구현·검증: 완료. Phase 3 전체·Phase 4 전체: 미완료.**

`source scripts/cloud-env.sh` 뒤 `npm run test:checkpoint:cli`를 실행해 통과했다. JDK 25·Node 24·Linux/POSIX와 기존 V14 JAR·테스트 클래스의 BackupCliFixture를 사용했다. 사본 검증 자체는 Java 표준 API만 사용하며 별도 라이브러리·브라우저를 요구하지 않는다.

| 경계 | 결과 |
|---|---|
| 정상 종료 H2/실행물 사본·반복 검증 | 완료, 원본/사본 SHA-256 일치와 원본 바이트 불변 |
| 권한·실행 스크립트 | 완료, 디렉터리 0700·파일 0600, 실제 bash wrapper의 검증 성공 |
| 실제 JAR가 사용하는 H2 잠금 | 완료, 임의 루프백 포트/합성 DB·작업 비활성 fixture의 readiness 200 후 SOURCE_IN_USE 거부, 출력 디렉터리 미생성 |
| 정상 종료 후 사본 | 완료, fixture 종료 후 복사 성공과 종료 상태 DB 해시 보존 |
| 기존 대상·심볼릭 링크 입력/부모 | 완료, 거부하고 기존 사본/원본 보존 |
| 파일 변조/누락·미완성 manifest·권한 이상 | 완료, JAR/DB 변조·manifest 누락/INCOMPLETE·파일 0644/디렉터리 0755 모두 거부 |
| 잘못된 입력 | 완료, 잘못된 JAR·누락 DB·알 수 없는 인수·중복 옵션을 거부 |
| 출력·부작용 | 완료, 고정 상태/오류 코드만 출력, 합성 회원 본문/비밀번호 값 제외, CLI의 서버 실행/복구·역할/키 등록 없음 |

명령은 신규 대상만 생성하고 원본 H2의 배타 FileChannel 잠금을 사본/영수증 확인까지 유지한다. 복사 전후 원본 해시·파일 식별자·크기/변경 시각과 사본 해시가 모두 일치해야 READY다. 필수 파일/권한/형식/해시·DIMPage JAR 구조를 확인한 뒤 manifest를 완료 영수증으로 사용한다.
실행 중인 실제 개발 DB/사본/키를 테스트 입력에 사용하지 않았다. 모든 합성 경로·실행 프로세스는 테스트가 정리했다. CI에는 애플리케이션/testClasses 빌드 다음 `test:checkpoint:cli`를 추가했다. 원격 CI 실행 결과는 아니다.

## 후보와 근거 재사용

| 대상 | SHA-256 |
|---|---|
| 소스/fixture/빌드 입력 223개 | `1827bcf1c69cd0fe264b4b3fc490d6151def92a3c8546e260e0846d7a06f68f4` |
| build/libs/DIMPage-0.1.0.jar | `2a07d43680805b9694395bc35b87c99a076b6be6492029c5e9dfb07fd836c1b2` |

[경로순 식별 방식](phase-three-completion-verification.md#후보와-재현)을 사용했다. main 클래스/자원 141개가 JAR와 바이트 일치했다.
앱 클래스/자원은 [반복·가져오기 검증](phase-four-refinement-verification.md)의 후보와 동일하므로 해당 서버 275건·암호화 17건·영향 브라우저/CLI 통과 근거를 재사용한다. 이번에 전체 서버/브라우저를 재실행했다고 집계하지 않는다. 새 Java 파일은 Gradle 배포 JAR에 들어가지 않는 독립 소스 실행 도구다.
로그와 새 도구/fixture의 해시는 build/development-checkpoint-evidence에 보존한다. `bash -n scripts/development-checkpoint.sh`, `node --check tests/development-checkpoint.cli.mjs`, 문서/링크 검사와 `git diff --check`를 통과했다.
3000 포트의 개발 앱은 기존 최종 JAR로 유지하고 익명 API의 401·health ready/live 200을 확인했다. 재빌드/개발 DB 변경은 수행하지 않았다.

## 한계와 남은 범위

이 도구는 주어진 로컬 파일 두 개의 바이트 보존을 확인한다. 실제 DB 내용·스키마/JSON의 실행물 호환성·삭제 원장 최신성·장기 보존·원본 상실 복구·운영 수용을 대신하지 않는다. 해시 manifest는 인증된 관리형 암호화 백업이 아니다. 다른 소유자 입력 거부는 코드에 있지만 실제 다른 사용자 계정으로 실행한 검사는 포함하지 않았다.
기존 수동 사본과 관리형 FULL/LEDGER는 형식/보존 경계가 다르며 변경하지 않았다. Phase 3의 [외부 게이트](phase-three-completion-verification.md#외부-게이트와-인계), Phase 4의 [별도 범위](../00_project/phase-four-status.md)는 여전히 미완료다. 추가 엔진 다운로드 정책도 이전과 동일하게 제한되어 반복 다운로드를 시도하지 않았다.
