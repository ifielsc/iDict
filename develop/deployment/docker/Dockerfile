# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
ARG JAVA_IMAGE=eclipse-temurin@sha256:03fedab2c0d7355868b5ba5330d64088b956a0bfac48f904e5c57207e261e2c9
FROM ${JAVA_IMAGE}
ARG LIBREOFFICE_VERSION=4:24.2.7-0ubuntu0.24.04.7
ARG CURL_VERSION=8.5.0-2ubuntu10.16
ARG FONTCONFIG_VERSION=2.15.0-1.1ubuntu2
RUN test -n "$LIBREOFFICE_VERSION" && apt-get update && \
    DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
      "libreoffice-writer=$LIBREOFFICE_VERSION" "curl=$CURL_VERSION" "fontconfig=$FONTCONFIG_VERSION" && \
    mkdir -p /opt/idict/licenses /var/lib/idict/secrets /config /drivers && \
    dpkg-query -W > /opt/idict/licenses/system-packages.txt && \
    rm -rf /var/lib/apt/lists/* && \
    groupadd --gid 10001 idict && useradd --uid 10001 --gid idict --home-dir /var/lib/idict --no-create-home idict && \
    chown -R idict:idict /var/lib/idict
WORKDIR /opt/idict
COPY idict-starter-1.0.0.jar ./
COPY fonts/ /usr/local/share/fonts/idict/
COPY licenses/ ./licenses/
COPY entrypoint.sh ./
RUN chmod 755 entrypoint.sh && fc-cache -f
ENV IDICT_HOME=/var/lib/idict IDICT_RUNTIME_DIRECTORY=/var/lib/idict \
    IDICT_BIND_ADDRESS=0.0.0.0 IDICT_PORT=8080 IDICT_WORD_ENGINE=/usr/bin/libreoffice \
    HOME=/var/lib/idict
USER 10001:10001
EXPOSE 8080
STOPSIGNAL SIGTERM
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
    CMD curl --fail --silent http://127.0.0.1:8080/actuator/health >/dev/null || exit 1
ENTRYPOINT ["/opt/idict/entrypoint.sh"]
