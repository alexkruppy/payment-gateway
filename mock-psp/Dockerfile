FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml .
COPY mock-psp/pom.xml mock-psp/pom.xml
RUN mvn -B -q -pl mock-psp dependency:go-offline

COPY mock-psp/src mock-psp/src
RUN mvn -B -q -pl mock-psp package -DskipTests

FROM eclipse-temurin:21-jre
RUN groupadd --system --gid 1001 app && useradd --system --uid 1001 --gid app app
USER app
WORKDIR /app
COPY --from=build /workspace/mock-psp/target/mock-psp-*.jar mock-psp.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "mock-psp.jar"]
