# 기본 Compose MySQL 포트 격리 구현

상태: 완료 · 로컬 구현과 검증

## 목표

기본 Compose는 DB를 내부망에 두고, 로컬 SQL 클라이언트는 명시적 오버레이에서 루프백 포트를 사용한다.

## 하지 않는 일

운영 스택과 기존 Docker 볼륨은 작업 대상에서 제외한다.

## 현재 증거

[이슈 #73](https://github.com/JooonWooKim/nanacocoa-service/issues/73) · main `b5a7a59` · [Quality 검사](https://github.com/JooonWooKim/nanacocoa-service/actions/runs/46216668340) PASS.

## 결정

기본 구성의 내부 주소와 이름 있는 데이터 볼륨을 재사용한다. 로컬 디버그 설정은 명시적인 Compose 파일로 적용한다.

## 작업 분해

- [x] 이슈·추적 브랜치 준비와 기존 파일 백업
- [x] 공용 템플릿, 디버그 오버레이, 회귀 검사와 전환 문서
- [x] 격리 Docker 실제 검증과 보안 기준선 갱신

## 진행 상황

- 2026-11-29: 브랜치 전환 전후 기존 변경 파일 22개의 SHA-256이 일치했다. 기존 생성 Compose가 당시 공용 템플릿과 동일한 것도 확인해 백업했다.
- 2026-11-29: 실제 격리 스택에서 기본 → 디버그 → 기본을 적용하고 앱 기동, 호스트 SQL의 접속·차단, 합성 행 보존을 확인한 뒤 NC-OPS-003 기준선을 제거했다.
- 2026-11-29: 이전 기본 모델의 포트 게시를 새 검사에서 거부했다. 배포 및 롤백 리허설의 공통 Compose 오버라이드는 새 템플릿을 정상 해석했다. 기존 사용자 파일 19개는 바이트 단위로 같고 3개는 기존 변경을 보존하며 함께 편집했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short --branch` | PASS | feature/73이 origin/feature/73을 추적 |
| `docker compose up -d --wait` · 격리 전환 | PASS | 기본 미게시, 디버그 루프백 SQL 조회, 해제 후 포트 차단과 합성 행 유지. 임시 프로젝트·이미지 정리 |
| `python3 -B src/test/python/test_mysql_compose_policy.py` | PASS | 기본·디버그 접근, 잘못된 포트·망·마운트 회귀 4개 |
| `./scripts/harness smoke` | PASS | 비프로덕션 값으로 기본·디버그 모델 확인 |
| `./scripts/harness check` | BASELINED | Java 268개, 평가 63개 통과. 아키텍처 예외와 NC-DATA-001 유지 |
| `./scripts/harness docs` | PASS | 문서 링크 및 실행 기록 검사 |
| `git diff --check` | PASS | diff 공백 검사 |

## 위험과 롤백

기존 로컬 설정에서 새 기본 구성으로 전환할 때 포트·네트워크 변경에 따라 MySQL 컨테이너가 재생성될 수 있다. 볼륨은 같은 프로젝트에서 이어서 사용한다.

## 미해결 항목

운영 반영과 로컬 SQL 도구의 실제 설정 적용은 별도 단계다.

## 완료 조건

기본 및 디버그 모드 실제 바인딩과 데이터 보존을 확인한 뒤 문서와 하네스를 통과한다.
