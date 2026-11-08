# Image de l'application (optionnelle : la boutique utilise le service Windows,
# voir deploy/windows). Utile pour un serveur Linux ou des tests d'intégration.
#
#   docker build -t noutta-facturier .
#   docker run -p 8080:8080 -e DB_URL=... -e DB_PASSWORD=... -e JWT_SECRET=... noutta-facturier

FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src/ src/
RUN ./mvnw -B -q package -DskipTests

FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install -y --no-install-recommends postgresql-client curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --create-home noutta
WORKDIR /opt/noutta
COPY --from=build /app/target/noutta-facturier.jar app.jar
RUN mkdir -p logs sauvegardes && chown -R noutta:noutta /opt/noutta
USER noutta
ENV TZ=Africa/Douala \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -Dfile.encoding=UTF-8"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s \
    CMD curl -fsS http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
