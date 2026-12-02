# syntax=docker/dockerfile:1
# Контекст сборки - корень репозитория: сервис зависит от модулей contracts и platform-commons.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
# Корневой POM перечисляет все модули, поэтому Maven нужны POM каждого из них, а исходники - только трёх.
COPY pom.xml ./
COPY contracts/pom.xml contracts/
COPY platform-commons/pom.xml platform-commons/
COPY bank-mock/pom.xml bank-mock/
COPY bank-adapter/pom.xml bank-adapter/
COPY retrieval-processor/pom.xml retrieval-processor/
COPY payment-processor/pom.xml payment-processor/
COPY forecast-processor/pom.xml forecast-processor/
COPY agent-processor/pom.xml agent-processor/
COPY audit-service/pom.xml audit-service/
COPY chat-facade/pom.xml chat-facade/
COPY admin-facade/pom.xml admin-facade/
COPY contracts/openapi contracts/openapi
COPY contracts/reference contracts/reference
COPY contracts/src/main contracts/src/main
COPY platform-commons/src/main platform-commons/src/main
COPY retrieval-processor/src/main retrieval-processor/src/main
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -pl retrieval-processor -am -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
USER app
WORKDIR /app
COPY --from=build /workspace/retrieval-processor/target/retrieval-processor-*.jar app.jar
EXPOSE 8085
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=5 \
    CMD wget -qO- http://localhost:8085/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
