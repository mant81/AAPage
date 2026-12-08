# 로컬 암호화 백업과 격리 복구

[환경·배포](README.md)에 속한다. 정책은 [탈퇴/보존](../01_feature/account-retention.md)을 따른다.

## 실행 계약

앱 내부 자동 사본은 dimpage.backup.enabled=true로 별도 활성화하며 기본값은 false다.
key-file/full-store/ledger-store에는 소유자가 준비한 별도 키와 두 전용 저장소 경로를 지정한다. 앱이 키나 저장소를 임의 생성하지 않는다.
기본 60초마다 삭제 원장을 내보내고 최초 실행/기본 1시간 간격으로 전체 사본을 생성한다. full-interval-ms는 60초~24시간 범위다.
같은 프로세스의 겹친 실행은 건너뛰고, 변조/다른 키/저장소는 거부한다. 새 원장 생성 성공 후 인증된 35일 만료 파일만 정리한다.
실패는 내용/경로/키를 기록하지 않고 관리자에게 FAILED 상태로 제공한다. 상태/시각은 프로세스 재시작 시 초기화한다.
이는 주기적 암호화 원장 사본이며 트랜잭션별 독립 연속 원장이나 오프사이트 매체를 대체하지 않는다. 복구 후보의 격리/최신 출처 확인 계약은 유지한다.

현재 대상은 로컬 H2와 전용 MariaDB다. 웹 관리 API로 DB 전체 다운로드나 원본 DB 덮어쓰기를 제공하지 않는다.
암호화 백업은 별도 maintenance CLI의 읽기 일관성 트랜잭션으로 모든 DIMPage 테이블을 기록한다.
H2 파일은 앱을 종료한 뒤 실행하고 MariaDB는 InnoDB의 REPEATABLE READ snapshot을 사용한다.
기존 미커밋 작업·data/backups의 수동 개발 사본은 새 저장소의 자동 삭제 대상으로 삼지 않는다.

새 관리 저장소는 전용 빈 디렉터리·고유 marker·0700 권한, 키 파일은 외부 경로·32바이트·0600으로 만든다.
저장소를 별도 매체로 복사할 때 .dimpage-store marker와 소유/권한을 함께 보존한다. 새 init으로 만든 UUID는 기존 암호문을 인수하지 못한다.
AES-256-GCM·임의 12바이트 IV를 사용하고 형식/시각/스키마/종류/저장소/키 식별자를 AAD로 인증한다.
전체 DB·삭제 원장은 각각 FULL/LEDGER 암호문으로 저장한다. 데이터·키·SQL·회원 값은 CLI 출력/로그에 기록하지 않는다.
완료 파일만 원자적으로 게시하며 예외 종료 시 자신 소유 임시 파일만 정리한다.
강제 종료/전원 손실로 남은 .partial은 완료 백업으로 취급하지 않으며 운영자가 별도로 확인한다.

보존 상한은 인증된 생성 시각부터 35일이다. mtime·파일 이름으로 만료를 판단하지 않는다.
prune은 먼저 무결성과 저장소 소유를 검사해 만료 후보와 plan digest를 출력한다.
실제 삭제에는 apply와 같은 digest를 요구한다. 잘못된 키·변조·symlink·후보 변화는 삭제 전 거부한다.
기존 임의 파일·다른 저장소·다른 키의 파일을 지우지 않는다.

## 복구 경계

restore의 선택 옵션 --member=회원ID는 새 빈 격리 DB에 해당 회원 행과 소유 데이터만 복구한다.
다른 회원·관리자 감사·페이지 공유는 가져오지 않는다. 기존 로그인/권한 초기화와 최신 원장 재적용은 전체 복구와 같다.
선택한 회원이 전체 사본에 없거나 기존 데이터가 있는 대상이면 거부한다. 실제 운영 DB로 병합하거나 서비스를 개방하는 명령은 제공하지 않는다.

restore는 새 빈 격리 DB에만 허용한다. 원본/기존 회원이 있는 대상은 거부한다.
무결성·35일 기한·현재 스키마와 일치하는 FULL 백업 및 별도 LEDGER를 먼저 검증한다.
삭제 원장은 백업보다 새롭고 5분 이내 생성된 것으로 제한한다. 오래된 원장으로 안전하게 복구됐다고 판정하지 않는다.
원장이 최신이라는 운영 출처는 지정 담당자의 별도 보관/내보내기 절차가 보장해야 한다.
이 CLI는 원장 export 이후의 삭제 요청까지 자동으로 외부 저장했다는 보장을 제공하지 않는다.
원본 상실로 최신 원장을 확보할 수 없으면 복구 후보를 서비스에 개방하지 않고 별도 사고 복구 검토가 필요하다.

행/관계·페이지 부모를 복원한 뒤 최신 삭제 원장을 병합하고 기한 전 접근 차단/기한 후 본 삭제를 재적용한다.
복구 DB의 기존 인증 토큰·기기·임시 전송·푸시 연결/작업은 폐기한다.
모든 회원 세션을 회수하고 활성 계정 비밀번호 재설정을 요구하며, 운영자 역할은 비활성화해 별도 재등록을 요구한다.
보관함·MFA·첨부의 암호문은 그대로 보존하며 해당 원래 키/사용자 비밀번호 없이는 복호화하지 않는다.
복원 실패는 격리 후보를 미완료 상태로 남기고 정상 서비스로 전환하지 않는다. 원본 DB를 수정하거나 삭제하지 않는다.

