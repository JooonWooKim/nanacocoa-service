# Nanacocoa 에이전트 지도

Nanacocoa는 정적 페이지, MySQL, Redis, Flyway, Toss Payments와 선택적 S3
이미지 저장소를 사용하는 Java 17 / Spring Boot 3.5 커머스 백엔드입니다.

## 먼저 읽을 문서

- 시스템 및 의존성 지도: [ARCHITECTURE.md](ARCHITECTURE.md)
- 고객 화면 디자인 기준: [DESIGN.md](DESIGN.md)
- 문서 인덱스: [docs/README.md](docs/README.md)
- 로컬 환경 구성: [docs/runbooks/local-development.md](docs/runbooks/local-development.md)
- 테스트 전략: [docs/runbooks/testing.md](docs/runbooks/testing.md)
- 품질 상태: [docs/quality/QUALITY_SCORE.md](docs/quality/QUALITY_SCORE.md)
- 활성 실행 계획: [docs/exec-plans/active](docs/exec-plans/active)
- 알려진 기술부채: [docs/exec-plans/tech-debt-tracker.md](docs/exec-plans/tech-debt-tracker.md)

## 주요 명령

```sh
./scripts/harness help
./scripts/harness doctor
./scripts/harness check
./scripts/harness test
./scripts/harness eval
./scripts/harness smoke
./scripts/harness evidence
```

`check`는 로컬 CI 계약입니다. 문서화된 정확한 테스트 실패 기준선만
허용하며, 새로운 실패나 검토되지 않은 실패 해소가 발생하면 실패합니다.
`test`는 항상 Gradle을 엄격하게 실행하므로 기준선 부채가 해결될 때까지
실패 상태를 유지합니다.

## 아키텍처 불변식

- 웹 요청 흐름은 `Controller -> Service/Facade -> Repository`를 유지합니다.
- Controller는 요청 바인딩·검증, 하나의 애플리케이션 경계 호출, 응답 래핑만
  담당합니다. Repository 직접 접근, Entity 변경, 트랜잭션 관리는 금지합니다.
- Service와 Facade가 비즈니스 검증과 트랜잭션 조정을 담당합니다.
- Repository는 영속성 접근만 포함하고 `JpaRepository`를 확장합니다.
- 새로운 응답·오류 형식을 만들지 말고 `SuccessMessage`,
  `NanacocoaException`, `ErrorCode`, 전역 예외 처리기를 재사용합니다.
- 관련 없는 작업에서는 기존 `dto.reqeust` 패키지 철자를 유지합니다.
- 결제 상태 전이, 멱등성, 락, 보상, 복구는 집중 테스트가 필요한 고위험
  동작으로 취급합니다.
- 적용된 Flyway 마이그레이션을 수정하지 않습니다. 새 버전을 추가하고
  `./scripts/harness migrations --accept-new`로 등록합니다.

세부 내용은 [ARCHITECTURE.md](ARCHITECTURE.md)를 참고하고 기계적으로
강제되는 규칙은 `./scripts/harness architecture`로 확인합니다.

## 안전 원칙

- 변경되었거나 추적되지 않은 사용자 파일을 보존합니다. 현재 저장소에는
  최초 커밋이 없으므로 어떤 파일도 폐기 가능하다고 가정하지 않습니다.
- `.env`, 자격 증명, 결제 키, 세션 값, 고객 데이터를 출력하거나 커밋하지
  않습니다.
- 테스트에서 실제 Toss Payments나 S3를 호출하지 않습니다.
- 명시적 사용자 승인 없이 `docker compose down -v`, Docker 볼륨 삭제,
  배포, push, PR 생성·병합, sandbox·승인 설정 완화를 수행하지 않습니다.
- Gradle wrapper를 사용합니다. 효과와 호환 버전이 검증된 경우에만
  의존성을 추가합니다.

## 작업공간 작업 원칙

코드 변경 작업은 사용자가 현재 열어 둔 로컬 작업 트리와 체크아웃한
브랜치에서 직접 수행합니다. 별도의 Git worktree를 자동으로 생성하지 않습니다.

작업 전후에 `git status`를 확인하고 기존에 변경되었거나 추적되지 않은
사용자 파일을 보존합니다. 브랜치 생성과 전환은 사용자가 명시적으로 요청했거나
아래 자동 작업 흐름을 요청한 경우 수행합니다. 커밋, 구현 변경의 push,
PR 생성·병합은 각각 사용자가 명시적으로 요청한 경우에만 수행합니다.

## PR 생성 요청의 자동 작업 흐름

사용자가 **“PR 생성해줘”**라고 요청하면 `nanacocoa-pr-review` 스킬의 흐름에 따라
제목과 본문을 준비하고 `./scripts/harness pr-create`를 실행합니다. 이 요청에는
생성한 PR에 `@codex review` 댓글을 남기는 작업이 포함됩니다. 사용자가 리뷰를
제외해 달라고 명시한 경우 그 요청을 따릅니다.

현재 브랜치에서 `main`으로 여는 것이 기본입니다. 이미 열린 동일 PR이나 기존 리뷰
요청은 재사용합니다. PR 생성과 댓글 결과를 각각 확인해 링크를 보고합니다.
이 흐름에는 브랜치 push와 PR 병합에 대한 승인이 포함되지 않습니다.

