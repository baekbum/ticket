FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.gradle sh ./gradlew --no-daemon bootJar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl fontconfig font-dejavu \
    && addgroup -S -g 10001 ticksy && adduser -S -u 10001 -G ticksy ticksy \
    && mkdir -p /app/uploads/explanations \
    && chown -R ticksy:ticksy /app
ARG SERVICE
COPY --from=build /src/${SERVICE}/build/libs/${SERVICE}-0.0.1-SNAPSHOT.jar /app/app.jar
COPY infra/production/java-entrypoint.sh /usr/local/bin/ticksy
USER ticksy
ENTRYPOINT ["sh", "/usr/local/bin/ticksy"]
