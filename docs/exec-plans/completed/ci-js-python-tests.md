# JavaScript와 Python 단위 테스트 CI

상태: 완료

## 목표
일반 PR과 main push에서 두 전체 테스트 모음을 각각 실행하고 실패를 표시한다.

## 하지 않는 일
브랜치 보호 설정 변경, 운영 배포, Java 실패 기준선 변경.

## 현재 증거
main 32ccb3f의 Quality는 Harness check와 MySQL 8.4 quality를 실행한다.

## 결정
Node.js 없는 환경에서도 기존 check를 실행할 수 있게 별도 명령과 GitHub 잡을 제공한다.
출시 증거 수집 시 같은 시도의 네 잡을 모두 확인한다.

## 작업 분해
- [x] 액션과 런타임 버전 검증
- [x] 품질 잡, 로컬 명령, 증거 수집과 회귀 검사 추가
- [x] 전체 검증과 문서 검토

## 진행 상황
- 2026-12-18: 공식 액션 태그와 런타임 배포 태그를 확인했다.

## 명령과 증거
| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `python3 -B src/test/python/test_release_evidence.py` | PASS | 누락·건너뜀·실패 포함 11개 |
| `node --test src/test/js/*.test.cjs` | PASS | 144개 |
| `python3 -B -m unittest discover -s src/test/python` | PASS | Git 정보가 없는 파일 사본에서 HEAD 조회 실패 후 기본 깊이 1 checkout에서 168개 통과 |
| `./scripts/harness test-js`, `./scripts/harness test-python` | PASS | 저장소 밖에서 각각 144개·168개 실행, 합성 실패 코드 17 전달 및 추가 인자 거부 |

## 위험과 롤백
이전 두 잡만 있는 실행은 증거가 부족해 BLOCKED가 된다. 취소할 때 workflow와 수집 계약을 함께 되돌린다.

## 미해결 항목
PR의 실제 호스팅 결과 확인과 필수 상태 검사 지정은 별도다.

## 완료 조건
독립 명령과 기존 하네스 계약의 회귀가 없다.
