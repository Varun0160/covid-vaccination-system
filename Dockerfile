# ---------- Stage 1: build the jar ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Copy pom first so dependencies are cached unless pom.xml changes
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q -DskipTests package

# ---------- Stage 2: small runtime image ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# Run as a normal user, not root
RUN useradd --system --create-home appuser
COPY --from=build /build/target/*.jar app.jar
USER appuser

EXPOSE 1010
ENTRYPOINT ["java", "-jar", "app.jar"]