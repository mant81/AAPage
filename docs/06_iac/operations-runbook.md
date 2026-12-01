# 로컬 배포·관측·복구·롤백 절차

[환경·배포](README.md)에 속한다. 현재 대상은 로컬 Java/컨테이너이며 공개 운영 환경은 미지정이다.
암호화 형식·35일 정리·최신 원장과 격리 경계는 [백업 계약](backup-recovery.md)을 따른다.

## 로컬 키 초기화와 실행

JAR 빌드 뒤 소유자만 접근하는 새 경로에 초기화한다. 기존 경로는 거부하며 키를 읽거나 덮어쓰지 않는다.

```bash
source scripts/cloud-env.sh
mkdir -p data
node scripts/init-local-runtime.mjs --directory=/workspace/AAPage/data/local-runtime
java -jar build/libs/DIMPage-0.1.0.jar --spring.profiles.active=dev --dimpage.mail.mode=file --server.port=3000 --spring.config.import=configtree:/workspace/AAPage/data/local-runtime/config/
```

초기화는 관리자/회원 MFA·VAPID/푸시 저장·백업 키와 서로 다른 full/ledger 저장소를 만든다.
출력은 경로/상태만 포함한다. configtree는 앱 내부에서 키를 읽으며 사용자에게 키 내용을 출력하거나 채팅으로 보내지 않는다.
이는 새 로컬 키 초기화이며 활성 서비스의 키 회전 도구가 아니다. 초기화 결과가 READY이기 전에 앱에 연결하지 않는다.
관리자 역할을 자동으로 부여하지 않는다. 실제 계정 역할 변경은 [운영자/키 절차](../09_security/operator-key-operations.md)로 검토한다.
실제 개발 DB의 키/역할 활성화는 이 검증에서 실행하지 않았다. 합성 디렉터리에서 설정/키 기능과 재초기화 거부를 검사한다.

## 컨테이너 배포와 점검

`./gradlew bootJar` 후 Dockerfile로 빌드한다. .dockerignore는 JAR만 빌드 문맥에 포함하므로 실제 data/키/원본 저장소는 이미지에 넣지 않는다.
Compose는 loopback 포트·전용 데이터 볼륨·UID 10001·읽기 전용 루트·capability 제거로 실행한다.
기본 Compose는 dev/file·H2이며 키가 없는 로컬 확인용이다. 컨테이너 운영 키는 소유자/UID 10001에 맞는 별도 비밀 공급을 구성한다.
호스트용 configtree의 절대 저장소 경로와 컨테이너 마운트 경로를 혼용하지 않는다.

- /health/live 200: 프로세스의 최소 응답. /health/ready 200: DB SELECT 1 성공, 503: 준비 안 됨.
- 관리자 overview: 알림 작업 실행/실패, 자동 사본 NOT_CONFIGURED/NOT_READY/RUNNING/HEALTHY/STALE/FAILED와 시각, HTTP 저장/충돌/거부/오류 집계.
- 본문·비밀값·쿠키·토큰·원본 쿼리를 로그/관측에 넣지 않는다. 집계는 재시작 시 초기화되며 장기 SLA를 증명하지 않는다.
- 백업 FAILED/STALE 또는 준비 점검 503이면 접근 범위/저장소 용량·권한·키 제공·DB 연결을 확인한다. 원문 키를 출력하지 않는다.

## 복구와 삭제 안전

1. 회원 쓰기/탈퇴를 중단하고 최신 독립 원장을 확보한다. 원본을 잃어 최신 출처를 증명할 수 없으면 복구 후보를 개방하지 않는다.
2. FULL과 별도 LEDGER를 verify한다. FULL 유효 35일·원장이 더 최신/5분 이내·현재 스키마여야 한다.
3. restore를 새 빈 대상에 실행한다. 회원 1명은 --member=회원ID를 추가하며 다른 회원·공유/관리자 감사는 제외한다.
4. 삭제 원장 재적용·본문/관계/이력·선택 회원 격리·세션/토큰 회수·비밀번호 재설정/역할 비활성을 확인한다.
5. 원래 암호화 키의 공급, 비밀번호 재설정과 새 MFA/운영 권한을 별도로 검토한다. CLI의 ISOLATED_RESTORED는 운영 개방 승인 상태가 아니다.
6. 실제 개방은 책임자가 최신 원장/매체/RPO·RTO와 고객/보안 수용을 확인한 후 수행한다. 본 도구는 원본 덮어쓰기나 자동 개방을 제공하지 않는다.

기본 full 간격 1시간/ledger 주기 60초는 구현 설정이다. 주기+처리 시간만큼 갱신 지연이 생기며 운영 RPO 보장이 아니다.
삭제 원장은 트랜잭션별 독립 연속 복제가 아니므로 원본 상실 시 마지막 snapshot 이후의 요청 공백을 해결하지 못한다.
별도 경로가 같은 디스크에 있으면 독립/오프사이트 보관으로 판정하지 않는다. 매체·반출 암호화·키 분리·RPO/RTO 운영 목표는 실제 운영 담당의 확인이 필요하다.

## 롤백

readiness 실패 후보에 트래픽을 연결하지 않고 직전 이미지 digest/설정과 데이터 볼륨을 유지한다.
후보를 종료한 뒤 알려진 정상 이미지/설정으로 시작하고 재로그인·저장·원본 데이터 유지를 확인한다.
동적 host 포트는 재시작 뒤 다시 조회한다. DB 이행은 이미지 교체만으로 되돌리지 않는다.
비호환 이행이 있으면 닫힌 사본·최신 원장으로 별도 후보를 복구해 검토하며 실제 DB에 이전 스키마를 강제 적용하지 않는다.
검증용 컨테이너/볼륨의 정리는 소유 label/이름이 확인된 임시 대상에 한한다. 실제 중지에 볼륨 삭제 옵션을 사용하지 않는다.

## 검증 명령

`npm run test:deployment`는 실제 이미지 빌드·비루트/권한·가입/동의/인증/저장·재시작·데이터 유지·실패 설정 롤백을 격리 볼륨으로 검사한다.
`npm run test:backup:cli`는 실제 JAR의 전체/회원 선택 복구·인증 초기화·타 회원 제외를 검사한다.
`npm run test:performance:soak`는 MariaDB의 실제 작업자/자동 사본과 사용자 요청·관측 가능한 InnoDB 잠금을 함께 검사한다.
이 결과를 외부 배포/TLS·수탁/백업 매체·실제 장애/고객 수용으로 확장하지 않는다.