## 다음 기능 준비 요청의 자동 작업 흐름

사용자가 **“다음 기능 준비해줘”**라고 요청하면 아래 단계를 순서대로 진행합니다.
이 요청으로 GitHub 이슈 생성, 원격 브랜치 생성, 로컬 브랜치 전환을 함께
승인한 것으로 봅니다.

1. [커머스 출시 PRD](docs/product-specs/commerce-launch-prd.md)의 우선순위와
   선행 조건을 최신 원격 `main`, 관련 이슈와 PR에 대조합니다. 착수할 수 있는
   최우선 미완료 기능 하나를 선택합니다.
2. 구현 PRD 초안을 작성합니다. 기존 기능 PRD가 있으면 갱신안을 작성합니다. 범위,
   API와 화면 동작, 실패 처리, 인수 기준을 정리합니다.
3. 이슈 생성 전에 `git status`로 기존 변경과 브랜치 전환 가능 여부를 확인합니다.
   이전 작업이 섞이거나 충돌할 우려가 있으면 해당 파일을 확인하고 사용자 변경을
   보존합니다. `origin` 저장소에 같은 기능의 이슈가 있으면 재사용하고,
   없으면 우선순위, 구현 범위, 완료 체크리스트를 담아 생성합니다. 공개 이슈에는
   검토에 필요한 정보만 적습니다.
4. 원격 `main`을 기준으로 `origin`에 `feature/{이슈번호}`를 생성합니다.
   예를 들어 이슈가 `#16`이면 `feature/16`을 사용합니다. 기존 브랜치가
   있으면 재사용하며 재실행 시 같은 이슈와 브랜치에서 이어갑니다.
5. 현재 작업 트리에서 해당 원격 브랜치를 추적하는 로컬 브랜치로 전환합니다.
   강제 전환 없이 전후 상태를 비교해 사용자 변경이 보존됐는지 확인합니다.
   전환한 브랜치의 작업 트리에 구현 PRD를 `docs/product-specs/`에 저장하거나
   갱신합니다.

준비가 끝나면 PRD 경로, GitHub 이슈 링크, 체크아웃한 로컬 브랜치와 추적
원격 브랜치를 보고합니다. 작성하거나 갱신한 구현 PRD의 작업 내용을
`작업 항목`, `구현 범위`, `인수 기준` 열로 구성한 표로 보여줍니다.
코드 구현과 구현 검증은 별도 요청에서 진행합니다.

## 기능 구현 후 출시 PRD 갱신

기능을 구현하면 완료 보고 전에
[커머스 출시 PRD](docs/product-specs/commerce-launch-prd.md)를 반드시 갱신합니다.

- 해당 기능의 구현 범위, 검증 결과, 남은 출시 작업을 실제 상태에 맞게 기록하고
  구현 PRD와 관련 이슈·PR을 연결합니다.
- 구현·검증 완료와 원격 `main` 반영 완료를 구분합니다. 병합 전에는 `main`에
  반영됐다고 기록하지 않으며, 남아 있는 정책 승인·통합 검증을 완료 처리하지 않습니다.
- 우선순위 표와 구현 순서를 함께 점검하여 이미 구현한 기능이 다음 구현 작업으로
  남지 않도록 정리합니다. 기준일과 근거 커밋도 확인한 상태에 맞게 갱신합니다.
- PR을 병합하거나 병합 완료를 확인하는 작업에서는 출시 PRD를 다시 점검하고
  `main 반영 대기` 등의 문구를 실제 병합 상태와 PR 링크로 갱신합니다.
- 완료 보고에 출시 PRD 갱신 여부와 남은 작업을 포함합니다. 문서 갱신은
  커밋·push·PR 생성·병합에 대한 별도 승인 원칙을 변경하지 않습니다.

## 계획과 완료 조건

여러 단계로 진행되거나 위험한 작업은
[docs/exec-plans/PLANS.md](docs/exec-plans/PLANS.md)를
`docs/exec-plans/active/`로 복사해 진행 중 갱신하고, 완료 후 증거와 함께
`completed/`로 이동합니다.

변경은 다음 조건을 모두 만족해야 완료됩니다.

1. 관련 테스트와 `./scripts/harness check`를 실행했습니다.
2. 실패를 PASS, FAIL, BLOCKED, SKIPPED, BASELINED 중 하나로 분류했습니다.
3. 아키텍처, 문서, 마이그레이션, 보안 검사가 계속 통과합니다.
4. 실제 동작과 문서가 일치합니다.
5. 회귀, 보안, 데이터 손실 위험 관점에서 변경 내용을 검토했습니다.
6. 기능 구현 작업은 출시 PRD의 구현·검증 상태와 남은 작업을 갱신했고,
   병합을 확인한 경우 `main` 반영 상태까지 실제와 일치합니다.

## Code Review Rules

- 리뷰 제목, 본문, 요약은 한국어로 작성합니다.
- 각 지적은 문제점과 해결방안 순서로 설명합니다.
- 코드 식별자, 파일 경로, 오류 메시지는 원문을 유지합니다.
