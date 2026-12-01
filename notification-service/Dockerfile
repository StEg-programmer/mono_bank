FROM maven:3.9.12-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn --batch-mode --no-transfer-progress -pl notification-service -am package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/notification-service/target/notification-service-1.0-SNAPSHOT.jar app.jar
ENV SERVER_ADDRESS=0.0.0.0
USER 10001
EXPOSE 8090
ENTRYPOINT ["java","-Xmx256m","-jar","app.jar"]
