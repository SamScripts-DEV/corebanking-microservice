FROM eclipse-temurin:25-jdk-noble AS build
WORKDIR /workspace
COPY --chmod=0755 mvnw ./
COPY .mvn/ .mvn/
COPY pom.xml ./
COPY customer-service/pom.xml customer-service/
COPY account-service/pom.xml account-service/
COPY customer-service/src/main/ customer-service/src/main/
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -q -pl customer-service -am \
    -Dmaven.test.skip=true -Djacoco.skip=true package
RUN cp customer-service/target/customer-service-*.jar application.jar \
 && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

FROM eclipse-temurin:25-jre-noble
RUN if ! command -v curl >/dev/null 2>&1; then \
      apt-get update \
      && apt-get install -y --no-install-recommends curl \
      && rm -rf /var/lib/apt/lists/*; \
    fi \
 && groupadd --system --gid 10001 corebanking \
 && useradd --system --uid 10001 --gid corebanking --no-create-home --shell /usr/sbin/nologin corebanking
WORKDIR /application
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./
USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60.0", "-jar", "application.jar"]
