FROM maven:3.9.16-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml ./
COPY maven-settings.xml /root/.m2/settings.xml
RUN mvn -B -ntp -s /root/.m2/settings.xml dependency:go-offline
COPY src ./src
RUN mvn -B -ntp -s /root/.m2/settings.xml clean package -DskipTests
FROM eclipse-temurin:25-jre
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 appuser
COPY --from=build /app/target/backend-0.1.0.jar app.jar
USER appuser
EXPOSE 8080
HEALTHCHECK --interval=20s --timeout=5s --start-period=60s --retries=12 CMD curl --fail --silent http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java","-XX:MaxRAMPercentage=75","-jar","app.jar"]
