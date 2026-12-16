# 아키텍처 변천

구조가 바뀔 때마다 그 시점의 다이어그램을 버전 폴더로 남깁니다. 이전 버전 폴더는 덮어쓰지 않습니다.
버전 이름은 루트 README의 "아키텍처 진화 로드맵"을 따릅니다.

## 버전 이력

| 버전 | 기간 | 바뀐 점 | 바꾼 이유 (문제 → 측정) | 근거 |
|---|---|---|---|---|
| [v1](v1-monolith/) | 1개월차 | 모놀리식 MVP. 도메인 3개(member, performance, reservation) + JWT 인증, 락 없는 예매, EC2 한 대에 app·MySQL 컨테이너 | 출발점 | ADR-000~012, #1~#13 |
| v1.1 | 2개월차 | 동시성 제어 (결정 전) | 중복 예매 재현 → 해결 방식별 측정 후 기록 | |
| v1.2 | 3개월차 | 트래픽 대응 (결정 전) | | |
| v2 | 4개월차 | 결제 (결정 전) | | |
| v3 | 5개월차 | 이벤트 기반 분리 (결정 전) | | |

"결정 전" 칸은 측정이 끝난 뒤 실제로 고른 방식과 수치로 채웁니다.

## 버전 폴더 규칙

- 폴더 이름: `v{버전}-{주제}` (예: `v1-monolith`)
- 문서용은 SVG, 노드별 근거 소스(커밋·줄 번호)는 인터랙티브 HTML에 담습니다.
- 그 버전에서 바뀌지 않은 다이어그램은 다시 만들지 않고 이전 버전 폴더를 링크합니다.
- 바뀐 다이어그램은 이전 버전과 같은 파일 이름으로 만들어 나란히 비교할 수 있게 합니다 (예: `v1-monolith/reservation-r1-sequence.svg` ↔ 새 버전 폴더의 같은 이름).

## v1 (1개월차 모놀리식 MVP)

| 다이어그램 | 내용 | 이미지 | 인터랙티브 |
|---|---|---|---|
| 아키텍처 | 요청 → Spring Security(JWT) → 도메인 → MySQL | [architecture.svg](v1-monolith/architecture.svg) | [architecture.html](v1-monolith/architecture.html) |
| 예매 생성 (R1) 시퀀스 | 검증 순서, 트랜잭션 범위, 락 없는 구간 (ADR-002) | [reservation-r1-sequence.svg](v1-monolith/reservation-r1-sequence.svg) | [reservation-r1-sequence.html](v1-monolith/reservation-r1-sequence.html) |
| 배포 | CI, EC2 단일 서버, Compose(app + MySQL), 보안 그룹, `.env` (ADR-012) | [deployment.svg](v1-monolith/deployment.svg) | [deployment.html](v1-monolith/deployment.html) |
| ERD | Flyway V1 기준 테이블 7개 | [erd.svg](v1-monolith/erd.svg) | [erd.html](v1-monolith/erd.html) |

- 아키텍처·시퀀스·ERD는 커밋 `9d66c13`(#25), 배포는 커밋 `b4079f5`(#34) 기준 소스를 근거로 합니다.
- Swagger UI(#12)는 app 안의 문서 화면이라 구조 그림에 노드로 넣지 않았습니다.
