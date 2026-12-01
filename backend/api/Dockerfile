# API SafeZone para o Render (Web Service do tipo Docker, Root Directory = backend/api).
# Estágio 1 compila com JDK 21; estágio 2 roda só com o JRE.

FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
# o pom e o wrapper vêm antes do código: se só o código mudar, as dependências ficam em cache
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN sh ./mvnw -q -B dependency:go-offline
COPY src src
# os testes precisam de banco; rode-os localmente antes do merge
RUN sh ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
# memória ajustada aos 512 MB do plano gratuito do Render
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -Xss512k"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
