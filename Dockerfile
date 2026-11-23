# Build from repo root: Railway Root Directory stays "/"
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY backend/mvnw .
COPY backend/.mvn .mvn
COPY backend/pom.xml .
COPY backend/src src
RUN chmod +x mvnw && ./mvnw -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
# The SPA sends event times as local wall-clock (no zone), and LogService
# compares them with LocalDateTime.now(). The container defaults to UTC, so
# a Sydney "now" looked 10 hours in the future and every save was rejected.
ENTRYPOINT ["java", "-Duser.timezone=Australia/Sydney", "-jar", "app.jar"]
