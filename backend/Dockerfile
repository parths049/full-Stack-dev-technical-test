FROM maven:3-eclipse-temurin-27 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline
COPY src src
# The tests start a PostgreSQL container, which an image build cannot do. See the README for running them.
RUN mvn -B -ntp package -Dmaven.test.skip=true

FROM eclipse-temurin:27-jre
WORKDIR /app
RUN useradd --system --no-create-home app
COPY --from=build /build/target/inventory.jar .
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "inventory.jar"]
