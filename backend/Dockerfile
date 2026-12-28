FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S czechpath && adduser -S -G czechpath czechpath \
    && mkdir -p /app/data/avatars \
    && chown -R czechpath:czechpath /app
COPY --from=build --chown=czechpath:czechpath /workspace/target/czechpath-api-*.jar /app/app.jar
USER czechpath
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
