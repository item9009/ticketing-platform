# 배포 가이드 (1개월차, #11)

EC2 한 대에 애플리케이션과 MySQL을 Docker Compose로 띄웁니다. 왜 이 구성인지는 README의 ADR-012를 봅니다.
아래 값과 수치는 2026-12-16 실제 배포에서 사용·측정한 것입니다.

```
[인터넷] ──:80──▶ [EC2 t4g.small "ticketing-prod", ap-southeast-2]
                    └ docker compose (compose.prod.yaml)
                       ├ app   : ticketing-platform (8080 → 호스트 80)
                       └ mysql : mysql:8.4 (호스트에 포트 미노출, 볼륨 mysql-data)
```

## 1. EC2 인스턴스 만들기 (콘솔)

| 항목 | 값 | 이유 |
|---|---|---|
| 리전 | 아시아 태평양(시드니) ap-southeast-2 | 프로젝트 계정의 지정 리전 (ADR-012) |
| 이름 | `ticketing-prod` | |
| AMI | Ubuntu Server 26.04 LTS, **64비트(Arm)** | t4g는 Graviton(ARM). `eclipse-temurin`, `mysql:8.4` 이미지 모두 arm64 지원 |
| 인스턴스 유형 | t4g.small (2 vCPU, 2GiB) | 실측 앱 약 340MB + MySQL 약 475MB + OS. 1GiB(t4g.micro)는 빠듯하고 서버에서 빌드할 수 없음 |
| 키 페어 | 사용하지 않음 | AWS가 만든 키 파일(.pem)을 내려받는 대신, 내 PC에서 만든 SSH 공개키를 사용자 데이터로 넣는다 |
| 스토리지 | gp3 20GiB | 이미지·빌드 캐시·DB 데이터 (실측 사용 약 11%에서 시작) |
| 퍼블릭 IP | 자동 할당 | 중지 후 다시 시작하면 바뀐다 (Elastic IP는 중지 중에도 과금되어 쓰지 않음) |

**보안 그룹 `ticketing-prod-sg` 인바운드**

