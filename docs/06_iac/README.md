# 인프라·환경·배포

[전체 문서 개요](../README.md)로 돌아간다.
현재 도구와 실행 명령은 [프로젝트 진입 지침](../../AGENTS.md)이 소유한다.

## 개발 환경

- [cloud-install.sh](../../scripts/cloud-install.sh)는 JDK 설치·체크섬 검증·npm 설치·편집기 빌드·서버 테스트·JAR 생성을 수행한다.
- [cloud-env.sh](../../scripts/cloud-env.sh)는 관리형 클라우드의 JAVA_HOME·Java PATH·프록시·시스템 TLS 신뢰·캐시를 활성화한다.
- [application.yml](../../src/main/resources/application.yml)은 기본 dev·H2와 mariadb·gmail·smtp·staging·prod 프로필을 제공한다.
- 개발 실행 데이터는 data, 서버 산출물은 build/libs, 편집기 번들은 src/main/resources/static/editor.js에 둔다.
- H2 파일 DB를 사용하는 동일 작업 디렉터리에서는 앱 프로세스 하나만 실행한다.
- JDK와 캐시·의존성 파일은 유지될 수 있으나 프로세스는 새 환경에서 다시 시작해야 한다.

MariaDB는 DB_URL, DB_USER, DB_PASSWORD가 필요하다. SMTP의 설정과 현재 외부 연계 조건은
[메일 연계](../07_integration/README.md)가 소유한다.

## 환경과 CI

dev는 개발 캐시·file 메일을, staging·prod는 외부 DB 설정·템플릿 캐시·Secure 쿠키를 사용한다.
prod는 HTTPS 링크·Secure 쿠키·SMTP 모드가 충족되어야 시작할 수 있다.
Gmail 계정 추가 전 기본 실행은 dev다. 계정 등록 후 dev,gmail 또는 prod,gmail 조합을 적용한다.

[GitHub 검증 workflow](../../.github/workflows/verify.yml)는 고정된 action SHA와 MariaDB image digest를 사용한다.
Node 문법·암호·번들, 서버·H2/MariaDB·TLS, 브라우저, 문서 검증을 수행하도록 정의했다.
동등한 로컬 단계는 검증하며 GitHub 원격 job 실행은 실제 커밋·push 이후 확인해야 한다.
운영 배포 단계는 포함하지 않는다.

## 배포 목표와 미완료 항목

dev·staging·prod 환경 분리, CI/CD, DB migration·배포 전 백업,
HTTPS·Secure 쿠키, 시크릿 공급·권한, 모니터링·장애 대응·롤백을 설계하고 검증해야 한다.
관리형 클라우드 설정 초안 저장과 실제 환경 게시·운영 배포는 각각 확인한다.
현재 운영 인프라·도메인·국가·서비스 계정은 미지정이다.

검증은 [출시 검증 계획](../10_test/release-verification-plan.md)을 따른다.

## 예약 작업자

서버 작업자는 기본 15초 주기로 실행하고 DB에 예약·전달 상태를 보관한다.
dimpage.reminders.enabled=false로 작업자를 끌 수 있으며 poll-ms·initial-delay-ms로 주기를 구성한다.
dimpage.reminders.max-batches는 실행당 최대 100건 조회 배치의 수로 1부터 100까지의 정수만 허용하며 기본값은 1이다.
계획 스캔은 실행당 한 번 수행하고 배치가 비거나 새 작업이 없으면 조기에 끝낸다. 실패한 동일 작업을 같은 실행에서 반복 시도하지 않는다.
설정을 늘리면 한 실행의 DB/CPU 사용과 실행 시간이 늘어난다. 기본 15초 fixed-delay는 실행 종료 후 기다리므로 처리량/지연 목표에 맞춰 별도 측정한다.
여러 인스턴스는 동일 DB의 사용자 workspace 잠금과 예약별 유일 키를 사용한다.
현재 계획 보충은 활성 workspace를 순회하므로 대규모 사용자 부하와 인덱스/운영 관측은 출시 검증 대상이다.
실패 5회 이후 FAILED 상태는 알림 센터의 예약 상태에서 확인하고 재시도할 수 있다.

## 데이터 이동 상태

