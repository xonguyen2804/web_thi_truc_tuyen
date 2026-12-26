FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /build
COPY pom.xml ./
COPY src/ ./src/
RUN mvn -B package

FROM tomcat:10.1-jdk21-temurin

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

COPY docker/server.xml /usr/local/tomcat/conf/server.xml
COPY --from=build /build/target/OnlineExam.war /usr/local/tomcat/webapps/OnlineExam.war