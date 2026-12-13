# ---- build stage: compile + run unit/integration tests ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
# set SKIP_TESTS=true to speed up image builds (tests still run in CI / locally)
ARG SKIP_TESTS=false
RUN mvn -q -B package -DskipTests=${SKIP_TESTS}

# ---- runtime stage ----
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --create-home trustdesk && mkdir -p /app/reports && chown trustdesk /app/reports
COPY --from=build /build/target/trustdesk-backend.jar app.jar
USER trustdesk
EXPOSE 8080
# bash /dev/tcp probe: no curl/wget needed in the runtime image
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=12 \
  CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf "GET /actuator/health HTTP/1.0\r\n\r\n" >&3 && grep -q UP <&3' || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
