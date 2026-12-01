FROM maven:3.9.12-eclipse-temurin-21 AS build
WORKDIR /workspace
ENV MAVEN_OPTS="-Xmx384m -XX:ActiveProcessorCount=2"
COPY . .
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn --batch-mode --no-transfer-progress -pl notification-service -am package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/notification-service/target/notification-service-1.0-SNAPSHOT.jar app.jar
ENV SERVER_ADDRESS=0.0.0.0 \
    JAVA_TOOL_OPTIONS="-Xms32m -Xmx128m -XX:ActiveProcessorCount=2 -XX:ReservedCodeCacheSize=48m -Xss512k"
USER 10001:10001
EXPOSE 8090
ENTRYPOINT ["java","-jar","app.jar"]
