# 이슈 #87 문의 사진 한 장

상태: 완료

## 목표
사진을 선택·제거하고 실패 후 작성 내용을 보존한다. 같은 제출의 중복 저장과 타인 조회를 차단한다.

## 하지 않는 일
추가 대화의 파일 업로드, 공개 이미지 URL, 외부 저장소 전송, 운영 배포.

## 현재 증거
원격 main 787239e에는 V23까지 적용됐다. 이전 PR #88은 V21을 사용하고 MIME 대조와 JS·HTTP 사진 회귀가 빠져 있다.

## 결정
회원 행 잠금과 제출 키를 유지하고 V24 별도 행에 재인코딩된 사진을 저장한다. 목록에서는 사진을 읽지 않는다.

## 작업 분해
- [x] 기존 코드와 보안 계약 확인
- [x] multipart 접수, 비공개 조회와 화면 구현
- [x] 회귀 검증과 문서 검토

## 진행 상황
- 2026-12-18: PR #146 검토 후 JPEG 방향 2~8을 픽셀에 적용했다. 기존 저장본에는 원본 방향 정보가 없어 소급 변경하지 않는다.
- 2026-12-18: PR #88의 이미지 처리와 화면을 현행 기준에 맞춰 수정하고 MIME·서명 대조 및 실제 HTTP 검증을 추가했다.

## 명령과 증거
| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `./scripts/harness migrations --accept-new` | PASS | V24 등록, V1~V23 보존 |
| `python3 -B src/test/python/customer_support_e2e_http.py` | PASS | 합성 서버에서 4개 시나리오 |
| `node --test src/test/js/*.test.cjs` | PASS | 144개 |
| `./gradlew test --rerun-tasks` | PASS | 기존 319개와 새 4개, 실패·건너뜀 없음 |
| `python3 -B -m unittest discover -s src/test/python` | PASS | 166개 |
| `./gradlew -I <임시 설정> photoMysqlTest` | PASS | loopback 임시 MySQL 8.4.10의 별도 두 DB에서 고객센터 16개 검증 |
| `./gradlew test --tests "*CustomerSupportIntegrationTest"` | PASS | PR #146 보완 후 16개. EXIF 1~8의 크기·모서리 배치와 메타데이터 제거 확인 |
| `./gradlew test` | PASS | PR #146 보완 후 324개, 실패·건너뜀 없음 |

## 위험과 롤백
구버전 앱은 첨부를 보여주지 못한다. 신규 접수를 중지하고 V24와 비공개 데이터를 유지한 채 호환 버전으로 복구한다.

## 미해결 항목
운영자는 배포 전 보관·파기, 접근 권한, 백업 용량을 검토한다.

## 완료 조건
제출·조회·실패 시나리오 및 전체 테스트와 하네스 검사.
