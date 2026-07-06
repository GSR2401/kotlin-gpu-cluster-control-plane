FROM gradle:8.14-jdk21 AS build
WORKDIR /workspace
COPY settings.gradle.kts build.gradle.kts ./
COPY src ./src
RUN gradle clean installDist --no-daemon

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 appuser
WORKDIR /app
COPY --from=build /workspace/build/install/kotlin-gpu-cluster-control-plane/ ./
USER appuser
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["/app/bin/kotlin-gpu-cluster-control-plane"]
