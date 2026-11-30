# syntax=docker/dockerfile:1

# ---- Etapa 1: compilar. Aquí sí hay Maven y el JDK completo; nada de esto llega a la imagen final.
FROM eclipse-temurin:21-jdk AS construccion
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
# La caché de Maven evita volver a descargar las librerías en cada construcción.
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp -DskipTests package

# ---- Etapa 2: la imagen final, solo con lo necesario para ejecutar (JRE y el .jar).
FROM eclipse-temurin:21-jre
# curl: para el chequeo de salud de Docker Compose. Usuario sin privilegios y con número fijo (Kubernetes lo exige).
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 fincore \
    && useradd --system --uid 10001 --gid 10001 --no-create-home --shell /usr/sbin/nologin fincore
WORKDIR /app
COPY --from=construccion /app/target/*.jar /app/app.jar
USER 10001:10001
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
