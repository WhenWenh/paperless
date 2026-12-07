FROM eclipse-temurin:25-jdk AS build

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

RUN ./mvnw dependency:go-offline -B

COPY batch/src batch/src

RUN ./mvnw package -pl batch -am -DskipTests -B

FROM eclipse-temurin:25-jre

WORKDIR /app

COPY --from=build /app/batch/target/batch-*.jar app.jar

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
