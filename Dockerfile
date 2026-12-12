# Build stage: compile with Maven
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B package -DskipTests

# Run stage: small image with only Java + the jar
FROM eclipse-temurin:25-jre
WORKDIR /app
# Run as an ordinary user, not root, so a bug in the app can't change the container
RUN groupadd --system petly && useradd --system --gid petly --no-create-home petly
COPY --from=build --chown=root:root /app/target/*.jar app.jar
USER petly
EXPOSE 5080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
