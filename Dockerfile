# Runtime image. The jar is built on the host (or CI) with `mvn package` before `docker build`.
# A self-contained multi-stage build is available in Dockerfile.build for environments without Maven.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd -r app && useradd -r -g app app
COPY target/zk-webui.jar app.jar
USER app
EXPOSE 9090
HEALTHCHECK --interval=5s --timeout=4s --retries=40 \
    CMD curl -fsS http://localhost:9090/actuator/health | grep -q UP || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
