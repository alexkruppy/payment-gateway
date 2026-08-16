FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml .
COPY gateway/pom.xml gateway/pom.xml
RUN mvn -B -q -pl gateway dependency:go-offline

COPY gateway/src gateway/src
RUN mvn -B -q -pl gateway package -DskipTests

FROM eclipse-temurin:21-jre
RUN groupadd --system --gid 1001 app && useradd --system --uid 1001 --gid app app
USER app
WORKDIR /app
COPY --from=build /workspace/gateway/target/gateway-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
