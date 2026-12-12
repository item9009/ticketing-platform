# CLAUDE.md

공연·팝업 티켓 예매 플랫폼. 1인 포트폴리오 프로젝트로, **모놀리식 MVP에서 시작해 문제를 재현 → 측정 → 개선 → 재측정하며 아키텍처를 단계적으로 진화**시키는 과정을 기록하는 것이 목적이다. 결과물만큼 "왜 바꿨는지"의 기록(ADR, PR 본문, 측정 수치)이 중요하다.

## 기준 문서 (작업 전에 먼저 읽기)

| 무엇 | 어디 |
|---|---|
| 정책 P1~P9, ERD, 제약·인덱스, ADR, 진행 현황 | `README.md` |
| REST API 명세 (공통 규칙, 엔드포인트, 에러 코드) | `docs/api-spec.md` |
| 브랜치·커밋·PR 규칙 | `CONTRIBUTING.md` |
| 스키마 | `src/main/resources/db/migration/` |

- 코드가 문서와 달라지면 **문서도 같은 PR에서 고친다.** 정책·API·ERD를 바꾸는 결정은 README의 ADR에 새 번호로 남긴다.
- 문서와 사용자 지시가 충돌하면 진행하기 전에 물어본다.

## 기술 스택

Java 21 · Spring Boot 4.2 · Gradle 8.14 · Spring Data JPA · MySQL 8.4 · Flyway · Lombok · JUnit 5 · Testcontainers 2.x

Spring Boot 4 / Spring Framework 7 기준이다. 3.x 예제를 그대로 쓰면 깨지는 부분이 있다.
- Jackson 3 (`tools.jackson.*` 패키지). `com.fasterxml.jackson.annotation`은 그대로.
- 스타터 이름: `spring-boot-starter-webmvc`(web 아님), `spring-boot-starter-flyway` 등 모듈별 스타터.
- Testcontainers 2.x: `org.testcontainers.mysql.MySQLContainer`, 아티팩트 `testcontainers-mysql`.
- 의존성 버전은 적지 않는다 (Spring Boot BOM이 관리). BOM에 없는 라이브러리(jjwt, springdoc 등)만 버전을 명시한다.

## 명령어 (Windows PowerShell)

```powershell
docker compose up -d        # 로컬 MySQL (localhost:3306, ticketing/ticketing)
.\gradlew.bat test          # 테스트 (Testcontainers → Docker Desktop 실행 필요)
.\gradlew.bat bootRun       # 실행, http://localhost:8080/actuator/health
docker compose down -v      # DB 초기화 (Flyway가 처음부터 다시 실행됨)
```

작업을 끝냈다고 말하기 전에 `.\gradlew.bat test`를 실행해 통과를 확인한다.

## 작업 흐름

**이슈 → 브랜치 → 커밋 → PR → Squash and merge.** main에 직접 커밋·push하지 않는다.

1. 이슈 번호 확인 (`gh issue view {번호}`) → 완료 기준을 읽는다
2. `git switch main; git pull` 후 브랜치 생성: `feat/{번호}-{영문-설명}` (`fix/`, `refactor/`, `perf/`, `test/`, `docs/`, `chore/`)
3. 커밋: Conventional Commits, **제목은 한글**, 50자 이내, 끝에 `(#번호)`
   - 예: `feat: 회원가입 API 구현 (#6)`
   - 커밋 하나에는 변경 하나. 기능 구현과 리팩터링을 섞지 않는다.
4. PR: `.github/pull_request_template.md` 형식(문제 / 해결 / 측정 결과 / 고민한 점)을 채우고 본문에 `Closes #번호`
5. **머지는 사용자가 확인한 뒤** 한다. 묻지 않고 머지하지 않는다.

## 패키지 구조

도메인별로 나눈다. 계층별(controller/service 최상위) 구조로 만들지 않는다.

```
io.github.item9009.ticketing
├── member/          # controller, service, repository, domain, dto
├── performance/     # 공연, 좌석 등급, 회차, 회차별 좌석
├── reservation/     # 예매, 예매 좌석
└── global/          # config, entity(BaseTimeEntity), error, security, util
```

## 코딩 규칙

