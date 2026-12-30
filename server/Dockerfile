FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
RUN ./gradlew --no-daemon --quiet dependencies > /dev/null
COPY wire wire
COPY src/main src/main
RUN ./gradlew --no-daemon installDist

FROM eclipse-temurin:21-jre-alpine
RUN adduser -S -D -H -u 10001 lopa
COPY --from=build /src/build/install/lopa-server /app
USER lopa
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s CMD wget -qO /dev/null http://127.0.0.1:8080/health
CMD ["/app/bin/lopa-server"]
