# 운영 배포 기반
상태: 완료

## 목표
HTTPS 경계와 SHA별 배포, 복구 가능한 백업을 준비한다.
## 하지 않는 일
실제 서비스 전환, 키 발급, 정책 승인과 DB 복원.
## 현재 증거
main cee8d85의 앱 포트는 loopback이며 정책은 classpath에서 읽는다.
## 결정
기존 오버레이를 조합하고 이미지와 백업을 보존한다.
## 작업 분해
- [x] 요구사항 검토
- [x] 구현과 검증
## 진행 상황
- 2026-12-18: 템플릿과 운영 인수 규칙을 검토했다.
## 명령과 증거
| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git rev-parse origin/main` | PASS | cee8d85 |
| `./gradlew test --rerun-tasks` | PASS | Java 319개 |
| `node --test src/test/js/*.test.cjs` | PASS | JS 141개 |
| `python3 -B -m unittest discover -s src/test/python` | PASS | Python 166개. Compose 병합과 실패·거부 포함 |
| `caddy validate` | PASS | 고정 이미지에서 이메일 지정 및 생략 |
| `wget -Y off` | PASS | 네트워크 격리 Caddy의 loopback 준비 상태 확인 |
| `./scripts/harness check` | BASELINED | 기존 구조·보안 예외 유지, 실행 앱 부재로 런타임 smoke 생략 |
| `scripts/restore-db.sh` | PASS | 격리 MySQL 8.4.10 합성 값 42 복원, 두 파일 600 |
## 위험과 롤백
이전 이미지와 스키마 호환성을 확인한 뒤 앱만 전환한다.
## 미해결 항목
실환경 승인과 리허설.
## 완료 조건
격리 테스트와 하네스 확인.
