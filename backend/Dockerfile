# Imagem da API para um contêiner de 512 MB. Monte a partir desta pasta: docker build -t cashflow-api .
# As variáveis de ambiente que ela espera estão em .env.example.

FROM eclipse-temurin:25-jdk AS compilacao
WORKDIR /app
# As dependências mudam pouco: em uma camada própria, só são baixadas de novo quando o pom.xml muda.
COPY .mvn .mvn
COPY mvnw pom.xml ./
# "sh mvnw" porque o arquivo não tem permissão de execução no git.
RUN sh mvnw -B -q dependency:go-offline
COPY src src
# Os testes precisam de um banco e rodam no CI, antes desta etapa.
RUN sh mvnw -B -q package -DskipTests \
    && java -Djarmode=tools -jar target/cashflow-api-*.jar extract --layers --destination camadas \
    && mv camadas/application/cashflow-api-*.jar camadas/application/app.jar

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --no-create-home --shell /usr/sbin/nologin cashflow

# Da que menos muda para a que mais muda: um deploy comum só envia a última, de poucos KB.
COPY --from=compilacao /app/camadas/dependencies/ ./
COPY --from=compilacao /app/camadas/spring-boot-loader/ ./
COPY --from=compilacao /app/camadas/snapshot-dependencies/ ./
COPY --from=compilacao /app/camadas/application/ ./
USER cashflow

# MALLOC_ARENA_MAX: o glibc reserva áreas de memória para as threads. Duas bastam e evitam que o processo inche.
ENV LANG=C.UTF-8 TZ=America/Sao_Paulo MALLOC_ARENA_MAX=2

EXPOSE 8080

# Medido no Windows com 600 envios de 1 MB, 30 ao mesmo tempo (quatro em processamento e os outros recebendo 503): a JVM
# inteira chegou a 415 MB. No Linux, quem confere é o CI, só com uso leve.
#   -Xmx200m                 Coube tudo isso. Metaspace, código e threads usam perto de 180 MB além disto.
#   -Xss512k                 Metade da pilha padrão, para até 30 threads do Tomcat e as da JVM.
#   UseSerialGC              O coletor que menos gasta memória, e o certo para uma fração de CPU.
#   UseCompactObjectHeaders  Cada objeto fica menor (Java 25).
#   TieredStopAtLevel=1      Sem o compilador C2, que sozinho chegou a usar 84 MB. Sobe mais rápido e perde velocidade
#                            só em cálculo longo, que esta API quase não tem.
#   ReservedCodeCacheSize    Teto do código compilado. O uso medido ficou abaixo de 30 MB.
#   ExitOnOutOfMemoryError   Sem memória, o processo termina e a hospedagem sobe outro, em vez de seguir pela metade.
#   user.timezone, *.encoding  Não dependem do que a imagem base traz.
# A forma de lista faz do java o processo 1: ele recebe o SIGTERM e termina os pedidos em andamento antes de sair.
ENTRYPOINT ["java", \
    "-Xmx200m", \
    "-Xss512k", \
    "-XX:+UseSerialGC", \
    "-XX:+UseCompactObjectHeaders", \
    "-XX:TieredStopAtLevel=1", \
    "-XX:ReservedCodeCacheSize=64m", \
    "-XX:+ExitOnOutOfMemoryError", \
    "-Duser.timezone=America/Sao_Paulo", \
    "-Dfile.encoding=UTF-8", \
    "-Dstdout.encoding=UTF-8", \
    "-Dstderr.encoding=UTF-8", \
    "-jar", "app.jar"]
