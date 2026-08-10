FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/target/customer-service-agent-0.1.0-SNAPSHOT.jar /app/app.jar
COPY customer_orders.json product_catalog.json /app/
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
