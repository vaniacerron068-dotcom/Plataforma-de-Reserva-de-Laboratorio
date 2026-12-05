# 1) Compilar el frontend
FROM node:22-alpine AS frontend
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# 2) Compilar el backend
FROM maven:3.9-eclipse-temurin-17 AS backend
WORKDIR /app
COPY PlataformaReservas/pom.xml ./
COPY PlataformaReservas/src ./src
RUN mvn -B -q clean package -DskipTests

# 3) Imagen final: API + sitio web en un solo contenedor
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=backend /app/target/app.jar ./app.jar
COPY --from=frontend /app/dist ./public
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
