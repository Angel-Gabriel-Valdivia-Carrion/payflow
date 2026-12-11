# ---- Stage 1: build the jar with Maven (not shipped) ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
# Copy only the pom first: Docker caches the dependency download layer until the pom changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
# Tests run in CI / locally, not while building the image.
RUN mvn -B -q -DskipTests package

# ---- Stage 2: small runtime image (JRE only, non-root user) ----
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /build/target/accounts-service-*.jar app.jar
USER app
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
