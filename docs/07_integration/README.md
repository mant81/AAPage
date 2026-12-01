# 시스템·업무 연계

[전체 문서 개요](../README.md)로 돌아간다.

## Gmail 회원 메일

메일 제공자는 Gmail SMTP다.
[GmailMailConfiguration](../../src/main/java/com/dimpage/GmailMailConfiguration.java)은
smtp.gmail.com:587, STARTTLS 필수, 인증서 호스트 검사, UTF-8, 인증 제한 시간과 비활성 디버그를 설정한다.
[MailDelivery](../../src/main/java/com/dimpage/MailDelivery.java)는 동일한 가입·인증·재설정 메일을 전송한다.

현재 기본 실행은 dev 프로필의 file 모드다.
Gmail 계정 등록과 실제 인증·수신 테스트는 추후 작업으로 보류했다.
보류한 실제 Gmail 테스트는 PASS로 집계하지 않는다.

## 계정 추가 시 설정

| 설정 | 입력과 적용 |
|---|---|
| SMTP_USERNAME | Gmail 또는 Google Workspace 계정의 전체 이메일 주소 |
| SMTP_PASSWORD | Google 2단계 인증 후 생성한 앱 비밀번호 |
| DIMPAGE_BASE_URL | 인증 링크에 사용할 서비스 주소, 공개 운영은 HTTPS |
| DIMPAGE_MAIL_FROM | 선택 값, 기본은 SMTP_USERNAME |
| SMTP_HTTP_PROXY | 선택 HTTP CONNECT 프록시, 미지정 시 HTTPS_PROXY 경로 사용 |
| SPRING_PROFILES_ACTIVE | 개발은 dev, Gmail 추가 시 dev,gmail |

Google 계정 비밀번호와 앱 비밀번호는 별도로 관리한다.
앱 비밀번호는 환경 설정에 안전하게 입력하고 소스·문서·채팅·로그에 기록하지 않는다.
조직 정책상 앱 비밀번호 발급이 제한되면 해당 계정의 OAuth2 또는 Workspace 전송 정책을 별도 검토해야 한다.
설정 참고는 Google의 앱 비밀번호 및 외부 메일 클라이언트 안내다.

- [Google 앱 비밀번호 안내](https://support.google.com/mail/answer/185833)
- [Gmail 외부 클라이언트 설정](https://support.google.com/mail/answer/7126229)

## 네트워크와 확인 범위

현재 관리형 클라우드의 SMTP HTTP CONNECT 요청은 403 응답을 관찰했다.
smtp.gmail.com 허용은 환경 설정 초안에 저장했으며 실제 적용·연결 확인은 Gmail 계정 추가 시 수행한다.
SMTP는 587 포트의 TCP·STARTTLS 경로가 필요하다.
HTTPS 요청에서만 치환되는 프록시 비밀값을 SMTP 앱 비밀번호로 사용할 수 없다.

로컬 TLS fixture에서 정상 전송·UTF-8 본문·수신자와 인증 실패,
STARTTLS 미지원·호스트 불일치 거부를 검증한다.
이 검증은 실제 Gmail 인증·수신과 분리한다.
계정 추가 후 가입·재발송·재설정 수신, 링크 주소·만료·실패 안내를 확인한다.

## 다른 연계

외부 캘린더·외부 서비스·AI는 [P2 범위](../01_feature/release-scope.md)를 따른다.
외부 공유·초대는 개인 데이터 분리 정책과 변경 범위·접근 제어를 설계해야 한다.

## 회원 데이터 이동

로컬 파일 ↔ 브라우저 암호화 ↔ 인증된 [내보내기/가져오기 API](../05_api/README.md#데이터-이동)를 제공한다.
외부 저장소·메일로 파일을 전송하지 않으며 현재 계정에서 선택한 파일만 처리한다.
파일 포맷과 운영 DB 전체 백업의 경계는 [데이터 이동](../01_feature/data-transfer.md)을 따른다.
