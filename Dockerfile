FROM maven:3-eclipse-temurin-25@sha256:76d19431f9ac48f100fc7b0ba10590c643816dfbe302edc8edeca954c4772cbd AS build

WORKDIR /build
COPY pom.xml ./
RUN mvn -B -ntp dependency:go-offline
COPY src/ ./src/
COPY WebContent/ ./WebContent/
# Without a build time, every file in the WAR is dated 1980. Tomcat makes ETags from
# size and date, so browsers would keep an old file when a new one has the same size.
RUN mvn -B -ntp package -DskipTests -Dproject.build.outputTimestamp=$(date +%s)

FROM eclipse-temurin:25-jre-alpine@sha256:69c2a26e9894016e274c880fa542956d005b3755f84db765145185e87405bd89

RUN addgroup -S trumpcards && adduser -S -G trumpcards trumpcards \
    && mkdir -p /app/work \
    && chown trumpcards:trumpcards /app /app/work
WORKDIR /app/work
COPY --from=build --chown=trumpcards:trumpcards /build/target/dependency/webapp-runner.jar /app/webapp-runner.jar
COPY --from=build --chown=trumpcards:trumpcards /build/target/*.war /app/app.war
USER trumpcards
ENV PORT=8080
EXPOSE 8080
CMD ["sh", "-c", "exec java -XX:MaxRAMPercentage=70 -XX:+UseSerialGC -jar /app/webapp-runner.jar --port \"$PORT\" /app/app.war"]
