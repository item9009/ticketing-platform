# 운영 이미지 빌드 (#11)
# 빌드: docker build -t ticketing-platform .
# 실행: DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET 환경 변수가 필요합니다. (README "배포" 참고)

# 1단계: jar 빌드. 테스트는 CI(build)에서 이미 통과한 코드만 main에 들어오므로 여기서는 건너뜁니다.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# 의존성만 먼저 받아 두면 소스만 바뀔 때 이 레이어를 재사용합니다.
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN ./gradlew dependencies --no-daemon -q > /dev/null

COPY src src
RUN ./gradlew bootJar --no-daemon -x test

# 2단계: 실행 이미지. JDK 대신 JRE만 담아 크기를 줄입니다.
FROM eclipse-temurin:21-jre
WORKDIR /app

# ADR-006: 컨테이너 OS와 JVM 시간대를 Asia/Seoul로 고정
ENV TZ=Asia/Seoul
# 컨테이너 메모리 한도의 75%까지 힙으로 씁니다. 작은 EC2(1GB)에서도 OOM 없이 뜨도록 비율로 잡습니다.
ENV JAVA_TOOL_OPTIONS="-Duser.timezone=Asia/Seoul -XX:MaxRAMPercentage=75"
ENV SPRING_PROFILES_ACTIVE=prod

# root가 아닌 사용자로 실행합니다.
RUN groupadd --system app && useradd --system --gid app app
USER app

COPY --from=build /workspace/build/libs/*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
