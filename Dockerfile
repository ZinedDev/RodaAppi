# Baut die ganze App (Frontend + Backend) zu einem einzigen kleinen Container.
# Wird vom Hoster (z. B. Render) automatisch benutzt. Lokal testen:
#   docker build -t rodaappi .
#   docker run -p 8080:8080 -e MONGODB_URI=... -e GOOGLE_ID=... -e GOOGLE_SECRET=... rodaappi

# 1) Frontend bauen (React/Vite -> fertige Dateien in /frontend/dist)
FROM node:22-alpine AS frontend
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# 2) Backend bauen (Spring Boot); das fertige Frontend wird mit eingepackt.
#    Die Tests laufen nicht hier, sondern bei jedem Push in GitHub Actions.
FROM maven:3.9-eclipse-temurin-25 AS backend
WORKDIR /backend
COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline -DskipTests
COPY backend/src ./src
COPY --from=frontend /frontend/dist ./src/main/resources/static
RUN mvn -B -q package -DskipTests

# 3) Schlankes Laufzeit-Image: nur Java und die fertige App, kein Quellcode
FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --no-create-home rodaappi
COPY --from=backend /backend/target/*.jar app.jar
USER rodaappi

# Frontend und Backend laufen unter derselben Adresse
ENV APP_FRONTEND_URL=/
# Der Hoster nimmt https entgegen und reicht intern weiter; so erkennt die App das
ENV SERVER_FORWARD_HEADERS_STRATEGY=native
# Sparsam mit Speicher umgehen (kleine Gratis-Server haben 512 MB)
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -Xss512k"

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
