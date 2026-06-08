# ══════════════════════════════════════════════════════════════════
# FeatureFlux — Dockerfile Multietapa (Solo para CI/CD y nube)
# Para desarrollo local: usar ./mvnw spring-boot:run
# ══════════════════════════════════════════════════════════════════

# ── Etapa 1: Compilación ────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn package -DskipTests -B

# ── Etapa 2: Ejecución ligera ───────────────────────────────────
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar
EXPOSE 9091

# Memoria restringida para contenedores pequeños en la nube
ENTRYPOINT ["java", "-Xms128m", "-Xmx384m", "-jar", "app.jar"]
