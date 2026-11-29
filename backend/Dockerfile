FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B verify

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system examledger && useradd --system --gid examledger examledger && mkdir -p /app/data && chown examledger:examledger /app/data
COPY --from=build /workspace/target/examledger-api-0.1.0-SNAPSHOT.jar app.jar
USER examledger
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