| 포트 | 소스 | 용도 |
|---|---|---|
| 80 | 0.0.0.0/0 | 서비스 (배포 URL) |
| 22 | 작업 PC의 공인 IP/32 | 내 PC에서 SSH |
| 22 | 13.239.158.0/29 | 콘솔의 EC2 Instance Connect(브라우저 접속). 시드니 리전 대역 ([ip-ranges.json](https://ip-ranges.amazonaws.com/ip-ranges.json)의 `EC2_INSTANCE_CONNECT`) |

MySQL 3306은 열지 않는다. 작업 PC의 IP가 바뀌면 22번 규칙을 고친다 (`curl https://checkip.amazonaws.com`).

**사용자 데이터 (고급 세부 정보 → 사용자 데이터)**

```yaml
#cloud-config
ssh_authorized_keys:
  - ssh-ed25519 AAAA... ticketing-prod-<PC 이름>   # 내 PC의 ~/.ssh/ticketing-prod.pub 내용
timezone: Asia/Seoul
```

내 PC에서 키 만들기: `ssh-keygen -t ed25519 -f ~/.ssh/ticketing-prod -C "ticketing-prod-<PC 이름>"`

## 2. 서버 준비 (최초 1회)

```bash
ssh -i ~/.ssh/ticketing-prod ubuntu@<퍼블릭 IP>

# Docker, Compose, Git
sudo apt-get update
sudo apt-get install -y docker.io docker-compose-v2 docker-buildx git
sudo usermod -aG docker $USER   # 다시 접속하면 sudo 없이 docker 사용

# 스왑 2GiB: Gradle 빌드 중 메모리 부족(OOM) 방지
sudo fallocate -l 2G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

설치된 버전: Docker 29.1.3, Compose 2.40.3, buildx 0.30.1, Git 2.53.0

## 3. 배포

```bash
git clone https://github.com/item9009/ticketing-platform.git
cd ticketing-platform

# 비밀값은 서버에서 무작위로 만들고 화면에 출력하지 않는다
umask 077
cat > .env <<EOF
DB_USERNAME=ticketing
DB_PASSWORD=$(openssl rand -hex 24)
MYSQL_ROOT_PASSWORD=$(openssl rand -hex 24)
JWT_SECRET=$(openssl rand -base64 48 | tr -d '\n')
ADMIN_EMAIL=
ADMIN_PASSWORD=
EOF

docker compose -f compose.prod.yaml up -d --build   # 첫 빌드 약 2분 (실측 123초)
docker compose -f compose.prod.yaml ps
curl http://localhost/actuator/health   # {"status":"UP"}
```

외부 확인: `http://<퍼블릭 IP>/actuator/health`

`.env`는 서버에만 있다. 서버를 새로 만들면 DB 비밀번호가 바뀌므로, 데이터를 옮길 때는 백업(아래)으로 옮긴다.

## 4. 새 버전 배포

서버가 중지돼 있으면 먼저 시작하고, 바뀐 퍼블릭 IP를 콘솔에서 확인한다.

```bash
cd ticketing-platform

# 1. DB 백업. 앱이 시작될 때 Flyway가 스키마를 바꿀 수 있다. 파일 크기가 0이 아닌지 확인한다
docker exec ticketing-prod-mysql sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction ticketing' > ~/backup-$(date +%F).sql
ls -lh ~/backup-*.sql

# 2. 반드시 main에서 빌드한다. git pull만 하면 서버가 다른 브랜치에 있을 때 예전 코드가 다시 빌드된다
git fetch origin
git switch main
git pull --ff-only
git log --oneline -1   # GitHub main의 최신 커밋과 같은지 확인

# 3. MySQL은 그대로 두고 앱만 다시 빌드·실행
docker compose -f compose.prod.yaml up -d --build app
docker image prune -f

# 4. 30초쯤 뒤 확인
docker compose -f compose.prod.yaml logs app | grep -iE "flyway|migrat|Started|ERROR"
curl http://localhost/actuator/health   # {"status":"UP"}
```

헬스 체크가 `UP`이어도 새 버전이라는 뜻은 아니다. 커밋 해시와 마이그레이션 로그를 함께 본다.

## 5. 다른 PC에서 작업하기

- 콘솔(EC2 → 인스턴스 → `ticketing-prod`)은 같은 계정으로 로그인하면 어디서나 보인다.
- **브라우저 접속:** 인스턴스 선택 → 연결 → EC2 Instance Connect. 키 파일이 필요 없다.
- **터미널 접속:** 새 PC에서 `ssh-keygen`으로 키를 만들고, 브라우저 접속으로 들어가 공개키를 `~/.ssh/authorized_keys`에 한 줄 추가한다. 보안 그룹 22번에 그 PC의 IP를 추가한다. 비밀키 파일은 PC 사이에 옮기지 않는다.

## 6. 운영 메모

- **로그:** `docker compose -f compose.prod.yaml logs -f app`
- **DB 접속:** `docker exec -it ticketing-prod-mysql mysql -uticketing -p ticketing`
- **백업(수동):** `docker exec ticketing-prod-mysql sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction ticketing' > backup-$(date +%F).sql`
- **데이터 위치:** Docker 볼륨 `mysql-data`. `docker compose down -v`를 하면 **DB가 지워진다.** 멈출 때는 `down`(볼륨 유지)만 쓴다.
- **비용:** 쓰지 않는 기간에는 콘솔에서 인스턴스를 **중지**한다. 컴퓨팅·퍼블릭 IP 요금은 멈추고 EBS(디스크) 요금만 남는다. 다시 시작하면 퍼블릭 IP가 바뀌고, 컨테이너는 `restart: unless-stopped`로 자동으로 올라온다.

## 7. 배포 확인 기록 (2026-12-16)

| 항목 | 결과 |
|---|---|
| 첫 빌드+기동 | 123초 (서버에서 Gradle 빌드 포함), 앱 기동 13.7초 |
| 헬스 체크 (한국 → 시드니) | `{"status":"UP"}`, HTTP 200, 0.50초 |
| 시간대 (ADR-006) | MySQL `now()`·`@@system_time_zone` = KST, 앱 컨테이너 `date` = KST |
| 메모리 | 앱 342MB / 768MB, MySQL 476MB / 640MB, 서버 여유 약 470MB + 스왑 2GB |
| API | 회원가입 201 → 로그인 토큰 발급 → 내 정보 200, 토큰 없이 401 (Problem Details) |
| 외부에서 3306 | 접속 불가 (의도대로) |

## 8. 재배포 기록 (2026-12-27, 2개월차 버전)

`c94da08`(#58)을 배포했다. 접속은 EC2 Instance Connect를 사용했다.

| 항목 | 결과 |
|---|---|
| Flyway | V1 → V3 (V2 `version` 컬럼 추가, V3 삭제. 적용 0.42초) |
| 앱 기동 | 14.49초 |
| 헬스 체크·Swagger·공연 목록 (외부) | HTTP 200 |
| `/actuator/prometheus` (외부) | HTTP 404 (운영은 health만 노출, ADR-014) |

예매 API는 운영 서버에서 따로 호출하지 않았다.

**문제:** 첫 시도에서는 예전 코드가 다시 빌드됐다. 서버가 1개월차 배포 때의 `chore/11-deploy` 브랜치(`d80dd37`)에 남아 있어 `git pull`로는 `main`의 변경을 받지 못했다. 컨테이너가 새로 뜨고 헬스 체크도 `UP`이라 겉으로는 성공처럼 보였고, 빌드 로그의 jar 복사 단계가 `CACHED`인 것을 보고 커밋을 확인해 알았다. 4절에 `git switch main`과 커밋 확인을 추가했다.
