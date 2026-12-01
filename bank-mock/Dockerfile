# syntax=docker/dockerfile:1
# Контекст сборки - корень репозитория: модулю нужен родительский pom.xml.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY bank-mock/pom.xml bank-mock/
COPY bank-mock/src/main bank-mock/src/main
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -f bank-mock/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
USER app
WORKDIR /app
COPY --from=build /workspace/bank-mock/target/bank-mock-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
