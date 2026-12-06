FROM node:20-bookworm-slim AS node

FROM eclipse-temurin:21-jdk-noble AS build

COPY --from=node /usr/local/bin/node /usr/local/bin/node
COPY --from=node /usr/local/lib/node_modules/npm /usr/local/lib/node_modules/npm
RUN ln -s ../lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm

WORKDIR /app
COPY . .
RUN ./gradlew --no-daemon bootJar

FROM eclipse-temurin:21-jre-noble

WORKDIR /app
COPY --from=build /app/build/libs/user-service-0.0.1-SNAPSHOT.jar /app/application.jar
COPY docker/application.yml /app/config/application.yml

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/application.jar"]
