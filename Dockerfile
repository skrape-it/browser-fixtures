FROM eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b
LABEL org.opencontainers.image.source="https://github.com/skrape-it/browser-fixtures"
WORKDIR /app
COPY build/libs/browser-fixtures-*-all.jar browser-fixtures.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/browser-fixtures.jar"]
CMD ["--bind", "0.0.0.0"]
