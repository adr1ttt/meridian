# One Dockerfile for every Java service. SERVICE picks which jar ends up in the image.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY libs libs
COPY services services
RUN --mount=type=cache,target=/root/.m2 mvn -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
ARG SERVICE
WORKDIR /app
RUN adduser -D -H meridian
COPY --from=build /src/services/${SERVICE}/target/${SERVICE}.jar app.jar
USER meridian
ENV JAVA_OPTS="-XX:+UseSerialGC -XX:MaxRAMPercentage=60 -Xss512k"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
