# syntax=docker/dockerfile:1

# ---- build stage: compile the Spring Boot fat jar with Maven ----
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app

# Cache dependencies first (only re-downloads when pom.xml changes).
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Build the application jar (tests skipped for faster/cheaper cloud builds).
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ---- run stage: slim JRE image that just runs the jar ----
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/fhir-fsh-generator-1.0.0.jar app.jar

# Let the JVM use the container's memory limit (important on Render's free 512MB plan).
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"

# Render injects the port to listen on via the PORT env var; Spring reads server.port=${PORT:8080}.
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
