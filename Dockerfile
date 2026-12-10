FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /build
COPY pom.xml .
RUN mvn -B -ntp dependency:copy-dependencies -DincludeScope=runtime

COPY src/ src/
RUN mvn -B -ntp package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/classes/ ./classes/
COPY --from=build /build/target/dependency/ ./lib/
ENTRYPOINT ["java", "-cp", "/app/classes:/app/lib/*"]