Flyway V5는 임시 처리/영수증 테이블을 추가한다. 기존 V1~V4 마이그레이션은 변경하지 않는다.
정리 작업자는 애플리케이션 안에서 60초 간격으로 만료 본문과 보존 기간이 지난 기록을 정리한다.
운영 프록시의 업로드 제한도 [API 크기 계약](../05_api/README.md#데이터-이동)에 맞춰 배포 시 확인한다.
이동식 회원 파일은 운영 DB 전체 백업을 대신하지 않는다.

## 관리자 MFA 배포 설정

prod는 DIMPAGE_ADMIN_MFA_KEY(Base64 32바이트)를 필수로 검증한다. dev의 빈 설정은 일반 기능 개발을 허용하되 MFA를 사용할 수 없다.
실제 키 주입·운영자 지정·키 회전/복구·다중 인스턴스 세션·감사 보존은 아직 운영 검증하지 않았다.
역할과 키 취급은 [운영자 접근](../09_security/admin-access.md)을 따른다. 자동 가입/DDL은 운영자를 만들지 않는다.
Flyway V6는 운영 권한·MFA·감사 테이블과 회원 상태 버전을 추가한다. V1~V5는 변경하지 않는다.
개발 DB는 V6 이행 후 정상 기동을 확인하고 종료 상태의 사본을 보관했다.
이행 전 복구 기준은 기존 V5 닫힌 백업이며 현재 경로는 [재개 위치](../00_project/current-work.md)가 소유한다.

## 로컬 후속 기능 실행

현재 실행 목표는 외부 서버/도메인 없는 로컬 dev/file 모드다. 실제 SMTP는 계정 등록 전까지 이연한다.
Flyway V7~V11은 탈퇴 원장·템플릿·초대 공유·암호화 첨부·회원 MFA 테이블을 추가한다.
DIMPAGE_MEMBER_MFA_KEY는 Base64 32바이트 키이며 미설정 시 DIMPAGE_ADMIN_MFA_KEY를 사용한다.
두 값이 모두 없으면 회원 MFA를 새로 활성화할 수 없다. 테스트는 격리 fixture 키를 사용하고 실제 회원 키를 등록하지 않는다.
삭제 주기 작업은 기본 60초 간격/초기 60초 후 실행하고 dimpage.retention.enabled=false로 비활성화할 수 있다.
비활성화는 운영의 7일 삭제 의무를 충족하지 않으므로 운영에서는 작업 상태·실패와 원장 별도 보관을 확인해야 한다.
서비스 워커/PWA는 HTTPS 또는 localhost의 secure context가 필요하다. 설치 가능 여부/메뉴는 브라우저·OS에 따른다.
실제 푸시 발송·35일 백업 만료/복구·성능 목표·공개 운영 배포는 이 기능 구현으로 완료되지 않는다.

## 선택 웹 푸시 설정

V12는 구독과 전달 작업을 추가한다. DIMPAGE_PUSH_PUBLIC_KEY/PRIVATE_KEY는 P-256 VAPID 쌍,
DIMPAGE_PUSH_SUBJECT는 mailto 또는 HTTPS 연락 주소, DIMPAGE_PUSH_STORAGE_KEY는 Base64 32바이트 AES 키다.
세 VAPID 값이 모두 비면 서버 전달을 끄고, 일부만/잘못 설정되면 시작 검증에서 거부한다.
저장 키가 없으면 configured=false로 구독을 받지 않는다. 실제 값은 문서·저장소·로그에 넣지 않는다.
dimpage.push.enabled=false는 15초 전달 작업을 비활성화한다. 로컬 기본은 키 미등록으로 외부 발송하지 않는다.
서버는 JDK HTTP Client의 3초 연결/5초 요청 제한과 리다이렉트 금지를 사용한다.
web-push 5.1.2의 암호화/VAPID 준비 경로만 사용하고 오래된 비동기 HTTP/CLI 전이 의존성은 제외했다.
실제 외부 키 공급·브라우저 구독·기기/OS 표시 검증은 별도 작업이다.

- [로컬 암호화 백업·격리 복구](backup-recovery.md): 별도 maintenance 도구·35일 보존·삭제 원장·기존 DB 보호.

## 로컬 컨테이너

[Dockerfile](Dockerfile)과 [Compose](compose.yml)는 빌드한 JAR만 포함하고 UID 10001·읽기 전용 루트·권한 제거·로컬 주소 포트·전용 데이터 볼륨을 사용한다.
먼저 bootJar를 생성한 뒤 저장소 루트에서 `docker compose -f docs/06_iac/compose.yml up --build -d`로 실행한다.
이는 dev/file·H2 로컬 실행이며 공개 HTTPS/SMTP 운영 구성이 아니다. 기존 앱의 포트 3000과 동시에 사용하지 않는다.
상태 점검은 /health/live와 /health/ready, 회원/DB 유지 확인 후 중지에는 `docker compose -f docs/06_iac/compose.yml down`을 사용한다. 데이터 볼륨 삭제 옵션은 일반 중지에 사용하지 않는다.
