FROM eclipse-temurin:17-jre-noble

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl fonts-dejavu-core \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 instrument \
    && useradd --uid 10001 --gid 10001 --no-create-home instrument \
    && install -d -m 0750 -o 10001 -g 10001 /app/logs /app/uploads /app/portal-assets

WORKDIR /app
COPY --chmod=0444 admin.jar /app/admin.jar

USER 10001:10001
EXPOSE 8080
CMD ["java", "-jar", "/app/admin.jar"]
