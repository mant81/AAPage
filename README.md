# DIMPage

페이지를 중심으로 개인 지식·업무·일정·보관함을 연결하는 웹서비스입니다.

- [프로젝트 문서 안내](docs/README.md)
- [WBS와 개발 순서](docs/00_project/wbs.md)
- [단계별 진척도](docs/00_project/IMPLEMENTATION.md)
- [요구사항 추적표](docs/00_project/requirement-trace.md)
- [현재 작업 재개 위치](docs/00_project/current-work.md)

## 개발 시작

기술 구성, 설치·실행·검증 명령과 코드 배치는 [프로젝트 진입 지침](AGENTS.md)을 따릅니다.
환경과 실행 산출물은 [인프라 문서](docs/06_iac/README.md),
실제 SMTP 설정은 [연계 문서](docs/07_integration/README.md)에서 관리합니다.

## 요구사항과 품질

기능 기준은 [PRD v2.0](docs/01_feature/PRD.md)과 [출시 범위](docs/01_feature/release-scope.md)입니다.
현재 구현과 공개 출시까지 남은 차이는 단계별 진척도와 요구사항 추적표에서 확인할 수 있습니다.
제품 수용과 배포 판정은 [품질 게이트](docs/10_test/README.md)를 따릅니다.

## 개발 하네스

적용한 하네스의 정책·어댑터는 harness에 원본 사본으로 보관하고 프로젝트 규칙은 루트 AGENTS.md에서 연결합니다.
사용법과 라이선스는 [하네스 안내](harness/README.ko.md)와 [하네스 라이선스](harness/LICENSE)를 참고합니다.
