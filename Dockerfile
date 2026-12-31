FROM maven:3-eclipse-temurin-25@sha256:76d19431f9ac48f100fc7b0ba10590c643816dfbe302edc8edeca954c4772cbd AS build

WORKDIR /build
COPY pom.xml ./
RUN mvn -B -ntp dependency:go-offline
COPY src/ ./src/
COPY WebContent/ ./WebContent/
# Without a build time, every file in the WAR is dated 1980. Tomcat makes ETags from
# size and date, so browsers would keep an old file when a new one has the same size.
RUN mvn -B -ntp package -DskipTests -Dproject.build.outputTimestamp=$(date +%s)

FROM tomcat:11.0.30-jre25-temurin-noble@sha256:c60926ef846cb7c70e3b4a508aa941b0da409c01a2274f56042e12ad82e20186

# Take the port from PORT, close the shutdown port, and keep no access log in the container.
RUN sed -i -e 's/port="8080"/port="${port.http}"/' -e 's/port="8005"/port="-1"/' \
        -e 's/autoDeploy="true"/autoDeploy="false"/' -e '/<Valve className="org.apache.catalina.valves.AccessLogValve"/,/\/>/d' conf/server.xml \
    && grep -q 'port="${port.http}"' conf/server.xml && grep -q '<Server port="-1"' conf/server.xml \
    && grep -q 'autoDeploy="false"' conf/server.xml && ! grep -q AccessLogValve conf/server.xml \
    && groupadd -r trumpcards && useradd -r -g trumpcards trumpcards \
    && chown -R trumpcards:trumpcards webapps work temp logs conf
COPY --from=build --chown=trumpcards:trumpcards /build/target/*.war webapps/ROOT.war
USER trumpcards
ENV PORT=8080
EXPOSE 8080
CMD ["sh", "-c", "export CATALINA_OPTS=\"-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Dport.http=$PORT\"; exec catalina.sh run"]
