FROM eclipse-temurin:8-jre-jammy

LABEL maintainer="swy-bigdata-training"
WORKDIR /app

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms256m -Xmx512m -Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8"

COPY target/swy-bigdata-system.jar /app/app.jar

# 可选：把内网 Harbor 的 CA 证书放到 certs/*.crt，构建时导入 JVM 信任库
COPY certs /tmp/harbor-certs
RUN if ls /tmp/harbor-certs/*.crt >/dev/null 2>&1; then \
        i=0; \
        for cert in /tmp/harbor-certs/*.crt; do \
            i=$((i+1)); \
            keytool -importcert -noprompt -trustcacerts -alias "harbor-ca-$i" \
                -file "$cert" \
                -keystore "$JAVA_HOME/lib/security/cacerts" \
                -storepass changeit; \
        done; \
    fi \
    && rm -rf /tmp/harbor-certs

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
