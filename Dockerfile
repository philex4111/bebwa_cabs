FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY . .
RUN chmod +x gradlew && ./gradlew --no-daemon installDist

FROM eclipse-temurin:21-jre
WORKDIR /app
ENV PORT=8080
COPY --from=build --chown=10001:10001 /workspace/build/install/bebwa-cabs-backend/ ./
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["/app/bin/bebwa-cabs-backend"]