## 검증과 운영 한계

격리 H2/MariaDB의 사본 데이터·트리/FK·원장 재적용·비밀 제외·키/변조 거부·35일 경계·prune 계획 충돌·기존 DB 보호를 검증한다.
실제 회원 데이터 복구·키 등록·기존 백업 삭제는 테스트 대상이 아니다.
자동 주기 실행·별도 매체/오프사이트·연속 삭제 원장 보관·키 회전/분실 복구·실제 운영 RPO/RTO·개인 단위 운영 복구는 별도 미완료다.
현재 새 저장소는 실제 개발 환경에 등록하지 않는다. 지정 운영 구성 전 관리 화면의 백업 상태는 미설정으로 유지한다.

## 실행 방법

JDK 25·Linux/POSIX 파일 권한이 필요하다. 먼저 JAR와 테스트 보조 클래스를 빌드한다.
CLI는 PropertiesLauncher로 별도 main을 실행하며 HTTP와 예약 작업을 강제로 끈다.
H2 source는 IFEXISTS/ACCESS_MODE_DATA=r로 열고 Flyway validate만 수행한다. 보류 중인 migration은 적용하지 않고 거부한다.
MariaDB는 별도 DIMPAGE_MAINTENANCE_DB_PASSWORD를 비밀 관리 경로에서 프로세스 환경으로 주입한다. 명령 인수에 비밀번호를 넣지 않는다.
복구 대상 H2는 새 sa/빈 DB 비밀번호이며, 애플리케이션 회원 비밀번호는 모두 재설정 상태다.

아래 경로·백업 ID는 실제 운영자가 정한다. 기존 저장소를 init하거나 기존 키를 덮어쓰지 않는다.

```bash
source scripts/cloud-env.sh
./gradlew test bootJar --no-daemon --max-workers=2

dimpage_recovery_root="$HOME/.local/share/dimpage-recovery"
mkdir -p -m 700 "$dimpage_recovery_root/keys"
bash scripts/backup-maintenance.sh keygen --key-file="$dimpage_recovery_root/keys/backup.key"
bash scripts/backup-maintenance.sh init --store="$dimpage_recovery_root/archives"
bash scripts/backup-maintenance.sh init --store="$dimpage_recovery_root/ledger"

# H2 앱을 종료한 뒤 실제 절대 경로로 바꿔 실행한다.
bash scripts/backup-maintenance.sh backup \
  --store="$dimpage_recovery_root/archives" \
  --key-file="$dimpage_recovery_root/keys/backup.key" \
  --database-url="jdbc:h2:file:/absolute/path/AAPage/data/dimpage;MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE"

# 복구 전 쓰기/탈퇴 요청을 중지하고 최신 원장을 별도 저장소로 내보낸다.
bash scripts/backup-maintenance.sh ledger \
  --store="$dimpage_recovery_root/ledger" \
  --key-file="$dimpage_recovery_root/keys/backup.key" \
  --database-url="jdbc:h2:file:/absolute/path/AAPage/data/dimpage;MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE"
```

FULL과 LEDGER의 DIMPAGE_RESULT.id를 각각 dimpage_full_id/dimpage_ledger_id에 지정한 뒤 검증/격리 복구한다.
다음 예시의 변수는 바로 위 명령 결과의 공개 ID이며 비밀 키 값이 아니다.

```bash
bash scripts/backup-maintenance.sh verify \
  --store="$dimpage_recovery_root/archives" \
  --key-file="$dimpage_recovery_root/keys/backup.key" --archive="$dimpage_full_id"

bash scripts/backup-maintenance.sh restore \
  --store="$dimpage_recovery_root/archives" \
  --key-file="$dimpage_recovery_root/keys/backup.key" --archive="$dimpage_full_id" \
  --ledger-store="$dimpage_recovery_root/ledger" --ledger="$dimpage_ledger_id" \
  --target-dir="$dimpage_recovery_root/new-isolated-candidate"

# 먼저 후보 목록과 digest를 확인한다. 실제 삭제는 지정 digest와 apply=true가 모두 필요하다.
bash scripts/backup-maintenance.sh prune \
  --store="$dimpage_recovery_root/archives" --key-file="$dimpage_recovery_root/keys/backup.key"
bash scripts/backup-maintenance.sh prune \
  --store="$dimpage_recovery_root/archives" --key-file="$dimpage_recovery_root/keys/backup.key" \
  --apply=true --plan-digest="$dimpage_prune_digest"
```

