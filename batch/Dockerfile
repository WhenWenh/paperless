FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /app

COPY mvnw .
COPY .mvn .mvn
COPY pom.xml .
COPY share/pom.xml share/pom.xml
COPY api/pom.xml api/pom.xml
COPY ocr/pom.xml ocr/pom.xml
COPY genai/pom.xml genai/pom.xml
COPY batch/pom.xml batch/pom.xml

RUN sed -i 's/\r$//' mvnw && chmod +x mvnw

COPY batch/src batch/src
COPY batch/examples batch/examples
RUN ./mvnw -B -pl batch -am package

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

COPY --from=build /app/batch/target/batch-*.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
