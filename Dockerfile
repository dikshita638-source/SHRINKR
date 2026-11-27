FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src src
RUN mvn -B -DskipTests clean package

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app
COPY --from=build /workspace/target/shrinkr-1.0.0.jar /app/shrinkr.jar
ENV APP_BASE_URL=https://shrinkr-j5mu.onrender.com
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java -jar /app/shrinkr.jar --server.port=${PORT:-8080}"]
