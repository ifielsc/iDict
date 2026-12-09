#!/bin/sh
# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
set -eu
umask 077
test -r /config/application.yml || { echo 'Missing /config/application.yml / 缺少配置文件。' >&2; exit 1; }
mkdir -p "$IDICT_HOME/data" "$IDICT_HOME/logs" "$IDICT_HOME/secrets" "$IDICT_HOME/native"
# SQLite loads its bundled native library; /tmp deliberately remains noexec.
exec java -Dloader.path=file:/drivers/ -Dorg.sqlite.tmpdir="$IDICT_HOME/native" -jar /opt/idict/idict-starter-1.1.0.jar \
  --spring.config.additional-location=file:/config/application.yml,optional:file:/run/secrets/bootstrap.properties \
  --server.shutdown=graceful --spring.lifecycle.timeout-per-shutdown-phase=60s "$@"
