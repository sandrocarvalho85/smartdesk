FROM eclipse-temurin:21-jre-jammy

WORKDIR /app
COPY --chown=10001:10001 target/user-service-*.jar /app/user-service.jar
USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/user-service.jar"]
