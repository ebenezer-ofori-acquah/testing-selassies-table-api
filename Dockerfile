FROM maven:3.9.16-eclipse-temurin-21

WORKDIR /workspace

COPY pom.xml .
COPY src ./src

ENV API_BASE_URL=http://host.docker.internal:8080

CMD ["sh", "-c", "rm -rf target/allure-results && exec mvn --batch-mode verify"]
