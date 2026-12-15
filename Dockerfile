FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
RUN mvn --batch-mode --no-transfer-progress -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -g 10001 -S cardguard && adduser -u 10001 -S -G cardguard cardguard
WORKDIR /app
COPY --from=build /build/target/cardguard-0.1.0-SNAPSHOT.jar ./cardguard.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/cardguard.jar"]
