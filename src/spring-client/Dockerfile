# 第一階段：用 Maven 編譯
FROM maven:3-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY src ./src
RUN mvn -q -B package

# 第二階段：只放執行需要的東西，映像檔比較小
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/app.jar .
# 不用 root 執行
USER 10001
EXPOSE 8080
CMD ["java", "-XX:MaxRAMPercentage=50", "-jar", "app.jar"]