**엔티티**
- `BaseTimeEntity`를 상속한다 (created_at, updated_at 자동).
- `@NoArgsConstructor(access = PROTECTED)`, `@Getter`만. `@Setter`, `@Data` 금지. 상태 변경은 의도가 드러나는 메서드로 (`reservation.cancel(now)`).
- 생성은 정적 팩토리 메서드나 `@Builder`를 private 생성자에.
- 연관관계는 기본 `@ManyToOne(fetch = LAZY)`. 양방향은 꼭 필요할 때만.
- 상태값: `@Enumerated(EnumType.STRING)` + `@Column(length = 20)`. 문자열 컬럼은 ERD의 길이를 `@Column(length = ...)`로 맞춘다 (`ddl-auto=validate`).

**스키마**
- 테이블·컬럼·인덱스 변경은 **새 Flyway 파일**(`V2__설명.sql` ...)로만 한다. 이미 머지된 마이그레이션 파일은 수정하지 않는다.
- `ddl-auto`는 `validate`에서 바꾸지 않는다 (ADR-008).

**API**
- 요청·응답 DTO는 `record`. 엔티티를 그대로 반환하지 않는다.
- 입력 검증은 Bean Validation(`@Valid`), 비즈니스 규칙 위반은 `BusinessException(ErrorCode)`.
- 에러 응답은 RFC 9457 Problem Details + `code` 필드 (`docs/api-spec.md` 1.5). 에러 코드는 명세 4장의 목록을 쓰고, 새로 만들면 명세에도 추가한다.
- 예매는 내부 `id` 대신 `reservationNo`만 외부에 노출한다 (ADR-007). 남의 예매 조회는 404.

**시간**
- 시간대는 Asia/Seoul로 통일되어 있다 (ADR-006). `LocalDateTime` 사용.
- 정책 판단(P4 오픈, P6 취소 기한, P8 마감)에 쓰는 현재 시각은 `LocalDateTime.now()`를 직접 부르지 말고 **`Clock` 빈을 주입**받아 쓴다. 테스트에서 시각을 고정하기 위해서다.

**테스트**
- DB가 필요한 테스트는 `TestcontainersConfiguration`을 `@Import`해 실제 MySQL로 돌린다. H2를 추가하지 않는다.
- 정책(P1~P9)마다 성공·실패 케이스를 테스트로 남긴다. `@DisplayName`은 한글로 정책 번호를 포함한다.
- 비밀번호, JWT 시크릿 같은 값을 코드나 `application.yml`에 실제 값으로 넣지 않는다. 환경 변수 + 로컬 기본값(개발용임이 드러나는 값)으로 둔다.

## 일부러 하지 않는 것 (바꾸기 전에 반드시 물어볼 것)

- **MVP 예매는 락 없이 구현한다 (ADR-002).** 비관적·낙관적 락, 분산락, `synchronized`, `schedule_seat.version`을 넣지 않는다. 2개월차에 중복 예매를 재현하고 해결 방식을 측정·비교하는 것이 핵심 콘텐츠다.
- `reservation_seat.schedule_seat_id`에 단독 UNIQUE를 걸지 않는다 (같은 이유).
- 잔여석 카운터 컬럼, 캐시를 미리 넣지 않는다 (ADR-004, 3개월차에 측정 후 결정).
- 리프레시 토큰은 2개월차 (ADR-005). MVP는 Access Token만.
- 로드맵보다 앞선 기술(Redis, Kafka, 결제 등)을 미리 도입하지 않는다.

## 현재 진행 상황

- 완료: 요구사항(#1), ERD(#2), 저장소 규칙(#3), API 명세(#4), 프로젝트 세팅(#5)
- **다음: #6 회원가입·로그인 (Spring Security · JWT)**
  - API 명세 A1(회원가입), A2(로그인), A3(내 정보)
  - BCrypt, JWT Access Token 1시간, `Authorization: Bearer` 필터, 401/403을 Problem Details로
  - 로그인 실패는 이메일 없음·비밀번호 틀림 모두 같은 에러 (`AUTH_INVALID_CREDENTIALS`)
  - JWT 시크릿은 환경 변수 `JWT_SECRET`
  - ADMIN 초기 계정은 Flyway에 비밀번호 해시를 넣지 않고, 환경 변수(`ADMIN_EMAIL`, `ADMIN_PASSWORD`)가 있을 때만 시작 시 없으면 생성
  - 전역 예외 처리(#9)의 기본 골격(`ErrorCode`, `BusinessException`, `@RestControllerAdvice`)이 필요하면 #6에서 최소한으로 만들고 PR에 적는다
- 이후: #7 조회 API → #8 예매·취소 API → #9 전역 예외 처리 → #10 CI → #11 배포 → #12 Swagger → #13 회고
