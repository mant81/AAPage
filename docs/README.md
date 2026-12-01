# DIMPage 문서 개요

DIMPage는 개인 비공개 워크스페이스에서 페이지·업무·일정·보관함을 연결하는 웹서비스다.
기능 기준은 [PRD v2.0 원문](01_feature/PRD.md)이며 실제 기술·실행 기준은 [프로젝트 진입 지침](../AGENTS.md)이 소유한다.
기술 제안과 실제 구성의 차이는 [아키텍처](03_architecture/README.md)에서 관리한다.

## 문서 안내

| 폴더 | 역할 |
|---|---|
| [00_project](00_project/README.md) | 프로젝트 공통 계획·개발 규칙·협업·이력 |
| [01_feature](01_feature/README.md) | 기획·기능 요구사항·업무 규칙·범위 |
| [02_screen](02_screen/README.md) | 메뉴·화면 정의·와이어프레임·HTML |
| [03_architecture](03_architecture/README.md) | 시스템·모듈 구조·기술 결정·구현 경계 |
| [04_data](04_data/README.md) | 데이터 모델·테이블·관계·무결성 |
| [05_api](05_api/README.md) | API·요청/응답·오류·공통 계약 |
| [06_iac](06_iac/README.md) | 인프라·환경 구성·배포 |
| [07_integration](07_integration/README.md) | 시스템·설비·업무 간 연계 |
| [08_nonfunctional](08_nonfunctional/README.md) | 성능·가용성·복구·운영 품질 목표 |
| [09_security](09_security/README.md) | 인증·인가·데이터 보호·감사 정책 |
| [10_test](10_test/README.md) | 테스트 계획·품질 게이트·검증 결과 |

## 작업과 진행 상황

- [WBS와 선행 조건](00_project/wbs.md)
- [Phase 4 후속 웹 기능 결과](00_project/phase-four-status.md)
- [Phase 3 출시 준비 결과](00_project/phase-three-status.md)
- [Phase 2 페이지 연결 결과](00_project/phase-two-status.md)
- [Phase 1 핵심 페이지 결과](00_project/phase-one-status.md)
- [Phase 0 보강 결과](00_project/phase-zero-status.md)
- [단계별 개발 진척도 보고서](00_project/IMPLEMENTATION.md)
- [현재 재개 위치와 미확정 항목](00_project/current-work.md)
- [요구사항별 구현·검증 추적표](00_project/requirement-trace.md)
- [검증 결과와 한계](10_test/verification-results.md)

## 소유 원칙

문서 루트는 docs다. 지정 폴더명과 README.md는 프로젝트의 고정 탐색 경로다.
요구사항 원문은 01_feature, 작업 순서와 미완료 범위는 00_project,
화면·구조·데이터·API·환경·연계·품질·보안·검증 정의는 각 담당 폴더가 소유한다.
다른 문서에서는 해당 소유 경로를 링크한다.

단계별 보고서와 추적표는 명시된 작업 트리 기준으로 보존한 보고 산출물이다.
실행 전에는 WBS와 관련 소유 정의를 확인해 현재성을 다시 평가한다.
실행 작업은 범위와 완료 기준이 확정될 때 의미 있는 이름의 개별 작업 문서로 분리한다.

## 요구사항 적용

개인 데이터 분리와 P0·P1·P2 범위는 [출시 범위](01_feature/release-scope.md)를 따른다.
첨부 UI의 프로젝트·QA·고객 포털 패널은 [화면 정의](02_screen/README.md)를 따른다.
외부 공유와 첨부 업로드의 개발 범위는 출시 범위에서 판정한다.
문서 변경은 소유 폴더에서 수행하고 관련 링크·산출물 경로를 함께 갱신한다.
