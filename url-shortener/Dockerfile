FROM maven:3.9-eclipse-temurin-21 AS build-stage
WORKDIR /workspace

COPY pom.xml .
RUN mvn dependency:go-offline -B -q

COPY src ./src
RUN mvn package -DskipTests -B -q

FROM eclipse-temurin:21-jre AS runtime-stage
WORKDIR /app

COPY --from=build-stage /workspace/target/url-shortener-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
