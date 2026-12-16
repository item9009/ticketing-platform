# 배포 가이드 (1개월차, #11)

EC2 한 대에 애플리케이션과 MySQL을 Docker Compose로 띄웁니다. 왜 이 구성인지는 README의 ADR-012를 봅니다.

```
[인터넷] ──:80──▶ [EC2 t4g.small, ap-southeast-2]
                    └ docker compose (compose.prod.yaml)
                       ├ app   : ticketing-platform (8080 → 호스트 80)
                       └ mysql : mysql:8.4 (호스트에 포트 미노출, 볼륨 mysql-data)
```

## 1. EC2 인스턴스 만들기 (콘솔)

| 항목 | 값 | 이유 |
|---|---|---|
| 리전 | 아시아 태평양(시드니) ap-southeast-2 | 프로젝트 계정의 지정 리전 (ADR-012) |
| AMI | Ubuntu Server 24.04 LTS, **64비트(Arm)** | t4g는 Graviton(ARM). `eclipse-temurin`, `mysql:8.4` 이미지 모두 arm64 지원 |
| 인스턴스 유형 | t4g.small (2 vCPU, 2GiB) | 앱 768MB + MySQL 640MB + OS. 1GiB(t4g.micro)는 빌드·실행 모두 빠듯함 |
| 키 페어 | 새로 생성 또는 없이 (EC2 Instance Connect 사용) | |
| 스토리지 | gp3 20GiB | 이미지·빌드 캐시·DB 데이터 |
| 보안 그룹 인바운드 | HTTP 80: 0.0.0.0/0, SSH 22: 내 IP | MySQL 3306은 열지 않는다 |

## 2. 서버 준비 (최초 1회)

콘솔의 **연결 → EC2 Instance Connect**로 접속한 뒤 실행합니다.

```bash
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

## 3. 배포

```bash
git clone https://github.com/item9009/ticketing-platform.git
cd ticketing-platform

cp .env.example .env
vi .env          # 비밀번호·JWT_SECRET을 바꾼다 (openssl rand -base64 48)
chmod 600 .env

docker compose -f compose.prod.yaml up -d --build
docker compose -f compose.prod.yaml ps
curl http://localhost/actuator/health   # {"status":"UP"}
```

외부 확인: `http://<EC2 퍼블릭 IP>/actuator/health`

## 4. 새 버전 배포

```bash
cd ticketing-platform
git pull
docker compose -f compose.prod.yaml up -d --build app   # MySQL은 그대로 두고 앱만 다시 빌드·실행
docker image prune -f
```

## 5. 운영 메모

- **로그:** `docker compose -f compose.prod.yaml logs -f app`
- **DB 접속:** `docker exec -it ticketing-prod-mysql mysql -uticketing -p ticketing`
- **백업(수동):** `docker exec ticketing-prod-mysql sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction ticketing' > backup-$(date +%F).sql`
- **데이터 위치:** Docker 볼륨 `mysql-data`. `docker compose down -v`를 하면 **DB가 지워진다.** 멈출 때는 `down`(볼륨 유지)만 쓴다.
- **비용:** 인스턴스를 중지하면 컴퓨팅 요금은 멈추지만 EBS와 (Elastic IP를 붙였다면) IP 요금은 계속 나간다. 중지 후 다시 시작하면 퍼블릭 IP가 바뀐다.