MariaDB source는 jdbc:mariadb://127.0.0.1:포트/DB 또는 localhost와 database-user를 사용한다.
CLI는 새 H2 디렉터리에만 복구한다. Java 서비스의 격리 MariaDB 복구는 전용 테스트 DB에서 검증한다.
source 키 파일은 백업/원장 저장소 밖에 보관하고 별도 복구 매체/권한/분실 대응은 운영 담당자가 마련한다.
원장 내보내기 이후의 삭제 요청이 생기지 않도록 전환 시점까지 쓰기를 멈춰야 한다. 5분 신선도 검사가 연속 원장 보관을 대신하지 않는다.
ISOLATED_RESTORED는 격리 DB 복원 결과이며 운영 전환/법적 수용/고객 수용 승인이 아니다.
원장 대상에 과거 운영자 역할이 복원되면 자동 삭제하지 않고 복구를 중단할 수 있다. 역할/탈퇴 기록의 별도 검토가 필요하다.

## 고객 포털 V13

V13 사본은 고객 포털/멤버십/QA를 포함한다. 전체 복구에서는 멤버십을 모두 초기화해 소유자의 재초대와 고객 재수락을 요구한다.
단일 회원 복구는 고객 포털/멤버십/QA를 가져오지 않는다. 최신 삭제 원장으로 reporter_id의 타 프로젝트 접수도 제거한다.
기존 V12 사본은 V12 실행물과 함께 보존하며 현재 V13 CLI로 강제 읽기/복구하지 않는다.

V14 가입 대기 초대도 전체 사본에 포함하되 복구 시 초기화한다. 단일 회원 복구에는 포함하지 않는다. 보존 작업은 만료 이메일 초대와 탈퇴한 회원의 가입 대기 초대도 정리한다.

## 반복 구간과 대응 실행물

이후 일정의 firstOccurrence는 JSON 확장이며 스키마 번호는 V14다. 이전 실행물은 이 경계를 해석하지 않으므로 스키마 번호만 같다고 이전 JAR 단독 교체를 허용하지 않는다. 빌드 전에 개발 프로세스/포트의 종료를 확인하고 닫힌 DB와 기존 실행물 모두를 별도 사본에 복사해 바이트 해시·소유자 전용 권한을 검증한다. 실패 시 빌드를 진행하지 않는다.
복구는 대응 JAR/DB를 격리 대상에 함께 준비하고 health/현재성·업무 데이터·삭제 원장을 별도 확인한 뒤 판단한다. 실행물/DB 해시·사본의 격리 기동 근거는 [후속 검증](../10_test/phase-four-refinement-verification.md)에 연결한다. 이 수동 개발 사본은 관리형 암호화/오프사이트 사본이나 실제 운영 RPO/RTO 근거가 아니다.

## 개발 사본 CLI

JDK 25·Linux/POSIX에서 앱을 종료한 후 실행한다. 기존 실행물과 명시한 `.mv.db` 파일을 함께 복사하고 원본을 수정하지 않는다. 빌드하기 전에 성공 상태를 확인한다.

```bash
bash scripts/development-checkpoint.sh \
  --jar=build/libs/DIMPage-0.1.0.jar \
  --database=data/dimpage.mv.db \
  --directory=data/backups/development-before-change
bash scripts/development-checkpoint.sh \
  --verify=data/backups/development-before-change
```

대상 부모는 미리 존재해야 하고 대상 디렉터리는 새 경로여야 한다. 이미 존재하는 대상·심볼릭 링크 경로·다른 소유자의 입력을 거부한다. 앱이 사용하는 H2 파일은 배타 FileChannel 잠금 획득에 실패하므로 복사하지 않는다. 앱을 자동 종료하지 않으며 실행 중인 JAR를 빌드하는 명령도 포함하지 않는다.
성공은 `DIMPAGE_CHECKPOINT=READY`, 검증 성공은 `DIMPAGE_CHECKPOINT=VERIFIED`, 실패는 0이 아닌 종료 코드와 고정 오류 코드다. 스크립트/자동화는 실패 시 빌드를 중단해야 한다.

사본 디렉터리 0700·파일 0600에 DIMPage.jar·dimpage.mv.db를 저장한다. 두 원본의 복사 전후 해시·파일 식별자/변경 시각·복사본 해시를 비교하고 manifest.properties를 마지막에 기록한다. 검증은 필수 파일/형식·권한·SHA-256·DIMPage JAR 구조를 다시 검사한다. 실패한 생성이 만든 알려진 파일만 정리하며 기존 사본/원본을 덮어쓰지 않는다.
이 manifest는 원시 개발 파일의 점검 영수증이며 관리형 백업의 인증/암호화 형식과 다르다. 실제 DB 스키마/업무 내용·실행물 호환성·삭제 원장 최신성이나 재해 복구 수용을 증명하지 않는다. 재기동 확인은 사본을 다시 격리 복제한 대상에서 수행해 보존 사본을 변경하지 않는다.
사용한 JAR/DB 조합의 호환성은 별도로 검증한다. 스키마 번호가 같아도 JSON 의미가 달라질 수 있다. 생성한 개발 사본은 기존 수동 사본과 동일하게 관리형 35일 자동 정리에서 제외한다.

검증 명령은 `npm run test:checkpoint:cli`이며 실제 개발 DB/키 대신 합성 DB와 실제 JAR를 사용한다. [검증 근거](../10_test/development-checkpoint-verification.md)가 지정 범위와 한계를 소유한다.
